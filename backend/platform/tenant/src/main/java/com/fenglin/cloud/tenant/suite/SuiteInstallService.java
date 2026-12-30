package com.fenglin.cloud.tenant.suite;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.tenant.customization.SuiteCatalogProjectionRepository;
import com.fenglin.cloud.tenant.suite.SuiteDefinition.Unit;
import com.fenglin.cloud.tenant.suite.SuiteDtos.EntitlementView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallRequest;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallResult;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.StepView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.UpgradeRequest;

/**
 * 行业套件安装编排：安装、卸载、升级、重试与权益重算。
 *
 * <p>状态机与步骤见设计 01 §4–§6。所有写操作先做只读校验再创建实例；步骤表以
 * {@code (install_id, step_code)} 抢占执行，重复请求不产生第二份数据。</p>
 */
@Service
public class SuiteInstallService {

    private static final Logger log = LoggerFactory.getLogger(SuiteInstallService.class);

    /**
     * v2 安装 14 步（设计 05 §3.1）：新增 RESOLVE_EXTENSIONS、PROVISION_EXTENSION_SCHEMA、
     * BIND_CONNECTORS、APPLY_DATA_SCOPE；旧套件无扩展/连接器声明时对应步骤按 SKIPPED 处理。
     */
    public static final List<String> INSTALL_STEPS = List.of(
            "VALIDATE", "CREATE_INSTALL", "RESOLVE_EXTENSIONS", "MATERIALIZE_APPS",
            "APPLY_ROLES", "APPLY_ENTITLEMENTS", "PROVISION_EXTENSION_SCHEMA", "BIND_CONNECTORS",
            "BOOTSTRAP_MASTER_DATA", "BOOTSTRAP_KPI", "SAMPLE_DOCS", "APPLY_DATA_SCOPE",
            "PUBLISH_EVENT", "ACTIVATE");

    public static final List<String> UNINSTALL_STEPS = List.of(
            "VALIDATE", "DISABLE_APPS", "REVOKE_ENTITLEMENTS", "DISABLE_ROLES",
            "MARK_DISABLED", "PUBLISH_EVENT", "FINALIZE");

    public static final List<String> UPGRADE_STEPS = List.of(
            "VALIDATE_UPGRADE", "SNAPSHOT_CONFIG", "APPLY_UNIT_ADD", "APPLY_UNIT_DEPRECATE",
            "APPLY_CONFIG", "APPLY_ROLES", "APPLY_KPI", "PUBLISH_EVENT", "FINALIZE");

    private static final Set<String> ALLOWED_DOMAINS =
            Set.of("HCM", "FIN", "SCM", "EAM", "BI", "OAC", "CRM", "MOM", "PAY", "AI");

    private final SuiteCatalog catalog;
    private final SuiteCatalogProjectionRepository projectionRepository;
    private final SuiteInstallRepository installRepository;
    private final TenantStateRepository tenantState;
    private final IdempotencyRepository idempotency;
    private final TenantOperationLockRepository lockRepository;
    private final SuiteIntegrationGateway gateway;
    private final AuditClient auditClient;
    private final DomainEventPublisher eventPublisher;
    private final TransactionTemplate transactions;
    private final String platformVersion;
    private final Duration lockTtl;

    public SuiteInstallService(SuiteCatalog catalog,
                               SuiteCatalogProjectionRepository projectionRepository,
                               SuiteInstallRepository installRepository,
                               TenantStateRepository tenantState,
                               IdempotencyRepository idempotency,
                               TenantOperationLockRepository lockRepository,
                               SuiteIntegrationGateway gateway,
                               AuditClient auditClient,
                               DomainEventPublisher eventPublisher,
                               TransactionTemplate transactions,
                               @Value("${fl.suite.platform-version:5.0.0}") String platformVersion,
                               @Value("${fl.suite.lock-ttl-seconds:900}") long lockTtlSeconds) {
        this.catalog = catalog;
        this.projectionRepository = projectionRepository;
        this.installRepository = installRepository;
        this.tenantState = tenantState;
        this.idempotency = idempotency;
        this.lockRepository = lockRepository;
        this.gateway = gateway;
        this.auditClient = auditClient;
        this.eventPublisher = eventPublisher;
        this.transactions = transactions;
        this.platformVersion = platformVersion;
        this.lockTtl = Duration.ofSeconds(Math.max(60, lockTtlSeconds));
    }

    // ================================================================ 安装

    public InstallView createInstall(String tenantId, InstallRequest request, String idempotencyKey,
                                     String actor) {
        return createInstall(tenantId, request, idempotencyKey, actor, null, true);
    }

    /**
     * 创建安装实例并落步骤。{@code provisioningId} 非空表示由开通编排发起，锁由开通持有。
     */
    public InstallView createInstall(String tenantId, InstallRequest request, String idempotencyKey,
                                     String actor, String provisioningId, boolean acquireLock) {
        String key = requireIdempotencyKey(idempotencyKey);
        InstallRequest normalized = normalize(request);
        SuiteDefinition definition = requireDefinition(normalized.suiteCode(), normalized.version());
        String requestHash = SuiteJson.sha256(SuiteJson.canonical(Map.of(
                "suiteCode", definition.suiteCode(),
                "version", definition.version(),
                "mode", normalized.mode(),
                "sampleData", normalized.sampleData(),
                "options", normalized.options() == null ? Map.of() : normalized.options())));

        InstallView existing = findIdempotentInstall(tenantId, definition, key, requestHash);
        if (existing != null) {
            // 幂等重放优先于状态校验：安装完成/失败后重复相同请求仍返回同一实例。
            return existing;
        }
        validateInstall(tenantId, normalized, definition, provisioningId != null);

        String owner = acquireLock ? "install:" + tenantId + ":" + key : null;
        try {
            return transactions.execute(status -> {
                if (owner != null && !lockRepository.acquire(tenantId, "INSTALL", owner, lockTtl)) {
                    throw SuiteErrors.stateConflict("该租户存在进行中的开通/安装操作，请稍后重试");
                }
                var row = installRepository.insertInstall(tenantId, definition.suiteCode(),
                        definition.version(), normalized.mode(),
                        Boolean.TRUE.equals(normalized.sampleData()),
                        key, requestHash,
                        SuiteJson.canonical(normalized.options() == null
                                ? Map.of() : normalized.options()),
                        provisioningId, actor);
                installRepository.insertSteps(row.installId(), INSTALL_STEPS);
                return view(row);
            });
        } catch (DuplicateKeyException ex) {
            InstallView raced = findIdempotentInstall(tenantId, definition, key, requestHash);
            if (raced != null) {
                return raced;
            }
            throw SuiteErrors.idempotencyConflict("幂等键冲突，请使用新的 Idempotency-Key");
        } catch (RuntimeException ex) {
            if (owner != null) {
                lockRepository.release(tenantId, owner);
            }
            throw ex;
        }
    }

    private InstallView findIdempotentInstall(String tenantId, SuiteDefinition definition,
                                              String key, String requestHash) {
        return installRepository.findByIdempotency(tenantId, definition.suiteCode(),
                        definition.version(), key)
                .map(row -> {
                    if (!requestHash.equals(row.requestHash())) {
                        throw SuiteErrors.idempotencyConflict(
                                "同一 Idempotency-Key 的请求内容不一致，请使用新的幂等键");
                    }
                    return view(row);
                }).orElse(null);
    }

    /**
     * 执行安装，入参依次为安装。
     *
     * @param installId 安装
     */
    public void executeInstall(String installId) {
        SuiteInstallRepository.InstallRow install = installRepository.findInstall(installId)
                .orElse(null);
        if (install == null) {
            return;
        }
        enterContext(install);
        String lockOwner = install.provisioningId() == null
                ? ensureInstallLock(install) : null;
        try {
            if (SuiteInstallRepository.FAILED.equals(install.status())) {
                installRepository.resetStepsAfterFailure(installId);
                installRepository.updateInstall(installId, SuiteInstallRepository.INSTALLING,
                        install.currentStep(), null, null, install.revision());
                install = installRepository.findInstall(installId).orElseThrow();
            }
            if (!SuiteInstallRepository.INSTALLING.equals(install.status())) {
                return;
            }
            SuiteDefinition definition = catalog.find(install.suiteCode(), install.suiteVersion())
                    .orElse(null);
            if (definition == null) {
                throw SuiteErrors.versionUnavailable("套件版本已不在目录中："
                        + install.suiteCode() + "@" + install.suiteVersion());
            }
            for (String step : INSTALL_STEPS) {
                SuiteInstallRepository.StepRow stepRow = stepRow(installId, step);
                if (stepRow == null || SuiteInstallRepository.STEP_DONE.equals(stepRow.status())
                        || SuiteInstallRepository.STEP_SKIPPED.equals(stepRow.status())) {
                    continue;
                }
                if (!installRepository.claimStep(installId, step)) {
                    continue;
                }
                try {
                    StepOutcome outcome = runInstallStep(step, install, definition);
                    installRepository.finishStep(installId, step, outcome.status(),
                            SuiteJson.canonical(outcome.payload()), null);
                    installRepository.updateInstall(installId, SuiteInstallRepository.INSTALLING,
                            step, null, null, install.revision());
                } catch (RuntimeException ex) {
                    failInstall(install, step, ex);
                    return;
                }
            }
            installRepository.updateInstall(installId, SuiteInstallRepository.INSTALLED,
                    "ACTIVATE", null, Instant.now(), install.revision());
            audit(install, "SUITE_INSTALL", "SUCCESS", "套件安装完成：" + install.suiteCode()
                    + "@" + install.suiteVersion());
        } finally {
            if (lockOwner != null) {
                lockRepository.release(install.tenantId(), lockOwner);
            }
            TenantContext.clear();
        }
    }

    private StepOutcome runInstallStep(String step, SuiteInstallRepository.InstallRow install,
                                       SuiteDefinition definition) {
        return switch (step) {
            case "VALIDATE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE, Map.of(
                    "checksum", definition.checksum(),
                    "version", definition.version(),
                    "units", definition.unitCodes()));
            case "CREATE_INSTALL" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("installId", install.installId()));
            case "MATERIALIZE_APPS" -> materializeApps(install, definition);
            case "APPLY_ROLES" -> applyRoles(install, definition);
            case "APPLY_ENTITLEMENTS" -> applyEntitlements(install, definition);
            case "BOOTSTRAP_MASTER_DATA" -> bootstrapMasterData(install, definition);
            case "BOOTSTRAP_KPI" -> bootstrapKpi(install, definition);
            case "SAMPLE_DOCS" -> sampleDocuments(install, definition);
            case "PUBLISH_EVENT" -> publishInstalled(install, definition);
            case "ACTIVATE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("status", SuiteInstallRepository.INSTALLED));
            default -> new StepOutcome(SuiteInstallRepository.STEP_SKIPPED, Map.of());
        };
    }

    private StepOutcome materializeApps(SuiteInstallRepository.InstallRow install,
                                        SuiteDefinition definition) {
        List<SuiteIntegrationGateway.AppSpec> apps = appSpecs(definition, installedUnits(definition));
        var result = gateway.materializeApps(install.tenantId(), definition.suiteCode(),
                definition.version(), apps, install.installId() + ":apps");
        Map<String, Object> payload = new LinkedHashMap<>(result.payload());
        payload.put("appIds", apps.stream().map(SuiteIntegrationGateway.AppSpec::appId).toList());
        payload.put("executed", result.executed());
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
    }

    private StepOutcome applyRoles(SuiteInstallRepository.InstallRow install,
                                   SuiteDefinition definition) {
        List<SuiteIntegrationGateway.RoleSpec> roles = roleSpecs(definition);
        var result = gateway.applyRoles(install.tenantId(), definition.suiteCode(),
                definition.version(), roles, install.installId() + ":roles");
        Map<String, Object> payload = new LinkedHashMap<>(result.payload());
        payload.put("roles", roles.stream().map(SuiteIntegrationGateway.RoleSpec::roleCode).toList());
        payload.put("executed", result.executed());
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
    }

    private StepOutcome applyEntitlements(SuiteInstallRepository.InstallRow install,
                                          SuiteDefinition definition) {
        List<String> units = installedUnits(definition);
        for (Unit unit : definition.units()) {
            if (units.contains(unit.unitCode())) {
                installRepository.subscribeUnit(install.tenantId(), unit.unitCode(),
                        definition.suiteCode(), definition.version(), unit.appIds(),
                        install.installId(), install.createdBy());
            }
        }
        List<String> flagKeys = new ArrayList<>();
        for (SuiteDefinition.FeatureFlag flag : definition.featureFlags()) {
            if (flag.unitCode() != null && !units.contains(flag.unitCode())) {
                continue;
            }
            var current = tenantState.featureFlag(install.tenantId(), flag.flagKey());
            if (current.isPresent() && "MANUAL".equals(current.get().source())) {
                continue;
            }
            tenantState.putFeatureFlag(install.tenantId(), flag.flagKey(),
                    Boolean.parseBoolean(flag.defaultValue()), "SUITE", definition.suiteCode(),
                    install.createdBy());
            flagKeys.add(flag.flagKey());
        }
        int version = recomputeEntitlements(install.tenantId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("units", units);
        payload.put("featureFlags", flagKeys);
        payload.put("entitlementVersion", version);
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
    }

    private StepOutcome bootstrapMasterData(SuiteInstallRepository.InstallRow install,
                                            SuiteDefinition definition) {
        int applied = 0;
        for (SuiteDefinition.MasterData row : definition.masterData()) {
            installRepository.applyBootstrap(install.tenantId(), "MASTER_DATA", row.dataSet(),
                    row.naturalKey(), row.ownerDomain(), definition.suiteCode(),
                    definition.version(), install.installId(), SuiteJson.canonical(row.row()), false);
            applied++;
        }
        return new StepOutcome(SuiteInstallRepository.STEP_DONE,
                Map.of("applied", applied, "dataSets", definition.masterData().stream()
                        .map(SuiteDefinition.MasterData::dataSet).distinct().toList()));
    }

    private StepOutcome bootstrapKpi(SuiteInstallRepository.InstallRow install,
                                     SuiteDefinition definition) {
        int applied = 0;
        for (SuiteDefinition.Kpi kpi : definition.kpis()) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("kpiCode", kpi.kpiCode());
            payload.put("name", kpi.name());
            payload.put("formula", kpi.formula());
            payload.put("datasetCode", kpi.datasetCode());
            payload.put("dimensions", kpi.dimensions());
            installRepository.applyBootstrap(install.tenantId(), "KPI", "KPI", kpi.kpiCode(),
                    "BI", definition.suiteCode(), definition.version(), install.installId(),
                    SuiteJson.canonical(payload), false);
            applied++;
        }
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, Map.of("applied", applied));
    }

    private StepOutcome sampleDocuments(SuiteInstallRepository.InstallRow install,
                                        SuiteDefinition definition) {
        if (!install.sampleData()) {
            return new StepOutcome(SuiteInstallRepository.STEP_SKIPPED,
                    Map.of("skipped", true, "reason", "sampleData=false"));
        }
        int applied = 0;
        for (SuiteDefinition.SampleDocument document : definition.sampleDocuments()) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("docType", document.docType());
            payload.put("sampleCode", document.sampleCode());
            payload.put("scenario", document.scenario());
            payload.put("document", document.document());
            payload.put("sample", true);
            installRepository.applyBootstrap(install.tenantId(), "SAMPLE_DOCUMENT",
                    document.docType(), document.sampleCode(), null, definition.suiteCode(),
                    definition.version(), install.installId(), SuiteJson.canonical(payload), true);
            applied++;
        }
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, Map.of("applied", applied));
    }

    private StepOutcome publishInstalled(SuiteInstallRepository.InstallRow install,
                                         SuiteDefinition definition) {
        String eventId = eventPublisher.publish("fl.tenant.suite.installed.v1",
                "fl.tenant.suite.installed.v1", Map.of(
                        "installId", install.installId(),
                        "tenantId", install.tenantId(),
                        "suiteCode", definition.suiteCode(),
                        "version", definition.version(),
                        "units", installedUnits(definition)));
        return new StepOutcome(SuiteInstallRepository.STEP_DONE, Map.of("eventId", eventId));
    }

    private void failInstall(SuiteInstallRepository.InstallRow install, String step, Exception ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        installRepository.finishStep(install.installId(), step, SuiteInstallRepository.STEP_FAILED,
                null, message);
        installRepository.updateInstall(install.installId(), SuiteInstallRepository.FAILED, step,
                message, Instant.now(), install.revision());
        audit(install, "SUITE_INSTALL", "FAILURE", "套件安装失败于步骤 " + step + "：" + message);
        log.warn("套件安装失败：install={}，step={}，原因={}", install.installId(), step, message);
    }

    // ================================================================ 重试

    /**
     * 处理相关数据，入参依次为租户标识、安装。
     *
     * @param tenantId 租户标识
     *
     * @param installId 安装
     *
     * @return 相关数据
     */
    public InstallView retry(String tenantId, String installId) {
        SuiteInstallRepository.InstallRow install = requireInstall(tenantId, installId);
        if (!SuiteInstallRepository.FAILED.equals(install.status())) {
            throw SuiteErrors.stateConflict("只有 FAILED 状态的安装实例允许重试");
        }
        installRepository.resetStepsAfterFailure(installId);
        String status;
        if ("UPGRADE".equals(install.operation())) {
            status = SuiteInstallRepository.UPGRADING;
        } else if ("UNINSTALL".equals(install.operation())) {
            status = SuiteInstallRepository.UNINSTALLING;
        } else {
            status = SuiteInstallRepository.INSTALLING;
        }
        installRepository.updateInstall(installId, status, install.currentStep(), null, null,
                install.revision());
        audit(install, "SUITE_INSTALL_RETRY", "SUCCESS",
                "重试套件安装，operation=" + install.operation());
        return view(requireInstall(tenantId, installId));
    }

    // ================================================================ 升级

    public InstallView upgrade(String tenantId, String installId, UpgradeRequest request,
                               String idempotencyKey, String actor) {
        String key = requireIdempotencyKey(idempotencyKey);
        SuiteInstallRepository.InstallRow install = requireInstall(tenantId, installId);
        if (!SuiteInstallRepository.INSTALLED.equals(install.status())) {
            throw SuiteErrors.stateConflict("只有 INSTALLED 状态的套件实例允许升级");
        }
        String targetVersion = request == null ? null : request.version();
        SuiteDefinition target = catalog.find(install.suiteCode(), targetVersion)
                .orElseThrow(() -> SuiteErrors.versionUnavailable(
                        "目标版本不存在：" + install.suiteCode() + "@" + targetVersion));
        if (SuiteCatalog.compareVersion(target.version(), install.suiteVersion()) <= 0) {
            throw SuiteErrors.stateConflict("目标版本必须高于当前版本：当前 "
                    + install.suiteVersion() + "，目标 " + target.version());
        }
        projectionRepository.findStatus(install.suiteCode(), target.version())
                .ifPresent(status -> {
                    if ("REVOKED".equals(status)) {
                        throw SuiteErrors.stateConflict("目标版本已召回，禁止升级："
                                + install.suiteCode() + "@" + target.version());
                    }
                    if ("DEPRECATED".equals(status)) {
                        throw SuiteErrors.stateConflict("目标版本已弃用，禁止升级："
                                + install.suiteCode() + "@" + target.version());
                    }
                });
        validateDefinition(target, false);
        String requestHash = SuiteJson.sha256(SuiteJson.canonical(Map.of(
                "installId", installId, "version", target.version())));
        var existing = idempotency.find(tenantId, "SUITE_UPGRADE", key);
        if (existing.isPresent()) {
            if (!requestHash.equals(existing.get().requestHash())) {
                throw SuiteErrors.idempotencyConflict("同一 Idempotency-Key 的升级请求内容不一致");
            }
            return view(requireInstall(tenantId, installId));
        }
        String owner = "upgrade:" + installId;
        try {
            transactions.executeWithoutResult(status -> {
                if (idempotency.begin(tenantId, "SUITE_UPGRADE", key, requestHash) == null) {
                    throw SuiteErrors.idempotencyConflict("升级请求正在处理中，请勿重复提交");
                }
                if (!lockRepository.acquire(tenantId, "UPGRADE", owner, lockTtl)) {
                    throw SuiteErrors.stateConflict("该租户存在进行中的租户操作，请稍后重试");
                }
                List<SuiteInstallRepository.StepRow> steps = installRepository.findSteps(installId);
                boolean hasUpgradeSteps = steps.stream()
                        .anyMatch(step -> "VALIDATE_UPGRADE".equals(step.stepCode()));
                if (hasUpgradeSteps) {
                    installRepository.resetAllSteps(installId);
                } else {
                    installRepository.insertSteps(installId, UPGRADE_STEPS);
                }
                installRepository.updateOperation(installId, "UPGRADE",
                        SuiteJson.canonical(Map.of("targetVersion", target.version(),
                                "options", request.options() == null ? Map.of() : request.options())));
                installRepository.updateInstall(installId, SuiteInstallRepository.UPGRADING,
                        "VALIDATE_UPGRADE", null, null, install.revision());
                idempotency.complete(tenantId, "SUITE_UPGRADE", key, installId, "IN_PROGRESS");
            });
        } catch (RuntimeException ex) {
            lockRepository.release(tenantId, owner);
            throw ex;
        }
        audit(install, "SUITE_UPGRADE", "SUCCESS", "发起套件升级：" + install.suiteVersion()
                + " → " + target.version());
        return view(requireInstall(tenantId, installId));
    }

    /**
     * 执行相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void executeUpgrade(String installId) {
        SuiteInstallRepository.InstallRow install = installRepository.findInstall(installId)
                .orElse(null);
        if (install == null) {
            return;
        }
        enterContext(install);
        String owner = "upgrade:" + installId;
        ensureLock(install.tenantId(), "UPGRADE", owner);
        try {
            if (SuiteInstallRepository.FAILED.equals(install.status())) {
                installRepository.resetStepsAfterFailure(installId);
                installRepository.updateInstall(installId, SuiteInstallRepository.UPGRADING,
                        install.currentStep(), null, null, install.revision());
                install = installRepository.findInstall(installId).orElseThrow();
            }
            if (!SuiteInstallRepository.UPGRADING.equals(install.status())) {
                return;
            }
            Map<String, Object> options = SuiteInstallRepository.readMap(install.optionsJson());
            Object optionValue = options.get("targetVersion") != null
                    ? options.get("targetVersion") : options.get("version");
            String targetVersion = optionValue == null ? null : String.valueOf(optionValue);
            SuiteDefinition target = catalog.find(install.suiteCode(), targetVersion)
                    .orElse(null);
            if (target == null) {
                throw SuiteErrors.versionUnavailable("目标版本不存在："
                        + install.suiteCode() + "@" + targetVersion);
            }
            SuiteDefinition current = catalog.find(install.suiteCode(), install.suiteVersion())
                    .orElse(target);
            for (String step : UPGRADE_STEPS) {
                SuiteInstallRepository.StepRow stepRow = stepRow(installId, step);
                if (stepRow == null || SuiteInstallRepository.STEP_DONE.equals(stepRow.status())
                        || SuiteInstallRepository.STEP_SKIPPED.equals(stepRow.status())) {
                    continue;
                }
                if (!installRepository.claimStep(installId, step)) {
                    continue;
                }
                try {
                    StepOutcome outcome = runUpgradeStep(step, install, current, target);
                    installRepository.finishStep(installId, step, outcome.status(),
                            SuiteJson.canonical(outcome.payload()), null);
                    installRepository.updateInstall(installId, SuiteInstallRepository.UPGRADING,
                            step, null, null, install.revision());
                } catch (RuntimeException ex) {
                    String message = ex.getMessage() == null ? ex.getClass().getSimpleName()
                            : ex.getMessage();
                    installRepository.finishStep(installId, step,
                            SuiteInstallRepository.STEP_FAILED, null, message);
                    installRepository.updateInstall(installId, SuiteInstallRepository.FAILED, step,
                            message, Instant.now(), install.revision());
                    audit(install, "SUITE_UPGRADE", "FAILURE",
                            "套件升级失败于步骤 " + step + "：" + message);
                    return;
                }
            }
            installRepository.updateInstallVersion(installId, target.version());
            installRepository.updateInstall(installId, SuiteInstallRepository.INSTALLED,
                    "FINALIZE", null, Instant.now(), install.revision());
            recomputeEntitlements(install.tenantId());
            audit(install, "SUITE_UPGRADE", "SUCCESS", "套件升级完成：" + install.suiteVersion()
                    + " → " + target.version());
        } finally {
            lockRepository.release(install.tenantId(), owner);
            TenantContext.clear();
        }
    }

    private StepOutcome runUpgradeStep(String step, SuiteInstallRepository.InstallRow install,
                                       SuiteDefinition current, SuiteDefinition target) {
        return switch (step) {
            case "VALIDATE_UPGRADE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("fromVersion", current.version(), "toVersion", target.version(),
                            "checksum", target.checksum()));
            case "SNAPSHOT_CONFIG" -> new StepOutcome(SuiteInstallRepository.STEP_DONE, Map.of(
                    "fromVersion", current.version(),
                    "units", installRepository.activeUnitCodes(install.tenantId(),
                            install.suiteCode()),
                    "featureFlags", tenantState.featureFlags(install.tenantId())));
            case "APPLY_UNIT_ADD" -> {
                List<String> active = installRepository.activeUnitCodes(install.tenantId(),
                        install.suiteCode());
                List<Unit> added = target.units().stream()
                        .filter(unit -> installedUnits(target).contains(unit.unitCode())
                                && !active.contains(unit.unitCode()))
                        .toList();
                for (Unit unit : added) {
                    installRepository.subscribeUnit(install.tenantId(), unit.unitCode(),
                            target.suiteCode(), target.version(), unit.appIds(),
                            install.installId(), install.createdBy());
                }
                var result = gateway.materializeApps(install.tenantId(), target.suiteCode(),
                        target.version(), appSpecs(target,
                                added.stream().map(Unit::unitCode).toList()),
                        install.installId() + ":units:add");
                Map<String, Object> payload = new LinkedHashMap<>(result.payload());
                payload.put("addedUnits", added.stream().map(Unit::unitCode).toList());
                payload.put("executed", result.executed());
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
            }
            case "APPLY_UNIT_DEPRECATE" -> {
                List<String> active = installRepository.activeUnitCodes(install.tenantId(),
                        install.suiteCode());
                List<Unit> removed = current.units().stream()
                        .filter(unit -> active.contains(unit.unitCode())
                                && !target.unitCodes().contains(unit.unitCode()))
                        .toList();
                for (Unit unit : removed) {
                    installRepository.disableUnit(install.tenantId(), unit.unitCode(),
                            install.suiteCode());
                }
                List<String> appIds = removed.stream().flatMap(unit -> unit.appIds().stream())
                        .toList();
                var result = gateway.disableApps(install.tenantId(), target.suiteCode(), appIds,
                        "套件升级移除单元", install.installId() + ":units:deprecate");
                Map<String, Object> payload = new LinkedHashMap<>(result.payload());
                payload.put("removedUnits", removed.stream().map(Unit::unitCode).toList());
                payload.put("executed", result.executed());
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
            }
            case "APPLY_CONFIG" -> {
                List<String> applied = new ArrayList<>();
                for (SuiteDefinition.FeatureFlag flag : target.featureFlags()) {
                    var existing = tenantState.featureFlag(install.tenantId(), flag.flagKey());
                    if (existing.isPresent() && "MANUAL".equals(existing.get().source())) {
                        continue;
                    }
                    tenantState.putFeatureFlag(install.tenantId(), flag.flagKey(),
                            Boolean.parseBoolean(flag.defaultValue()), "SUITE",
                            target.suiteCode(), install.createdBy());
                    applied.add(flag.flagKey());
                }
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE,
                        Map.of("updatedFlags", applied));
            }
            case "APPLY_ROLES" -> applyRoles(install, target);
            case "APPLY_KPI" -> bootstrapKpi(install, target);
            case "PUBLISH_EVENT" -> {
                List<String> active = installRepository.activeUnitCodes(install.tenantId(),
                        install.suiteCode());
                String eventId = eventPublisher.publish("fl.tenant.suite.upgraded.v1",
                        "fl.tenant.suite.upgraded.v1", Map.of(
                                "installId", install.installId(),
                                "tenantId", install.tenantId(),
                                "suiteCode", target.suiteCode(),
                                "fromVersion", current.version(),
                                "toVersion", target.version(),
                                "units", active));
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE,
                        Map.of("eventId", eventId));
            }
            case "FINALIZE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("version", target.version()));
            default -> new StepOutcome(SuiteInstallRepository.STEP_SKIPPED, Map.of());
        };
    }

    // ================================================================ 卸载

    public InstallView uninstall(String tenantId, String installId, String idempotencyKey,
                                 String actor) {
        String key = requireIdempotencyKey(idempotencyKey);
        SuiteInstallRepository.InstallRow install = requireInstall(tenantId, installId);
        if (SuiteInstallRepository.UNINSTALLED.equals(install.status())) {
            return view(install);
        }
        if (!SuiteInstallRepository.INSTALLED.equals(install.status())) {
            throw SuiteErrors.stateConflict("只有 INSTALLED 状态的套件实例允许卸载");
        }
        String requestHash = SuiteJson.sha256(SuiteJson.canonical(Map.of("installId", installId)));
        var existing = idempotency.find(tenantId, "SUITE_UNINSTALL", key);
        if (existing.isPresent()) {
            if (!requestHash.equals(existing.get().requestHash())) {
                throw SuiteErrors.idempotencyConflict("同一 Idempotency-Key 的卸载请求内容不一致");
            }
            return view(requireInstall(tenantId, installId));
        }
        String owner = "uninstall:" + installId;
        try {
            transactions.executeWithoutResult(status -> {
                if (idempotency.begin(tenantId, "SUITE_UNINSTALL", key, requestHash) == null) {
                    throw SuiteErrors.idempotencyConflict("卸载请求正在处理中，请勿重复提交");
                }
                if (!lockRepository.acquire(tenantId, "UNINSTALL", owner, lockTtl)) {
                    throw SuiteErrors.stateConflict("该租户存在进行中的租户操作，请稍后重试");
                }
                List<SuiteInstallRepository.StepRow> steps = installRepository.findSteps(installId);
                boolean hasUninstallSteps = steps.stream()
                        .anyMatch(step -> "DISABLE_APPS".equals(step.stepCode()));
                if (hasUninstallSteps) {
                    installRepository.resetAllSteps(installId);
                } else {
                    installRepository.insertSteps(installId, UNINSTALL_STEPS);
                }
                installRepository.updateOperation(installId, "UNINSTALL", install.optionsJson());
                installRepository.updateInstall(installId, SuiteInstallRepository.UNINSTALLING,
                        "VALIDATE", null, null, install.revision());
                idempotency.complete(tenantId, "SUITE_UNINSTALL", key, installId, "IN_PROGRESS");
            });
        } catch (RuntimeException ex) {
            lockRepository.release(tenantId, owner);
            throw ex;
        }
        audit(install, "SUITE_UNINSTALL", "SUCCESS", "发起套件卸载：" + install.suiteCode()
                + "@" + install.suiteVersion());
        return view(requireInstall(tenantId, installId));
    }

    /**
     * 执行相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void executeUninstall(String installId) {
        SuiteInstallRepository.InstallRow install = installRepository.findInstall(installId)
                .orElse(null);
        if (install == null) {
            return;
        }
        enterContext(install);
        String owner = "uninstall:" + installId;
        ensureLock(install.tenantId(), "UNINSTALL", owner);
        try {
            if (SuiteInstallRepository.FAILED.equals(install.status())) {
                installRepository.resetStepsAfterFailure(installId);
                installRepository.updateInstall(installId, SuiteInstallRepository.UNINSTALLING,
                        install.currentStep(), null, null, install.revision());
                install = installRepository.findInstall(installId).orElseThrow();
            }
            if (!SuiteInstallRepository.UNINSTALLING.equals(install.status())) {
                return;
            }
            SuiteDefinition definition = catalog.find(install.suiteCode(), install.suiteVersion())
                    .orElse(null);
            for (String step : UNINSTALL_STEPS) {
                SuiteInstallRepository.StepRow stepRow = stepRow(installId, step);
                if (stepRow == null || SuiteInstallRepository.STEP_DONE.equals(stepRow.status())
                        || SuiteInstallRepository.STEP_SKIPPED.equals(stepRow.status())) {
                    continue;
                }
                if (!installRepository.claimStep(installId, step)) {
                    continue;
                }
                try {
                    StepOutcome outcome = runUninstallStep(step, install, definition);
                    installRepository.finishStep(installId, step, outcome.status(),
                            SuiteJson.canonical(outcome.payload()), null);
                    installRepository.updateInstall(installId,
                            SuiteInstallRepository.UNINSTALLING, step, null, null,
                            install.revision());
                } catch (RuntimeException ex) {
                    String message = ex.getMessage() == null ? ex.getClass().getSimpleName()
                            : ex.getMessage();
                    installRepository.finishStep(installId, step,
                            SuiteInstallRepository.STEP_FAILED, null, message);
                    installRepository.updateInstall(installId, SuiteInstallRepository.FAILED, step,
                            message, Instant.now(), install.revision());
                    audit(install, "SUITE_UNINSTALL", "FAILURE",
                            "套件卸载失败于步骤 " + step + "：" + message);
                    return;
                }
            }
            installRepository.updateInstall(installId, SuiteInstallRepository.UNINSTALLED,
                    "FINALIZE", null, Instant.now(), install.revision());
            audit(install, "SUITE_UNINSTALL", "SUCCESS", "套件卸载完成：" + install.suiteCode());
        } finally {
            lockRepository.release(install.tenantId(), owner);
            TenantContext.clear();
        }
    }

    private StepOutcome runUninstallStep(String step, SuiteInstallRepository.InstallRow install,
                                         SuiteDefinition definition) {
        return switch (step) {
            case "VALIDATE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("installId", install.installId(), "suiteCode", install.suiteCode()));
            case "DISABLE_APPS" -> {
                List<String> appIds = definition == null ? List.of() : definition.appIds();
                var result = gateway.disableApps(install.tenantId(), install.suiteCode(), appIds,
                        "套件卸载", install.installId() + ":disable");
                Map<String, Object> payload = new LinkedHashMap<>(result.payload());
                payload.put("appIds", appIds);
                payload.put("executed", result.executed());
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE, payload);
            }
            case "REVOKE_ENTITLEMENTS" -> {
                tenantState.disableSuiteFlags(install.tenantId(), install.suiteCode());
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE,
                        Map.of("suiteCode", install.suiteCode()));
            }
            case "DISABLE_ROLES" -> {
                var result = gateway.disableRoles(install.tenantId(), install.suiteCode(),
                        install.installId() + ":disable-roles");
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE, result.payload());
            }
            case "MARK_DISABLED" -> {
                int disabled = installRepository.disableSuiteUnits(install.tenantId(),
                        install.suiteCode(), install.createdBy());
                recomputeEntitlements(install.tenantId());
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE,
                        Map.of("disabledUnits", disabled));
            }
            case "PUBLISH_EVENT" -> {
                String eventId = eventPublisher.publish("fl.tenant.suite.uninstalled.v1",
                        "fl.tenant.suite.uninstalled.v1", Map.of(
                                "installId", install.installId(),
                                "tenantId", install.tenantId(),
                                "suiteCode", install.suiteCode(),
                                "version", install.suiteVersion()));
                yield new StepOutcome(SuiteInstallRepository.STEP_DONE,
                        Map.of("eventId", eventId));
            }
            case "FINALIZE" -> new StepOutcome(SuiteInstallRepository.STEP_DONE,
                    Map.of("status", SuiteInstallRepository.UNINSTALLED));
            default -> new StepOutcome(SuiteInstallRepository.STEP_SKIPPED, Map.of());
        };
    }

    /**
     * 开通失败补偿：把未完成的套件实例回滚为 UNINSTALLED（停用入口/单元/开关），
     * 保证不出现「权益已开、应用未就绪」的半安装状态。补偿失败不抛出，写 last_error 供人工介入。
     */
    public void abortInstall(String tenantId, String installId, String reason) {
        SuiteInstallRepository.InstallRow install = installRepository.findInstall(installId)
                .orElse(null);
        if (install == null || SuiteInstallRepository.UNINSTALLED.equals(install.status())) {
            return;
        }
        enterContext(install);
        StringBuilder note = new StringBuilder(reason == null ? "开通补偿" : reason);
        try {
            SuiteDefinition definition = catalog.find(install.suiteCode(), install.suiteVersion())
                    .orElse(null);
            if (definition != null) {
                try {
                    gateway.disableApps(tenantId, install.suiteCode(), definition.appIds(),
                            "开通失败补偿", installId + ":abort");
                } catch (RuntimeException ex) {
                    note.append("；停用应用失败：").append(ex.getMessage());
                }
            }
            try {
                gateway.disableRoles(tenantId, install.suiteCode(), installId + ":abort-roles");
            } catch (RuntimeException ex) {
                note.append("；停用角色失败：").append(ex.getMessage());
            }
            installRepository.disableSuiteUnits(tenantId, install.suiteCode(), "provisioning-rollback");
            tenantState.disableSuiteFlags(tenantId, install.suiteCode());
            recomputeEntitlements(tenantId);
            installRepository.updateInstall(installId, SuiteInstallRepository.UNINSTALLED,
                    "ABORTED", note.toString(), Instant.now(), install.revision());
            audit(install, "SUITE_INSTALL_ROLLBACK", "SUCCESS", note.toString());
        } finally {
            TenantContext.clear();
        }
    }

    // ================================================================ 权益
    /** 重算租户权益快照，返回新的权益版本号。 */
    public int recomputeEntitlements(String tenantId) {
        int version = tenantState.bumpEntitlementVersion(tenantId);
        List<String> units = installRepository.activeUnitCodes(tenantId);
        Map<String, Boolean> features = tenantState.featureFlags(tenantId);
        Map<String, List<String>> routes = routes(units);
        tenantState.putEntitlement(tenantId, "units", SuiteJson.canonical(units),
                "ARRAY", "SUITE", version);
        tenantState.putEntitlement(tenantId, "features", SuiteJson.canonical(features),
                "OBJECT", "SUITE", version);
        tenantState.putEntitlement(tenantId, "routes", SuiteJson.canonical(routes),
                "OBJECT", "SUITE", version);
        return version;
    }

    /**
     * 处理权益视图，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 权益视图
     */
    public EntitlementView entitlementView(String tenantId) {
        TenantStateRepository.TenantRow tenant = tenantState.findTenant(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户不存在：" + tenantId));
        List<String> units = installRepository.activeUnitCodes(tenantId);
        Map<String, Boolean> features = tenantState.featureFlags(tenantId);
        String subscriptionStatus;
        Instant expireAt = tenant.serviceExpireAt() != null
                ? tenant.serviceExpireAt() : tenant.trialExpireAt();
        if ("PROVISION_FAILED".equals(tenant.status())) {
            subscriptionStatus = "NONE";
        } else if (tenant.trialExpireAt() != null && tenant.trialExpireAt().isAfter(Instant.now())) {
            subscriptionStatus = "TRIAL";
        } else {
            subscriptionStatus = "ACTIVE";
        }
        String dataMode = "demo".equalsIgnoreCase(tenant.tenantCode())
                || subscriptionStatus.equals("TRIAL") ? "DEMO" : "REAL";
        return new EntitlementView(tenantId, tenant.entitlementVersion(), tenant.status(),
                tenant.planCode(), subscriptionStatus, tenant.seatQuota(), 0,
                units, features, routes(units),
                expireAt == null ? null : expireAt.toString(), dataMode);
    }

    private Map<String, List<String>> routes(List<String> units) {
        Map<String, Set<String>> grouped = new TreeMap<>();
        for (String unitCode : units) {
            String domain = SuiteUnits.find(unitCode).map(SuiteUnits.Unit::domain).orElse(null);
            if (domain == null) {
                continue;
            }
            grouped.computeIfAbsent("/api/" + domain.toLowerCase(Locale.ROOT),
                    key -> new LinkedHashSet<>()).add(unitCode);
        }
        Map<String, List<String>> routes = new LinkedHashMap<>();
        grouped.forEach((route, codes) -> routes.put(route, List.copyOf(codes)));
        return routes;
    }

    /** 供域内二次校验：单元未订阅时抛 FL110602。 */
    public void requireUnit(String tenantId, String unitCode) {
        if (!installRepository.activeUnitCodes(tenantId).contains(unitCode)) {
            throw SuiteErrors.unitNotSubscribed("单元未订阅：" + unitCode);
        }
    }

    // ================================================================ 查询

    /**
     * 查询列表相关数据，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public List<InstallView> listInstalls(String tenantId, String suiteCode) {
        return installRepository.findInstalls(tenantId, suiteCode).stream()
                .map(this::view).toList();
    }

    /**
     * 获取安装，入参依次为租户标识、安装。
     *
     * @param tenantId 租户标识
     *
     * @param installId 安装
     *
     * @return 安装
     */
    public InstallView getInstall(String tenantId, String installId) {
        return view(requireInstall(tenantId, installId));
    }

    /**
     * 处理视图，入参依次为安装。
     *
     * @param install 安装
     *
     * @return 视图
     */
    public InstallView view(SuiteInstallRepository.InstallRow install) {
        List<StepView> steps = installRepository.findSteps(install.installId()).stream()
                .map(step -> new StepView(step.stepCode(), step.status(), step.attempts(),
                        step.error(), string(step.startedAt()), string(step.finishedAt()),
                        SuiteInstallRepository.readMap(step.payloadJson())))
                .toList();
        Map<String, Map<String, Object>> payloads = new LinkedHashMap<>();
        steps.forEach(step -> payloads.put(step.stepCode(), step.payload()));
        List<String> units = SuiteInstallRepository.UNINSTALLED.equals(install.status())
                ? List.of() : installRepository.activeUnitCodes(install.tenantId(),
                install.suiteCode());
        List<String> appIds = stringList(payloads.getOrDefault("MATERIALIZE_APPS", Map.of())
                .get("appIds"));
        List<String> roles = stringList(payloads.getOrDefault("APPLY_ROLES", Map.of())
                .get("roles"));
        List<String> flags = stringList(payloads.getOrDefault("APPLY_ENTITLEMENTS", Map.of())
                .get("featureFlags"));
        int masterRows = intValue(payloads.getOrDefault("BOOTSTRAP_MASTER_DATA", Map.of())
                .get("applied"));
        int samples = intValue(payloads.getOrDefault("SAMPLE_DOCS", Map.of()).get("applied"));
        InstallResult result = new InstallResult(units, appIds, roles, flags, masterRows, samples);
        return new InstallView(install.installId(), install.tenantId(), install.suiteCode(),
                install.suiteVersion(), install.status(), install.mode(), install.sampleData(),
                install.currentStep(), steps, result, install.lastError(),
                string(install.startedAt()), string(install.finishedAt()), install.revision());
    }

    // ================================================================ 校验

    private InstallRequest normalize(InstallRequest request) {
        if (request == null || request.suiteCode() == null || request.suiteCode().isBlank()) {
            throw SuiteErrors.manifestInvalid("suiteCode 不能为空");
        }
        String mode = request.mode() == null || request.mode().isBlank()
                ? "PRODUCTION" : request.mode().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("TRIAL", "PRODUCTION").contains(mode)) {
            throw SuiteErrors.manifestInvalid("mode 只能是 TRIAL 或 PRODUCTION");
        }
        boolean sample = request.sampleData() != null
                ? request.sampleData() : "TRIAL".equals(mode);
        if (sample && !Boolean.TRUE.equals(request.confirmSampleData())) {
            throw SuiteErrors.manifestInvalid("sampleData=true 时必须同时传 confirmSampleData=true");
        }
        if (request.billingMode() != null && !request.billingMode().isBlank()
                && !Set.of("INCLUDED", "ADDON").contains(request.billingMode().toUpperCase(Locale.ROOT))) {
            throw SuiteErrors.manifestInvalid("billingMode 只能是 INCLUDED 或 ADDON");
        }
        return new InstallRequest(request.suiteCode().trim(), request.version(), mode, sample,
                request.confirmSampleData(), request.billingMode(), request.options());
    }

    private SuiteDefinition requireDefinition(String suiteCode, String version) {
        SuiteDefinition definition = catalog.find(suiteCode, version).orElseThrow(() -> {
            if (catalog.find(suiteCode, null).isEmpty()) {
                return SuiteErrors.notFound("套件不存在：" + suiteCode);
            }
            return SuiteErrors.versionUnavailable("套件版本不存在：" + suiteCode + "@" + version);
        });
        if (!"PUBLISHED".equals(definition.status())) {
            throw SuiteErrors.versionUnavailable("套件版本不可安装：" + definition.version());
        }
        // 召回/弃用按投影状态阻断新装（设计 any-01 §6.3）：已装租户保留可运行，但不允许新装。
        projectionRepository.findStatus(definition.suiteCode(), definition.version())
                .ifPresent(status -> {
                    if ("REVOKED".equals(status)) {
                        throw SuiteErrors.versionUnavailable("套件版本已召回，禁止新装："
                                + definition.suiteCode() + "@" + definition.version());
                    }
                    if ("DEPRECATED".equals(status)) {
                        throw SuiteErrors.versionUnavailable("套件版本已弃用，禁止新装："
                                + definition.suiteCode() + "@" + definition.version());
                    }
                });
        return definition;
    }

    private void validateInstall(String tenantId, InstallRequest request,
                                 SuiteDefinition definition, boolean provisioning) {
        var tenant = tenantState.findTenant(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户不存在：" + tenantId));
        if (!provisioning && !Set.of("ACTIVE", "TRIAL").contains(tenant.status())) {
            throw SuiteErrors.tenantState("租户状态不允许安装套件：" + tenant.status());
        }
        validateDefinition(definition, Boolean.TRUE.equals(request.sampleData()));
        installRepository.findActive(tenantId, definition.suiteCode()).ifPresent(active -> {
            throw SuiteErrors.stateConflict("该套件存在进行中的实例：" + active.installId());
        });
        installRepository.findInstalled(tenantId, definition.suiteCode()).ifPresent(installed -> {
            throw SuiteErrors.stateConflict("套件已安装，请使用升级接口：" + installed.installId());
        });
    }

    private void validateDefinition(SuiteDefinition definition, boolean sampleData) {
        if (SuiteCatalog.compareVersion(definition.minPlatformVersion(), platformVersion) > 0) {
            throw SuiteErrors.incompatible("套件要求平台版本 ≥ " + definition.minPlatformVersion()
                    + "，当前 " + platformVersion);
        }
        for (String unitCode : definition.requiredUnitCodes()) {
            if (!SuiteUnits.contains(unitCode)) {
                throw SuiteErrors.manifestInvalid("必选单元不在平台单元目录中：" + unitCode);
            }
        }
        for (Unit unit : definition.units()) {
            if (unit.required() && unit.appIds().isEmpty()) {
                throw SuiteErrors.manifestInvalid("必选单元缺少应用入口：" + unit.unitCode());
            }
        }
        for (SuiteDefinition.Role role : definition.roles()) {
            if ("TENANT".equals(role.roleType())) {
                for (String permission : role.permissions()) {
                    if (permission.startsWith("admin.")) {
                        throw SuiteErrors.manifestInvalid(
                                "租户角色不得授予平台权限：" + role.roleCode() + " → " + permission);
                    }
                }
            }
        }
        for (SuiteDefinition.MasterData row : definition.masterData()) {
            if (!ALLOWED_DOMAINS.contains(row.ownerDomain())) {
                throw SuiteErrors.manifestInvalid("主数据 ownerDomain 非法："
                        + row.ownerDomain() + "（" + row.dataSet() + "）");
            }
        }
        if (sampleData && definition.sampleDocuments().isEmpty()) {
            // 没有示例单据时允许安装，示例步骤按 SKIPPED 处理；此处不阻断。
            log.debug("套件 {} 未声明示例单据，sampleData 步骤将跳过", definition.suiteCode());
        }
    }

    // ================================================================ 内部工具

    private SuiteInstallRepository.InstallRow requireInstall(String tenantId, String installId) {
        return installRepository.findInstall(installId)
                .filter(row -> row.tenantId().equals(tenantId))
                .orElseThrow(() -> SuiteErrors.notFound("安装实例不存在：" + installId));
    }

    private SuiteInstallRepository.StepRow stepRow(String installId, String stepCode) {
        return installRepository.findSteps(installId).stream()
                .filter(step -> step.stepCode().equals(stepCode)).findFirst().orElse(null);
    }

    private List<String> installedUnits(SuiteDefinition definition) {
        return definition.units().stream()
                .filter(unit -> unit.required() || unit.defaultEnabled())
                .map(Unit::unitCode).toList();
    }

    private List<SuiteIntegrationGateway.AppSpec> appSpecs(SuiteDefinition definition,
                                                           List<String> unitCodes) {
        List<SuiteIntegrationGateway.AppSpec> apps = new ArrayList<>();
        int order = 0;
        for (Unit unit : definition.units()) {
            if (!unitCodes.contains(unit.unitCode())) {
                continue;
            }
            String menuName = definition.menus().stream()
                    .filter(menu -> menu.appId() != null && unit.appIds().contains(menu.appId()))
                    .map(SuiteDefinition.Menu::name).findFirst().orElse(unit.unitName());
            String description = unit.permissions().isEmpty() ? unit.unitName()
                    : unit.unitName() + "（" + unit.officialCode() + "）";
            for (String appId : unit.appIds()) {
                apps.add(new SuiteIntegrationGateway.AppSpec(appId, menuName, definition.vendor(),
                        unit.domain(), description, unit.entryPath(), unit.unitCode(),
                        unit.required(), order++));
            }
        }
        return apps;
    }

    private List<SuiteIntegrationGateway.RoleSpec> roleSpecs(SuiteDefinition definition) {
        return definition.roles().stream()
                .map(role -> new SuiteIntegrationGateway.RoleSpec(role.roleCode(), role.roleName(),
                        role.roleType(), role.permissions(), role.dataScope()))
                .toList();
    }

    private void enterContext(SuiteInstallRepository.InstallRow install) {
        TenantContext.set(install.installId(), install.tenantId(), "suite-installer",
                "suite-installer", Set.of(), Set.of(), "admin");
    }

    /**
     * 异步执行前确保持有租户锁：首次安装由 create 持有；失败重试时 create 持有的锁已释放，
     * 由执行线程重新抢占。返回需要释放的 owner，不用锁时返回 null。
     */
    private String ensureInstallLock(SuiteInstallRepository.InstallRow install) {
        String tenantId = install.tenantId();
        if (lockRepository.holder(tenantId).isPresent()) {
            return "install:" + tenantId + ":" + install.idempotencyKey();
        }
        String owner = "install:" + install.installId();
        if (lockRepository.acquire(tenantId, "INSTALL", owner, lockTtl)) {
            return owner;
        }
        String current = lockRepository.holder(tenantId).orElse(null);
        log.warn("套件安装未取得租户锁，可能已有操作进行中：install={}，holder={}",
                install.installId(), current);
        return null;
    }

    private void ensureLock(String tenantId, String operation, String owner) {
        if (lockRepository.holder(tenantId).isEmpty()
                && !lockRepository.acquire(tenantId, operation, owner, lockTtl)) {
            log.warn("租户锁被占用，任务继续但依赖状态机串行：tenant={}，operation={}",
                    tenantId, operation);
        }
    }

    private void audit(SuiteInstallRepository.InstallRow install, String action, String result,
                       String detail) {
        auditClient.record(new AuditEvent(null, install.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "tenant_suite_install",
                install.installId(), result, detail, null, null, Instant.now()));
    }

    private static String requireIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw SuiteErrors.manifestInvalid("管理端写操作必须提供 Idempotency-Key 请求头");
        }
        String trimmed = key.trim();
        if (trimmed.length() < 8 || trimmed.length() > 80) {
            throw SuiteErrors.manifestInvalid("Idempotency-Key 长度必须为 8-80 个字符");
        }
        return trimmed;
    }

    private static List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull)
                    .map(String::valueOf).toList();
        }
        return List.of();
    }

    private static int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? 0 : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static String string(Instant value) {
        return value == null ? null : value.toString();
    }

    private record StepOutcome(String status, Map<String, Object> payload) {
    }
}
