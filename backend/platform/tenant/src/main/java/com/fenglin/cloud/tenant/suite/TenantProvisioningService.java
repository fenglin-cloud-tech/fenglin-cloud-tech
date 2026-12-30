package com.fenglin.cloud.tenant.suite;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.tenant.billing.TenantBillingService;
import com.fenglin.cloud.tenant.service.TenantAdminAccountService;
import com.fenglin.cloud.tenant.suite.SuiteDtos.CreateTenantRequest;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallRequest;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ProvisioningAccepted;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ProvisioningStepView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ProvisioningView;

/**
 * 租户开通编排：创建租户记录 → 安装套件 → 聚合权益 → 激活（设计 01 §7）。
 *
 * <p>开通持有 {@code tenant_operation_lock(operation=PROVISION)}，套件安装复用同一把锁；
 * 任一步失败置 {@code PROVISION_FAILED} 并逆序补偿（回滚已安装套件），管理端可重试。</p>
 */
@Service
public class TenantProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(TenantProvisioningService.class);

    /** 设计 04 §2.1.1：4-32 位小写字母/数字/下划线/中划线，与前端开通向导校验一致。 */
    private static final Pattern TENANT_CODE = Pattern.compile("^[a-z0-9][a-z0-9_-]{3,31}$");

    private final SuiteCatalog catalog;
    private final TenantStateRepository tenantState;
    private final TenantProvisioningRepository provisioningRepository;
    private final SuiteInstallService installService;
    private final TenantOperationLockRepository lockRepository;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final TenantBillingService billingService;
    private final TenantAdminAccountService adminAccounts;
    private final TransactionTemplate transactions;
    private final Duration lockTtl;

    public TenantProvisioningService(SuiteCatalog catalog,
                                     TenantStateRepository tenantState,
                                     TenantProvisioningRepository provisioningRepository,
                                     SuiteInstallService installService,
                                     TenantOperationLockRepository lockRepository,
                                     DomainEventPublisher eventPublisher,
                                     AuditClient auditClient,
                                     TenantBillingService billingService,
                                     TenantAdminAccountService adminAccounts,
                                     TransactionTemplate transactions,
                                     @Value("${fl.suite.lock-ttl-seconds:900}") long lockTtlSeconds) {
        this.catalog = catalog;
        this.tenantState = tenantState;
        this.provisioningRepository = provisioningRepository;
        this.installService = installService;
        this.lockRepository = lockRepository;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.billingService = billingService;
        this.adminAccounts = adminAccounts;
        this.transactions = transactions;
        this.lockTtl = Duration.ofSeconds(Math.max(60, lockTtlSeconds));
    }

    public ProvisioningAccepted create(CreateTenantRequest request, String idempotencyKey,
                                       String actor) {
        String key = requireKey(idempotencyKey);
        validate(request);
        String tenantId = "tnt_" + request.tenantCode();
        String requestHash = SuiteJson.sha256(SuiteJson.canonical(request));
        var existingProvisioning = provisioningRepository.findByIdempotency(tenantId, key);
        if (existingProvisioning.isPresent()) {
            var row = existingProvisioning.get();
            if (!requestHash.equals(row.requestHash())) {
                throw SuiteErrors.idempotencyConflict("同一 Idempotency-Key 的开通请求内容不一致");
            }
            return accepted(row);
        }
        if (tenantState.findTenantByCode(request.tenantCode()).isPresent()) {
            throw SuiteErrors.tenantCodeExists("租户编码已存在：" + request.tenantCode());
        }
        String suiteCodes = String.join(",", request.suiteCodes());
        int seatQuota = request.seatQuota() == null ? 50 : request.seatQuota();
        int isolation = request.isolationLevel() == null ? 0 : request.isolationLevel();
        Instant trialExpire = request.trialDays() != null && request.trialDays() > 0
                ? Instant.now().plus(Duration.ofDays(request.trialDays())) : null;

        ProvisioningAccepted accepted;
        try {
            accepted = transactions.execute(status -> {
                String owner = "provision:" + tenantId + ":" + key;
                if (!lockRepository.acquire(tenantId, "PROVISION", owner, lockTtl)) {
                    throw SuiteErrors.stateConflict("该租户存在进行中的开通/安装操作，请稍后重试");
                }
                tenantState.insertTenant(tenantId, request.tenantCode(), request.tenantName(),
                        request.industryCode() == null ? "GENERAL" : request.industryCode(),
                        isolation, request.planCode(), TenantProvisioningRepository.PROVISIONING,
                        seatQuota, trialExpire);
                var row = provisioningRepository.insert(tenantId, request.tenantCode(), key,
                        requestHash, SuiteJson.canonical(request), suiteCodes, actor);
                return accepted(row);
            });
        } catch (RuntimeException ex) {
            lockRepository.release(tenantId, "provision:" + tenantId + ":" + key);
            throw ex;
        }
        audit(tenantId, "TENANT_PROVISION", "SUCCESS", "创建租户开通任务：" + request.tenantCode()
                + "，套件=" + suiteCodes);
        return accepted;
    }

    /**
     * 执行相关数据，入参依次为开通。
     *
     * @param provisioningId 开通
     */
    public void execute(String provisioningId) {
        var provisioning = provisioningRepository.find(provisioningId).orElse(null);
        if (provisioning == null) {
            return;
        }
        TenantContext.set(provisioningId, provisioning.tenantId(), "provisioner", "provisioner",
                Set.of(), Set.of(), "admin");
        String owner = "provision:" + provisioning.tenantId() + ":" + provisioning.idempotencyKey();
        List<String> installIds = new ArrayList<>();
        try {
            if (TenantProvisioningRepository.SUCCEEDED.equals(provisioning.status())) {
                return;
            }
            if (TenantProvisioningRepository.FAILED.equals(provisioning.status())) {
                provisioningRepository.update(provisioningId,
                        TenantProvisioningRepository.PROVISIONING, provisioning.currentStep(),
                        null, null);
            }
            List<String> suiteCodes = split(provisioning.suiteCodes());
            for (String step : TenantProvisioningRepository.STEPS) {
                var stepRow = provisioningRepository.steps(provisioningId).stream()
                        .filter(item -> item.stepCode().equals(step)).findFirst().orElse(null);
                if (stepRow == null || "DONE".equals(stepRow.status())
                        || "SKIPPED".equals(stepRow.status())) {
                    if ("SUITE_INSTALL".equals(step)) {
                        installIds.addAll(installIdsFrom(stepRow));
                    }
                    continue;
                }
                if (!provisioningRepository.claimStep(provisioningId, step)) {
                    continue;
                }
                try {
                    switch (step) {
                        case "TENANT_RECORD" -> provisioningRepository.finishStep(provisioningId,
                                step, "DONE", SuiteJson.canonical(Map.of(
                                        "tenantId", provisioning.tenantId(),
                                        "status", TenantProvisioningRepository.PROVISIONING)), null);
                        case "BILLING_SUBSCRIBE" -> {
                            var snapshot = billingService.ensureSubscription(provisioning.tenantId(),
                                    requestOf(provisioning));
                            billingService.applySnapshot(provisioning.tenantId(), snapshot);
                            provisioningRepository.finishStep(provisioningId, step, "DONE",
                                    SuiteJson.canonical(Map.of(
                                            "subscriptionId", snapshot.subscriptionId(),
                                            "status", snapshot.status(),
                                            "planCode", snapshot.planCode(),
                                            "seats", snapshot.seats())), null);
                        }
                        case "ENTITLEMENT_SNAPSHOT" -> {
                            int version = billingService.recompute(provisioning.tenantId());
                            provisioningRepository.finishStep(provisioningId, step, "DONE",
                                    SuiteJson.canonical(Map.of("entitlementVersion", version)),
                                    null);
                        }
                        case "SUITE_INSTALL" -> {
                            List<String> ids = installSuites(provisioning, suiteCodes);
                            installIds.addAll(ids);
                            provisioningRepository.finishStep(provisioningId, step, "DONE",
                                    SuiteJson.canonical(Map.of("installIds", ids)), null);
                        }
                        case "ADMIN_ACCOUNT" -> {
                            CreateTenantRequest request = requestOf(provisioning);
                            CreateTenantRequest.Admin admin = request.admin();
                            var account = adminAccounts.provision(provisioning.tenantId(),
                                    request.tenantName(), provisioningId, admin.username(),
                                    admin.displayName(), admin.mobile(), admin.email());
                            Map<String, Object> result = new LinkedHashMap<>();
                            result.put("userId", account.userId());
                            result.put("username", account.username());
                            result.put("employeeId", account.employeeId());
                            result.put("expiresAt", account.activationExpiresAt() == null ? null
                                    : account.activationExpiresAt().toString());
                            provisioningRepository.finishStep(provisioningId, step, "DONE",
                                    SuiteJson.canonical(result), null);
                        }
                        case "ACTIVATE" -> {
                            // 套件安装后单元订阅已变化，激活前再落一次权益快照，保证网关拿到最终版本
                            int version = billingService.recompute(provisioning.tenantId());
                            tenantState.updateTenantStatus(provisioning.tenantId(), "ACTIVE");
                            String eventId = eventPublisher.publish("fl.tenant.provisioned.v1",
                                    "fl.tenant.provisioned.v1", Map.of(
                                            "tenantId", provisioning.tenantId(),
                                            "tenantCode", provisioning.tenantCode(),
                                            "suiteCodes", suiteCodes));
                            provisioningRepository.finishStep(provisioningId, step, "DONE",
                                    SuiteJson.canonical(Map.of("eventId", eventId,
                                            "entitlementVersion", version)), null);
                        }
                        default -> provisioningRepository.finishStep(provisioningId, step,
                                "SKIPPED", null, null);
                    }
                    provisioningRepository.update(provisioningId,
                            TenantProvisioningRepository.PROVISIONING, step, null, null);
                } catch (RuntimeException ex) {
                    String message = ex.getMessage() == null ? ex.getClass().getSimpleName()
                            : ex.getMessage();
                    provisioningRepository.finishStep(provisioningId, step, "FAILED", null, message);
                    fail(provisioning, step, message, installIds);
                    return;
                }
            }
            provisioningRepository.update(provisioningId, TenantProvisioningRepository.SUCCEEDED,
                    "ACTIVATE", null, Instant.now());
            audit(provisioning.tenantId(), "TENANT_PROVISION", "SUCCESS",
                    "租户开通完成：" + provisioning.tenantCode());
        } finally {
            lockRepository.release(provisioning.tenantId(), owner);
            TenantContext.clear();
        }
    }

    /**
     * 处理视图，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 视图
     */
    public ProvisioningView view(String tenantId) {
        var provisioning = provisioningRepository.findLatest(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户尚未发起开通：" + tenantId));
        return view(provisioning);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public ProvisioningView retry(String tenantId) {
        var provisioning = provisioningRepository.findLatest(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户尚未发起开通：" + tenantId));
        if (!TenantProvisioningRepository.FAILED.equals(provisioning.status())) {
            throw SuiteErrors.stateConflict("只有 PROVISION_FAILED 状态允许重试开通");
        }
        String owner = "provision:" + tenantId + ":" + provisioning.idempotencyKey();
        if (!lockRepository.acquire(tenantId, "PROVISION", owner, lockTtl)) {
            throw SuiteErrors.stateConflict("该租户存在进行中的操作，请稍后重试");
        }
        provisioningRepository.resetFailedSteps(provisioning.provisioningId());
        provisioningRepository.update(provisioning.provisioningId(),
                TenantProvisioningRepository.PROVISIONING, provisioning.currentStep(), null, null);
        tenantState.findTenant(tenantId).ifPresent(row ->
                tenantState.updateTenantStatus(tenantId, TenantProvisioningRepository.PROVISIONING));
        audit(tenantId, "TENANT_PROVISION_RETRY", "SUCCESS", "重试租户开通");
        return view(provisioningRepository.find(provisioning.provisioningId()).orElseThrow());
    }

    // ---------------------------------------------------------------- 步骤

    private List<String> installSuites(TenantProvisioningRepository.ProvisioningRow provisioning,
                                       List<String> suiteCodes) {
        List<String> installIds = new ArrayList<>();
        for (String suiteCode : suiteCodes) {
            SuiteDefinition definition = catalog.latest(suiteCode)
                    .orElseThrow(() -> SuiteErrors.notFound("套件不存在：" + suiteCode));
            var existing = installService.listInstalls(provisioning.tenantId(), suiteCode);
            var installed = existing.stream()
                    .filter(view -> SuiteInstallRepository.INSTALLED.equals(view.status()))
                    .findFirst();
            if (installed.isPresent()) {
                installIds.add(installed.get().installId());
                continue;
            }
            var failed = existing.stream()
                    .filter(view -> SuiteInstallRepository.FAILED.equals(view.status()))
                    .findFirst();
            InstallView install;
            if (failed.isPresent()) {
                install = installService.retry(provisioning.tenantId(), failed.get().installId());
                installService.executeInstall(install.installId());
            } else {
                InstallRequest request = new InstallRequest(definition.suiteCode(),
                        definition.version(), "PRODUCTION", false, null, "INCLUDED", Map.of());
                install = installService.createInstall(provisioning.tenantId(), request,
                        provisioning.provisioningId() + ":suite:" + suiteCode + ":"
                                + existing.size(),
                        provisioning.createdBy(), provisioning.provisioningId(), false);
                installService.executeInstall(install.installId());
            }
            InstallView current = installService.getInstall(provisioning.tenantId(),
                    install.installId());
            if (!SuiteInstallRepository.INSTALLED.equals(current.status())) {
                throw SuiteErrors.stepFailed("套件安装未完成：" + suiteCode + "，状态 "
                        + current.status() + "，原因 " + current.lastError());
            }
            installIds.add(current.installId());
        }
        return installIds;
    }

    private void fail(TenantProvisioningRepository.ProvisioningRow provisioning, String step,
                      String message, List<String> installIds) {
        String compensation = compensate(provisioning.tenantId(), installIds);
        // 计费订阅不随失败回滚：重试时按 tenant.subscription_id 回读同一订阅，避免重复计费
        String lastError = "开通失败于步骤 " + step + "：" + message + compensation;
        provisioningRepository.update(provisioning.provisioningId(),
                TenantProvisioningRepository.FAILED, step, lastError, Instant.now());
        tenantState.updateTenantStatus(provisioning.tenantId(), "PROVISION_FAILED");
        audit(provisioning.tenantId(), "TENANT_PROVISION", "FAILURE", lastError);
        log.warn("租户开通失败：tenant={}，step={}，原因={}", provisioning.tenantId(), step,
                message);
    }

    private String compensate(String tenantId, List<String> installIds) {
        // 补偿以实际实例为准：失败步骤可能在返回 installId 之前抛出，
        // 因此重新扫描该租户所有未回滚实例，避免留下半安装状态。
        List<String> candidates = new ArrayList<>(installIds);
        installService.listInstalls(tenantId, null).stream()
                .filter(view -> !SuiteInstallRepository.UNINSTALLED.equals(view.status()))
                .map(InstallView::installId)
                .filter(id -> !candidates.contains(id))
                .forEach(candidates::add);
        if (candidates.isEmpty()) {
            return "";
        }
        StringBuilder note = new StringBuilder("；已补偿回滚 ").append(candidates.size()).append(" 个套件");
        for (String installId : candidates) {
            try {
                installService.abortInstall(tenantId, installId, "租户开通失败自动回滚");
            } catch (RuntimeException ex) {
                note.append("；MANUAL_INTERVENTION ").append(installId).append(": ")
                        .append(ex.getMessage());
            }
        }
        return note.toString();
    }

    /** 开通请求快照反序列化：计费订阅步骤需要套餐/席位/试用等原始参数。 */
    private CreateTenantRequest requestOf(TenantProvisioningRepository.ProvisioningRow provisioning) {
        try {
            return SuiteJson.MAPPER.readValue(provisioning.requestJson(), CreateTenantRequest.class);
        } catch (JsonProcessingException ex) {
            throw SuiteErrors.stepFailed("开通请求快照损坏，需人工介入：" + provisioning.tenantId());
        }
    }

    private List<String> installIdsFrom(TenantProvisioningRepository.StepRow stepRow) {
        if (stepRow == null) {
            return List.of();
        }
        Map<String, Object> payload = SuiteInstallRepository.readMap(stepRow.payloadJson());
        Object ids = payload.get("installIds");
        if (ids instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(String::valueOf).toList();
        }
        return List.of();
    }

    // ---------------------------------------------------------------- 校验与视图

    private void validate(CreateTenantRequest request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        if (request.tenantCode() == null || !TENANT_CODE.matcher(request.tenantCode()).matches()) {
            throw SuiteErrors.manifestInvalid("tenantCode 必须为 4-32 位小写字母/数字/下划线/中划线");
        }
        if (request.tenantName() == null || request.tenantName().isBlank()) {
            throw SuiteErrors.manifestInvalid("tenantName 不能为空");
        }
        if (request.planCode() == null || request.planCode().isBlank()) {
            throw SuiteErrors.manifestInvalid("planCode 不能为空");
        }
        if (request.suiteCodes() == null || request.suiteCodes().isEmpty()) {
            throw SuiteErrors.manifestInvalid("suiteCodes 至少包含 1 个套件");
        }
        if (request.admin() == null || request.admin().username() == null
                || request.admin().username().isBlank()
                || request.admin().displayName() == null
                || request.admin().displayName().isBlank()) {
            throw SuiteErrors.manifestInvalid("admin.username 与 admin.displayName 不能为空");
        }
        boolean sample = Boolean.TRUE.equals(request.sampleData());
        if (sample && !Boolean.TRUE.equals(request.confirmSampleData())) {
            throw SuiteErrors.manifestInvalid("sampleData=true 时必须同时传 confirmSampleData=true");
        }
        for (String suiteCode : request.suiteCodes()) {
            SuiteDefinition definition = catalog.latest(suiteCode)
                    .orElseThrow(() -> SuiteErrors.notFound("套件不存在：" + suiteCode));
            for (String unitCode : definition.requiredUnitCodes()) {
                if (!SuiteUnits.contains(unitCode)) {
                    throw SuiteErrors.manifestInvalid("套件必选单元不在平台单元目录中：" + suiteCode
                            + " → " + unitCode);
                }
            }
        }
    }

    private ProvisioningAccepted accepted(TenantProvisioningRepository.ProvisioningRow row) {
        return new ProvisioningAccepted(row.tenantId(), row.provisioningId(),
                TenantProvisioningRepository.PROVISIONING, TenantProvisioningRepository.STEPS.size());
    }

    private ProvisioningView view(TenantProvisioningRepository.ProvisioningRow row) {
        List<ProvisioningStepView> steps = provisioningRepository.steps(row.provisioningId())
                .stream().map(step -> new ProvisioningStepView(step.stepCode(), step.status(),
                        step.attempts(), step.error(),
                        step.startedAt() == null ? null : step.startedAt().toString(),
                        step.finishedAt() == null ? null : step.finishedAt().toString()))
                .toList();
        return new ProvisioningView(row.provisioningId(), row.tenantId(), row.tenantCode(),
                row.status(), row.currentStep(), steps, row.lastError(),
                row.startedAt() == null ? null : row.startedAt().toString(),
                row.finishedAt() == null ? null : row.finishedAt().toString(), row.revision());
    }

    private void audit(String tenantId, String action, String result, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "tenant_provisioning",
                null, result, detail, null, null, Instant.now()));
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim)
                .filter(item -> !item.isEmpty()).toList();
    }

    private static String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw SuiteErrors.manifestInvalid("管理端写操作必须提供 Idempotency-Key 请求头");
        }
        String trimmed = key.trim();
        if (trimmed.length() < 8 || trimmed.length() > 80) {
            throw SuiteErrors.manifestInvalid("Idempotency-Key 长度必须为 8-80 个字符");
        }
        return trimmed;
    }
}
