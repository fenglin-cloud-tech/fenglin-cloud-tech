package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.TenantRepository.InstallRow;
import com.fenglin.cloud.tenant.TenantRepository.SuiteUnitRow;
import com.fenglin.cloud.tenant.TenantRepository.TenantRow;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 套件安装/升级/卸载：安装前校验订阅是否包含必选单元（或允许加购），
 * 安装产物写 tenant_unit_subscription，并触发权益重算。
 */
@Service
public class SuiteInstallService {

    private static final Set<String> INSTALLABLE_TENANT_STATUS =
            Set.of("PROVISIONING", "ACTIVE", "SUSPENDED");
    private static final List<String> STEPS = List.of("VALIDATE", "BILLING_ADDON",
            "MATERIALIZE_APPS", "APPLY_ENTITLEMENTS");

    private final TenantRepository repository;
    private final SuiteCatalogService catalog;
    private final BillingClient billingClient;
    private final TenantEntitlementService entitlements;
    private final TenantEventPublisher events;
    private final Clock clock;

    public SuiteInstallService(TenantRepository repository, SuiteCatalogService catalog,
                               BillingClient billingClient, TenantEntitlementService entitlements,
                               TenantEventPublisher events, Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.billingClient = billingClient;
        this.entitlements = entitlements;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public TenantDtos.InstallResponse install(String tenantId, TenantDtos.SuiteInstallRequest request,
                                              String idempotencyKey) {
        if (request == null || request.suiteCode() == null) {
            throw ApiException.badRequest("suiteCode 必填");
        }
        TenantRow tenant = requireTenant(tenantId);
        if (!INSTALLABLE_TENANT_STATUS.contains(tenant.status())) {
            throw TenantErrors.tenantStatus("租户状态不允许安装套件：" + tenant.status());
        }
        TenantRepository.SuiteVersionRow version = catalog.requirePublished(request.suiteCode(),
                request.version());
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            InstallRow existing = repository.findInstallByKey(tenantId, idempotencyKey).orElse(null);
            if (existing != null) {
                return view(existing.installId());
            }
        }
        String mode = request.mode() == null ? "PRODUCTION" : request.mode();
        if (Boolean.TRUE.equals(request.sampleData())
                && !Boolean.TRUE.equals(request.confirmSampleData())) {
            throw ApiException.unprocessable("写入示例数据需 confirmSampleData=true");
        }
        List<String> required = catalog.requiredUnits(request.suiteCode(), version.version());
        List<String> missing = missingUnits(tenantId, required);
        String billingMode = request.billingMode() == null ? "INCLUDED" : request.billingMode();
        if (!missing.isEmpty() && "ADDON".equals(billingMode)) {
            if (tenant.subscriptionId() == null) {
                throw TenantErrors.unitMissing("租户无有效订阅，需加购单元：" + missing);
            }
            for (String unit : missing) {
                billingClient.addUnit(tenant.subscriptionId(), unit,
                        "suite-addon:" + tenantId + ":" + request.suiteCode() + ":" + unit);
            }
            missing = missingUnits(tenantId, required);
        }
        if (!missing.isEmpty()) {
            throw TenantErrors.unitMissing("套餐未覆盖套件必选单元：" + String.join(",", missing));
        }

        Instant now = Instant.now(clock);
        String installId = "ins_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        repository.insertInstall(installId, tenantId, request.suiteCode(), version.version(),
                "INSTALLING", mode, "VALIDATE", idempotencyKey,
                sha(idempotencyKey, request.suiteCode(), version.version()),
                request.options() == null ? null : request.options().toString(),
                com.fenglin.cloud.common.tenant.TenantContext.userId(), now);
        for (String step : STEPS) {
            repository.insertInstallStep(installId, step, now);
        }
        repository.updateInstallStep(installId, "VALIDATE", "DONE",
                "{\"requiredUnits\":" + required + "}", null, now);
        repository.updateInstallStep(installId, "BILLING_ADDON",
                "ADDON".equals(billingMode) ? "DONE" : "SKIPPED",
                "{\"billingMode\":\"" + billingMode + "\"}", null, now);
        try {
            for (SuiteUnitRow unit : catalog.units(request.suiteCode(), version.version())) {
                if (unit.defaultEnabled()) {
                    repository.upsertUnitSubscription(tenantId, unit.unitCode(), "SUITE",
                            request.suiteCode(), unit.appIds(), version.version(), "SUBSCRIBED", now);
                }
            }
            // 工作台应用物化由 fl-workbench materialize 内部接口完成（本期按权益过滤入口，物化留桩）
            repository.updateInstallStep(installId, "MATERIALIZE_APPS", "DONE",
                    "{\"units\":" + catalog.units(request.suiteCode(), version.version()).size() + "}",
                    null, now);
            entitlements.recompute(tenantId);
            repository.updateInstallStep(installId, "APPLY_ENTITLEMENTS", "DONE", null, null, now);
            repository.updateInstall(installId, "INSTALLED", "APPLY_ENTITLEMENTS", null, null, now);
        } catch (RuntimeException ex) {
            repository.updateInstall(installId, "FAILED", "APPLY_ENTITLEMENTS", ex.getMessage(), null, now);
            repository.updateInstallStep(installId, "APPLY_ENTITLEMENTS", "FAILED", null,
                    ex.getMessage(), now);
            throw ex;
        }
        publish(tenantId, installId, request.suiteCode(), version.version(), "INSTALLED");
        return view(installId);
    }

    @Transactional
    public TenantDtos.InstallResponse upgrade(String tenantId, String installId, String version) {
        InstallRow install = requireInstall(tenantId, installId);
        if (!"INSTALLED".equals(install.status())) {
            throw TenantErrors.state("安装实例状态不允许升级：" + install.status());
        }
        TenantRepository.SuiteVersionRow target = catalog.requirePublished(install.suiteCode(), version);
        List<String> required = catalog.requiredUnits(install.suiteCode(), target.version());
        List<String> missing = missingUnits(tenantId, required);
        if (!missing.isEmpty()) {
            throw TenantErrors.unitMissing("套餐未覆盖升级后必选单元：" + String.join(",", missing));
        }
        Instant now = Instant.now(clock);
        repository.insertInstallStep(installId, "UPGRADE_VALIDATE", now);
        repository.updateInstallStep(installId, "UPGRADE_VALIDATE", "DONE",
                "{\"version\":\"" + target.version() + "\"}", null, now);
        for (SuiteUnitRow unit : catalog.units(install.suiteCode(), target.version())) {
            if (unit.defaultEnabled()) {
                repository.upsertUnitSubscription(tenantId, unit.unitCode(), "SUITE",
                        install.suiteCode(), unit.appIds(), target.version(), "SUBSCRIBED", now);
            }
        }
        entitlements.recompute(tenantId);
        repository.insertInstallStep(installId, "UPGRADE_APPLY", now);
        repository.updateInstallStep(installId, "UPGRADE_APPLY", "DONE", null, null, now);
        repository.updateInstall(installId, "INSTALLED", "UPGRADE_APPLY", null, target.version(), now);
        publish(tenantId, installId, install.suiteCode(), target.version(), "UPGRADED");
        return view(installId);
    }

    @Transactional
    public TenantDtos.InstallResponse uninstall(String tenantId, String installId) {
        InstallRow install = requireInstall(tenantId, installId);
        if (!"INSTALLED".equals(install.status())) {
            throw TenantErrors.state("安装实例状态不允许卸载：" + install.status());
        }
        Instant now = Instant.now(clock);
        repository.updateInstall(installId, "UNINSTALLING", "UNINSTALL", null, null, now);
        repository.disableSuiteUnits(tenantId, install.suiteCode(), now);
        entitlements.recompute(tenantId);
        repository.updateInstall(installId, "UNINSTALLED", "UNINSTALL", null, null, now);
        publish(tenantId, installId, install.suiteCode(), install.suiteVersion(), "UNINSTALLED");
        return view(installId);
    }

    public TenantDtos.InstallResponse get(String tenantId, String installId) {
        requireInstall(tenantId, installId);
        return view(installId);
    }

    @Transactional
    public TenantDtos.InstallResponse retry(String tenantId, String installId) {
        InstallRow install = requireInstall(tenantId, installId);
        if (!"FAILED".equals(install.status())) {
            throw TenantErrors.state("仅失败的安装可重试：" + install.status());
        }
        return install(tenantId, new TenantDtos.SuiteInstallRequest(install.suiteCode(),
                        install.suiteVersion(), install.mode(), false, false, "INCLUDED", null),
                "retry:" + installId + ":" + System.currentTimeMillis());
    }

    public List<TenantDtos.InstallResponse> list(String tenantId) {
        return repository.listInstalls(tenantId).stream()
                .map(row -> view(row.installId())).toList();
    }

    public TenantDtos.InstallResponse view(String installId) {
        InstallRow install = repository.findInstall(installId)
                .orElseThrow(() -> TenantErrors.notFound("安装实例不存在：" + installId));
        List<TenantDtos.StepView> steps = repository.installSteps(installId).stream()
                .map(step -> new TenantDtos.StepView(step.stepCode(), step.status(), step.attempts(),
                        step.error(), iso(step.startedAt()), iso(step.finishedAt())))
                .toList();
        List<String> units = catalog.units(install.suiteCode(), install.suiteVersion()).stream()
                .map(SuiteUnitRow::unitCode).toList();
        return new TenantDtos.InstallResponse(install.installId(), install.tenantId(),
                install.suiteCode(), install.suiteVersion(), install.status(),
                install.currentStep(), steps, units, install.lastError());
    }

    public boolean hasRequiredUnits(String tenantId, List<String> units) {
        return missingUnits(tenantId, units).isEmpty();
    }

    private List<String> missingUnits(String tenantId, List<String> required) {
        if (required.isEmpty()) {
            return List.of();
        }
        TenantRow tenant = requireTenant(tenantId);
        if (tenant.subscriptionId() == null) {
            throw TenantErrors.unitMissing("租户无有效订阅，不能安装套件");
        }
        return billingClient.missingUnits(tenantId, required);
    }

    private TenantRow requireTenant(String tenantId) {
        return repository.findTenantById(tenantId)
                .orElseThrow(() -> TenantErrors.notFound("租户不存在：" + tenantId));
    }

    private InstallRow requireInstall(String tenantId, String installId) {
        InstallRow install = repository.findInstall(installId)
                .orElseThrow(() -> TenantErrors.notFound("安装实例不存在：" + installId));
        if (!tenantId.equals(install.tenantId())) {
            throw TenantErrors.notFound("安装实例不存在：" + installId);
        }
        return install;
    }

    private void publish(String tenantId, String installId, String suiteCode, String version,
                         String status) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("installId", installId);
        payload.put("suiteCode", suiteCode);
        payload.put("suiteVersion", version);
        payload.put("status", status);
        events.publish("fl.tenant.suite.install.changed", tenantId, payload);
    }

    private static String sha(String... values) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            String joined = String.join(":", values);
            return java.util.HexFormat.of().formatHex(
                    digest.digest(joined.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            return "";
        }
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
