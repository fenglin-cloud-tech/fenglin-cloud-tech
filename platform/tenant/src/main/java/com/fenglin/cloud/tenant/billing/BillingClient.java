package com.fenglin.cloud.tenant.billing;

import java.util.List;

/**
 * 计费服务内部客户端契约（POST /api/internal/billing/**）。
 * 生产实现走 HTTP；测试与私有化可替换实现。
 */
public interface BillingClient {

    record CreateSubscriptionRequest(String tenantId, String planCode, Integer planVersion,
                                     Integer trialDays, Integer seats, List<String> suites,
                                     List<String> requiredUnits, String idempotencyKey,
                                     String source) {
    }

    record SubscriptionSnapshot(String tenantId, String subscriptionId, String planCode,
                                int planVersion, String status, int seats, String seatPrice,
                                List<String> units, java.util.Map<String, String> features,
                                java.util.Map<String, String> quotas, String currentPeriodStart,
                                String currentPeriodEnd, String trialEndAt) {
    }

    SubscriptionSnapshot createSubscription(CreateSubscriptionRequest request);

    SubscriptionSnapshot snapshot(String tenantId);

    /** 套餐配额（apiQps/storageGb/exportRows/eventPushes），供网关 QPS 与业务配额校验。 */
    java.util.Map<String, String> quotas(String tenantId);

    List<String> missingUnits(String tenantId, List<String> requiredUnits);

    void addUnit(String subscriptionId, String unitCode, String idempotencyKey);
}
