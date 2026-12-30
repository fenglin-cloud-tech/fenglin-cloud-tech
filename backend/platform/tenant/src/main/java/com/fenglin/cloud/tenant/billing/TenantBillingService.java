package com.fenglin.cloud.tenant.billing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.event.TenantEventPublisher;
import com.fenglin.cloud.tenant.suite.SuiteCatalog;
import com.fenglin.cloud.tenant.suite.SuiteDtos.CreateTenantRequest;
import com.fenglin.cloud.tenant.suite.SuiteInstallService;
import com.fenglin.cloud.tenant.suite.TenantStateRepository;

/**
 * 计费 ↔ 租户权益衔接（P6 合并）：计费是订阅事实源，租户中台是权益快照事实源。
 *
 * <p>职责：开通时按套餐建立订阅、把订阅快照（订阅号/套餐/席位/周期）回写 {@code tenant}，
 * 再触发套件引擎重算权益快照并发布 {@code fl.tenant.entitlement.changed.v1}，
 * 供网关按 {@code X-FL-Entitlement-Version} 失效缓存。套件安装本身仍由 P5 套件引擎负责。</p>
 */
@Service
public class TenantBillingService {

    private static final Logger log = LoggerFactory.getLogger(TenantBillingService.class);

    static final String TOPIC_ENTITLEMENT_CHANGED = "fl.tenant.entitlement.changed";

    private final BillingClient billingClient;
    private final TenantStateRepository tenantState;
    private final SuiteInstallService installService;
    private final SuiteCatalog catalog;
    private final TenantEventPublisher events;

    public TenantBillingService(BillingClient billingClient, TenantStateRepository tenantState,
                                SuiteInstallService installService, SuiteCatalog catalog,
                                TenantEventPublisher events) {
        this.billingClient = billingClient;
        this.tenantState = tenantState;
        this.installService = installService;
        this.catalog = catalog;
        this.events = events;
    }

    /**
     * 开通步骤「计费订阅」：已有订阅号时直接回读快照（重试不重复开通），
     * 否则按套餐创建；计费侧已存在（FL120201）同样回读，保证 Saga 可重试。
     */
    public BillingClient.SubscriptionSnapshot ensureSubscription(String tenantId,
                                                                 CreateTenantRequest request) {
        var tenant = tenantState.findTenant(tenantId)
                .orElseThrow(() -> ApiException.badRequest("租户不存在：" + tenantId));
        if (tenant.subscriptionId() != null && !tenant.subscriptionId().isBlank()) {
            return billingClient.snapshot(tenantId);
        }
        List<String> suiteCodes = request.suiteCodes() == null ? List.of() : request.suiteCodes();
        String mode = request.trialDays() != null && request.trialDays() > 0
                ? "TRIAL" : "PRODUCTION";
        BillingClient.CreateSubscriptionRequest createRequest =
                new BillingClient.CreateSubscriptionRequest(tenantId, request.planCode(),
                        request.planVersion(), request.trialDays(), request.seatQuota(), suiteCodes,
                        requiredUnits(suiteCodes), "tenant:" + request.tenantCode(), "SALES");
        try {
            return billingClient.createSubscription(createRequest);
        } catch (ApiException ex) {
            if (!"FL120201".equals(ex.getCode())) {
                throw ex;
            }
            // 计费侧已建但本地未落订阅号（上次 Saga 中断）：按幂等语义回读
            return billingClient.snapshot(tenantId);
        }
    }

    /** 订阅快照回写租户行：套餐/席位/周期以计费为准。 */
    public void applySnapshot(String tenantId, BillingClient.SubscriptionSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        var tenant = tenantState.findTenant(tenantId).orElse(null);
        int seats = snapshot.seats() > 0 ? snapshot.seats()
                : tenant == null ? 0 : tenant.seatQuota();
        String planCode = snapshot.planCode() == null || snapshot.planCode().isBlank()
                ? tenant == null ? null : tenant.planCode() : snapshot.planCode();
        tenantState.updateTenantSubscription(tenantId, snapshot.subscriptionId(), planCode, seats,
                parseInstant(snapshot.trialEndAt()), parseInstant(snapshot.currentPeriodEnd()));
    }

    /**
     * 重算权益快照：可传入已取到的订阅快照，避免重复调用计费；
     * 返回新的权益版本号，版本单调递增供网关判定缓存失效。
     */
    public int recompute(String tenantId, BillingClient.SubscriptionSnapshot snapshot) {
        BillingClient.SubscriptionSnapshot effective = snapshot;
        var tenant = tenantState.findTenant(tenantId).orElse(null);
        if (effective == null && tenant != null && tenant.subscriptionId() != null) {
            try {
                effective = billingClient.snapshot(tenantId);
            } catch (ApiException ex) {
                // 计费不可用不阻断权益重算：用租户行既有套餐/席位兜底
                log.warn("权益重算读取计费快照失败 tenantId={}：{}", tenantId, ex.getMessage());
            }
        }
        applySnapshot(tenantId, effective);
        int version = installService.recomputeEntitlements(tenantId);
        publishChanged(tenantId, version, tenant == null ? null : tenant.planCode(), effective);
        return version;
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int recompute(String tenantId) {
        return recompute(tenantId, null);
    }

    /**
     * 订阅事件驱动：状态映射到租户状态（停用/冻结/恢复），并重算权益。
     *
     * @return 是否处理了已知租户
     */
    public boolean applySubscriptionChanged(String tenantId, String subscriptionId,
                                            String planCode, Integer seats, String status,
                                            String currentPeriodEnd) {
        var tenant = tenantState.findTenant(tenantId).orElse(null);
        if (tenant == null) {
            return false;
        }
        String targetStatus = mapTenantStatus(status);
        // 开通中的租户状态由开通 Saga 负责，事件只回写订阅字段，避免抢跑覆盖
        if (targetStatus != null && !"PROVISIONING".equals(tenant.status())
                && !"PROVISION_FAILED".equals(tenant.status())) {
            tenantState.updateTenantStatus(tenantId, targetStatus);
        }
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            String resolvedPlan = planCode == null || planCode.isBlank()
                    ? tenant.planCode() : planCode;
            tenantState.updateTenantSubscription(tenantId, subscriptionId, resolvedPlan,
                    seats == null || seats <= 0 ? tenant.seatQuota() : seats,
                    tenant.trialExpireAt(), parseInstant(currentPeriodEnd));
        }
        recompute(tenantId);
        return true;
    }

    private void publishChanged(String tenantId, int version, String planCode,
                                BillingClient.SubscriptionSnapshot snapshot) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("version", version);
        payload.put("planCode", snapshot == null || snapshot.planCode() == null
                ? planCode : snapshot.planCode());
        payload.put("subscriptionStatus", snapshot == null ? null : snapshot.status());
        payload.put("seatQuota", snapshot == null ? null : snapshot.seats());
        try {
            events.publish(TOPIC_ENTITLEMENT_CHANGED, tenantId, payload);
        } catch (RuntimeException ex) {
            log.warn("权益变更事件发布失败 tenantId={}：{}", tenantId, ex.getMessage());
        }
    }

    private List<String> requiredUnits(List<String> suiteCodes) {
        Set<String> units = new LinkedHashSet<>();
        for (String suiteCode : suiteCodes) {
            catalog.latest(suiteCode).ifPresent(definition ->
                    units.addAll(definition.requiredUnitCodes()));
        }
        return new ArrayList<>(units);
    }

    private static String mapTenantStatus(String subscriptionStatus) {
        if (subscriptionStatus == null || subscriptionStatus.isBlank()) {
            return null;
        }
        return switch (subscriptionStatus) {
            case "TRIAL", "ACTIVE", "PAST_DUE" -> "ACTIVE";
            case "SUSPENDED" -> "SUSPENDED";
            case "EXPIRED", "TERMINATED" -> "FROZEN";
            // CANCELLED：保留期内仍可用，到期后由 EXPIRED 事件冻结
            default -> null;
        };
    }

    private static Instant parseInstant(String value) {
        try {
            return value == null || value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
