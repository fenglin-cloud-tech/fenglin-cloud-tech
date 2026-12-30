package com.fenglin.cloud.expense.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 启动时从 HCM 内部接口同步全量员工投影；失败只告警，不阻塞费用域启动。
 * 演示环境未开启同步时，首次访问员工组织视图会按租户兜底同步。
 */
@Component
public class EmployeeProjectionSync {

    private static final Logger log = LoggerFactory.getLogger(EmployeeProjectionSync.class);

    private final HcmEmployeeClient client;
    private final EmployeeProjectionService projectionService;
    private final boolean enabled;
    private final boolean rlsEnabled;

    public EmployeeProjectionSync(HcmEmployeeClient client,
                                  EmployeeProjectionService projectionService,
                                  @Value("${fl.expense.hcm.sync-enabled:false}") boolean enabled,
                                  @Value("${fl.tenancy.rls.enabled:false}") boolean rlsEnabled) {
        this.client = client;
        this.projectionService = projectionService;
        this.enabled = enabled;
        this.rlsEnabled = rlsEnabled;
    }

    /**
     * 响应相关数据。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled || !client.configured()) {
            return;
        }
        if (rlsEnabled) {
            // PostgreSQL RLS 下启动线程没有租户上下文，全量跨租户同步会被 fail-closed 拒绝；
            // 改为首次访问时按租户兜底同步。
            log.info("[expense-hcm] RLS 已启用，跳过启动全量同步，使用按租户按需同步");
            return;
        }
        try {
            client.fetchAndStore(projectionService, null);
        } catch (RuntimeException ex) {
            log.warn("[expense-hcm] 启动同步员工投影失败，等待按需同步", ex);
        }
    }
}
