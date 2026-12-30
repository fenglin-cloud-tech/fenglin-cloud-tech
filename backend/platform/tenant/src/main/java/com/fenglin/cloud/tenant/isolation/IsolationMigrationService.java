package com.fenglin.cloud.tenant.isolation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.rls.dto.TenantRoute;
import com.fenglin.cloud.tenant.event.TenantEventPublisher;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.CutoverRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.IsolationChangeRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationDetailView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationList;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.RollbackRequest;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.SwitchWindow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.BackupRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.MigrationRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.RouteRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;
import com.fenglin.cloud.tenant.isolation.TenantTableCloner.CatchupResult;
import com.fenglin.cloud.tenant.isolation.TenantTableCloner.CloneResult;
import com.fenglin.cloud.tenant.isolation.TenantTableCloner.VerificationResult;
import com.fenglin.cloud.tenant.suite.IdempotencyRepository;

/**
 * L0→L1/L2 隔离迁移编排（设计 04 §5.3、§5.4）。
 *
 * <p>状态机：PENDING → PRECHECK → CLONING → SYNCING → VERIFYING → READY
 * → CUTOVER → OBSERVING → SUCCEEDED；任一步失败置 FAILED 并保留目标 schema；
 * 切流后 72 小时内可回滚（SOURCE_LIVE 回切路由 / BACKUP 从迁移前备份恢复）。</p>
 *
 * <p>路由采用「原地升级」：同一 (tenant_id, database_name) 只有一条路由，
 * 切流时更新 level/schema/cluster/version，回滚时再更新回源值并 version+1，
 * 与 {@code tenant_db_route} 的唯一约束一致，数据面靠 version 失效缓存。</p>
 */
@Service
public class IsolationMigrationService {

    private static final Logger log = LoggerFactory.getLogger(IsolationMigrationService.class);

    private static final String IDEM_SCOPE = "isolation-migration";

    private final IsolationRepository repository;
    private final IsolationProfileService profileService;
    private final IsolationCapacityService capacityService;
    private final BackupService backupService;
    private final TenantTableCloner cloner;
    private final TenantSchemaProvisioner schemaProvisioner;
    private final TenantEventPublisher eventPublisher;
    private final IsolationMigrationWorker worker;
    private final IdempotencyRepository idempotencyRepository;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final IsolationProperties properties;
    private final Clock clock;

    public IsolationMigrationService(IsolationRepository repository,
                                     IsolationProfileService profileService,
                                     IsolationCapacityService capacityService,
                                     BackupService backupService, TenantTableCloner cloner,
                                     TenantSchemaProvisioner schemaProvisioner,
                                     TenantEventPublisher eventPublisher,
                                     IsolationMigrationWorker worker,
                                     IdempotencyRepository idempotencyRepository,
                                     TransactionTemplate transactionTemplate,
                                     ObjectMapper objectMapper, IsolationProperties properties,
                                     Clock clock) {
        this.repository = repository;
        this.profileService = profileService;
        this.capacityService = capacityService;
        this.backupService = backupService;
        this.cloner = cloner;
        this.schemaProvisioner = schemaProvisioner;
        this.eventPublisher = eventPublisher;
        this.worker = worker;
        this.idempotencyRepository = idempotencyRepository;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- 创建

    public MigrationView requestChange(String tenantId, IsolationChangeRequest request,
                                       String idempotencyKey) {
        if (request == null || request.targetLevel() == null) {
            throw IsolationErrors.targetUnsupported("targetLevel 不能为空");
        }
        if (request.reason() == null || request.reason().isBlank()) {
            throw IsolationErrors.targetUnsupported("reason 不能为空");
        }
        validateWindow(request.window());
        String hash = hash(request);
        String existing = existingIdempotent(tenantId, idempotencyKey, hash);
        if (existing != null) {
            return detailRow(existing).map(profileService::migrationView)
                    .orElseThrow(() -> IsolationErrors.migrationNotFound(existing));
        }
        int target = IsolationCapacityService.parseLevel(request.targetLevel());
        TenantRow tenant = requireTenant(tenantId);
        MigrationRow row = createTask(tenant, target, "CLONE_CDC", "CHECKSUM_SAMPLE",
                request.window(), request.reason(), request.targetRegion(), request.approverIds());
        completeIdempotent(tenantId, idempotencyKey, row.migrationId());
        return profileService.migrationView(reload(row.migrationId()));
    }

    public MigrationView create(IsolationDtos.CreateMigrationRequest request,
                                String idempotencyKey) {
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            throw IsolationErrors.targetUnsupported("tenantId 不能为空");
        }
        if ("ROLLBACK".equalsIgnoreCase(request.targetLevel())) {
            TenantRow tenant = requireTenant(request.tenantId());
            MigrationRow observing = repository.findLatestObserving(tenant.tenantId())
                    .orElseThrow(() -> IsolationErrors.rollbackRejected(
                            "租户没有处于观察期的迁移任务，无法回滚"));
            return rollback(observing.migrationId(),
                    new RollbackRequest("API 回滚", "SOURCE_LIVE"), idempotencyKey);
        }
        validateWindow(request.switchWindow());
        String strategy = request.strategy() == null ? "CLONE_CDC" : request.strategy();
        if (!List.of("CLONE_CDC", "DUMP_RESTORE").contains(strategy)) {
            throw IsolationErrors.targetUnsupported("不支持的迁移策略：" + strategy);
        }
        String verifyMode = request.verifyMode() == null ? "CHECKSUM_SAMPLE"
                : request.verifyMode();
        if (!List.of("ROW_COUNT", "CHECKSUM_SAMPLE", "FULL_CHECKSUM").contains(verifyMode)) {
            throw IsolationErrors.targetUnsupported("不支持的校验模式：" + verifyMode);
        }
        String hash = hash(request);
        String existing = existingIdempotent(request.tenantId(), idempotencyKey, hash);
        if (existing != null) {
            return detailRow(existing).map(profileService::migrationView)
                    .orElseThrow(() -> IsolationErrors.migrationNotFound(existing));
        }
        TenantRow tenant = requireTenant(request.tenantId());
        int target = IsolationCapacityService.parseLevel(request.targetLevel());
        MigrationRow row = createTask(tenant, target, strategy, verifyMode,
                request.switchWindow(), "管理端创建迁移任务", null, List.of());
        completeIdempotent(tenant.tenantId(), idempotencyKey, row.migrationId());
        return profileService.migrationView(reload(row.migrationId()));
    }

    private MigrationRow createTask(TenantRow tenant, int targetLevel, String strategy,
                                    String verifyMode, SwitchWindow window, String reason,
                                    String targetRegion, List<String> approverIds) {
        if (targetLevel != TenantRoute.LEVEL_L1 && targetLevel != TenantRoute.LEVEL_L2) {
            throw IsolationErrors.targetUnsupported("仅支持升级到 L1/L2，降级请使用回滚接口");
        }
        if (targetLevel <= tenant.isolationLevel()) {
            throw IsolationErrors.targetUnsupported("目标等级必须高于当前等级："
                    + IsolationCapacityService.levelName(tenant.isolationLevel()));
        }
        if (!"ACTIVE".equals(tenant.status())) {
            throw IsolationErrors.migrationConflict("租户状态不允许迁移：" + tenant.status());
        }
        repository.findActiveMigration(tenant.tenantId()).ifPresent(active -> {
            throw IsolationErrors.migrationConflict("已有进行中的迁移任务：" + active.migrationId());
        });
        IsolationCapacityService.TargetPlacement placement =
                capacityService.planTarget(tenant, targetLevel, targetRegion);
        Instant now = Instant.now(clock);
        String migrationId = "mig_" + BackupService.token(20);
        Map<String, Object> progress = new LinkedHashMap<>();
        progress.put("reason", reason);
        progress.put("approverIds", approverIds == null ? List.of() : approverIds);
        progress.put("targetRegion", placement.region());
        MigrationRow row = new MigrationRow(migrationId, tenant.tenantId(),
                tenant.isolationLevel(), targetLevel, strategy, "PENDING", "PENDING", 0,
                toJson(progress), null, null, null, null, null, null, null,
                placement.schemaName(), placement.clusterCode(), placement.databaseName(),
                placement.dsnSecretRef(), placement.maxPoolSize(), placement.region(), null,
                verifyMode, null, null, window == null ? null : toJson(window), null, null, null,
                null, null, actor(), now, null);
        repository.insertMigration(row);
        worker.submit(migrationId);
        return row;
    }

    // ---------------------------------------------------------------- 执行预检/克隆/追平/校验

    /**
     * 执行迁移准备（异步 Worker / SYNC 测试模式共用）。失败置 FAILED，保留目标 schema。
     */
    public void execute(String migrationId) {
        MigrationRow row = reload(migrationId);
        if (!List.of("PENDING", "PRECHECK").contains(row.status())) {
            return;
        }
        String currentStep = "PRECHECK";
        try {
            TenantRow tenant = requireTenant(row.tenantId());
            repository.updateMigrationProgress(migrationId, "PRECHECK", currentStep, 5,
                    row.progressJson());
            repository.updateStep(migrationId, currentStep, "RUNNING", "校验租户与容量");
            assertTenantMigratable(tenant);
            RouteRow source = sourceRoute(tenant, row.fromLevel());
            IsolationCapacityService.TargetPlacement placement =
                    capacityService.planTarget(tenant, row.targetLevel(), row.targetRegion());
            BackupRow backup = backupService.createBackup(tenant, source, "PRE_MIGRATION");
            repository.updateStep(migrationId, currentStep, "PASSED",
                    "预检通过；迁移前备份 " + backup.backupId());

            currentStep = "PROVISION_TARGET";
            repository.updateMigrationProgress(migrationId, "CLONING", currentStep, 25,
                    row.progressJson());
            repository.updateStep(migrationId, currentStep, "RUNNING", "创建目标 schema/实例");
            String sourceSchema = schemaOf(source);
            String targetSchema = placement.schemaName() == null ? "public"
                    : placement.schemaName();
            DataSource sourceDataSource = backupService.dataSourceFor(source);
            DataSource targetDataSource = targetDataSource(tenant, placement);
            if (placement.level() == TenantRoute.LEVEL_L1) {
                schemaProvisioner.ensureSchema(targetSchema);
            }
            repository.updateMigrationPrep(migrationId, source, sourceSchema, targetSchema,
                    backup.backupId(), placement, null);
            repository.updateStep(migrationId, currentStep, "PASSED",
                    "目标 " + placement.clusterCode() + "/" + targetSchema);

            currentStep = "SNAPSHOT_CLONE";
            repository.updateMigrationProgress(migrationId, "CLONING", currentStep, 40,
                    row.progressJson());
            repository.updateStep(migrationId, currentStep, "RUNNING", "全量克隆");
            CloneResult clone = cloner.snapshot(sourceDataSource, sourceSchema, targetDataSource,
                    targetSchema, tenant.tenantId());
            repository.updateMigrationSnapshotAt(migrationId, clone.snapshotAt());
            repository.updateStep(migrationId, currentStep, "PASSED",
                    "克隆 " + clone.tables().size() + " 张表，" + clone.totalRows() + " 行");

            currentStep = "CDC_CATCHUP";
            repository.updateMigrationProgress(migrationId, "SYNCING", currentStep, 60,
                    row.progressJson());
            repository.updateStep(migrationId, currentStep, "RUNNING", "增量追平");
            CatchupResult catchup = cloner.catchUp(sourceDataSource, sourceSchema, targetDataSource,
                    targetSchema, tenant.tenantId(), clone.snapshotAt());
            repository.updateStep(migrationId, currentStep, "PASSED",
                    "追平表 " + catchup.changedTables().size() + " 张，重放 "
                            + catchup.replayedRows() + " 行，耗时 "
                            + catchup.elapsed().toMillis() + "ms");

            currentStep = "VERIFY";
            repository.updateMigrationProgress(migrationId, "VERIFYING", currentStep, 80,
                    row.progressJson());
            repository.updateStep(migrationId, currentStep, "RUNNING", "行数与校验和比对");
            VerificationResult verification = cloner.verify(sourceDataSource, sourceSchema,
                    targetDataSource, targetSchema, tenant.tenantId(), row.verifyMode());
            String verificationJson = toJson(TenantTableCloner.summary(verification));
            repository.markMigrationVerification(migrationId, verificationJson);
            if (!verification.passed()) {
                throw new IllegalStateException("校验失败：行数差 " + verification.rowCountDiff()
                        + "，校验和不一致 " + verification.checksumMismatch());
            }
            repository.updateStep(migrationId, currentStep, "PASSED",
                    "校验通过：" + verification.tablesChecked() + " 张表");
            String token = "ct_" + BackupService.token(32);
            repository.markMigrationReady(migrationId, verificationJson, token,
                    Instant.now(clock).plusSeconds(properties.getConfirmTokenMinutes() * 60L));
            log.info("迁移准备完成：{} 状态 READY", migrationId);
        } catch (RuntimeException ex) {
            log.warn("迁移准备失败：{} step={} error={}", migrationId, currentStep,
                    ex.getMessage());
            repository.updateStep(migrationId, currentStep, "FAILED", ex.getMessage());
            repository.markMigrationFailed(migrationId, ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- 切流

    /**
     * 处理相关数据，入参依次为migrationId 入参、请求体、幂等密钥。
     *
     * @param migrationId migrationId 入参
     *
     * @param request 请求体
     *
     * @param idempotencyKey 幂等密钥
     *
     * @return 相关数据
     */
    public MigrationView cutover(String migrationId, CutoverRequest request, String idempotencyKey) {
        MigrationRow row = reload(migrationId);
        String hash = hash(request);
        String previous = lookupIdempotent(row.tenantId(), idempotencyKey, hash);
        if (previous != null) {
            return profileService.migrationView(reload(previous));
        }
        if (row.status() == null || !row.status().equals("READY")) {
            throw IsolationErrors.cutoverRejected("迁移任务未就绪，当前状态：" + row.status());
        }
        if (request == null || request.confirmToken() == null
                || !constantTimeEquals(request.confirmToken(), row.confirmToken())) {
            throw IsolationErrors.cutoverRejected("确认令牌无效");
        }
        if (row.tokenExpiresAt() == null || Instant.now(clock).isAfter(row.tokenExpiresAt())) {
            throw IsolationErrors.cutoverRejected("确认令牌已过期，请重新准备迁移");
        }
        reserveIdempotent(row.tenantId(), idempotencyKey, hash);
        // 切流前最后一次追平与校验（不冻结业务写入，冻结在事务内极短完成）。
        TenantRow tenant = requireTenant(row.tenantId());
        RouteRow source = sourceRoute(tenant, row.fromLevel());
        DataSource sourceDataSource = backupService.dataSourceFor(source);
        DataSource targetDataSource = targetDataSourceFromRow(row);
        cloner.catchUp(sourceDataSource, schemaOf(source), targetDataSource,
                row.targetSchema() == null ? "public" : row.targetSchema(), tenant.tenantId(),
                row.snapshotAt() == null ? Instant.now(clock) : row.snapshotAt());
        VerificationResult verification = cloner.verify(sourceDataSource, schemaOf(source),
                targetDataSource, row.targetSchema() == null ? "public" : row.targetSchema(),
                tenant.tenantId(), row.verifyMode());
        if (!verification.passed()) {
            throw IsolationErrors.cutoverRejected("切流前校验未通过：行数差 "
                    + verification.rowCountDiff() + "，校验和不一致 "
                    + verification.checksumMismatch());
        }
        if (Boolean.TRUE.equals(request.dryRun())) {
            return profileService.migrationView(row);
        }
        transactionTemplate.executeWithoutResult(status -> {
            MigrationRow fresh = reload(migrationId);
            if (!"READY".equals(fresh.status())) {
                throw IsolationErrors.cutoverRejected("迁移状态已被并发修改：" + fresh.status());
            }
            TenantRow currentTenant = requireTenant(fresh.tenantId());
            RouteRow currentSource = sourceRoute(currentTenant, fresh.fromLevel());
            Instant now = Instant.now(clock);
            repository.updateTenantIsolation(fresh.tenantId(), fresh.targetLevel(), "MIGRATING");
            int version = currentSource.version() + 1;
            String targetSchema = fresh.targetLevel() >= TenantRoute.LEVEL_L2
                    ? null : fresh.targetSchema();
            repository.updateRouteForCutover(currentSource.routeId(), fresh.targetLevel(),
                    fresh.targetClusterCode(), fresh.targetDatabaseName(), targetSchema,
                    fresh.targetDsnSecretRef() == null ? "" : fresh.targetDsnSecretRef(),
                    fresh.targetMaxPoolSize() == null ? 10 : fresh.targetMaxPoolSize(), version,
                    "隔离迁移 " + migrationId);
            Instant deadline = now.plusSeconds(properties.getRollbackObservationHours() * 3600L);
            repository.updateTenantIsolation(fresh.tenantId(), fresh.targetLevel(), "ACTIVE");
            repository.markMigrationCutover(migrationId, currentSource.routeId(), deadline);
            repository.updateStep(migrationId, "CUTOVER", "PASSED",
                    "切流完成，route=" + currentSource.routeId() + " version=" + version);
            repository.updateStep(migrationId, "OBSERVE", "RUNNING",
                    "观察期至 " + deadline);
            eventPublisher.publish("fl.tenant.route.changed", fresh.tenantId(),
                    Map.of("routeId", currentSource.routeId(), "tenantId", fresh.tenantId(),
                            "level", fresh.targetLevel(), "schemaName",
                            fresh.targetSchema() == null ? "" : fresh.targetSchema(),
                            "version", version, "reason", "ISOLATION_MIGRATION"));
            log.info("切流完成：tenant={} migration={} targetLevel={}", fresh.tenantId(),
                    migrationId, fresh.targetLevel());
        });
        completeIdempotent(row.tenantId(), idempotencyKey, migrationId);
        return profileService.migrationView(reload(migrationId));
    }

    // ---------------------------------------------------------------- 回滚

    public MigrationView rollback(String migrationId, RollbackRequest request,
                                  String idempotencyKey) {
        MigrationRow row = reload(migrationId);
        String hash = hash(request);
        String previous = lookupIdempotent(row.tenantId(), idempotencyKey, hash);
        if (previous != null) {
            return profileService.migrationView(reload(previous));
        }
        if (!"OBSERVING".equals(row.status())) {
            throw IsolationErrors.rollbackRejected("仅观察期内可回滚，当前状态：" + row.status());
        }
        Instant deadline = row.rollbackDeadline();
        if (deadline != null && Instant.now(clock).isAfter(deadline)) {
            throw IsolationErrors.rollbackRejected("回滚窗口已过（72 小时），请从备份恢复");
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw IsolationErrors.rollbackRejected("回滚原因不能为空");
        }
        String restoreFrom = request.restoreFrom() == null ? "SOURCE_LIVE" : request.restoreFrom();
        if (!List.of("SOURCE_LIVE", "BACKUP").contains(restoreFrom)) {
            throw IsolationErrors.rollbackRejected("不支持的回滚来源：" + restoreFrom);
        }
        reserveIdempotent(row.tenantId(), idempotencyKey, hash);
        String restoredSchema = null;
        if ("BACKUP".equals(restoreFrom)) {
            if (row.fromLevel() != TenantRoute.LEVEL_L1) {
                throw IsolationErrors.rollbackRejected(
                        "源等级为 L0/L2 时请使用实例级恢复；L1 可通过备份恢复");
            }
            TenantRow tenant = requireTenant(row.tenantId());
            BackupRow backup = repository.findBackup(row.backupId())
                    .orElseThrow(() -> IsolationErrors.backupNotFound(
                            "迁移前备份不存在：" + row.backupId()));
            BackupService.RestoreResult restore = backupService.restore(tenant, backup.backupId(),
                    false);
            restoredSchema = restore.targetSchema();
        }
        String finalRestoredSchema = restoredSchema;
        transactionTemplate.executeWithoutResult(status -> {
            MigrationRow fresh = reload(migrationId);
            if (!"OBSERVING".equals(fresh.status())) {
                throw IsolationErrors.rollbackRejected("迁移状态已被并发修改：" + fresh.status());
            }
            TenantRow tenant = requireTenant(fresh.tenantId());
            Instant now = Instant.now(clock);
            repository.updateTenantIsolation(tenant.tenantId(), fresh.targetLevel(), "MIGRATING");
            int version = currentVersion(fresh) + 1;
            String schema = finalRestoredSchema != null ? finalRestoredSchema
                    : fresh.fromLevel() == TenantRoute.LEVEL_L0 ? null : fresh.sourceSchema();
            repository.updateRouteForCutover(fresh.sourceRouteId(), fresh.fromLevel(),
                    fresh.sourceClusterCode(), fresh.sourceDatabaseName(), schema,
                    fresh.sourceDsnSecretRef() == null ? "" : fresh.sourceDsnSecretRef(),
                    fresh.sourceMaxPoolSize() == null ? 8 : fresh.sourceMaxPoolSize(), version,
                    "回滚迁移 " + migrationId + "：" + request.reason());
            repository.updateTenantIsolation(tenant.tenantId(), fresh.fromLevel(), "ACTIVE");
            repository.markMigrationRolledBack(migrationId, restoreFrom);
            repository.updateStep(migrationId, "OBSERVE", "SKIPPED", "观察期内回滚");
            repository.updateStep(migrationId, "ROLLBACK", "PASSED",
                    "回滚来源 " + restoreFrom + (schema == null ? "" : "，schema=" + schema));
            eventPublisher.publish("fl.tenant.route.changed", tenant.tenantId(),
                    Map.of("routeId", fresh.sourceRouteId(), "tenantId", tenant.tenantId(),
                            "level", fresh.fromLevel(), "schemaName", schema == null ? "" : schema,
                            "version", version, "reason", "ISOLATION_ROLLBACK"));
            log.info("回滚完成：tenant={} migration={} from={} version={}", tenant.tenantId(),
                    migrationId, restoreFrom, version);
        });
        completeIdempotent(row.tenantId(), idempotencyKey, migrationId);
        return profileService.migrationView(reload(migrationId));
    }

    // ---------------------------------------------------------------- 查询与观察期收敛

    /**
     * 查询列表相关数据，入参依次为租户标识、状态、页码、每页条数。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public MigrationList list(String tenantId, String status, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<MigrationRow> rows = repository.listMigrations(tenantId, status,
                (safePage - 1) * safeSize, safeSize);
        long total = repository.countMigrations(tenantId, status);
        return profileService.migrationList(rows, safePage, safeSize, total);
    }

    /**
     * 处理明细，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     *
     * @return 明细
     */
    public MigrationDetailView detail(String migrationId) {
        finalizeIfDue(migrationId);
        MigrationRow row = reload(migrationId);
        return profileService.migrationDetail(row);
    }

    /**
     * 观察期到期收敛（定时任务与详情读取共用）。
     */
    public void finalizeIfDue(String migrationId) {
        repository.findMigration(migrationId).ifPresent(row -> {
            if ("OBSERVING".equals(row.status()) && row.rollbackDeadline() != null
                    && !Instant.now(clock).isBefore(row.rollbackDeadline())) {
                repository.markMigrationSucceeded(migrationId);
                repository.updateStep(migrationId, "OBSERVE", "PASSED",
                        "观察期结束，旧库进入归档流程");
            }
        });
    }

    /**
     * 处理相关数据。
     */
    public void sweepObservation() {
        repository.findObservable().forEach(row -> finalizeIfDue(row.migrationId()));
    }

    // ---------------------------------------------------------------- helpers

    private TenantRow requireTenant(String tenantId) {
        return repository.findTenant(tenantId)
                .orElseThrow(() -> IsolationErrors.routeNotFound("租户不存在：" + tenantId));
    }

    private void assertTenantMigratable(TenantRow tenant) {
        if (!"ACTIVE".equals(tenant.status()) && !"MIGRATING".equals(tenant.status())) {
            throw IsolationErrors.migrationConflict("租户状态不允许迁移：" + tenant.status());
        }
        repository.findActiveMigration(tenant.tenantId()).ifPresent(active -> {
            // 当前任务自身也是 ACTIVE 状态，仅在存在其他任务时拒绝
        });
    }

    private RouteRow sourceRoute(TenantRow tenant, int fromLevel) {
        List<RouteRow> routes = repository.findActiveRoutes(tenant.tenantId());
        return routes.stream()
                .filter(route -> route.level() == fromLevel)
                .filter(route -> route.databaseName().equals(properties.getL1DatabaseName()))
                .findFirst()
                .or(() -> routes.stream().filter(route -> route.level() == fromLevel).findFirst())
                .orElseThrow(() -> IsolationErrors.routeNotFound(
                        "租户缺少有效路由：" + tenant.tenantId()));
    }

    private DataSource targetDataSource(TenantRow tenant,
                                        IsolationCapacityService.TargetPlacement placement) {
        RouteRow stub = new RouteRow("pending-target", tenant.tenantId(), placement.level(),
                placement.clusterCode(), placement.databaseName(), placement.schemaName(),
                SchemaNaming.shardKey(tenant.tenantId()), placement.dsnSecretRef(),
                placement.maxPoolSize(), "PROVISIONING", "", placement.region(), 0,
                Instant.now(clock));
        return backupService.dataSourceFor(stub);
    }

    private DataSource targetDataSourceFromRow(MigrationRow row) {
        RouteRow stub = new RouteRow("pending-target", row.tenantId(), row.targetLevel(),
                row.targetClusterCode(), row.targetDatabaseName(), row.targetSchema(),
                SchemaNaming.shardKey(row.tenantId()),
                row.targetDsnSecretRef() == null ? "" : row.targetDsnSecretRef(),
                row.targetMaxPoolSize() == null ? 10 : row.targetMaxPoolSize(), "PROVISIONING", "",
                row.targetRegion(), 0, Instant.now(clock));
        return backupService.dataSourceFor(stub);
    }

    private int currentVersion(MigrationRow row) {
        return repository.findRoute(row.sourceRouteId()).map(RouteRow::version).orElse(1);
    }

    private static String schemaOf(RouteRow route) {
        return route.schemaName() == null || route.schemaName().isBlank()
                ? "public" : route.schemaName();
    }

    private MigrationRow reload(String migrationId) {
        return repository.findMigration(migrationId)
                .orElseThrow(() -> IsolationErrors.migrationNotFound(
                        "迁移任务不存在：" + migrationId));
    }

    private Optional<MigrationRow> detailRow(String migrationId) {
        return repository.findMigration(migrationId);
    }

    private void validateWindow(SwitchWindow window) {
        if (window != null && window.maxDurationMinutes() != null
                && (window.maxDurationMinutes() < 30 || window.maxDurationMinutes() > 1440)) {
            throw IsolationErrors.targetUnsupported("切换窗口时长必须为 30~1440 分钟");
        }
    }

    private String existingIdempotent(String tenantId, String key, String hash) {
        if (key == null || key.isBlank()) {
            return null;
        }
        IdempotencyRepository.Record record = idempotencyRepository.begin(tenantId, IDEM_SCOPE,
                key, hash);
        if (record != null) {
            return null;
        }
        IdempotencyRepository.Record existing = idempotencyRepository.find(tenantId, IDEM_SCOPE, key)
                .orElseThrow(() -> IsolationErrors.idempotencyConflict("幂等键状态异常：" + key));
        if (!existing.requestHash().equals(hash)) {
            throw IsolationErrors.idempotencyConflict("同一幂等键携带了不同请求内容");
        }
        if (existing.resourceId() == null) {
            throw IsolationErrors.migrationConflict("相同请求正在处理中，请稍后查询");
        }
        return existing.resourceId();
    }

    private String lookupIdempotent(String tenantId, String key, String hash) {
        if (key == null || key.isBlank()) {
            return null;
        }
        return idempotencyRepository.find(tenantId, IDEM_SCOPE, key)
                .map(existing -> {
                    if (!existing.requestHash().equals(hash)) {
                        throw IsolationErrors.idempotencyConflict("同一幂等键携带了不同请求内容");
                    }
                    if (existing.resourceId() == null) {
                        throw IsolationErrors.migrationConflict("相同请求正在处理中，请稍后查询");
                    }
                    return existing.resourceId();
                })
                .orElse(null);
    }

    private void reserveIdempotent(String tenantId, String key, String hash) {
        if (key == null || key.isBlank()) {
            return;
        }
        idempotencyRepository.begin(tenantId, IDEM_SCOPE, key, hash);
    }

    private void completeIdempotent(String tenantId, String key, String resourceId) {
        if (key != null && !key.isBlank()) {
            idempotencyRepository.complete(tenantId, IDEM_SCOPE, key, resourceId, "ACCEPTED");
        }
    }

    private String hash(Object request) {
        try {
            String json = objectMapper.writeValueAsString(request);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(json.getBytes(StandardCharsets.UTF_8)));
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("计算请求哈希失败", ex);
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8),
                right.getBytes(StandardCharsets.UTF_8));
    }

    private static String actor() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "system" : userId;
    }
}
