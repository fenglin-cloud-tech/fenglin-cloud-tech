package com.fenglin.cloud.tenant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 权益对账：每日从 billing 快照重建租户权益，修复事件丢失或状态漂移。
 * 快照未变化时不递增版本、不发事件（recompute 内部做幂等比较）。
 */
@Component
public class TenantReconcileScheduler {

    private static final Logger log = LoggerFactory.getLogger(TenantReconcileScheduler.class);

    private final TenantRepository repository;
    private final TenantEntitlementService entitlements;

    public TenantReconcileScheduler(TenantRepository repository,
                                    TenantEntitlementService entitlements) {
        this.repository = repository;
        this.entitlements = entitlements;
    }

    @Scheduled(cron = "${fl.tenant.reconcile-cron:0 20 3 * * ?}")
    public void reconcile() {
        int checked = 0;
        int failed = 0;
        for (String tenantId : repository.reconcileTenantIds()) {
            checked++;
            try {
                entitlements.recompute(tenantId);
            } catch (RuntimeException ex) {
                failed++;
                log.warn("租户权益对账失败 tenantId={}：{}", tenantId, ex.getMessage());
            }
        }
        log.info("租户权益对账完成：检查 {}，失败 {}", checked, failed);
    }
}
