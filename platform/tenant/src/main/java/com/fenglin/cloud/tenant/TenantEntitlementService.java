package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.TenantRepository.EntitlementRow;
import com.fenglin.cloud.tenant.TenantRepository.TenantRow;
import com.fenglin.cloud.tenant.billing.BillingClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 权益快照：从 billing 订阅 + 单元订阅聚合，写入 tenant_entitlement，
 * 单调递增 tenant.entitlement_version，并发布 fl.tenant.entitlement.changed.v1。
 */
@Service
public class TenantEntitlementService {

    static final String TOPIC_ENTITLEMENT_CHANGED = "fl.tenant.entitlement.changed";

    private final TenantRepository repository;
    private final BillingClient billingClient;
    private final IamSeatClient iamSeatClient;
    private final TenantEventPublisher events;
    private final Clock clock;

    public TenantEntitlementService(TenantRepository repository, BillingClient billingClient,
                                    IamSeatClient iamSeatClient, TenantEventPublisher events,
                                    Clock clock) {
        this.repository = repository;
        this.billingClient = billingClient;
        this.iamSeatClient = iamSeatClient;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public TenantDtos.EntitlementView recompute(String tenantId) {
        TenantRow tenant = repository.findTenantById(tenantId)
                .orElseThrow(() -> TenantErrors.notFound("租户不存在：" + tenantId));
        BillingClient.SubscriptionSnapshot snapshot = null;
        if (tenant.subscriptionId() != null && !tenant.subscriptionId().isBlank()) {
            try {
                snapshot = billingClient.snapshot(tenantId);
            } catch (ApiException ex) {
                if (!"FL120501".equals(ex.getCode())) {
                    throw ex;
                }
            }
        }
        Set<String> units = new LinkedHashSet<>();
        Map<String, Boolean> features = new LinkedHashMap<>();
        String planCode = tenant.planCode();
        String subscriptionStatus = "NONE";
        int seatQuota = tenant.seatQuota();
        String periodEnd = null;
        if (snapshot != null) {
            units.addAll(snapshot.units());
            snapshot.features().forEach((key, value) ->
                    features.put(key, Boolean.parseBoolean(value)));
            planCode = snapshot.planCode();
            subscriptionStatus = snapshot.status();
            seatQuota = snapshot.seats();
            periodEnd = snapshot.currentPeriodEnd();
        }
        repository.subscribedUnits(tenantId)
                .forEach(unit -> units.add(unit.unitCode()));
        repository.featureFlags(tenantId)
                .forEach(flag -> features.put(flag.flagKey(), flag.enabled()));

        Map<String, String> desired = new LinkedHashMap<>();
        desired.put("plan.code", quote(planCode));
        desired.put("subscription.status", quote(subscriptionStatus));
        desired.put("seat.quota", Integer.toString(seatQuota));
        if (periodEnd != null) {
            desired.put("subscription.period_end", quote(periodEnd));
        }
        Set<String> planUnits = snapshot == null ? Set.of() : new LinkedHashSet<>(snapshot.units());
        for (String unit : units) {
            desired.put("unit." + unit, "true");
        }
        features.forEach((key, value) -> desired.put("feature." + key, Boolean.toString(value)));

        Map<String, String> existing = new LinkedHashMap<>();
        repository.entitlements(tenantId)
                .forEach(row -> existing.put(row.entitlementKey(), row.valueJson()));
        boolean billingFieldsChanged = snapshot != null
                && (!java.util.Objects.equals(tenant.planCode(), snapshot.planCode())
                || tenant.seatQuota() != snapshot.seats()
                || !java.util.Objects.equals(tenant.serviceExpireAt(),
                        parseInstant(snapshot.currentPeriodEnd())));
        if (desired.equals(existing) && !billingFieldsChanged) {
            return view(tenantId);
        }

        int version = repository.bumpEntitlementVersion(tenantId);
        Instant now = Instant.now(clock);
        repository.deleteEntitlements(tenantId);
        Set<String> suiteUnits = new LinkedHashSet<>(units);
        suiteUnits.removeAll(planUnits);
        desired.forEach((key, value) -> {
            String valueType = key.startsWith("unit.") || key.startsWith("feature.") ? "BOOLEAN"
                    : key.startsWith("seat.") ? "NUMBER" : "STRING";
            String source = key.startsWith("unit.") && suiteUnits.contains(
                    key.substring("unit.".length())) ? "SUITE" : "PLAN";
            repository.insertEntitlement(tenantId, key, value, valueType, source, version, now);
        });

        if (snapshot != null) {
            repository.updateTenantSubscription(tenantId, tenant.subscriptionId(),
                    snapshot.planCode(), snapshot.seats(), parseInstant(snapshot.trialEndAt()),
                    parseInstant(snapshot.currentPeriodEnd()), now);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("version", version);
        payload.put("planCode", planCode);
        payload.put("subscriptionStatus", subscriptionStatus);
        payload.put("seatQuota", seatQuota);
        payload.put("units", new ArrayList<>(units));
        events.publish(TOPIC_ENTITLEMENT_CHANGED, tenantId, payload);
        return view(tenantId);
    }

    public TenantDtos.EntitlementView view(String tenantId) {
        TenantRow tenant = repository.findTenantById(tenantId)
                .orElseThrow(() -> TenantErrors.notFound("租户不存在：" + tenantId));
        Map<String, String> values = new LinkedHashMap<>();
        for (EntitlementRow row : repository.entitlements(tenantId)) {
            values.put(row.entitlementKey(), row.valueJson());
        }
        List<String> units = new ArrayList<>();
        Map<String, Boolean> features = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            if (key.startsWith("unit.") && Boolean.parseBoolean(unquote(value))) {
                units.add(key.substring("unit.".length()));
            }
            if (key.startsWith("feature.")) {
                features.put(key.substring("feature.".length()), Boolean.parseBoolean(unquote(value)));
            }
        });
        String planCode = unquote(values.get("plan.code"));
        String subscriptionStatus = unquote(values.get("subscription.status"));
        int seatQuota = parseNumber(values.get("seat.quota"), tenant.seatQuota());
        int seatUsed = iamSeatClient.activeSeats(tenantId).orElse(0);
        String periodEnd = unquote(values.get("subscription.period_end"));
        return new TenantDtos.EntitlementView(tenantId, tenant.entitlementVersion(),
                tenant.status(), planCode == null ? tenant.planCode() : planCode,
                subscriptionStatus == null ? "NONE" : subscriptionStatus, periodEnd, seatQuota,
                seatUsed, units, features, Map.of(), Instant.now(clock).toString(), periodEnd);
    }

    public int version(String tenantId) {
        return repository.findTenantById(tenantId)
                .map(TenantRow::entitlementVersion)
                .orElseThrow(() -> TenantErrors.notFound("租户不存在：" + tenantId));
    }

    @Transactional
    public TenantDtos.EntitlementView setFeatureFlag(String tenantId, String flagKey, boolean enabled,
                                                     String reason) {
        if (flagKey == null || flagKey.isBlank()) {
            throw ApiException.badRequest("flagKey 必填");
        }
        repository.upsertFeatureFlag(tenantId, flagKey, enabled, "MANUAL",
                com.fenglin.cloud.common.tenant.TenantContext.userName(), Instant.now(clock));
        return recompute(tenantId);
    }

    private static String quote(String value) {
        return value == null ? "\"\"" : "\"" + value.replace("\"", "\\\"") + "\"";
    }

    private static String unquote(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static int parseNumber(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(unquote(value));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static Instant parseInstant(String value) {
        try {
            return value == null || value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
