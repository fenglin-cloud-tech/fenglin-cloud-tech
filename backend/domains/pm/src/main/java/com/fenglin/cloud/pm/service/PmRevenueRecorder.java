package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.RevenueRow;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 收入确认写入器：里程碑达成的自动确认与完工百分比的手工确认共用，
 * 保证同一项目里程碑只确认一次，并在同一事务内投递 {@code fl.pm.revenue.recognized.v1}。
 */
@Component
class PmRevenueRecorder {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;

    PmRevenueRecorder(JdbcTemplate jdbc, DomainEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
    }

    boolean existsForMilestone(String tenantId, String projectId, String milestoneId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_revenue
                WHERE tenant_id = ? AND project_id = ? AND milestone_id = ?
                """, Integer.class, tenantId, projectId, milestoneId);
        return count != null && count > 0;
    }

    BigDecimal recognizedAmount(String tenantId, String projectId) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_revenue
                WHERE tenant_id = ? AND project_id = ?
                """, BigDecimal.class, tenantId, projectId);
        return PmSupport.amount(total);
    }

    RevenueRow insert(String tenantId, ProjectRow project, String method, String milestoneId,
                      BigDecimal percent, BigDecimal amount, LocalDate recognizedOn,
                      String remark) {
        String id = PmSupport.id("rev");
        String revenueNo = nextRevenueNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_revenue (id, tenant_id, project_id, revenue_no, method, milestone_id,
                    percent_value, amount, recognized_on, remark, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, project.id(), revenueNo, method,
                PmSupport.trimToNull(milestoneId), PmSupport.ratio(percent, "确认比例"),
                PmSupport.amount(amount), recognizedOn, PmSupport.trimToNull(remark),
                PmSupport.operatorId(), now);
        RevenueRow row = jdbc.query("SELECT id, tenant_id, project_id, revenue_no, method, milestone_id, "
                + "percent_value, amount, recognized_on, remark, created_by, "
                + "created_at FROM pm_revenue WHERE tenant_id = ? AND id = ?",
                        PmRepository.REVENUE_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("收入记录写入失败：" + id));
        publish(tenantId, project, row);
        return row;
    }

    private void publish(String tenantId, ProjectRow project, RevenueRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("revenueId", row.id());
        payload.put("revenueNo", row.revenueNo());
        payload.put("tenantId", tenantId);
        payload.put("method", row.method());
        payload.put("milestoneId", row.milestoneId());
        payload.put("percent", row.percent());
        payload.put("amount", PmSupport.amount(row.amount()));
        payload.put("recognizedOn", PmSupport.dateText(row.recognizedOn()));
        payload.put("currency", project.currency());
        payload.put("customerId", project.customerId());
        payload.put("customerName", project.customerName());
        payload.put("taxRate", new BigDecimal("0.13"));
        eventPublisher.publish(PmTopics.REVENUE_RECOGNIZED, PmTopics.REVENUE_RECOGNIZED, payload);
    }

    private String nextRevenueNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_revenue WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "REV-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsRevenueNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "REV-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsRevenueNo(String tenantId, String revenueNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_revenue WHERE tenant_id = ? AND revenue_no = ?",
                Integer.class, tenantId, revenueNo);
        return count != null && count > 0;
    }
}
