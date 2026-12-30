package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.UsageRepository;

/**
 * 套餐配额：QPS 由网关执行，存储 / 导出 / 事件推送由业务服务在边界调用本服务校验与记账。
 *
 * <p>配额上限来自 plan_quota（apiQps/storageGb/exportRows/eventPushes），
 * 用量复用 usage_rollup：存储为 gauge（MAX），导出与事件推送为月累计（SUM）。
 * 未配置上限视为不限；quotaEnforcement=false 时只统计不拦截。</p>
 */
@Service
public class QuotaService {

    public static final String API_QPS = "apiQps";
    public static final String STORAGE_GB = "storageGb";
    public static final String EXPORT_ROWS = "exportRows";
    public static final String EVENT_PUSHES = "eventPushes";

    private static final Set<String> KEYS = new LinkedHashSet<>(
            List.of(API_QPS, STORAGE_GB, EXPORT_ROWS, EVENT_PUSHES));
    private static final Map<String, String> METERS = Map.of(
            STORAGE_GB, "storage_gb", EXPORT_ROWS, "export_rows", EVENT_PUSHES, "event_pushes");
    private static final Set<String> GAUGES = Set.of(STORAGE_GB);

    private final SubscriptionRepository subscriptions;
    private final PlanCatalogService plans;
    private final UsageRepository usage;
    private final BillingProperties properties;
    private final Clock clock;

    public QuotaService(SubscriptionRepository subscriptions, PlanCatalogService plans,
                        UsageRepository usage, BillingProperties properties, Clock clock) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.usage = usage;
        this.properties = properties;
        this.clock = clock;
    }

    /** 租户配额快照：上限、已用、剩余；供网关/业务服务读取。 */
    public BillingDtos.QuotaView view(String tenantId) {
        SubscriptionRepository.SubscriptionRow subscription = subscriptions
                .findCurrent(tenantId, "FL-HUB")
                .orElseThrow(() -> BillingErrors.notFound("租户无有效订阅：" + tenantId));
        PlanRepository.VersionRow version = plans.requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        Map<String, Long> limits = plans.quotaLimits(version);
        Map<String, String> quotas = new LinkedHashMap<>();
        Map<String, String> used = new LinkedHashMap<>();
        Map<String, String> remaining = new LinkedHashMap<>();
        for (String key : KEYS) {
            Long limit = limits.get(key);
            quotas.put(key, limit == null ? "-1" : Long.toString(limit));
            BigDecimal consumption = used(tenantId, key);
            used.put(key, BillingDtos.qty(consumption));
            remaining.put(key, limit == null || limit < 0 ? "-1"
                    : BillingDtos.qty(BigDecimal.valueOf(limit).subtract(consumption)
                    .max(BigDecimal.ZERO)));
        }
        return new BillingDtos.QuotaView(tenantId, subscription.planCode(), quotas, used, remaining);
    }

    /** 配额校验：返回是否允许，不写用量。 */
    public BillingDtos.QuotaCheckResponse check(BillingDtos.QuotaCheckRequest request) {
        if (request == null || request.tenantId() == null || request.quotaKey() == null) {
            throw BillingErrors.invalid("tenantId 与 quotaKey 必填");
        }
        String key = normalize(request.quotaKey());
        BigDecimal requested = parse(request.requested() == null ? "1" : request.requested());
        Long limit = limit(request.tenantId(), key);
        BigDecimal consumption = used(request.tenantId(), key);
        BigDecimal remaining = limit == null || limit < 0 ? null
                : BigDecimal.valueOf(limit).subtract(consumption);
        boolean allowed = !properties.isQuotaEnforcement() || remaining == null
                || (GAUGES.contains(key) ? requested.compareTo(BigDecimal.valueOf(limit)) <= 0
                : consumption.add(requested).compareTo(BigDecimal.valueOf(limit)) <= 0);
        return new BillingDtos.QuotaCheckResponse(request.tenantId(), key,
                limit == null ? "-1" : Long.toString(limit), BillingDtos.qty(consumption),
                BillingDtos.qty(requested), allowed,
                remaining == null ? "-1" : BillingDtos.qty(remaining.max(BigDecimal.ZERO)));
    }

    /** 配额用量记账：dedupKey 幂等；过量时按配置拒绝（默认拦截）。 */
    @Transactional
    public BillingDtos.QuotaConsumeResponse consume(BillingDtos.QuotaConsumeRequest request) {
        if (request == null || request.tenantId() == null || request.quotaKey() == null) {
            throw BillingErrors.invalid("tenantId 与 quotaKey 必填");
        }
        String key = normalize(request.quotaKey());
        BigDecimal quantity = parse(request.quantity());
        if (quantity.signum() < 0) {
            throw BillingErrors.invalid("配额用量不能为负");
        }
        if (request.dedupKey() == null || request.dedupKey().isBlank()) {
            throw BillingErrors.idempotency("配额记账必须提供 dedupKey");
        }
        String meter = METERS.get(key);
        if (meter == null) {
            throw BillingErrors.invalid("QPS 由网关限流执行，不支持用量记账：" + key);
        }
        Instant now = Instant.now(clock);
        Instant occurredAt = request.occurredAt() == null || request.occurredAt().isBlank()
                ? now : Instant.parse(request.occurredAt());
        Instant periodStart = monthStart(occurredAt);
        var subscription = subscriptions.findCurrent(request.tenantId(), "FL-HUB").orElse(null);
        // 先占位保证 dedupKey 幂等；重复请求直接回放，不参与配额判定
        boolean inserted = usage.insert(request.tenantId(),
                subscription == null ? null : subscription.subscriptionId(), meter, quantity,
                occurredAt, periodStart, "QUOTA", request.dedupKey().trim());
        if (!inserted) {
            return new BillingDtos.QuotaConsumeResponse(request.tenantId(), key, "0",
                    BillingDtos.qty(used(request.tenantId(), key)), true);
        }
        BillingDtos.QuotaCheckResponse check = check(new BillingDtos.QuotaCheckRequest(
                request.tenantId(), key, BillingDtos.qty(quantity)));
        if (!check.allowed()) {
            // 超限回滚占位并拒绝
            throw BillingErrors.channelNotConfigured("配额已用尽：" + key + "，已用 "
                    + check.used() + " / 上限 " + check.limit());
        }
        if (GAUGES.contains(key)) {
            usage.rollup(request.tenantId(), meter, periodStart, quantity, BigDecimal.ZERO,
                    "MAX", now);
        } else {
            usage.addQuantity(request.tenantId(), meter, periodStart, quantity, now);
        }
        return new BillingDtos.QuotaConsumeResponse(request.tenantId(), key,
                BillingDtos.qty(quantity), BillingDtos.qty(used(request.tenantId(), key)), true);
    }

    private Long limit(String tenantId, String key) {
        SubscriptionRepository.SubscriptionRow subscription = subscriptions
                .findCurrent(tenantId, "FL-HUB").orElse(null);
        if (subscription == null) {
            return null;
        }
        PlanRepository.VersionRow version = plans.requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        return plans.quotaLimits(version).get(key);
    }

    private BigDecimal used(String tenantId, String key) {
        if (API_QPS.equals(key)) {
            return BigDecimal.ZERO;
        }
        String meter = METERS.get(key);
        if (GAUGES.contains(key)) {
            return usage.latestQuantity(tenantId, meter);
        }
        Instant periodStart = monthStart(Instant.now(clock));
        Instant next = monthStart(periodStart.plusSeconds(32L * 86400));
        return usage.rollupsBetween(tenantId, meter, periodStart, next).stream()
                .map(UsageRepository.RollupRow::quantity)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Instant monthStart(Instant at) {
        return LocalDate.ofInstant(at, ZoneOffset.UTC).withDayOfMonth(1)
                .atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    private static String normalize(String key) {
        String value = key.trim();
        if (!KEYS.contains(value)) {
            throw BillingErrors.invalid("未知配额键：" + key + "，可选 " + KEYS);
        }
        return value;
    }

    private static BigDecimal parse(String value) {
        try {
            return new BigDecimal(value.trim());
        } catch (RuntimeException ex) {
            throw BillingErrors.invalid("数量格式非法");
        }
    }
}
