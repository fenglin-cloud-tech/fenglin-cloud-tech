package com.fenglin.audit.service;

import com.fenglin.common.mybatis.partition.DdlConnectionConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 归档用跨租户读取器：日志与链按租户 RLS 隔离，整月归档必须看全量数据，
 * 因此显式使用独立 DDL 属主连接（{@code fl_login_ddl + SET ROLE fl_ddl_owner}）。
 * <p>只做 SELECT，不执行任何 DDL；连接每次用后即关，不放进应用连接池。</p>
 */
@Component
public class AuditArchiveReader {

    private static final Logger log = LoggerFactory.getLogger(AuditArchiveReader.class);
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String MONTHLY_PARTITION_PATTERN = "^hub_audit_log_[0-9]{6}$";

    private final DdlConnectionConfig ddl;

    public AuditArchiveReader(Environment environment) {
        this.ddl = DdlConnectionConfig.from(environment);
    }

    /**
     * 已存在的月分区后缀（yyyyMM），不含默认分区。
     */
    public List<String> listMonthlyPartitions(String schema, String parentTable) {
        String sql = "SELECT c.relname FROM pg_inherits i"
                + " JOIN pg_class p ON p.oid = i.inhparent"
                + " JOIN pg_class c ON c.oid = i.inhrelid"
                + " JOIN pg_namespace n ON n.oid = p.relnamespace"
                + " WHERE n.nspname = ? AND p.relname = ? AND c.relname ~ ?"
                + " ORDER BY c.relname";
        return query(sql, statement -> {
            statement.setString(1, schema);
            statement.setString(2, parentTable);
            statement.setString(3, MONTHLY_PARTITION_PATTERN);
        }, rs -> rs.getString(1).substring((parentTable + "_").length()));
    }

    /**
     * 整月事件类别统计：平台事件优先，其次安全事件，最后普通。
     */
    public MonthStats classify(YearMonth month) {
        String sql = "SELECT count(*),"
                + " count(*) FILTER (WHERE tenant_id = -1 OR event_type LIKE 'PLATFORM%') AS platform_count,"
                + " count(*) FILTER (WHERE risk_level IN ('HIGH', 'CRITICAL')"
                + "        OR event_type LIKE 'AUTH%' OR event_type LIKE '%MFA%'"
                + "        OR event_type LIKE '%PERMISSION%') AS security_count"
                + " FROM fenglin_hub.hub_audit_log WHERE occurred_at >= ? AND occurred_at < ?";
        return queryOne(sql, statement -> bindRange(statement, month), rs ->
                new MonthStats(rs.getLong(1), rs.getLong(2), rs.getLong(3)));
    }

    /**
     * 该月出现过的租户（日志与链取并集，平台租户 -1 也包含）。
     */
    public List<Long> tenantIds(YearMonth month) {
        String sql = "SELECT tenant_id FROM ("
                + " SELECT DISTINCT tenant_id FROM fenglin_hub.hub_audit_log"
                + "  WHERE occurred_at >= ? AND occurred_at < ?"
                + " UNION"
                + " SELECT DISTINCT tenant_id FROM fenglin_hub.hub_audit_chain WHERE partition_key = ?"
                + ") t ORDER BY tenant_id";
        return query(sql, statement -> {
            bindRange(statement, month);
            statement.setString(3, month.format(SUFFIX));
        }, rs -> rs.getLong(1));
    }

    /**
     * 该月有链记录的租户，用于链校验前置检查。
     */
    public List<Long> chainTenantIds(YearMonth month) {
        String sql = "SELECT DISTINCT tenant_id FROM fenglin_hub.hub_audit_chain"
                + " WHERE partition_key = ? AND deleted = 0 ORDER BY tenant_id";
        return query(sql, statement -> statement.setString(1, month.format(SUFFIX)), rs -> rs.getLong(1));
    }

    public List<Map<String, Object>> logs(long tenantId, YearMonth month) {
        String sql = "SELECT id, tenant_id, log_no, event_type, module, action, operator_id, operator_name,"
                + " target_type, target_id, request_id, trace_id, client_type, ip_enc, result, risk_level,"
                + " detail::text AS detail, occurred_at, created_by, created_at, deleted, version"
                + " FROM fenglin_hub.hub_audit_log"
                + " WHERE tenant_id = ? AND occurred_at >= ? AND occurred_at < ?"
                + " ORDER BY occurred_at, id";
        return query(sql, statement -> {
            statement.setLong(1, tenantId);
            bindRange(statement, month, 1);
        }, this::toRow);
    }

    public List<Map<String, Object>> chainRows(long tenantId, YearMonth month) {
        String sql = "SELECT id, tenant_id, log_id, partition_key, seq_no, content_hash, prev_hash, chain_hash,"
                + " anchor_at, created_at, updated_at, deleted, version"
                + " FROM fenglin_hub.hub_audit_chain"
                + " WHERE tenant_id = ? AND partition_key = ?"
                + " ORDER BY seq_no, id";
        return query(sql, statement -> {
            statement.setLong(1, tenantId);
            statement.setString(2, month.format(SUFFIX));
        }, this::toRow);
    }

    private Map<String, Object> toRow(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            row.put(meta.getColumnLabel(i).toLowerCase(), rs.getObject(i));
        }
        return row;
    }

    private void bindRange(PreparedStatement statement, YearMonth month) throws SQLException {
        bindRange(statement, month, 0);
    }

    private void bindRange(PreparedStatement statement, YearMonth month, int offset) throws SQLException {
        statement.setObject(offset + 1, OffsetDateTime.ofInstant(
                month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
        statement.setObject(offset + 2, OffsetDateTime.ofInstant(
                month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC));
    }

    private <T> List<T> query(String sql, StatementBinder binder, RowMapper<T> mapper) {
        try (Connection connection = ownerConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet rs = statement.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
                return rows;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("归档跨租户读取失败", ex);
        }
    }

    private <T> T queryOne(String sql, StatementBinder binder, RowMapper<T> mapper) {
        List<T> rows = query(sql, binder, mapper);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Connection ownerConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(ddl.url(), ddl.username(), ddl.password());
        try {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET ROLE " + quote(ddl.role()));
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT current_user")) {
                rs.next();
                if (!ddl.role().equals(rs.getString(1))) {
                    throw new SQLException("DDL 连接 SET ROLE 未生效：期望 " + ddl.role());
                }
            }
            return connection;
        } catch (SQLException | RuntimeException ex) {
            connection.close();
            log.error("归档读取器无法获得 DDL 属主连接", ex);
            throw ex;
        }
    }

    private String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    /**
     * @param total         日志总行数
     * @param platformCount 平台级行数（tenant_id=-1 或 PLATFORM* 事件）
     * @param securityCount 安全类行数
     */
    public record MonthStats(long total, long platformCount, long securityCount) {

        public String maxEventClass() {
            if (platformCount > 0) {
                return "PLATFORM";
            }
            if (securityCount > 0) {
                return "SECURITY";
            }
            return "STANDARD";
        }
    }
}
