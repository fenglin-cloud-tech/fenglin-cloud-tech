package com.fenglin.cloud.tenant.isolation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 隔离路由、迁移任务与备份的持久化。
 */
@Repository
public class IsolationRepository {

    public static final List<String> MIGRATION_STEPS = List.of(
            "PRECHECK", "PROVISION_TARGET", "SNAPSHOT_CLONE", "CDC_CATCHUP", "VERIFY",
            "CUTOVER", "OBSERVE");

    public static final List<String> ACTIVE_STATUSES = List.of(
            "PENDING", "PRECHECK", "CLONING", "SYNCING", "VERIFYING", "READY", "CUTOVER",
            "OBSERVING");

    private final JdbcTemplate jdbc;

    public IsolationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 租户记录，作为租户平台域内部传递的数据载体。
     */
    public record TenantRow(String tenantId, String tenantCode, String tenantName,
                            int isolationLevel, String status, String planCode) {
    }

    /**
     * 路由记录，作为租户平台域内部传递的数据载体。
     */
    public record RouteRow(String routeId, String tenantId, int level, String clusterCode,
                           String databaseName, String schemaName, int shardKey,
                           String dsnSecretRef, int maxPoolSize, String status,
                           String decisionReason, String dataRegion, int version,
                           Instant updatedAt) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record MigrationRow(String migrationId, String tenantId, int fromLevel, int targetLevel,
                               String strategy, String status, String currentStep,
                               double progressPercent, String progressJson, String sourceRouteId,
                               String sourceClusterCode, String sourceDatabaseName,
                               String sourceDsnSecretRef, Integer sourceMaxPoolSize,
                               String targetRouteId, String sourceSchema, String targetSchema,
                               String targetClusterCode, String targetDatabaseName,
                               String targetDsnSecretRef, Integer targetMaxPoolSize,
                               String targetRegion, Instant snapshotAt, String verifyMode,
                               String verificationJson, String backupId,
                               String switchWindowJson, String confirmToken,
                               Instant tokenExpiresAt, String rollbackFrom,
                               Instant rollbackDeadline, String lastError, String createdBy,
                               Instant createdAt, Instant finishedAt) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record StepRow(String migrationId, String stepCode, String status, Instant startedAt,
                          Instant finishedAt, String message) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record BackupRow(String backupId, String tenantId, int level, String kind,
                            String sourceSchema, String backupSchema, String status,
                            String manifestJson, int tableCount, long rowCount, String checksum,
                            Long sizeBytes, Instant verifiedAt, Instant createdAt,
                            Instant finishedAt, String lastError) {
    }

    /**
     * 实例记录，作为租户平台域内部传递的数据载体。
     */
    public record InstanceRow(String instanceCode, String clusterCode, String spec, String region,
                              int maxConnections, int maxStorageGb, String dsnSecretRef,
                              String status) {
    }

    // ---------------------------------------------------------------- tenant

    /**
     * 查询租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public Optional<TenantRow> findTenant(String tenantId) {
        return jdbc.query("""
                        SELECT tenant_id, tenant_code, tenant_name, isolation_level, status, plan_code
                          FROM tenant WHERE tenant_id = ?
                        """,
                (rs, i) -> new TenantRow(rs.getString("tenant_id"), rs.getString("tenant_code"),
                        rs.getString("tenant_name"), rs.getInt("isolation_level"),
                        rs.getString("status"), rs.getString("plan_code")),
                tenantId).stream().findFirst();
    }

    /**
     * 更新租户隔离，入参依次为租户标识、level 入参、状态。
     *
     * @param tenantId 租户标识
     *
     * @param level level 入参
     *
     * @param status 状态
     */
    public void updateTenantIsolation(String tenantId, int level, String status) {
        jdbc.update("UPDATE tenant SET isolation_level = ?, status = ?, updated_at = ?"
                + " WHERE tenant_id = ?", level, status, Timestamp.from(Instant.now()), tenantId);
    }

    // ---------------------------------------------------------------- route

    private static final String ROUTE_COLUMNS = """
            route_id, tenant_id, level, cluster_code, database_name, schema_name, shard_key,
            dsn_secret_ref, max_pool_size, status, decision_reason, data_region, version, updated_at
            """;

    /**
     * 写入路由，入参依次为路由。
     *
     * @param route 路由
     */
    public void insertRoute(RouteRow route) {
        jdbc.update("""
                        INSERT INTO tenant_db_route (route_id, tenant_id, level, cluster_code,
                            database_name, schema_name, shard_key, dsn_secret_ref, max_pool_size,
                            status, decision_reason, data_region, version, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                route.routeId(), route.tenantId(), route.level(), route.clusterCode(),
                route.databaseName(), route.schemaName(), route.shardKey(), route.dsnSecretRef(),
                route.maxPoolSize(), route.status(), route.decisionReason(), route.dataRegion(),
                route.version(), Timestamp.from(route.updatedAt()));
    }

    /**
     * 查询路由，入参依次为路由。
     *
     * @param routeId 路由
     *
     * @return 路由
     */
    public Optional<RouteRow> findRoute(String routeId) {
        return jdbc.query("SELECT " + ROUTE_COLUMNS + " FROM tenant_db_route WHERE route_id = ?",
                (rs, i) -> mapRoute(rs), routeId).stream().findFirst();
    }

    /**
     * 查询路由，入参依次为租户标识、databaseName 入参。
     *
     * @param tenantId 租户标识
     *
     * @param databaseName databaseName 入参
     *
     * @return 路由
     */
    public Optional<RouteRow> findRoute(String tenantId, String databaseName) {
        return jdbc.query("SELECT " + ROUTE_COLUMNS
                                + " FROM tenant_db_route WHERE tenant_id = ? AND database_name = ?",
                        (rs, i) -> mapRoute(rs), tenantId, databaseName).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<RouteRow> findActiveRoutes(String tenantId) {
        return jdbc.query("SELECT " + ROUTE_COLUMNS + """
                         FROM tenant_db_route
                        WHERE tenant_id = ? AND status = 'ACTIVE'
                        ORDER BY level DESC, database_name
                        """, (rs, i) -> mapRoute(rs), tenantId);
    }

    /**
     * 查询列表相关数据，入参依次为level 入参、编码、offset 入参、limit 入参。
     *
     * @param level level 入参
     *
     * @param clusterCode 编码
     *
     * @param offset offset 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<RouteRow> listRoutes(Integer level, String clusterCode, int offset, int limit) {
        StringBuilder sql = new StringBuilder("SELECT ").append(ROUTE_COLUMNS)
                .append(" FROM tenant_db_route WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (level != null) {
            sql.append(" AND level = ?");
            args.add(level);
        }
        if (clusterCode != null && !clusterCode.isBlank()) {
            sql.append(" AND cluster_code = ?");
            args.add(clusterCode);
        }
        sql.append(" ORDER BY tenant_id, database_name LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (rs, i) -> mapRoute(rs), args.toArray());
    }

    /**
     * 统计相关数据，入参依次为level 入参、编码。
     *
     * @param level level 入参
     *
     * @param clusterCode 编码
     *
     * @return 相关数据
     */
    public long countRoutes(Integer level, String clusterCode) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM tenant_db_route WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (level != null) {
            sql.append(" AND level = ?");
            args.add(level);
        }
        if (clusterCode != null && !clusterCode.isBlank()) {
            sql.append(" AND cluster_code = ?");
            args.add(clusterCode);
        }
        Long count = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    /**
     * 更新路由，入参依次为路由、状态。
     *
     * @param routeId 路由
     *
     * @param status 状态
     */
    public void updateRouteStatus(String routeId, String status) {
        jdbc.update("UPDATE tenant_db_route SET status = ?, updated_at = ? WHERE route_id = ?",
                status, Timestamp.from(Instant.now()), routeId);
    }

    /**
     * 更新路由，入参依次为路由、schemaName 入参、版本号。
     *
     * @param routeId 路由
     *
     * @param schemaName schemaName 入参
     *
     * @param version 版本号
     */
    public void updateRouteSchema(String routeId, String schemaName, int version) {
        jdbc.update("""
                UPDATE tenant_db_route SET schema_name = ?, version = ?, updated_at = ?
                 WHERE route_id = ?
                """, schemaName, version, Timestamp.from(Instant.now()), routeId);
    }

    public void updateRouteForCutover(String routeId, int level, String clusterCode,
                                      String databaseName, String schemaName, String dsnSecretRef,
                                      int maxPoolSize, int version, String reason) {
        jdbc.update("""
                UPDATE tenant_db_route
                   SET level = ?, cluster_code = ?, database_name = ?, schema_name = ?,
                       dsn_secret_ref = ?, max_pool_size = ?, status = 'ACTIVE', version = ?,
                       decision_reason = ?, updated_at = ?
                 WHERE route_id = ?
                """, level, clusterCode, databaseName, schemaName, dsnSecretRef, maxPoolSize,
                version, truncate(reason), Timestamp.from(Instant.now()), routeId);
    }

    /**
     * 统计相关数据，入参依次为level 入参、编码。
     *
     * @param level level 入参
     *
     * @param clusterCode 编码
     *
     * @return 相关数据
     */
    public int countRoutesByLevelAndCluster(int level, String clusterCode) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_db_route
                 WHERE level = ? AND cluster_code = ? AND status IN ('ACTIVE', 'DRAINING')
                """, Long.class, level, clusterCode);
        return count == null ? 0 : count.intValue();
    }

    // ---------------------------------------------------------------- migration

    private static final String MIGRATION_COLUMNS = """
            migration_id, tenant_id, from_level, target_level, strategy, status, current_step,
            progress_percent, progress_json, source_route_id, source_cluster_code,
            source_database_name, source_dsn_secret_ref, source_max_pool_size, target_route_id,
            source_schema, target_schema, target_cluster_code, target_database_name,
            target_dsn_secret_ref, target_max_pool_size, target_region, snapshot_at, verify_mode,
            verification_json, backup_id, switch_window_json, confirm_token, token_expires_at,
            rollback_from, rollback_deadline, last_error, created_by, created_at, finished_at
            """;

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertMigration(MigrationRow row) {
        jdbc.update("""
                        INSERT INTO tenant_isolation_migration (migration_id, tenant_id, from_level,
                            target_level, strategy, status, current_step, progress_percent,
                            progress_json, source_route_id, source_cluster_code,
                            source_database_name, source_dsn_secret_ref, source_max_pool_size,
                            target_route_id, source_schema, target_schema, target_cluster_code,
                            target_database_name, target_dsn_secret_ref, target_max_pool_size,
                            target_region, snapshot_at, verify_mode, verification_json, backup_id,
                            switch_window_json, confirm_token, token_expires_at, rollback_from,
                            rollback_deadline, last_error, created_by, created_at, finished_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.migrationId(), row.tenantId(), row.fromLevel(), row.targetLevel(),
                row.strategy(), row.status(), row.currentStep(), row.progressPercent(),
                row.progressJson(), row.sourceRouteId(), row.sourceClusterCode(),
                row.sourceDatabaseName(), row.sourceDsnSecretRef(), row.sourceMaxPoolSize(),
                row.targetRouteId(), row.sourceSchema(), row.targetSchema(),
                row.targetClusterCode(), row.targetDatabaseName(), row.targetDsnSecretRef(),
                row.targetMaxPoolSize(), row.targetRegion(), timestamp(row.snapshotAt()),
                row.verifyMode(), row.verificationJson(), row.backupId(), row.switchWindowJson(),
                row.confirmToken(), timestamp(row.tokenExpiresAt()), row.rollbackFrom(),
                timestamp(row.rollbackDeadline()), row.lastError(), row.createdBy(),
                timestamp(row.createdAt()), timestamp(row.finishedAt()));
        for (String step : MIGRATION_STEPS) {
            jdbc.update("""
                    INSERT INTO tenant_isolation_migration_step
                        (migration_id, step_code, status)
                    VALUES (?, ?, 'PENDING')
                    """, row.migrationId(), step);
        }
    }

    /**
     * 查询相关数据，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @return 相关数据
     */
    public Optional<MigrationRow> findMigration(String migrationId) {
        return jdbc.query("SELECT " + MIGRATION_COLUMNS
                                + " FROM tenant_isolation_migration WHERE migration_id = ?",
                        (rs, i) -> mapMigration(rs), migrationId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<MigrationRow> findActiveMigration(String tenantId) {
        return jdbc.query("SELECT " + MIGRATION_COLUMNS + """
                         FROM tenant_isolation_migration
                        WHERE tenant_id = ?
                          AND status IN ('PENDING', 'PRECHECK', 'CLONING', 'SYNCING', 'VERIFYING',
                                         'READY', 'CUTOVER', 'OBSERVING')
                        ORDER BY created_at DESC
                        """, (rs, i) -> mapMigration(rs), tenantId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<MigrationRow> findLatestObserving(String tenantId) {
        return jdbc.query("SELECT " + MIGRATION_COLUMNS + """
                         FROM tenant_isolation_migration
                        WHERE tenant_id = ? AND status = 'OBSERVING'
                        ORDER BY created_at DESC
                        """, (rs, i) -> mapMigration(rs), tenantId).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、状态、offset 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param offset offset 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<MigrationRow> listMigrations(String tenantId, String status, int offset, int limit) {
        StringBuilder sql = new StringBuilder("SELECT ").append(MIGRATION_COLUMNS)
                .append(" FROM tenant_isolation_migration WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (tenantId != null && !tenantId.isBlank()) {
            sql.append(" AND tenant_id = ?");
            args.add(tenantId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY created_at DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (rs, i) -> mapMigration(rs), args.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、状态。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long countMigrations(String tenantId, String status) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM tenant_isolation_migration WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (tenantId != null && !tenantId.isBlank()) {
            sql.append(" AND tenant_id = ?");
            args.add(tenantId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        Long count = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    /**
     * 查询相关数据。
     *
     * @return 相关数据
     */
    public List<MigrationRow> findObservable() {
        return jdbc.query("SELECT " + MIGRATION_COLUMNS
                        + " FROM tenant_isolation_migration WHERE status = 'OBSERVING'",
                (rs, i) -> mapMigration(rs));
    }

    public void updateMigrationProgress(String migrationId, String status, String currentStep,
                                        double progressPercent, String progressJson) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = ?, current_step = ?, progress_percent = ?, progress_json = ?
                 WHERE migration_id = ?
                """, status, currentStep, progressPercent, progressJson, migrationId);
    }

    public void updateMigrationPrep(String migrationId, RouteRow sourceRoute,
                                    String sourceSchema, String targetSchema, String backupId,
                                    IsolationCapacityService.TargetPlacement placement,
                                    Instant snapshotAt) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET source_route_id = ?, source_cluster_code = ?, source_database_name = ?,
                       source_dsn_secret_ref = ?, source_max_pool_size = ?,
                       source_schema = ?, target_schema = ?, backup_id = ?,
                       target_cluster_code = ?, target_database_name = ?, target_dsn_secret_ref = ?,
                       target_max_pool_size = ?, target_region = ?, snapshot_at = ?
                 WHERE migration_id = ?
                """, sourceRoute.routeId(), sourceRoute.clusterCode(),
                sourceRoute.databaseName(), sourceRoute.dsnSecretRef(),
                sourceRoute.maxPoolSize(), sourceSchema, targetSchema, backupId,
                placement.clusterCode(), placement.databaseName(), placement.dsnSecretRef(),
                placement.maxPoolSize(), placement.region(), timestamp(snapshotAt), migrationId);
    }

    /**
     * 更新相关数据，入参依次为migrationId 入参、snapshotAt 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @param snapshotAt snapshotAt 入参
     */
    public void updateMigrationSnapshotAt(String migrationId, Instant snapshotAt) {
        jdbc.update("UPDATE tenant_isolation_migration SET snapshot_at = ?"
                + " WHERE migration_id = ?", timestamp(snapshotAt), migrationId);
    }

    /**
     * 更新路由，入参依次为migrationId 入参、路由。
     *
     * @param migrationId migrationId 入参
     *
     * @param targetRouteId 路由
     */
    public void updateMigrationTargetRoute(String migrationId, String targetRouteId) {
        jdbc.update("UPDATE tenant_isolation_migration SET target_route_id = ?"
                + " WHERE migration_id = ?", targetRouteId, migrationId);
    }

    public void markMigrationReady(String migrationId, String verifyJson, String confirmToken,
                                   Instant tokenExpiresAt) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = 'READY', current_step = 'VERIFY', progress_percent = 100,
                       verification_json = ?, confirm_token = ?, token_expires_at = ?
                 WHERE migration_id = ?
                """, verifyJson, confirmToken, timestamp(tokenExpiresAt), migrationId);
    }

    /**
     * 处理相关数据，入参依次为migrationId 入参、JSON。
     *
     * @param migrationId migrationId 入参
     *
     * @param verifyJson JSON
     */
    public void markMigrationVerification(String migrationId, String verifyJson) {
        jdbc.update("UPDATE tenant_isolation_migration SET verification_json = ?"
                + " WHERE migration_id = ?", verifyJson, migrationId);
    }

    public void markMigrationCutover(String migrationId, String targetRouteId,
                                     Instant rollbackDeadline) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = 'OBSERVING', current_step = 'OBSERVE', progress_percent = 100,
                       target_route_id = ?, confirm_token = NULL, token_expires_at = NULL,
                       rollback_deadline = ?
                 WHERE migration_id = ?
                """, targetRouteId, timestamp(rollbackDeadline), migrationId);
    }

    /**
     * 处理相关数据，入参依次为migrationId 入参、错误。
     *
     * @param migrationId migrationId 入参
     *
     * @param error 错误
     */
    public void markMigrationFailed(String migrationId, String error) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = 'FAILED', last_error = ?, finished_at = ?
                 WHERE migration_id = ?
                """, truncate(error), Timestamp.from(Instant.now()), migrationId);
    }

    /**
     * 处理相关数据，入参依次为migrationId 入参、rollbackFrom 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @param rollbackFrom rollbackFrom 入参
     */
    public void markMigrationRolledBack(String migrationId, String rollbackFrom) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = 'ROLLED_BACK', current_step = 'ROLLBACK', rollback_from = ?,
                       finished_at = ?
                 WHERE migration_id = ?
                """, rollbackFrom, Timestamp.from(Instant.now()), migrationId);
    }

    /**
     * 处理相关数据，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     */
    public void markMigrationSucceeded(String migrationId) {
        jdbc.update("""
                UPDATE tenant_isolation_migration
                   SET status = 'SUCCEEDED', current_step = 'OBSERVE', finished_at = ?
                 WHERE migration_id = ?
                """, Timestamp.from(Instant.now()), migrationId);
    }

    /**
     * 更新相关数据，入参依次为migrationId 入参、编码、状态、消息。
     *
     * @param migrationId migrationId 入参
     *
     * @param stepCode 编码
     *
     * @param status 状态
     *
     * @param message 消息
     */
    public void updateStep(String migrationId, String stepCode, String status, String message) {
        Instant now = Instant.now();
        Integer updated = jdbc.update("""
                UPDATE tenant_isolation_migration_step
                   SET status = ?, message = ?,
                       started_at = CASE WHEN ? = 'RUNNING' AND started_at IS NULL THEN ? ELSE started_at END,
                       finished_at = CASE WHEN ? IN ('PASSED', 'FAILED', 'SKIPPED') THEN ? ELSE finished_at END
                 WHERE migration_id = ? AND step_code = ?
                """, status, truncate1000(message), status, Timestamp.from(now), status,
                Timestamp.from(now), migrationId, stepCode);
        if (updated != null && updated == 0) {
            jdbc.update("""
                    INSERT INTO tenant_isolation_migration_step
                        (migration_id, step_code, status, started_at, finished_at, message)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, migrationId, stepCode, status,
                    "RUNNING".equals(status) ? Timestamp.from(now) : null,
                    List.of("PASSED", "FAILED", "SKIPPED").contains(status)
                            ? Timestamp.from(now) : null,
                    truncate1000(message));
        }
    }

    /**
     * 查询相关数据，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @return 相关数据
     */
    public List<StepRow> findSteps(String migrationId) {
        return jdbc.query("""
                        SELECT migration_id, step_code, status, started_at, finished_at, message
                          FROM tenant_isolation_migration_step
                         WHERE migration_id = ?
                         ORDER BY CASE step_code
                             WHEN 'PRECHECK' THEN 1 WHEN 'PROVISION_TARGET' THEN 2
                             WHEN 'SNAPSHOT_CLONE' THEN 3 WHEN 'CDC_CATCHUP' THEN 4
                             WHEN 'VERIFY' THEN 5 WHEN 'CUTOVER' THEN 6 WHEN 'OBSERVE' THEN 7
                             ELSE 99 END
                        """, (rs, i) -> new StepRow(rs.getString("migration_id"),
                        rs.getString("step_code"), rs.getString("status"),
                        instant(rs, "started_at"), instant(rs, "finished_at"),
                        rs.getString("message")), migrationId);
    }

    // ---------------------------------------------------------------- backup

    private static final String BACKUP_COLUMNS = """
            backup_id, tenant_id, level, kind, source_schema, backup_schema, status, manifest_json,
            table_count, row_count, checksum, size_bytes, verified_at, created_at, finished_at,
            last_error
            """;

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertBackup(BackupRow row) {
        jdbc.update("""
                        INSERT INTO tenant_backup (backup_id, tenant_id, level, kind, source_schema,
                            backup_schema, status, manifest_json, table_count, row_count, checksum,
                            size_bytes, verified_at, created_at, finished_at, last_error)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.backupId(), row.tenantId(), row.level(), row.kind(), row.sourceSchema(),
                row.backupSchema(), row.status(), row.manifestJson(), row.tableCount(),
                row.rowCount(), row.checksum(), row.sizeBytes(), timestamp(row.verifiedAt()),
                timestamp(row.createdAt()), timestamp(row.finishedAt()), row.lastError());
    }

    /**
     * 查询相关数据，入参依次为backupId 入参。
     *
     * @param backupId backupId 入参
     *
     * @return 相关数据
     */
    public Optional<BackupRow> findBackup(String backupId) {
        return jdbc.query("SELECT " + BACKUP_COLUMNS + " FROM tenant_backup WHERE backup_id = ?",
                (rs, i) -> mapBackup(rs), backupId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<BackupRow> findLatestVerifiedBackup(String tenantId) {
        return jdbc.query("SELECT " + BACKUP_COLUMNS + """
                         FROM tenant_backup
                        WHERE tenant_id = ? AND status = 'VERIFIED'
                        ORDER BY created_at DESC
                        """, (rs, i) -> mapBackup(rs), tenantId).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、offset 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param offset offset 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<BackupRow> listBackups(String tenantId, int offset, int limit) {
        return jdbc.query("SELECT " + BACKUP_COLUMNS + """
                         FROM tenant_backup WHERE tenant_id = ?
                        ORDER BY created_at DESC LIMIT ? OFFSET ?
                        """, (rs, i) -> mapBackup(rs), tenantId, limit, offset);
    }

    public void completeBackup(String backupId, String status, String manifestJson, int tableCount,
                               long rowCount, String checksum, long sizeBytes, String error) {
        Instant now = Instant.now();
        jdbc.update("""
                UPDATE tenant_backup
                   SET status = ?, manifest_json = ?, table_count = ?, row_count = ?, checksum = ?,
                       size_bytes = ?, verified_at = ?, finished_at = ?, last_error = ?
                 WHERE backup_id = ?
                """, status, manifestJson, tableCount, rowCount, checksum, sizeBytes,
                "VERIFIED".equals(status) ? Timestamp.from(now) : null, Timestamp.from(now),
                truncate(error), backupId);
    }

    /**
     * 查询相关数据，入参依次为threshold 入参。
     *
     * @param threshold threshold 入参
     *
     * @return 相关数据
     */
    public List<BackupRow> findBackupsOlderThan(Instant threshold) {
        return jdbc.query("SELECT " + BACKUP_COLUMNS
                        + " FROM tenant_backup WHERE created_at < ? AND status = 'VERIFIED'",
                (rs, i) -> mapBackup(rs), Timestamp.from(threshold));
    }

    /**
     * 删除相关数据，入参依次为backupId 入参。
     *
     * @param backupId backupId 入参
     */
    public void deleteBackup(String backupId) {
        jdbc.update("DELETE FROM tenant_backup WHERE backup_id = ?", backupId);
    }

    // ---------------------------------------------------------------- instance

    /**
     * 查询相关数据，入参依次为region 入参。
     *
     * @param region region 入参
     *
     * @return 相关数据
     */
    public List<InstanceRow> findActiveInstances(String region) {
        String sql = """
                SELECT instance_code, cluster_code, spec, region, max_connections, max_storage_gb,
                       dsn_secret_ref, status
                  FROM tenant_db_instance
                 WHERE status = 'ACTIVE'
                """;
        if (region == null || region.isBlank()) {
            return jdbc.query(sql, (rs, i) -> mapInstance(rs));
        }
        return jdbc.query(sql + " AND region = ? ORDER BY max_connections",
                (rs, i) -> mapInstance(rs), region);
    }

    // ---------------------------------------------------------------- mapping

    private RouteRow mapRoute(ResultSet rs) throws SQLException {
        return new RouteRow(rs.getString("route_id"), rs.getString("tenant_id"),
                rs.getInt("level"), rs.getString("cluster_code"), rs.getString("database_name"),
                rs.getString("schema_name"), rs.getInt("shard_key"),
                rs.getString("dsn_secret_ref"), rs.getInt("max_pool_size"),
                rs.getString("status"), rs.getString("decision_reason"),
                rs.getString("data_region"), rs.getInt("version"),
                rs.getTimestamp("updated_at").toInstant());
    }

    private MigrationRow mapMigration(ResultSet rs) throws SQLException {
        return new MigrationRow(rs.getString("migration_id"), rs.getString("tenant_id"),
                rs.getInt("from_level"), rs.getInt("target_level"), rs.getString("strategy"),
                rs.getString("status"), rs.getString("current_step"),
                rs.getDouble("progress_percent"), rs.getString("progress_json"),
                rs.getString("source_route_id"), rs.getString("source_cluster_code"),
                rs.getString("source_database_name"), rs.getString("source_dsn_secret_ref"),
                (Integer) rs.getObject("source_max_pool_size"), rs.getString("target_route_id"),
                rs.getString("source_schema"), rs.getString("target_schema"),
                rs.getString("target_cluster_code"), rs.getString("target_database_name"),
                rs.getString("target_dsn_secret_ref"),
                (Integer) rs.getObject("target_max_pool_size"), rs.getString("target_region"),
                instant(rs, "snapshot_at"), rs.getString("verify_mode"),
                rs.getString("verification_json"), rs.getString("backup_id"),
                rs.getString("switch_window_json"), rs.getString("confirm_token"),
                instant(rs, "token_expires_at"), rs.getString("rollback_from"),
                instant(rs, "rollback_deadline"), rs.getString("last_error"),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant(),
                instant(rs, "finished_at"));
    }

    private BackupRow mapBackup(ResultSet rs) throws SQLException {
        return new BackupRow(rs.getString("backup_id"), rs.getString("tenant_id"),
                rs.getInt("level"), rs.getString("kind"), rs.getString("source_schema"),
                rs.getString("backup_schema"), rs.getString("status"),
                rs.getString("manifest_json"), rs.getInt("table_count"),
                rs.getLong("row_count"), rs.getString("checksum"),
                (Long) rs.getObject("size_bytes"), instant(rs, "verified_at"),
                rs.getTimestamp("created_at").toInstant(), instant(rs, "finished_at"),
                rs.getString("last_error"));
    }

    private InstanceRow mapInstance(ResultSet rs) throws SQLException {
        return new InstanceRow(rs.getString("instance_code"), rs.getString("cluster_code"),
                rs.getString("spec"), rs.getString("region"), rs.getInt("max_connections"),
                rs.getInt("max_storage_gb"), rs.getString("dsn_secret_ref"),
                rs.getString("status"));
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 1000 ? value : value.substring(0, 1000);
    }

    private static String truncate1000(String value) {
        return truncate(value);
    }
}
