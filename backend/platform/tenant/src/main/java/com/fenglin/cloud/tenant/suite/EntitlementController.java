package com.fenglin.cloud.tenant.suite;

import java.time.Instant;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.tenant.billing.BillingClient;
import com.fenglin.cloud.tenant.service.IamSeatClient;
import com.fenglin.cloud.tenant.suite.SuiteDtos.EntitlementView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.FeatureFlagUpdate;
import com.fenglin.cloud.tenant.suite.SuiteDtos.FeatureFlagUpdateResult;

/**
 * 权益快照与功能开关（设计 04 §2.1.4）。
 *
 * <p>{@code /api/internal/tenant/**} 供网关/IAM/工作台读取快照，服务令牌保护；
 * 用户端只读接口返回当前租户的 unit/features/routes。</p>
 */
@Tag(name = "租户 · Entitlement")
@RestController
public class EntitlementController {

    private final SuiteInstallService installService;
    private final TenantStateRepository tenantState;
    private final AuditClient auditClient;
    private final IamSeatClient iamSeatClient;
    private final BillingClient billingClient;

    public EntitlementController(SuiteInstallService installService,
                                 TenantStateRepository tenantState,
                                 AuditClient auditClient,
                                 IamSeatClient iamSeatClient,
                                 BillingClient billingClient) {
        this.installService = installService;
        this.tenantState = tenantState;
        this.auditClient = auditClient;
        this.iamSeatClient = iamSeatClient;
        this.billingClient = billingClient;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @GetMapping({"/api/v1/tenants/current/entitlements", "/api/tenants/current/entitlements"})
    @RequirePermission({"workbench:read"})
    public ApiResponse<EntitlementView> current() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return ApiResponse.ok(withSeatUsage(installService.entitlementView(tenantId)));
    }

    /**
     * 处理管理端视图，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 管理端视图
     */
    @GetMapping({"/api/v1/admin/tenants/{tenantId}/entitlements", "/api/admin/tenants/{tenantId}/entitlements"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<EntitlementView> adminView(@PathVariable String tenantId) {
        return ApiResponse.ok(withSeatUsage(installService.entitlementView(tenantId)));
    }

    /**
     * 展示侧补齐 {@code seatUsed}（IAM 席位用量）。内部快照接口不调用 IAM，
     * 避免网关热路径上多一次远程调用。
     */
    private EntitlementView withSeatUsage(EntitlementView view) {
        int used = iamSeatClient.activeSeats(view.tenantId()).orElse(view.seatUsed());
        return new EntitlementView(view.tenantId(), view.version(), view.tenantStatus(),
                view.planCode(), view.subscriptionStatus(), view.seatQuota(), used, view.units(),
                view.features(), view.routes(), view.expireAt(), view.dataMode());
    }

    /**
     * 处理内部，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 内部
     */
    @InternalEndpoint
    @GetMapping({"/api/v1/internal/tenant/entitlements", "/api/internal/tenant/entitlements"})
    public ApiResponse<SuiteDtos.InternalEntitlementView> internal(@RequestParam String tenantId) {
        EntitlementView view = installService.entitlementView(tenantId);
        Map<String, String> quotas;
        try {
            Map<String, String> loaded = billingClient.quotas(tenantId);
            quotas = loaded == null ? Map.of() : loaded;
        } catch (RuntimeException ex) {
            // 计费暂不可用时网关回退默认定价限流，不阻断业务请求
            quotas = Map.of();
        }
        return ApiResponse.ok(new SuiteDtos.InternalEntitlementView(view.tenantId(),
                view.version(), view.tenantStatus(), view.planCode(), view.subscriptionStatus(),
                view.seatQuota(), view.seatUsed(), view.units(), view.features(), view.routes(),
                view.expireAt(), view.dataMode(), quotas));
    }

    /**
     * 处理内部，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 内部
     */
    @InternalEndpoint
    @GetMapping({"/api/v1/internal/tenant/entitlement-version", "/api/internal/tenant/entitlement-version"})
    public ApiResponse<Map<String, Object>> internalVersion(@RequestParam String tenantId) {
        var tenant = tenantState.findTenant(tenantId)
                .orElseThrow(() -> SuiteErrors.notFound("租户不存在：" + tenantId));
        return ApiResponse.ok(Map.of("tenantId", tenantId, "version",
                tenant.entitlementVersion(), "status", tenant.status()));
    }

    @PutMapping({
            "/api/v1/admin/tenants/{tenantId}/feature-flags/{flagKey}",
            "/api/admin/tenants/{tenantId}/feature-flags/{flagKey}"})
    @RequirePermission({"admin.tenant.write"})
    public ApiResponse<FeatureFlagUpdateResult> updateFlag(
            @PathVariable String tenantId,
            @PathVariable String flagKey,
            @Valid @RequestBody FeatureFlagUpdate request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        tenantState.putFeatureFlag(tenantId, flagKey, request.enabled(), "MANUAL", null,
                TenantContext.userId());
        int version = installService.recomputeEntitlements(tenantId);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "TENANT_FEATURE_FLAG_UPDATE",
                "tenant_feature_flag", flagKey, "SUCCESS",
                "手工覆盖功能开关 " + flagKey + "=" + request.enabled()
                        + (request.reason() == null ? "" : "，原因：" + request.reason()),
                null, null, Instant.now()));
        return ApiResponse.ok(new FeatureFlagUpdateResult(tenantId, flagKey, request.enabled(),
                version));
    }
}
