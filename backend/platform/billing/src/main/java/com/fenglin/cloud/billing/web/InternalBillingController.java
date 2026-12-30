package com.fenglin.cloud.billing.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.service.BillingErrors;
import com.fenglin.cloud.billing.service.IdempotencyService;
import com.fenglin.cloud.billing.service.QuotaService;
import com.fenglin.cloud.billing.service.SubscriptionService;
import com.fenglin.cloud.billing.service.UsageService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;

/**
 * 内部计费接口（不经网关，仅集群内调用）：
 * tenant 开通/套件加购、权益快照、席位配额、用量上报。服务令牌由 fl-common ServiceAuthFilter 校验。
 */
@Tag(name = "计费 · InternalBilling")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/billing", "/api/internal/billing"})
public class InternalBillingController {

    private final SubscriptionService subscriptions;
    private final UsageService usage;
    private final IdempotencyService idempotency;
    private final QuotaService quotas;

    public InternalBillingController(SubscriptionService subscriptions, UsageService usage,
                                     IdempotencyService idempotency,
                                     QuotaService quotas) {
        this.subscriptions = subscriptions;
        this.usage = usage;
        this.idempotency = idempotency;
        this.quotas = quotas;
    }

    @PostMapping("/subscriptions")
    public ApiResponse<BillingDtos.SubscriptionView> create(
            @Valid @RequestBody BillingDtos.CreateSubscriptionRequest request,
            @RequestHeader(value = "X-FL-Idempotency-Key", required = false) String headerKey) {
        String key = headerKey;
        if (key == null || key.isBlank()) {
            key = request == null ? null : request.idempotencyKey();
        }
        if (key == null || key.isBlank()) {
            throw BillingErrors.idempotency("内部创建订阅必须提供幂等键");
        }
        String resolved = key;
        return ApiResponse.ok(idempotency.execute("internal.subscription.create", resolved, request,
                BillingDtos.SubscriptionView.class, () -> subscriptions.create(request)));
    }

    @PostMapping("/subscriptions/{subscriptionId}/items")
    public ApiResponse<BillingDtos.SubscriptionView> addItem(
            @PathVariable String subscriptionId, @Valid @RequestBody BillingDtos.ItemRequest request,
            @RequestHeader(value = "X-FL-Idempotency-Key", required = false) String key) {
        if (key == null || key.isBlank()) {
            return ApiResponse.ok(subscriptions.changeItem(subscriptionId, request));
        }
        return ApiResponse.ok(idempotency.execute("internal.subscription.item:" + subscriptionId,
                key, request, BillingDtos.SubscriptionView.class,
                () -> subscriptions.changeItem(subscriptionId, request)));
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    @PostMapping("/subscriptions/{subscriptionId}/activate")
    public ApiResponse<BillingDtos.SubscriptionView> activate(@PathVariable String subscriptionId) {
        return ApiResponse.ok(subscriptions.activate(subscriptionId, "内部开通转正"));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @GetMapping("/tenants/{tenantId}/subscription")
    public ApiResponse<BillingDtos.PlanSnapshot> snapshot(@PathVariable String tenantId) {
        return ApiResponse.ok(subscriptions.snapshot(tenantId));
    }

    /**
     * 处理席位，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 席位
     */
    @GetMapping("/tenants/{tenantId}/seat-quota")
    public ApiResponse<Map<String, Object>> seatQuota(@PathVariable String tenantId) {
        BillingDtos.PlanSnapshot snapshot = subscriptions.snapshot(tenantId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("planCode", snapshot.planCode());
        data.put("subscriptionStatus", snapshot.subscriptionStatus());
        data.put("seatQuota", snapshot.seats());
        data.put("seatPrice", snapshot.seatPrice());
        data.put("currentPeriodEnd", snapshot.currentPeriodEnd());
        return ApiResponse.ok(data);
    }

    @PostMapping("/entitlement-check")
    public ApiResponse<BillingDtos.EntitlementCheckResponse> entitlementCheck(
            @Valid @RequestBody BillingDtos.EntitlementCheckRequest request) {
        return ApiResponse.ok(subscriptions.checkUnits(request));
    }

    @PostMapping("/usage")
    public ApiResponse<BillingDtos.UsageResponse> reportUsage(
            @Valid @RequestBody BillingDtos.UsageReportRequest request) {
        return ApiResponse.ok(usage.report(request));
    }

    /**
     * 处理用量，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 用量
     */
    @GetMapping("/tenants/{tenantId}/usage")
    public ApiResponse<List<BillingDtos.UsageView>> usage(@PathVariable String tenantId) {
        return ApiResponse.ok(usage.list(tenantId));
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @GetMapping("/tenants/{tenantId}/quotas")
    public ApiResponse<BillingDtos.QuotaView> quotas(@PathVariable String tenantId) {
        return ApiResponse.ok(quotas.view(tenantId));
    }

    @PostMapping("/quotas/check")
    public ApiResponse<BillingDtos.QuotaCheckResponse> checkQuota(
            @Valid @RequestBody BillingDtos.QuotaCheckRequest request) {
        return ApiResponse.ok(quotas.check(request));
    }

    @PostMapping("/quotas/consume")
    public ApiResponse<BillingDtos.QuotaConsumeResponse> consumeQuota(
            @Valid @RequestBody BillingDtos.QuotaConsumeRequest request) {
        return ApiResponse.ok(quotas.consume(request));
    }
}
