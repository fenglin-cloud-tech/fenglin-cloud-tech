package com.fenglin.cloud.edu.service;

import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 教育域定时任务：录取逾期失效（15 分钟）、未来生效异动到点生效（1 小时）、账单逾期（每日）。
 * 逐租户切换上下文执行，任务内部使用条件更新保证多实例下「只生效一次」。
 */
@Component
@ConditionalOnProperty(name = "fl.edu.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class EduScheduler {

    private static final Logger log = LoggerFactory.getLogger(EduScheduler.class);

    private final JdbcTemplate jdbc;
    private final AdmissionService admissionService;
    private final StudentService studentService;
    private final TuitionService tuitionService;

    EduScheduler(JdbcTemplate jdbc, AdmissionService admissionService,
                 StudentService studentService, TuitionService tuitionService) {
        this.jdbc = jdbc;
        this.admissionService = admissionService;
        this.studentService = studentService;
        this.tuitionService = tuitionService;
    }

    @Scheduled(initialDelayString = "${fl.edu.scheduler.offer-initial-delay-ms:60000}",
            fixedDelayString = "${fl.edu.scheduler.offer-expire-ms:900000}")
    /**
     * 处理相关数据。
     */
    public void expireOffers() {
        for (String tenantId : tenants("edu_offer")) {
            inTenant(tenantId, () -> {
                int count = admissionService.expireOffers(tenantId);
                if (count > 0) {
                    log.info("教育域录取逾期失效 tenant={} count={}", tenantId, count);
                }
            });
        }
    }

    @Scheduled(initialDelayString = "${fl.edu.scheduler.status-initial-delay-ms:90000}",
            fixedDelayString = "${fl.edu.scheduler.status-effective-ms:3600000}")
    /**
     * 提交相关数据。
     */
    public void applyStatusChanges() {
        for (String tenantId : tenants("edu_status_change")) {
            inTenant(tenantId, () -> {
                int count = studentService.applyDueStatusChanges(tenantId);
                if (count > 0) {
                    log.info("教育域异动生效 tenant={} count={}", tenantId, count);
                }
            });
        }
    }

    @Scheduled(initialDelayString = "${fl.edu.scheduler.overdue-initial-delay-ms:120000}",
            fixedDelayString = "${fl.edu.scheduler.overdue-ms:86400000}")
    /**
     * 处理相关数据。
     */
    public void markOverdueBills() {
        for (String tenantId : tenants("fin_edu_bill")) {
            inTenant(tenantId, () -> {
                int count = tuitionService.markOverdue(tenantId);
                if (count > 0) {
                    log.info("教育域账单逾期 tenant={} count={}", tenantId, count);
                }
            });
        }
    }

    private List<String> tenants(String table) {
        return jdbc.queryForList("SELECT DISTINCT tenant_id FROM " + table, String.class);
    }

    private void inTenant(String tenantId, Runnable action) {
        TenantContext.set("", tenantId, "system", "系统任务", Set.of("TENANT_ADMIN"),
                Set.of(), "fl-biz-edu");
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("教育域定时任务失败 tenant={}", tenantId, ex);
        } finally {
            TenantContext.clear();
        }
    }
}
