package com.fenglin.cloud.workbench.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.ActivityRow;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.MessageRow;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.TodoRow;
import com.fenglin.cloud.workbench.service.WorkbenchService;

/**
 * 工作台事件消费：把费用域报销事件投影为统一待办、消息与跨应用动态。
 * 通过 (consumer, event_id) 幂等，重复投递不会生成重复待办或消息。
 */
@Service
public class WorkbenchEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(WorkbenchEventConsumer.class);

    static final String CONSUMER = "workbench-projection";
    static final String REPORT_SUBMITTED = "fl.expense.report.submitted";
    static final String REPORT_APPROVED = "fl.expense.report.approved";
    static final String REPORT_REJECTED = "fl.expense.report.rejected";
    static final String HCM_EMPLOYEE_OFFBOARDED = "fl.hcm.employee.offboarded.v1";

    private final WorkbenchRepository repository;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ObjectMapper objectMapper;

    public WorkbenchEventConsumer(WorkbenchRepository repository,
                                  IdempotentEventHandler idempotentEventHandler,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.idempotentEventHandler = idempotentEventHandler;
        this.objectMapper = objectMapper;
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
        boolean handled;
        if (REPORT_SUBMITTED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    this::onReportSubmitted);
        } else if (REPORT_APPROVED.equals(eventType) || REPORT_REJECTED.equals(eventType)) {
            boolean approve = REPORT_APPROVED.equals(eventType);
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> onReportResolved(payload, approve));
        } else if (HCM_EMPLOYEE_OFFBOARDED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> onEmployeeOffboarded(payload, envelope.eventId()));
        } else {
            log.debug("忽略非工作台关心的事件：{}", eventType);
            handled = false;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        return result;
    }

    private void onReportSubmitted(Map<String, Object> payload) {
        String tenantId = TenantContext.requireTenantId();
        String reportId = text(payload.get("reportId"));
        if (reportId.isBlank()) {
            throw new IllegalArgumentException("报销事件缺少 reportId");
        }
        String reportNo = text(payload.get("reportNo"));
        String applicant = text(payload.get("applicant"));
        String department = text(payload.get("departmentName"));
        String currency = payload.get("currency") == null ? "CNY" : text(payload.get("currency"));
        String category = text(payload.get("category"));
        BigDecimal amount = decimal(payload.get("amount"));
        Instant submittedAt = instant(payload.get("submittedAt"));
        String priority = priorityOf(amount);
        String todoId = "td_exp_" + reportId;
        String departmentText = department.isBlank() ? "" : "（" + department + "）";

        repository.insertTodoIfAbsent(new TodoRow(todoId, tenantId, "EXPENSE_APPROVAL",
                "报销单 " + reportNo + " 待审批", "PENDING", priority, true,
                "fl-exp", "丰麟云财务·费用报销", applicant, department, amount, currency, reportId,
                reportNo, category, submittedAt, WorkbenchService.defaultDueAt(submittedAt),
                applicant + departmentText + " 提交的" + categoryLabel(category)
                        + "报销，等待审批",
                null, null, null, null, text(payload.get("approverId")),
                text(payload.get("approverName")), text(payload.get("approverSource")),
                reportId, "USER", null, null, null, "/workbench/todos", null, 1, null));

        repository.insertMessageIfAbsent(new MessageRow(clip("msg_exp_submitted_" + reportId), tenantId,
                "APPROVAL", "新的费用报销待审批",
                applicant + departmentText + " 提交报销单 " + reportNo + "，金额 "
                        + amountText(amount) + " " + currency + "，请及时处理。",
                "HIGH".equals(priority) ? "HIGH" : "NORMAL", false, "/workbench/todos",
                submittedAt));

        repository.insertActivityIfAbsent(new ActivityRow(clip("act_exp_submitted_" + reportId), tenantId,
                "fl-exp", "丰麟云财务·费用报销", applicant, "提交报销单 " + reportNo,
                reportNo, submittedAt));
    }

    private void onReportResolved(Map<String, Object> payload, boolean approve) {
        String tenantId = TenantContext.requireTenantId();
        String reportId = text(payload.get("reportId"));
        String reporter = text(payload.get("operator"));
        String comment = text(payload.get("comment"));
        Instant resolvedAt = instant(payload.get("resolvedAt"));
        repository.findTodoByBusiness(tenantId, reportId).ifPresent(todo -> {
            if ("PENDING".equals(todo.status())) {
                String action = approve ? "APPROVED" : "REJECTED";
                repository.resolveTodo(tenantId, todo.id(), action, reporter, comment, resolvedAt);
                repository.insertMessageIfAbsent(new MessageRow(clip("msg_todo_" + todo.id()), tenantId,
                        "APPROVAL",
                        "待办「" + todo.title() + "」已" + (approve ? "通过" : "驳回"),
                        reporter + " 已处理待办「" + todo.title() + "」。",
                        approve ? "NORMAL" : "HIGH", false, "/workbench/todos", resolvedAt));
            }
        });
    }

    private void onEmployeeOffboarded(Map<String, Object> payload, String eventId) {
        String tenantId = TenantContext.requireTenantId();
        String employeeId = text(payload.get("employeeId"));
        String name = text(payload.get("name"));
        String department = text(payload.get("departmentName"));
        String reason = text(payload.get("reason"));
        String employeeText = name.isBlank() ? employeeId : name;
        String departmentText = department.isBlank() ? "" : "（" + department + "）";
        Instant occurredAt = instant(payload.get("offboardedAt"));
        repository.insertMessageIfAbsent(new MessageRow(
                clip("msg_hcm_offboard_" + eventId), tenantId, "SYSTEM", "员工离职提醒",
                "员工 " + employeeText + departmentText
                        + " 已在组织人事办理离职，费用报销等业务已停止受理。"
                        + (reason.isBlank() ? "" : "离职原因：" + reason),
                "HIGH", false, "/workbench/messages", occurredAt));
    }

    private static String categoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "TRAVEL" -> "差旅费";
            case "MEAL" -> "业务招待费";
            case "EQUIPMENT" -> "设备采购";
            case "MEETING" -> "会议费";
            default -> "费用";
        };
    }

    private static String priorityOf(BigDecimal amount) {
        if (amount == null) {
            return "LOW";
        }
        if (amount.compareTo(new BigDecimal("5000")) >= 0) {
            return "HIGH";
        }
        if (amount.compareTo(new BigDecimal("1000")) >= 0) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private static String amountText(BigDecimal amount) {
        return amount == null ? "0" : amount.stripTrailingZeros().toPlainString();
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String clip(String value) {
        return value.length() <= 64 ? value : value.substring(0, 64);
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static Instant instant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (RuntimeException ex) {
            return Instant.now();
        }
    }
}
