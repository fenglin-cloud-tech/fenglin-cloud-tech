package com.fenglin.cloud.tenant.isolation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * L0 → L1/L2 逻辑克隆与校验（设计 04 §5.3 CLONE_CDC / DUMP_RESTORE）。
 *
 * <p>实现边界：</p>
 * <ul>
 *   <li>快照：按 {@code tenant_id} 从源 schema 复制租户业务表到目标 schema；</li>
 *   <li>增量：对存在 {@code updated_at} 且快照后被修改的表执行一次「按租户重放」，
 *       生产环境应替换为 PostgreSQL 逻辑复制槽（{@code pgoutput}）；本实现保证
 *       单库/跨库（H2、PG）都能验证切流前后数据一致；</li>
 *   <li>表结构：使用 {@code CREATE TABLE AS SELECT ... WHERE 1=0}，不复制索引/约束，
 *       生产迁移使用 {@code pg_dump -Fc} / {@code pg_restore} 保留完整 DDL。</li>
 * </ul>
 */
@Component
public class TenantTableCloner {

    private static final Logger log = LoggerFactory.getLogger(TenantTableCloner.class);
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("[a-z0-9_]{1,63}");
    private static final Set<String> EXCLUDED_PREFIXES = Set.of(
            "tenant", "flyway", "outbox", "consumed", "idempotency", "schema_version");

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record TableResult(String table, long sourceRows, long targetRows, String checksum) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record CloneResult(Instant snapshotAt, List<TableResult> tables, long totalRows,
                              String checksum) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record VerificationResult(int tablesChecked, long rowCountDiff, int checksumMismatch,
                                     double sampleRate, boolean passed, long totalRows,
                                     String checksum, List<TableResult> tables) {
    }

    /**
     * 全量快照克隆：目标 schema 必须已存在。
     */
    public CloneResult snapshot(DataSource source, String sourceSchema, DataSource target,
                                String targetSchema, String tenantId) {
        Instant startedAt = Instant.now();
        List<TableResult> results = new ArrayList<>();
        long totalRows = 0;
        StringBuilder digestInput = new StringBuilder();
        for (String table : tenantTables(source, sourceSchema)) {
            ensureTargetTable(source, sourceSchema, target, targetSchema, table);
            long copied = copyTenantRows(source, sourceSchema, target, targetSchema, table,
                    tenantId, null);
            long targetRows = count(target, targetSchema, table, tenantId);
            if (copied != targetRows) {
                throw new IllegalStateException("快照行数不一致：" + table + " 写入 " + copied
                        + " 目标 " + targetRows);
            }
            String checksum = checksum(source, sourceSchema, table, tenantId, 100);
            results.add(new TableResult(table, copied, targetRows, checksum));
            totalRows += copied;
            digestInput.append(table).append(':').append(copied).append(':')
                    .append(checksum).append(';');
        }
        return new CloneResult(startedAt, results, totalRows, sha256(digestInput.toString()));
    }

    /**
     * CDC 追平：对快照后发生变更的表按租户重放（生产替换为逻辑复制槽）。
     *
     * @return 追平消耗时间与是否有变更
     */
    public CatchupResult catchUp(DataSource source, String sourceSchema, DataSource target,
                                 String targetSchema, String tenantId, Instant snapshotAt) {
        Instant startedAt = Instant.now();
        List<String> changedTables = new ArrayList<>();
        long replayedRows = 0;
        for (String table : tenantTables(source, sourceSchema)) {
            if (!hasColumn(source, sourceSchema, table, "updated_at")) {
                continue;
            }
            long changed = countUpdatedAfter(source, sourceSchema, table, tenantId, snapshotAt);
            if (changed == 0) {
                continue;
            }
            ensureTargetTable(source, sourceSchema, target, targetSchema, table);
            deleteTenantRows(target, targetSchema, table, tenantId);
            replayedRows += copyTenantRows(source, sourceSchema, target, targetSchema, table,
                    tenantId, null);
            changedTables.add(table);
        }
        return new CatchupResult(changedTables, replayedRows,
                Duration.between(startedAt, Instant.now()));
    }

    public VerificationResult verify(DataSource source, String sourceSchema, DataSource target,
                                     String targetSchema, String tenantId, String mode) {
        boolean full = "FULL_CHECKSUM".equals(mode);
        boolean rowCountOnly = "ROW_COUNT".equals(mode);
        int sampleSize = full ? 10_000 : 100;
        double sampleRate = full ? 1.0 : 0.01;
        int tablesChecked = 0;
        long rowCountDiff = 0;
        int checksumMismatch = 0;
        long totalRows = 0;
        StringBuilder digestInput = new StringBuilder();
        List<TableResult> tables = new ArrayList<>();
        for (String table : tenantTables(source, sourceSchema)) {
            tablesChecked++;
            long sourceRows = count(source, sourceSchema, table, tenantId);
            long targetRows = count(target, targetSchema, table, tenantId);
            rowCountDiff += Math.abs(sourceRows - targetRows);
            totalRows += sourceRows;
            String sourceChecksum = rowCountOnly ? "" : checksum(source, sourceSchema, table,
                    tenantId, sampleSize);
            String targetChecksum = rowCountOnly ? "" : checksum(target, targetSchema, table,
                    tenantId, sampleSize);
            if (!rowCountOnly && !sourceChecksum.equals(targetChecksum)) {
                checksumMismatch++;
            }
            tables.add(new TableResult(table, sourceRows, targetRows, sourceChecksum));
            digestInput.append(table).append(':').append(sourceRows).append(':')
                    .append(sourceChecksum).append(';');
        }
        boolean passed = rowCountDiff == 0 && checksumMismatch == 0;
        return new VerificationResult(tablesChecked, rowCountDiff, checksumMismatch, sampleRate,
                passed, totalRows, sha256(digestInput.toString()), tables);
    }

    /**
     * 处理租户，入参依次为数据来源、schema 入参。
     *
     * @param dataSource 数据来源
     *
     * @param schema schema 入参
     *
     * @return 租户
     */
    public List<String> tenantTables(DataSource dataSource, String schema) {
        List<String> tables = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            String catalog = connection.getCatalog();
            try (ResultSet rs = connection.getMetaData().getTables(catalog, null, "%",
                    new String[]{"TABLE"})) {
                while (rs.next()) {
                    String tableSchema = rs.getString("TABLE_SCHEM");
                    String tableName = rs.getString("TABLE_NAME");
                    if (tableSchema == null || !tableSchema.equalsIgnoreCase(schema)) {
                        continue;
                    }
                    if (!SAFE_IDENTIFIER.matcher(tableName.toLowerCase(Locale.ROOT)).matches()) {
                        continue;
                    }
                    if (EXCLUDED_PREFIXES.stream().anyMatch(
                            prefix -> tableName.toLowerCase(Locale.ROOT).startsWith(prefix))) {
                        continue;
                    }
                    if (!hasColumn(connection, schema, tableName, "tenant_id")) {
                        continue;
                    }
                    tables.add(tableName);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("读取源表清单失败：" + schema, ex);
        }
        tables.sort(String::compareTo);
        return tables;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record CatchupResult(List<String> changedTables, long replayedRows,
                                Duration elapsed) {
    }

    private record ColumnDef(String name, String typeName, int size, int decimalDigits,
                             boolean notNull) {
    }

    private void ensureTargetTable(DataSource source, String sourceSchema, DataSource target,
                                   String targetSchema, String table) {
        if (tableExists(target, targetSchema, table)) {
            return;
        }
        String ddl = createTableDdl(source, sourceSchema, targetSchema, table);
        try (Connection connection = target.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(ddl);
        } catch (SQLException ex) {
            throw new IllegalStateException("创建目标表失败：" + qualify(targetSchema, table), ex);
        }
    }

    /**
     * 按源表元数据生成目标 DDL。L1 同实例可用 CTAS，但 L2 独立实例无法跨库
     * {@code SELECT}，因此统一走元数据 DDL，保证 L1/L2 同一代码路径。
     * 不复制索引/约束/默认值（生产使用 pg_dump -Fc 保留完整 DDL）。
     */
    private String createTableDdl(DataSource source, String sourceSchema, String targetSchema,
                                  String table) {
        List<ColumnDef> columns = new ArrayList<>();
        try (Connection connection = source.getConnection();
             ResultSet rs = connection.getMetaData().getColumns(connection.getCatalog(), null,
                     "%", "%")) {
            while (rs.next()) {
                if (!sourceSchema.equalsIgnoreCase(rs.getString("TABLE_SCHEM"))
                        || !table.equalsIgnoreCase(rs.getString("TABLE_NAME"))) {
                    continue;
                }
                columns.add(new ColumnDef(rs.getString("COLUMN_NAME"), rs.getString("TYPE_NAME"),
                        rs.getInt("COLUMN_SIZE"), rs.getInt("DECIMAL_DIGITS"),
                        rs.getInt("NULLABLE") == DatabaseMetaData.columnNoNulls));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("读取源表结构失败：" + table, ex);
        }
        if (columns.isEmpty()) {
            throw new IllegalStateException("源表没有列：" + table);
        }
        StringBuilder ddl = new StringBuilder("CREATE TABLE ")
                .append(qualify(targetSchema, table)).append(" (");
        for (int i = 0; i < columns.size(); i++) {
            ColumnDef column = columns.get(i);
            if (i > 0) {
                ddl.append(", ");
            }
            if (!SAFE_IDENTIFIER.matcher(column.name().toLowerCase(Locale.ROOT)).matches()) {
                throw new IllegalStateException("非法列名：" + column.name());
            }
            ddl.append(column.name()).append(' ').append(sqlType(column));
            if (column.notNull()) {
                ddl.append(" NOT NULL");
            }
        }
        return ddl.append(')').toString();
    }

    private static String sqlType(ColumnDef column) {
        String type = column.typeName().toUpperCase(Locale.ROOT);
        if ((type.contains("CHAR") || type.contains("BINARY")) && column.size() > 0
                && column.size() < 1_000_000) {
            return type + "(" + column.size() + ")";
        }
        if ((type.contains("DECIMAL") || type.contains("NUMERIC")) && column.size() > 0) {
            return type + "(" + column.size() + "," + Math.max(0, column.decimalDigits()) + ")";
        }
        return type;
    }

    private boolean tableExists(DataSource dataSource, String schema, String table) {
        try (Connection connection = dataSource.getConnection();
             ResultSet rs = connection.getMetaData().getTables(connection.getCatalog(), null,
                     "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                if (schema.equalsIgnoreCase(rs.getString("TABLE_SCHEM"))
                        && table.equalsIgnoreCase(rs.getString("TABLE_NAME"))) {
                    return true;
                }
            }
            return false;
        } catch (SQLException ex) {
            throw new IllegalStateException("检查目标表失败：" + table, ex);
        }
    }

    private long copyTenantRows(DataSource source, String sourceSchema, DataSource target,
                                String targetSchema, String table, String tenantId,
                                Instant since) {
        String where = since == null ? " WHERE tenant_id = ?"
                : " WHERE tenant_id = ? AND updated_at > ?";
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (since != null) {
            args.add(Timestamp.from(since));
        }
        try (Connection sourceConnection = source.getConnection();
             PreparedStatement select = sourceConnection.prepareStatement(
                     "SELECT * FROM " + qualify(sourceSchema, table) + where)) {
            bind(select, args);
            List<Object[]> rows = new ArrayList<>();
            String insert;
            try (ResultSet rs = select.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int columns = meta.getColumnCount();
                StringBuilder columnList = new StringBuilder();
                StringBuilder placeholders = new StringBuilder();
                for (int i = 1; i <= columns; i++) {
                    if (i > 1) {
                        columnList.append(", ");
                        placeholders.append(", ");
                    }
                    columnList.append(meta.getColumnName(i));
                    placeholders.append('?');
                }
                insert = "INSERT INTO " + qualify(targetSchema, table) + " (" + columnList
                        + ") VALUES (" + placeholders + ")";
                while (rs.next()) {
                    Object[] row = new Object[columns];
                    for (int i = 0; i < columns; i++) {
                        row[i] = rs.getObject(i + 1);
                    }
                    rows.add(row);
                }
            }
            if (rows.isEmpty()) {
                return 0;
            }
            try (Connection targetConnection = target.getConnection();
                 PreparedStatement batch = targetConnection.prepareStatement(insert)) {
                for (Object[] row : rows) {
                    for (int i = 0; i < row.length; i++) {
                        batch.setObject(i + 1, row[i]);
                    }
                    batch.addBatch();
                }
                batch.executeBatch();
            }
            return rows.size();
        } catch (SQLException ex) {
            throw new IllegalStateException("复制租户数据失败：" + table + " - " + ex.getMessage(),
                    ex);
        }
    }

    private void deleteTenantRows(DataSource target, String targetSchema, String table,
                                  String tenantId) {
        try (Connection connection = target.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM " + qualify(targetSchema, table) + " WHERE tenant_id = ?")) {
            statement.setString(1, tenantId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("清理目标租户数据失败：" + table, ex);
        }
    }

    private long count(DataSource dataSource, String schema, String table, String tenantId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM " + qualify(schema, table) + " WHERE tenant_id = ?")) {
            statement.setString(1, tenantId);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("统计行数失败：" + table, ex);
        }
    }

    private long countUpdatedAfter(DataSource dataSource, String schema, String table,
                                   String tenantId, Instant since) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM " + qualify(schema, table)
                             + " WHERE tenant_id = ? AND updated_at > ?")) {
            statement.setString(1, tenantId);
            statement.setTimestamp(2, Timestamp.from(since));
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("统计增量行失败：" + table, ex);
        }
    }

    private String checksum(DataSource dataSource, String schema, String table, String tenantId,
                            int limit) {
        String sql = "SELECT * FROM " + qualify(schema, table) + " WHERE tenant_id = ?"
                + " ORDER BY 1 LIMIT ?";
        MessageDigest digest = sha256Digest();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setInt(2, limit);
            try (ResultSet rs = statement.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                while (rs.next()) {
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        Object value = rs.getObject(i);
                        digest.update(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
                        digest.update((byte) 0x1f);
                    }
                    digest.update((byte) 0x1e);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("计算校验和失败：" + table, ex);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private boolean hasColumn(DataSource dataSource, String schema, String table, String column) {
        try (Connection connection = dataSource.getConnection()) {
            return hasColumn(connection, schema, table, column);
        } catch (SQLException ex) {
            throw new IllegalStateException("读取列失败：" + table, ex);
        }
    }

    private boolean hasColumn(Connection connection, String schema, String table, String column)
            throws SQLException {
        try (ResultSet rs = connection.getMetaData().getColumns(connection.getCatalog(), null,
                "%", "%")) {
            while (rs.next()) {
                if (schema.equalsIgnoreCase(rs.getString("TABLE_SCHEM"))
                        && table.equalsIgnoreCase(rs.getString("TABLE_NAME"))
                        && column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                    return true;
                }
            }
            return false;
        }
    }

    private static String qualify(String schema, String table) {
        if (!SAFE_IDENTIFIER.matcher(schema).matches()
                || !SAFE_IDENTIFIER.matcher(table).matches()) {
            throw new IllegalArgumentException("非法标识符：" + schema + "." + table);
        }
        return schema + "." + table;
    }

    private static void bind(PreparedStatement statement, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            statement.setObject(i + 1, args.get(i));
        }
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JDK 缺少 SHA-256", ex);
        }
    }

    private static String sha256(String value) {
        return HexFormat.of().formatHex(
                sha256Digest().digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 处理相关数据，入参依次为result 入参。
     *
     * @param result result 入参
     *
     * @return 相关数据
     */
    public static Map<String, Object> summary(VerificationResult result) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("tablesChecked", result.tablesChecked());
        summary.put("rowCountDiff", result.rowCountDiff());
        summary.put("checksumMismatch", result.checksumMismatch());
        summary.put("sampleRate", result.sampleRate());
        summary.put("passed", result.passed());
        summary.put("totalRows", result.totalRows());
        summary.put("checksum", result.checksum());
        return summary;
    }
}
