package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.PlanRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.billing.repository.SubscriptionRepository.SubscriptionRow;

/**
 * 账期任务：续费扫描、欠费降级、账单生成、用量快照。任务按租户幂等，可重复执行。
 */
@Component
@ConditionalOnProperty(name = "fl.billing.scheduler-enabled", havingValue = "true",
        matchIfMissing = true)
/**
 * 计费计费调度：按既定节奏投递或重试。
 */
public class BillingScheduler {

    private static final Logger log = LoggerFactory.getLogger(BillingScheduler.class);

    private final SubscriptionRepository subscriptions;
    private final SubscriptionService subscriptionService;
    private final BillService bills;
    private final UsageService usage;
    private final PlanCatalogService plans;
    private final IamSeatUsageClient iamSeatUsage;
    private final BillingProperties properties;
    private final Clock clock;

    public BillingScheduler(SubscriptionRepository subscriptions, SubscriptionService subscriptionService,
                            BillService bills, UsageService usage, PlanCatalogService plans,
                            IamSeatUsageClient iamSeatUsage, BillingProperties properties, Clock clock) {
        this.subscriptions = subscriptions;
        this.subscriptionService = subscriptionService;
        this.bills = bills;
        this.usage = usage;
        this.plans = plans;
        this.iamSeatUsage = iamSeatUsage;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(cron = "${fl.billing.renewal-scan-cron:0 0 1 * * ?}")
    public void renewalScan() {
        Instant now = Instant.now(clock);
        List<SubscriptionRow> due = subscriptions.findRenewalDue(now.plusSeconds(7 * 86400L));
        for (SubscriptionRow row : due) {
            if (row.currentPeriodEnd().isAfter(now)) {
                continue; // 到期前 7 天只发提醒（事件由到期日续费产生）
            }
            try {
                subscriptionService.renew(row.subscriptionId());
            } catch (RuntimeException ex) {
                log.warn("订阅续费失败 subscriptionId={}：{}", row.subscriptionId(), ex.getMessage());
            }
        }
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(cron = "${fl.billing.delinquency-scan-cron:0 0 2 * * ?}")
    public void delinquencyScan() {
        int changed = subscriptionService.expireDue(Instant.now(clock));
        int applied = subscriptionService.applyDueChanges(Instant.now(clock));
        log.info("欠费/到期扫描完成：状态变更 {} 条，到期变更生效 {} 条", changed, applied);
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(cron = "${fl.billing.bill-run-cron:0 0 3 * * ?}")
    public void billRun() {
        if (properties.isPrivateMode()) {
            return;
        }
        for (SubscriptionRow row : subscriptions.findByStatus("ACTIVE")) {
            if ("INTERNAL".equals(row.planCode()) || bills.hasBillForCurrentPeriod(row)) {
                continue;
            }
            try {
                bills.generate(row, row.currentPeriodStart(), row.currentPeriodEnd(), "scheduler");
            } catch (RuntimeException ex) {
                log.warn("账单生成失败 subscriptionId={}：{}", row.subscriptionId(), ex.getMessage());
            }
        }
    }

    /**
     * 处理用量。
     */
    @Scheduled(cron = "${fl.billing.usage-snapshot-cron:0 30 2 * * ?}")
    public void usageSnapshot() {
        Instant now = Instant.now(clock);
        for (SubscriptionRow row : subscriptions.findByStatus("ACTIVE")) {
            if ("INTERNAL".equals(row.planCode())) {
                continue;
            }
            PlanRepository.VersionRow version = plans.requirePublishedVersion(row.planCode(),
                    row.planVersion());
            int includedUnits = (int) plans.units(row.planCode(), row.planVersion()).stream()
                    .filter(PlanRepository.UnitRow::included).count();
            int addonUnits = (int) subscriptions.items(row.subscriptionId()).stream()
                    .filter(item -> "ACTIVE".equals(item.status()) && "UNIT".equals(item.itemType()))
                    .count();
            usage.snapshot(row.tenantId(), row.subscriptionId(), "unit_subscribed",
                    BigDecimal.valueOf(includedUnits + addonUnits), now,
                    BigDecimal.valueOf(includedUnits), "MAX");
            iamSeatUsage.activeSeats(row.tenantId()).ifPresent(seats ->
                    usage.snapshot(row.tenantId(), row.subscriptionId(), "seat_active",
                            BigDecimal.valueOf(seats), now,
                            BigDecimal.valueOf(plans.includedSeats(version)), "MAX"));
        }
    }
}
