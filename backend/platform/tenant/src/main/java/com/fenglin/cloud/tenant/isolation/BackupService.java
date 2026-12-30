package com.fenglin.cloud.tenant.isolation;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.rls.dao.TenantDataSourceRegistry;
import com.fenglin.cloud.rls.dto.TenantRoute;
import com.fenglin.cloud.tenant.event.TenantEventPublisher;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.BackupRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.RouteRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;
import com.fenglin.cloud.tenant.isolation.TenantTableCloner.CloneResult;
import com.fenglin.cloud.tenant.isolation.TenantTableCloner.VerificationResult;

/**
 * 分级备份与单租户恢复（设计 04 §6）。
 *
 * <p>L1：每 schema 逻辑导出到同实例备份 schema（{@code bk_...}），可校验、可恢复；
 * L2：在独立实例内执行同样的逻辑备份（生产可替换为实例 PITR/pg_basebackup）；
 * L0：共享库内按租户逻辑导出，用于迁移前强制备份。所有备份写入
 * {@code tenant_backup} 并记录行数/校验和，恢复默认恢复到 {@code rs_...} 临时
 * schema，校验通过后才允许切路由，避免覆盖生产。</p>
 */
@Service
public class BackupService {

    private static final DateTimeFormatter SUFFIX =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private final DataSource sharedDataSource;
    private final TenantSchemaProvisioner schemaProvisioner;
    private final TenantTableCloner cloner;
    private final IsolationRepository repository;
    private final TenantEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<TenantDataSourceRegistry> registryProvider;
    private final Clock clock;

    public BackupService(DataSource sharedDataSource, TenantSchemaProvisioner schemaProvisioner,
                         TenantTableCloner cloner, IsolationRepository repository,
                         TenantEventPublisher eventPublisher, ObjectMapper objectMapper,
                         ObjectProvider<TenantDataSourceRegistry> registryProvider, Clock clock) {
        this.sharedDataSource = sharedDataSource;
        this.schemaProvisioner = schemaProvisioner;
        this.cloner = cloner;
        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.registryProvider = registryProvider;
        this.clock = clock;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record RestoreResult(BackupRow backup, VerificationResult verification,
                                String targetSchema, Integer routeVersion) {
    }

    /**
     * 创建相关数据，入参依次为租户标识、路由、kind 入参。
     *
     * @param tenant 租户标识
     *
     * @param route 路由
     *
     * @param kind kind 入参
     *
     * @return 相关数据
     */
    public BackupRow createBackup(TenantRow tenant, RouteRow route, String kind) {
        DataSource dataSource = dataSourceFor(route);
        String sourceSchema = route.schemaName() == null || route.schemaName().isBlank()
                ? "public" : route.schemaName();
        String backupSchema = SchemaNaming.backupSchemaFor(tenant.tenantCode(), tenant.tenantId(),
                SUFFIX.format(Instant.now(clock)) + "_" + token(4));
        String backupId = "bak_" + token(20);
        Instant now = Instant.now(clock);
        BackupRow running = new BackupRow(backupId, tenant.tenantId(), route.level(), kind,
                sourceSchema, backupSchema, "RUNNING", null, 0, 0, null, null, null, now, null,
                null);
        repository.insertBackup(running);
        try {
            schemaProvisioner.ensureSchema(backupSchema);
            CloneResult clone = cloner.snapshot(dataSource, sourceSchema, dataSource, backupSchema,
                    tenant.tenantId());
            VerificationResult verification = cloner.verify(dataSource, sourceSchema, dataSource,
                    backupSchema, tenant.tenantId(), "CHECKSUM_SAMPLE");
            if (!verification.passed()) {
                throw new IllegalStateException("备份校验失败：行数差 "
                        + verification.rowCountDiff() + "，校验和不一致 "
                        + verification.checksumMismatch());
            }
            String manifest = manifest(clone, verification);
            repository.completeBackup(backupId, "VERIFIED", manifest, clone.tables().size(),
                    clone.totalRows(), clone.checksum(), manifest.length(), null);
        } catch (RuntimeException ex) {
            repository.completeBackup(backupId, "FAILED", null, 0, 0, null, 0,
                    ex.getMessage());
            throw IsolationErrors.backupFailed("备份失败：" + ex.getMessage());
        }
        return repository.findBackup(backupId).orElseThrow();
    }

    /**
     * 恢复到临时 schema；默认 dry-run（不切路由）。
     */
    public RestoreResult restore(TenantRow tenant, String backupId, boolean activate) {
        BackupRow backup = repository.findBackup(backupId)
                .orElseThrow(() -> IsolationErrors.backupNotFound("备份不存在：" + backupId));
        if (!"VERIFIED".equals(backup.status())) {
            throw IsolationErrors.backupFailed("备份未通过校验，禁止恢复：" + backupId);
        }
        RouteRow route = repository.findActiveRoutes(tenant.tenantId()).stream().findFirst()
                .orElseThrow(() -> IsolationErrors.routeNotFound(
                        "租户无可用路由，无法恢复：" + tenant.tenantId()));
        DataSource dataSource = dataSourceFor(route);
        String restoreSchema = SchemaNaming.restoreSchemaFor(tenant.tenantCode(), tenant.tenantId(),
                SUFFIX.format(Instant.now(clock)) + "_" + token(4));
        schemaProvisioner.ensureSchema(restoreSchema);
        cloner.snapshot(dataSource, backup.backupSchema(), dataSource, restoreSchema,
                tenant.tenantId());
        VerificationResult verification = cloner.verify(dataSource, backup.backupSchema(),
                dataSource, restoreSchema, tenant.tenantId(), "CHECKSUM_SAMPLE");
        if (!verification.passed()) {
            throw IsolationErrors.backupFailed("恢复校验失败：行数差 "
                    + verification.rowCountDiff() + "，校验和不一致 "
                    + verification.checksumMismatch());
        }
        Integer routeVersion = null;
        if (activate) {
            if (route.level() != TenantRoute.LEVEL_L1) {
                throw IsolationErrors.targetUnsupported(
                        "仅 L1 路由支持自动切换恢复 schema；L0/L2 请使用实例恢复流程");
            }
            routeVersion = route.version() + 1;
            repository.updateRouteSchema(route.routeId(), restoreSchema, routeVersion);
            eventPublisher.publish("fl.tenant.route.changed", tenant.tenantId(),
                    Map.of("routeId", route.routeId(), "level", route.level(),
                            "schemaName", restoreSchema, "version", routeVersion,
                            "reason", "BACKUP_RESTORE"));
        }
        return new RestoreResult(backup, verification, restoreSchema, routeVersion);
    }

    /**
     * 查询列表相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<BackupRow> list(String tenantId) {
        return repository.listBackups(tenantId, 0, 100);
    }

    /**
     * 处理数据来源，入参依次为路由。
     *
     * @param route 路由
     *
     * @return 数据来源
     */
    public DataSource dataSourceFor(RouteRow route) {
        if (route.level() < TenantRoute.LEVEL_L2) {
            return sharedDataSource;
        }
        TenantDataSourceRegistry registry = registryProvider.getIfAvailable();
        if (registry == null) {
            throw IsolationErrors.insufficientCapacity(
                    "L2 独立实例注册表未配置，无法执行备份/迁移：" + route.clusterCode());
        }
        try {
            return registry.resolve(new TenantRoute(route.routeId(), route.tenantId(),
                    route.level(), route.clusterCode(), route.databaseName(), route.schemaName(),
                    route.shardKey(), route.dsnSecretRef(), route.maxPoolSize(), route.status(),
                    route.version()));
        } catch (SQLException ex) {
            throw IsolationErrors.insufficientCapacity("L2 实例不可用：" + ex.getMessage());
        }
    }

    private String manifest(CloneResult clone, VerificationResult verification) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("snapshotAt", clone.snapshotAt().toString());
        manifest.put("totalRows", clone.totalRows());
        manifest.put("checksum", clone.checksum());
        manifest.put("verification", TenantTableCloner.summary(verification));
        List<Map<String, Object>> tables = new ArrayList<>();
        for (var table : clone.tables()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("table", table.table());
            item.put("rows", table.sourceRows());
            item.put("checksum", table.checksum());
            tables.add(item);
        }
        manifest.put("tables", tables);
        try {
            return objectMapper.writeValueAsString(manifest);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    static String token(int length) {
        return UUID.randomUUID().toString().replace("-", "").substring(0, length);
    }
}
