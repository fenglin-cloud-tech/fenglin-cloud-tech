package com.fenglin.cloud.tenant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.tenant.billing.TenantBillingService;
import com.fenglin.cloud.tenant.suite.TenantStateRepository;

/**
 * 权益对账：每日从 billing 快照重建租户权益，修复事件丢失或状态漂移。
 * 快照未变化时不递增版本（套件引擎只按单元/开关差异重算）。
 */
@Component
public class TenantReconcileScheduler {

    private static final Logger log = LoggerFactory.getLogger(TenantReconcileScheduler.class);

    private final TenantStateRepository tenantState;
    private final TenantBillingService billing;

    public TenantReconcileScheduler(TenantStateRepository tenantState,
                                    TenantBillingService billing) {
        this.tenantState = tenantState;
        this.billing = billing;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(cron = "${fl.tenant.reconcile-cron:0 20 3 * * ?}")
    public void reconcile() {
        int checked = 0;
        int failed = 0;
        for (String tenantId : tenantState.billingLinkedTenantIds()) {
            checked++;
            try {
                billing.recompute(tenantId);
            } catch (RuntimeException ex) {
                failed++;
                log.warn("租户权益对账失败 tenantId={}：{}", tenantId, ex.getMessage());
            }
        }
        log.info("租户权益对账完成：检查 {}，失败 {}", checked, failed);
    }
}
