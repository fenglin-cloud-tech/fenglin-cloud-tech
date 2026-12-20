package com.fenglin.cloud.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.TenantRepository.ProvisioningRow;
import com.fenglin.cloud.tenant.TenantRepository.StepRow;
import com.fenglin.cloud.tenant.TenantRepository.TenantRow;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 租户开通 Saga（同步执行、状态可重试）：创建租户 → 订阅绑定 → 权益快照 → 套件安装 → 激活。
 * 失败保留 provisioning 与步骤记录，管理端可重试；订阅创建使用幂等键，重试不会重复开通。
 */
@Service
public class TenantProvisioningService {

    private static final List<String> STEPS = List.of("CREATE_TENANT", "BILLING_SUBSCRIBE",
            "APPLY_ENTITLEMENTS", "INSTALL_SUITE", "ACTIVATE_TENANT");
    private static final String IDEM_SCOPE = "tenant.create";

    private final TenantRepository repository;
    private final SuiteCatalogService catalog;
    private final SuiteInstallService installService;
    private final TenantEntitlementService entitlements;
    private final BillingClient billingClient;
    private final TenantEventPublisher events;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TenantProvisioningService(TenantRepository repository, SuiteCatalogService catalog,
                                     SuiteInstallService installService,
                                     TenantEntitlementService entitlements, BillingClient billingClient,
                                     TenantEventPublisher events, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.installService = installService;
        this.entitlements = entitlements;
        this.billingClient = billingClient;
        this.events = events;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public TenantDtos.ProvisioningResponse create(TenantDtos.CreateTenantRequest request,
                                                  String idempotencyKey) {
        validate(request, idempotencyKey);
        String hash = sha(json(request));
        TenantRepository.IdemRecord existing = repository.findIdempotency(IDEM_SCOPE,
                idempotencyKey).orElse(null);
        if (existing != null) {
            if (!existing.requestHash().equals(hash)) {
                throw TenantErrors.idempotency("幂等键冲突：同键不同请求");
            }
            if (existing.responseJson() != null) {
                try {
                    return objectMapper.readValue(existing.responseJson(),
                            TenantDtos.ProvisioningResponse.class);
                } catch (Exception ignored) {
                    // 响应快照损坏时继续按原请求重建
                }
            }
        }
        if (repository.findTenantByCode(request.tenantCode()).isPresent()) {
            throw TenantErrors.duplicateTenant("租户编码已存在：" + request.tenantCode());
        }
        Instant now = Instant.now(clock);
        String tenantId = "tnt_" + request.tenantCode();
        if (tenantId.length() > 32) {
            tenantId = tenantId.substring(0, 32);
        }
        repository.insertTenant(tenantId, request.tenantCode(), request.tenantName(),
                request.isolationLevel() == null ? 0 : request.isolationLevel(),
                request.planCode(), request.seatQuota() == null ? 0 : request.seatQuota(),
                request.industryCode() == null ? "GENERAL" : request.industryCode(), now);
        String provisioningId = "prv_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        repository.insertProvisioning(provisioningId, tenantId, json(request), idempotencyKey,
                hash, now);
        for (String step : STEPS) {
            repository.insertProvisioningStep(provisioningId, step,
                    "CREATE_TENANT".equals(step) ? "DONE" : "PENDING", now);
        }
        executeSaga(tenantId, provisioningId, request);
        TenantDtos.ProvisioningResponse response = new TenantDtos.ProvisioningResponse(tenantId,
                provisioningId, provisioningStatus(provisioningId), STEPS.size());
        repository.insertIdempotency(IDEM_SCOPE, idempotencyKey, hash, json(response),
                Instant.now(clock));
        return response;
    }

    @Transactional
    public TenantDtos.ProvisioningView retry(String tenantId) {
        ProvisioningRow provisioning = repository.findProvisioningByTenant(tenantId)
                .orElseThrow(() -> TenantErrors.notFound("开通实例不存在：" + tenantId));
        if (!"PROVISION_FAILED".equals(provisioning.status())
                && !"FAILED".equals(provisioning.status())) {
            throw TenantErrors.state("仅失败的开通可重试，当前：" + provisioning.status());
        }
        TenantDtos.CreateTenantRequest request;
        try {
            request = objectMapper.readValue(provisioning.requestJson(),
                    TenantDtos.CreateTenantRequest.class);
        } catch (Exception ex) {
            throw new ApiException("FL110205", "开通请求快照损坏，需人工介入", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        for (String step : STEPS) {
            repository.resetProvisioningStep(provisioning.provisioningId(), step);
        }
        repository.updateProvisioning(provisioning.provisioningId(), "RUNNING", "BILLING_SUBSCRIBE",
                null, null);
        repository.updateTenantStatus(tenantId, "PROVISIONING", Instant.now(clock));
        executeSaga(tenantId, provisioning.provisioningId(), request);
        return view(tenantId);
    }

    public TenantDtos.ProvisioningView view(String tenantId) {
        ProvisioningRow provisioning = repository.findProvisioningByTenant(tenantId)
                .orElseThrow(() -> TenantErrors.notFound("开通实例不存在：" + tenantId));
        List<TenantDtos.StepView> steps = new ArrayList<>();
        Map<String, StepRow> byCode = new LinkedHashMap<>();
        repository.provisioningSteps(provisioning.provisioningId())
                .forEach(step -> byCode.put(step.stepCode(), step));
        for (String code : STEPS) {
            StepRow step = byCode.get(code);
            if (step != null) {
                steps.add(new TenantDtos.StepView(step.stepCode(), step.status(), step.attempts(),
                        step.error(), iso(step.startedAt()), iso(step.finishedAt())));
            }
        }
        return new TenantDtos.ProvisioningView(tenantId, provisioning.provisioningId(),
                provisioning.status(), provisioning.currentStep(), steps, provisioning.lastError(),
                iso(provisioning.startedAt()), iso(provisioning.finishedAt()));
    }

    private void executeSaga(String tenantId, String provisioningId,
                             TenantDtos.CreateTenantRequest request) {
        Instant now = Instant.now(clock);
        try {
            String step = "BILLING_SUBSCRIBE";
            TenantRow tenant = repository.findTenantById(tenantId).orElseThrow();
            List<String> requiredUnits = new ArrayList<>(new LinkedHashSet<>(requiredUnits(request)));
            String suiteMode = request.trialDays() != null && request.trialDays() > 0
                    ? "TRIAL" : "PRODUCTION";
            BillingClient.SubscriptionSnapshot snapshot;
            if (tenant.subscriptionId() != null && !tenant.subscriptionId().isBlank()) {
                snapshot = billingClient.snapshot(tenantId);
            } else {
                try {
                    snapshot = billingClient.createSubscription(
                            new BillingClient.CreateSubscriptionRequest(tenantId, request.planCode(),
                                    request.planVersion(), request.trialDays(), request.seatQuota(),
                                    request.suiteCodes(), requiredUnits,
                                    "tenant:" + request.tenantCode(), "SALES"));
                } catch (ApiException ex) {
                    // 上次开通已在计费侧成功但本地未落订阅号：按幂等语义回读，避免重试卡死
                    if (!"FL120201".equals(ex.getCode())) {
                        throw ex;
                    }
                    snapshot = billingClient.snapshot(tenantId);
                }
            }
            repository.updateTenantSubscription(tenantId, snapshot.subscriptionId(),
                    snapshot.planCode(), snapshot.seats(), parseInstant(snapshot.trialEndAt()),
                    parseInstant(snapshot.currentPeriodEnd()), Instant.now(clock));
            repository.updateProvisioningStep(provisioningId, step, "DONE", null, Instant.now(clock));
            repository.updateProvisioning(provisioningId, "RUNNING", "APPLY_ENTITLEMENTS", null, null);

            step = "APPLY_ENTITLEMENTS";
            entitlements.recompute(tenantId);
            repository.updateProvisioningStep(provisioningId, step, "DONE", null, Instant.now(clock));
            repository.updateProvisioning(provisioningId, "RUNNING", "INSTALL_SUITE", null, null);

            step = "INSTALL_SUITE";
            List<String> suiteCodes = request.suiteCodes() == null ? List.of() : request.suiteCodes();
            for (String suiteCode : suiteCodes) {
                installService.install(tenantId, new TenantDtos.SuiteInstallRequest(suiteCode, null,
                                suiteMode, false, false, "INCLUDED", null),
                        "provision:" + request.tenantCode() + ":" + suiteCode);
            }
            repository.updateProvisioningStep(provisioningId, step, "DONE",
                    "{\"suites\":" + suiteCodes.size() + "}", Instant.now(clock));
            repository.updateProvisioning(provisioningId, "RUNNING", "ACTIVATE_TENANT", null, null);

            step = "ACTIVATE_TENANT";
            repository.updateTenantStatus(tenantId, "ACTIVE", Instant.now(clock));
            repository.updateProvisioningStep(provisioningId, step, "DONE", null, Instant.now(clock));
            repository.updateProvisioning(provisioningId, "PROVISIONED", "ACTIVATE_TENANT", null,
                    Instant.now(clock));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("provisioningId", provisioningId);
            payload.put("planCode", request.planCode());
            payload.put("suites", suiteCodes);
            payload.put("seats", repository.findTenantById(tenantId).map(TenantRow::seatQuota).orElse(0));
            events.publish("fl.tenant.provisioned", tenantId, payload);
        } catch (RuntimeException ex) {
            String failedStep = repository.findProvisioningByTenant(tenantId)
                    .map(ProvisioningRow::currentStep).orElse("BILLING_SUBSCRIBE");
            repository.updateProvisioningStep(provisioningId, failedStep, "FAILED",
                    ex.getMessage(), Instant.now(clock));
            repository.updateProvisioning(provisioningId, "PROVISION_FAILED", failedStep,
                    ex.getMessage(), Instant.now(clock));
            repository.updateTenantStatus(tenantId, "PROVISION_FAILED", Instant.now(clock));
        }
    }

    private List<String> requiredUnits(TenantDtos.CreateTenantRequest request) {
        List<String> units = new ArrayList<>();
        if (request.suiteCodes() != null) {
            for (String suiteCode : request.suiteCodes()) {
                units.addAll(catalog.requiredUnits(suiteCode, null));
            }
        }
        return units;
    }

    private String provisioningStatus(String provisioningId) {
        return repository.findProvisioning(provisioningId)
                .map(ProvisioningRow::status).orElse("RUNNING");
    }

    private void validate(TenantDtos.CreateTenantRequest request, String idempotencyKey) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        if (request.tenantCode() == null || !request.tenantCode().matches("[a-z0-9_-]{4,32}")) {
            throw ApiException.badRequest("tenantCode 必须为 4–32 位小写字母/数字/下划线/中划线");
        }
        if (request.tenantName() == null || request.tenantName().isBlank()) {
            throw ApiException.badRequest("tenantName 必填");
        }
        if (request.planCode() == null || request.planCode().isBlank()) {
            throw ApiException.badRequest("planCode 必填");
        }
        if (request.suiteCodes() == null || request.suiteCodes().isEmpty()) {
            throw ApiException.badRequest("suiteCodes 至少 1 个");
        }
        if (request.trialDays() != null && (request.trialDays() < 0 || request.trialDays() > 30)) {
            throw ApiException.badRequest("trialDays 必须在 0–30 之间");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw TenantErrors.idempotency("缺少 Idempotency-Key");
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("请求序列化失败", ex);
        }
    }

    private static String sha(String value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(
                    digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Instant parseInstant(String value) {
        try {
            return value == null || value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
