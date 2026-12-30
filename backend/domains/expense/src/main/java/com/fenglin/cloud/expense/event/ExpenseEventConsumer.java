package com.fenglin.cloud.expense.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.expense.service.EmployeeProjectionService;
import com.fenglin.cloud.expense.service.ExpenseIntegrationClient;

/**
 * 费用域事件消费：接收工作台审批结果事件，更新报销单状态并发布报销审批事件。
 * 按事件 ID 幂等，重复投递不会重复改状态或重复写审计。
 */
@Service
public class ExpenseEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExpenseEventConsumer.class);

    static final String CONSUMER = "expense-report-status";
    static final String EMPLOYEE_CONSUMER = "expense-employee-projection";
    static final String TODO_RESOLVED = "fl.workbench.todo.resolved";
    static final String REPORT_APPROVED = "fl.expense.report.approved";
    static final String REPORT_REJECTED = "fl.expense.report.rejected";
    static final String HCM_EMPLOYEE_ONBOARDED = "fl.hcm.employee.onboarded.v1";
    static final String HCM_EMPLOYEE_CHANGED = "fl.hcm.employee.changed.v1";
    static final String HCM_EMPLOYEE_OFFBOARDED = "fl.hcm.employee.offboarded.v1";

    private final JdbcTemplate jdbc;
    private final IdempotentEventHandler idempotentEventHandler;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ObjectMapper objectMapper;
    private final EmployeeProjectionService projectionService;
    private final ExpenseIntegrationClient integration;
    private final String budgetAccountCode;

    public ExpenseEventConsumer(JdbcTemplate jdbc, IdempotentEventHandler idempotentEventHandler,
                                DomainEventPublisher eventPublisher, AuditClient auditClient,
                                ObjectMapper objectMapper,
                                EmployeeProjectionService projectionService,
                                ExpenseIntegrationClient integration,
                                @Value(
                                        "${fl.expense.budget-account-code:6602}")
                                String budgetAccountCode) {
        this.jdbc = jdbc;
        this.idempotentEventHandler = idempotentEventHandler;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.objectMapper = objectMapper;
        this.projectionService = projectionService;
        this.integration = integration;
        this.budgetAccountCode = budgetAccountCode;
    }

    /**
     * 处理采集，入参依次为请求体、topic 入参。
     *
     * @param body 请求体
     *
     * @param topic topic 入参
     *
     * @return 采集
     */
    @Transactional
    public Map<String, Object> ingest(String body, String topic) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(body, EventEnvelope.class);
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("事件信封解析失败");
        }
        String tenantId = TenantContext.requireTenantId();
        if (envelope.tenantId() != null && !envelope.tenantId().isBlank()
                && !tenantId.equals(envelope.tenantId())) {
            throw ApiException.badRequest("事件租户与请求租户不一致");
        }

        String eventType = envelope.eventType() == null || envelope.eventType().isBlank()
                ? topic : envelope.eventType();
        boolean handled = false;
        if (TODO_RESOLVED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    this::onTodoResolved);
        } else if (HCM_EMPLOYEE_ONBOARDED.equals(eventType) || HCM_EMPLOYEE_CHANGED.equals(eventType)
                || HCM_EMPLOYEE_OFFBOARDED.equals(eventType)) {
            handled = idempotentEventHandler.handle(EMPLOYEE_CONSUMER, envelope, Map.class,
                    payload -> applyEmployeeEvent(eventType, envelope.eventId(), payload));
        } else {
            log.debug("忽略费用域不关心的事件：{}", eventType);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        return result;
    }

    private void onTodoResolved(Map<String, Object> payload) {
        String tenantId = TenantContext.requireTenantId();
        String reportId = text(payload.get("reportId"));
        if (reportId.isBlank()) {
            return;
        }
        String action = text(payload.get("action"));
        boolean approve = "APPROVED".equals(action);
        String status = approve ? "APPROVED" : "REJECTED";
        String operator = text(payload.get("operator"));
        String comment = text(payload.get("comment"));

        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT report_no, applicant, amount, currency, category, status,
                               project_id, project_no, cost_center
                        FROM expense_report WHERE tenant_id = ? AND id = ?
                        """, tenantId, reportId);
        if (rows.isEmpty()) {
            log.warn("审批事件对应的报销单不存在：tenant={} reportId={}", tenantId, reportId);
            return;
        }
        Map<String, Object> report = rows.get(0);
        if (!"PENDING".equals(String.valueOf(report.get("status")))) {
            return;
        }

        int updated = jdbc.update("""
                        UPDATE expense_report SET status = ?
                        WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                        """, status, tenantId, reportId);
        if (updated == 0) {
            return;
        }

        String reportNo = String.valueOf(report.get("report_no"));
        String applicant = String.valueOf(report.get("applicant"));
        Object amount = report.get("amount");
        String currency = String.valueOf(report.get("currency"));
        String category = String.valueOf(report.get("category"));
        Instant now = Instant.now();

        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(), operator,
                TenantContext.clientId(),
                approve ? "EXPENSE_REPORT_APPROVED" : "EXPENSE_REPORT_REJECTED",
                "expense_report", reportId, "SUCCESS",
                "工作台审批" + (approve ? "通过" : "驳回") + "报销单 " + reportNo
                        + (comment.isBlank() ? "" : "，意见：" + comment),
                null, null, now));

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("reportId", reportId);
        event.put("reportNo", reportNo);
        event.put("tenantId", tenantId);
        event.put("applicant", applicant);
        event.put("amount", amount instanceof BigDecimal decimal ? decimal : amount);
        event.put("currency", currency);
        event.put("category", category);
        event.put("status", status);
        event.put("projectId", nullableText(report.get("project_id")));
        event.put("projectNo", nullableText(report.get("project_no")));
        event.put("costCenterId", nullableText(report.get("cost_center")));
        event.put("glAccountCode", budgetAccountCode);
        event.put("operator", operator);
        event.put("comment", comment);
        event.put("approvedAt", now.toString());
        event.put("resolvedAt", now.toString());
        if (!approve) {
            integration.releaseBudget(tenantId, reportId, "报销单驳回释放预算");
            jdbc.update("UPDATE expense_report SET budget_status = 'RELEASED'"
                    + " WHERE tenant_id = ? AND id = ?", tenantId, reportId);
        }
        eventPublisher.publish(approve ? REPORT_APPROVED : REPORT_REJECTED,
                approve ? REPORT_APPROVED : REPORT_REJECTED, event);
    }

    private void applyEmployeeEvent(String eventType, String eventId, Map<String, Object> payload) {
        String tenantId = TenantContext.requireTenantId();
        String payloadTenant = nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("HCM 员工事件租户与投递租户不一致，已拒绝消费");
        }
        String employeeId = text(payload.get("employeeId"));
        if (employeeId.isBlank()) {
            throw new IllegalArgumentException("HCM 员工事件缺少 employeeId");
        }
        String departmentId = firstNonBlank(payload.get("departmentId"),
                payload.get("toDepartmentId"));
        String managerId = firstNonBlank(payload.get("managerId"), payload.get("toManagerId"));
        String status = HCM_EMPLOYEE_OFFBOARDED.equals(eventType)
                ? "LEFT" : nullableText(payload.get("status"));
        projectionService.upsert(new EmployeeProjectionService.Projection(tenantId, employeeId,
                nullableText(payload.get("employeeNo")), nullableText(payload.get("name")),
                nullableText(payload.get("iamUserId")), departmentId,
                nullableText(payload.get("departmentName")),
                nullableText(payload.get("costCenter")), managerId,
                nullableText(payload.get("managerName")), status), eventId);
        auditClient.record(new AuditEvent(null, tenantId, "system", "HCM事件",
                "fl-biz-hcm", "EXPENSE_EMPLOYEE_PROJECTION_SYNC", "expense_employee_projection",
                employeeId, "SUCCESS",
                "消费 HCM 员工事件 " + eventType + "：部门=" + departmentId + "，状态=" + status,
                eventId, null, Instant.now()));
    }

    private static String firstNonBlank(Object first, Object second) {
        String value = nullableText(first);
        return value == null ? nullableText(second) : value;
    }

    private static String nullableText(Object value) {
        String text = text(value);
        return text.isBlank() ? null : text;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
