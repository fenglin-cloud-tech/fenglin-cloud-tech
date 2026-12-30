package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.UsageRepository;

/**
 * 用量采集：批量上报、dedup_key 幂等、账期聚合。计量失败不影响业务主链路；
 * API/存储/事件计量本期只采集与展示，按 0 计价（留桩）。
 */
@Service
public class UsageService {

    private static final Set<String> MONTHLY_METERS = Set.of("api_calls", "storage_gb",
            "event_pushes", "workflow_instances");

    private final UsageRepository usage;
    private final SubscriptionRepository subscriptions;
    private final PlanCatalogService plans;
    private final Clock clock;

    public UsageService(UsageRepository usage, SubscriptionRepository subscriptions,
                        PlanCatalogService plans, Clock clock) {
        this.usage = usage;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.clock = clock;
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.UsageResponse report(BillingDtos.UsageReportRequest request) {
        if (request == null || request.tenantId() == null || request.meterCode() == null) {
            throw BillingErrors.invalid("tenantId 与 meterCode 必填");
        }
        if (!PlanCatalogService.METERS.contains(request.meterCode())) {
            throw BillingErrors.invalid("未知计量项：" + request.meterCode());
        }
        List<BillingDtos.UsageRecord> records = request.records();
        if (records == null || records.isEmpty() || records.size() > 500) {
            throw BillingErrors.invalid("records 数量必须在 1–500 之间");
        }
        SubscriptionRepository.SubscriptionRow subscription = subscriptions
                .findCurrent(request.tenantId(), "FL-HUB")
                .orElseThrow(() -> BillingErrors.notFound("租户无有效订阅：" + request.tenantId()));
        PlanRepository.VersionRow version = plans.requirePublishedVersion(subscription.planCode(),
                subscription.planVersion());
        PlanRepository.MeterRow meter = plans.meters(subscription.planCode(), subscription.planVersion())
                .stream().filter(m -> m.meterCode().equals(request.meterCode())).findFirst()
                .orElseThrow(() -> BillingErrors.invalid("套餐未配置计量项：" + request.meterCode()));
        Instant windowStart = request.windowStart() == null || request.windowStart().isBlank()
                ? Instant.now(clock) : Instant.parse(request.windowStart());
        Instant periodStart = periodStart(request.meterCode(), windowStart,
                subscription.currentPeriodStart());
        int accepted = 0;
        int duplicated = 0;
        int rejected = 0;
        for (BillingDtos.UsageRecord record : records) {
            if (record == null || record.dedupKey() == null || record.dedupKey().isBlank()) {
                rejected++;
                continue;
            }
            BigDecimal quantity;
            try {
                quantity = new BigDecimal(record.quantity());
            } catch (RuntimeException ex) {
                rejected++;
                continue;
            }
            if (quantity.signum() < 0) {
                rejected++;
                continue;
            }
            boolean inserted = usage.insert(request.tenantId(), subscription.subscriptionId(),
                    request.meterCode(), quantity, Instant.now(clock), periodStart, "API",
                    record.dedupKey());
            if (!inserted) {
                duplicated++;
                continue;
            }
            accepted++;
            usage.rollup(request.tenantId(), request.meterCode(), periodStart, quantity,
                    meter.includedQty(), meter.aggregation(), Instant.now(clock));
        }
        return new BillingDtos.UsageResponse(accepted, duplicated, rejected);
    }

    /**
     * 查询列表相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<BillingDtos.UsageView> list(String tenantId) {
        return usage.rollups(tenantId).stream()
                .map(row -> new BillingDtos.UsageView(row.meterCode(), BillingDtos.qty(row.quantity()),
                        BillingDtos.iso(row.periodStart()), row.status(),
                        BillingDtos.qty(row.includedQty()), BillingDtos.qty(row.overageQty())))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param meterCode 编码
     *
     * @return 相关数据
     */
    public BigDecimal latest(String tenantId, String meterCode) {
        return usage.latestQuantity(tenantId, meterCode);
    }

    /** 快照写入：席位/单元占用量以采集日去重，重复执行幂等。 */
    @Transactional
    public void snapshot(String tenantId, String subscriptionId, String meterCode, BigDecimal quantity,
                         Instant at, BigDecimal includedQty, String aggregation) {
        String date = at.atZone(ZoneOffset.UTC).toLocalDate().toString();
        String dedup = ("seat_active".equals(meterCode) ? "seat:" : "unit:") + date;
        boolean inserted = usage.insert(tenantId, subscriptionId, meterCode, quantity, at,
                periodStart(meterCode, at, at), "SNAPSHOT", dedup);
        if (inserted) {
            usage.rollup(tenantId, meterCode, periodStart(meterCode, at, at), quantity,
                    includedQty, aggregation, at);
        }
    }

    private static Instant periodStart(String meterCode, Instant windowStart, Instant periodAnchor) {
        if (MONTHLY_METERS.contains(meterCode)) {
            ZonedDateTime zoned = windowStart.atZone(ZoneOffset.UTC);
            return zoned.withDayOfMonth(1).toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC);
        }
        return periodAnchor;
    }
}
