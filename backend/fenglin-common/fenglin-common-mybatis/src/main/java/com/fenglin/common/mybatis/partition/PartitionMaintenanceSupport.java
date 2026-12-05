package com.fenglin.common.mybatis.partition;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 月分区维护公共实现：单事务内完成建分区/迁移默认分区数据/授权/RLS 策略复制。
 * <p>
 * 硬约束：
 * <ul>
 *   <li>同一事务内执行 DETACH → CREATE → 搬数 → DELETE → ATTACH，失败整体回滚，不会留下脱挂的 DEFAULT；</li>
 *   <li>以 {@code pg_try_advisory_xact_lock(2100, lockKey)} 串行化，拿不到锁直接放弃本次，不做任何部分操作；</li>
 *   <li>新分区开启 RLS 并逐条复制父表策略，不新增父表没有的策略。</li>
 * </ul>
 * DDL 使用独立数据源（{@code fenglin.db.ddl.*}）：以 {@code fl_login_ddl} 登录并立即
 * {@code SET ROLE fl_ddl_owner}，每次操作单连接、用后即关。找不到 DDL 配置或身份校验不通过即失败，
 * 不存在回退到应用数据源（超级用户）的兜底路径。
 */
public class PartitionMaintenanceSupport {

    private static final Logger log = LoggerFactory.getLogger(PartitionMaintenanceSupport.class);

    private static final int LOCK_NAMESPACE = 2100;
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final DateTimeFormatter TIMESTAMPTZ_BOUND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssxx");
    private static final DateTimeFormatter DATE_BOUND = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DdlConnectionConfig ddl;

    public PartitionMaintenanceSupport(DdlConnectionConfig ddl) {
        this.ddl = ddl;
    }

    /**
     * 启动自检：DDL 连接必须同时满足
     * session_user=登录角色、current_user=DDL 属主、对 schema 有 CREATE、非超级用户、非 BYPASSRLS。
     *
     * @throws IllegalStateException 连接不可用或任一条件不满足
     */
    public void verifyIdentity(String schema) {
        try (Connection connection = ownerConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT session_user, current_user,"
                             + " (SELECT rolsuper FROM pg_roles WHERE rolname = current_user),"
                             + " (SELECT rolbypassrls FROM pg_roles WHERE rolname = current_user),"
                             + " has_schema_privilege(current_user, " + literal(schema) + ", 'CREATE')")) {
            rs.next();
            String sessionUser = rs.getString(1);
            String currentUser = rs.getString(2);
            boolean superuser = rs.getBoolean(3);
            boolean bypassRls = rs.getBoolean(4);
            boolean canCreate = rs.getBoolean(5);

            List<String> violations = new ArrayList<>();
            if (!ddl.username().equals(sessionUser)) {
                violations.add("session_user=" + sessionUser + "，期望 " + ddl.username());
            }
            if (!ddl.role().equals(currentUser)) {
                violations.add("current_user=" + currentUser + "，期望 " + ddl.role());
            }
            if (superuser) {
                violations.add("rolsuper=true，DDL 角色不允许超级用户");
            }
            if (bypassRls) {
                violations.add("rolbypassrls=true，DDL 角色不允许绕过 RLS");
            }
            if (!canCreate) {
                violations.add("has_schema_privilege(" + schema + ", CREATE)=false");
            }
            if (!violations.isEmpty()) {
                throw new IllegalStateException("DDL 身份自检未通过：" + String.join("；", violations));
            }
            log.info("DDL 身份自检通过：session_user={} current_user={} schema={} CREATE=true rolsuper=false rolbypassrls=false",
                    sessionUser, currentUser, schema);
        } catch (SQLException ex) {
            throw new IllegalStateException("DDL 连接不可用，请检查 " + DdlConnectionConfig.PREFIX
                    + "* 与 FL_LOGIN_DDL_PASSWORD", ex);
        }
    }

    /**
     * 从 {@code today} 所在月起，连续确保 {@code monthCount} 个月的分区存在，返回本次新建数量。
     */
    public int ensureMonths(PartitionSpec spec, LocalDate today, int monthCount) {
        YearMonth start = YearMonth.from(today);
        int created = 0;
        for (int i = 0; i < monthCount; i++) {
            if (ensureMonth(spec, start.plusMonths(i))) {
                created++;
            }
        }
        return created;
    }

    /**
     * 确保指定月份分区存在；已存在或未取得锁时返回 false。
     */
    public boolean ensureMonth(PartitionSpec spec, YearMonth month) {
        String child = spec.childName(month.format(SUFFIX));
        try (Connection connection = ownerConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!tryLock(connection, spec)) {
                    log.info("分区维护未取得锁，跳过本轮：{}.{} lockKey={}", spec.schema(), child, spec.lockKey());
                    connection.rollback();
                    return false;
                }
                if (exists(connection, spec, child)) {
                    connection.rollback();
                    return false;
                }
                long defaultRows = countDefaultRows(connection, spec, month);
                if (defaultRows == 0) {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute(createPartitionSql(spec, child, month));
                    }
                } else {
                    migrateDefaultPartition(connection, spec, child, month);
                }
                grant(connection, spec, child);
                applyRls(connection, spec, child);
                connection.commit();
                log.info("月分区 {}.{} 就绪，从默认分区迁移 {} 条记录", spec.schema(), child, defaultRows);
                return true;
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("维护月分区失败: " + spec.qualifiedParent() + " " + child, ex);
        }
    }

    /**
     * 目标月份分区是否已经存在（不取得锁，只读）。
     */
    public boolean partitionExists(PartitionSpec spec, YearMonth month) {
        String child = spec.childName(month.format(SUFFIX));
        try (Connection connection = ownerConnection()) {
            return exists(connection, spec, child);
        } catch (SQLException ex) {
            throw new IllegalStateException("查询月分区失败: " + spec.qualifiedParent() + " " + child, ex);
        }
    }

    /**
     * 目标月份在默认分区中的残留行数；退役前必须为 0，否则整月数据不完整，不能 DETACH。
     */
    public long countDefaultRows(PartitionSpec spec, YearMonth month) {
        try (Connection connection = ownerConnection()) {
            return countDefaultRows(connection, spec, month);
        } catch (SQLException ex) {
            throw new IllegalStateException("统计默认分区残留失败: " + spec.qualifiedParent() + " "
                    + month.format(SUFFIX), ex);
        }
    }

    /**
     * 退役指定月份分区：单事务内 DETACH 并重命名为 {@code <child>_retired}。
     * 未取得锁或分区不存在返回 false；DETACH/改名失败整体回滚，原分区保持在线。
     */
    public boolean retireMonth(PartitionSpec spec, YearMonth month) {
        String suffix = month.format(SUFFIX);
        String child = spec.childName(suffix);
        String retired = retiredName(spec, suffix);
        try (Connection connection = ownerConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!tryLock(connection, spec)) {
                    log.info("退役分区未取得锁，跳过本轮：{}.{} lockKey={}", spec.schema(), child, spec.lockKey());
                    connection.rollback();
                    return false;
                }
                if (!exists(connection, spec, child)) {
                    connection.rollback();
                    return false;
                }
                if (exists(connection, spec, retired)) {
                    throw new IllegalStateException("已存在退役分区表，拒绝重复退役: "
                            + spec.schema() + "." + retired);
                }
                try (Statement statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE " + spec.qualifiedParent()
                            + " DETACH PARTITION " + spec.schema() + "." + child);
                    statement.execute("ALTER TABLE " + spec.schema() + "." + child
                            + " RENAME TO " + retired);
                }
                connection.commit();
                log.info("月分区已退役：{}.{} -> {}", spec.schema(), child, retired);
                return true;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("退役月分区失败: " + spec.qualifiedParent() + " " + child, ex);
        }
    }

    /**
     * 清除指定月份的链记录并 DROP 已退役分区，两者在同一 DDL 事务内完成。
     * 分区已不存在视为已完成（幂等）；未取得锁返回 false。
     *
     * @param qualifiedChainTable 链记录表全名（如 fenglin_hub.hub_audit_chain）
     */
    public boolean dropRetiredWithChain(PartitionSpec spec, YearMonth month, String qualifiedChainTable) {
        if (!qualifiedChainTable.matches("[A-Za-z0-9_.]+")) {
            throw new IllegalArgumentException("非法链表名: " + qualifiedChainTable);
        }
        String suffix = month.format(SUFFIX);
        String retired = retiredName(spec, suffix);
        try (Connection connection = ownerConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!tryLock(connection, spec)) {
                    connection.rollback();
                    return false;
                }
                if (!exists(connection, spec, retired)) {
                    connection.rollback();
                    return true;
                }
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM " + qualifiedChainTable + " WHERE partition_key = ?")) {
                    delete.setString(1, suffix);
                    int removed = delete.executeUpdate();
                    log.info("清除归档月链记录：partition_key={} rows={}", suffix, removed);
                }
                try (Statement statement = connection.createStatement()) {
                    statement.execute("DROP TABLE " + spec.schema() + "." + retired);
                }
                connection.commit();
                log.info("已删除退役分区：{}.{}", spec.schema(), retired);
                return true;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("清理退役分区失败: " + spec.qualifiedParent() + " " + retired, ex);
        }
    }

    /**
     * 7 天后悔窗口内恢复：把 {@code <child>_retired} 改名并 ATTACH 回父表。
     * 分区已在线或退役表不存在返回 false；失败整体回滚。
     */
    public boolean restoreRetired(PartitionSpec spec, YearMonth month) {
        String suffix = month.format(SUFFIX);
        String child = spec.childName(suffix);
        String retired = retiredName(spec, suffix);
        try (Connection connection = ownerConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!tryLock(connection, spec)) {
                    connection.rollback();
                    return false;
                }
                if (!exists(connection, spec, retired) || exists(connection, spec, child)) {
                    connection.rollback();
                    return false;
                }
                try (Statement statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE " + spec.schema() + "." + retired
                            + " RENAME TO " + child);
                    statement.execute("ALTER TABLE " + spec.qualifiedParent()
                            + " ATTACH PARTITION " + spec.schema() + "." + child
                            + " " + bounds(spec, month));
                }
                connection.commit();
                log.info("已从退役分区恢复：{}.{}", spec.schema(), child);
                return true;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("恢复退役分区失败: " + spec.qualifiedParent() + " " + child, ex);
        }
    }

    private String retiredName(PartitionSpec spec, String suffix) {
        return spec.childName(suffix) + "_retired";
    }

    private boolean tryLock(Connection connection, PartitionSpec spec) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_xact_lock(?, ?)")) {
            statement.setInt(1, LOCK_NAMESPACE);
            statement.setInt(2, spec.lockKey());
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        }
    }

    private boolean exists(Connection connection, PartitionSpec spec, String child) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT to_regclass(?) IS NOT NULL")) {
            statement.setString(1, spec.schema() + "." + child);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        }
    }

    private long countDefaultRows(Connection connection, PartitionSpec spec, YearMonth month) throws SQLException {
        String sql = "SELECT count(*) FROM " + spec.qualifiedDefault()
                + " WHERE " + spec.keyColumn() + " >= ? AND " + spec.keyColumn() + " < ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindRange(statement, spec, month);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private void migrateDefaultPartition(Connection connection, PartitionSpec spec, String child, YearMonth month)
            throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + spec.qualifiedParent() + " DETACH PARTITION " + spec.qualifiedDefault());
            statement.execute(createPartitionSql(spec, child, month));
        }
        String predicate = spec.keyColumn() + " >= ? AND " + spec.keyColumn() + " < ?";
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO " + spec.qualifiedParent() + " SELECT * FROM " + spec.qualifiedDefault()
                        + " WHERE " + predicate)) {
            bindRange(insert, spec, month);
            insert.executeUpdate();
        }
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM " + spec.qualifiedDefault() + " WHERE " + predicate)) {
            bindRange(delete, spec, month);
            delete.executeUpdate();
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + spec.qualifiedParent()
                    + " ATTACH PARTITION " + spec.qualifiedDefault() + " DEFAULT");
        }
    }

    private void bindRange(PreparedStatement statement, PartitionSpec spec, YearMonth month) throws SQLException {
        if (spec.keyType() == PartitionSpec.KeyType.TIMESTAMPTZ) {
            statement.setObject(1, OffsetDateTime.ofInstant(
                    month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
            statement.setObject(2, OffsetDateTime.ofInstant(
                    month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
        } else {
            statement.setObject(1, java.sql.Date.valueOf(month.atDay(1)));
            statement.setObject(2, java.sql.Date.valueOf(month.plusMonths(1).atDay(1)));
        }
    }

    private String createPartitionSql(PartitionSpec spec, String child, YearMonth month) {
        return "CREATE TABLE " + spec.schema() + "." + child + " PARTITION OF " + spec.qualifiedParent()
                + " " + bounds(spec, month);
    }

    private String bounds(PartitionSpec spec, YearMonth month) {
        String from;
        String to;
        if (spec.keyType() == PartitionSpec.KeyType.TIMESTAMPTZ) {
            from = TIMESTAMPTZ_BOUND.format(month.atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC));
            to = TIMESTAMPTZ_BOUND.format(month.plusMonths(1).atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC));
        } else {
            from = DATE_BOUND.format(month.atDay(1));
            to = DATE_BOUND.format(month.plusMonths(1).atDay(1));
        }
        return "FOR VALUES FROM ('" + from + "') TO ('" + to + "')";
    }

    private void grant(Connection connection, PartitionSpec spec, String child) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String grantee : spec.grantees()) {
                statement.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON " + spec.schema() + "." + child
                        + " TO " + grantee);
            }
        }
    }

    /**
     * 与父表保持一致的 RLS：父表开启则子分区开启，并逐条复制父表策略；子分区已存在的同名策略跳过。
     */
    private void applyRls(Connection connection, PartitionSpec spec, String child) throws SQLException {
        boolean rls;
        boolean force;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT relrowsecurity, relforcerowsecurity FROM pg_class WHERE oid = ?::regclass")) {
            statement.setString(1, spec.qualifiedParent());
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                rls = rs.getBoolean(1);
                force = rs.getBoolean(2);
            }
        }
        if (!rls) {
            return;
        }
        String qualifiedChild = spec.schema() + "." + child;
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + qualifiedChild + " ENABLE ROW LEVEL SECURITY");
            if (force) {
                statement.execute("ALTER TABLE " + qualifiedChild + " FORCE ROW LEVEL SECURITY");
            }
        }
        for (Policy policy : parentPolicies(connection, spec)) {
            // 按语义判重：既有子分区可能存在等价但命名不同的策略（如 *_default_* 前缀），不能重复建
            if (equivalentPolicyExists(connection, qualifiedChild, policy)) {
                continue;
            }
            String sql = "CREATE POLICY " + quote(policy.name()) + " ON " + qualifiedChild
                    + " AS " + (policy.permissive() ? "PERMISSIVE" : "RESTRICTIVE")
                    + " FOR " + policy.command()
                    + " TO " + String.join(", ", policy.roles())
                    + (policy.using() == null ? "" : " USING (" + policy.using() + ")")
                    + (policy.check() == null ? "" : " WITH CHECK (" + policy.check() + ")");
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            }
        }
    }

    private List<Policy> parentPolicies(Connection connection, PartitionSpec spec) throws SQLException {
        String sql = "SELECT p.polname, p.polcmd, p.polpermissive, "
                + "pg_get_expr(p.polqual, p.polrelid), pg_get_expr(p.polwithcheck, p.polrelid), "
                + "p.polroles::text, "
                + "ARRAY(SELECT CASE WHEN r = 0 THEN 'PUBLIC' ELSE quote_ident(pg_get_userbyid(r)) END "
                + "FROM unnest(p.polroles) AS r) "
                + "FROM pg_policy p WHERE p.polrelid = ?::regclass ORDER BY p.polname";
        List<Policy> policies = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, spec.qualifiedParent());
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    policies.add(new Policy(rs.getString(1), rs.getString(2), command(rs.getString(2)),
                            rs.getBoolean(3), rs.getString(4), rs.getString(5), rs.getString(6),
                            (String[]) rs.getArray(7).getArray()));
                }
            }
        }
        return policies;
    }

    private boolean equivalentPolicyExists(Connection connection, String qualifiedChild, Policy policy)
            throws SQLException {
        String sql = "SELECT 1 FROM pg_policy ep WHERE ep.polrelid = ?::regclass"
                + " AND ep.polcmd = ? AND ep.polpermissive = ? AND ep.polroles::text = ?"
                + " AND coalesce(pg_get_expr(ep.polqual, ep.polrelid), '') = coalesce(?, '')"
                + " AND coalesce(pg_get_expr(ep.polwithcheck, ep.polrelid), '') = coalesce(?, '')";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, qualifiedChild);
            statement.setString(2, policy.code());
            statement.setBoolean(3, policy.permissive());
            statement.setString(4, policy.rolesText());
            statement.setString(5, policy.using());
            statement.setString(6, policy.check());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private String command(String code) {
        return switch (code) {
            case "r" -> "SELECT";
            case "a" -> "INSERT";
            case "w" -> "UPDATE";
            case "d" -> "DELETE";
            default -> "ALL";
        };
    }

    private String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    private String literal(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    /**
     * 独立 DDL 连接：以 {@code fl_login_ddl} 登录，连接建立后立即 {@code SET ROLE fl_ddl_owner}；
     * 没有 DDL 配置时构造阶段就会失败，不存在回退到应用数据源的路径。
     */
    private Connection ownerConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(ddl.url(), ddl.username(), ddl.password());
        try {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET ROLE " + quote(ddl.role()));
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT current_user")) {
                rs.next();
                String currentUser = rs.getString(1);
                if (!ddl.role().equals(currentUser)) {
                    throw new SQLException("DDL 连接 SET ROLE 未生效：期望 " + ddl.role() + "，实际 " + currentUser);
                }
            }
            return connection;
        } catch (SQLException | RuntimeException ex) {
            connection.close();
            throw ex;
        }
    }

    private record Policy(String name, String code, String command, boolean permissive, String using, String check,
                          String rolesText, String[] roles) {
    }
}
