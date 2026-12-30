package com.fenglin.cloud.expense.controller;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.security.RequireUnit;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.expense.service.EmployeeProjectionService;
import com.fenglin.cloud.expense.service.ExpenseEmployeeService;
import com.fenglin.cloud.expense.service.ExpenseIntegrationClient;

/**
 * 示例业务域：丰麟云财务·费用报销。仅用于验证主链与多租户隔离，P0 使用 mock 数据。
 */
@Tag(name = "费用报销 · Expense")
@RestController
@RequireUnit({"P0-1"})
public class ExpenseController {

    private static final String REPORT_SUBMITTED_TOPIC = "fl.expense.report.submitted";

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;
    private final DomainEventPublisher domainEventPublisher;
    private final ExpenseEmployeeService employeeService;
    private final TransactionTemplate transactionTemplate;
    private final ExpenseIntegrationClient integration;
    private final boolean projectLinkageEnabled;
    private final boolean budgetCheckEnabled;
    private final String budgetAccountCode;

    public ExpenseController(JdbcTemplate jdbc, AuditClient auditClient,
                             DomainEventPublisher domainEventPublisher,
                             ExpenseEmployeeService employeeService,
                             TransactionTemplate transactionTemplate,
                             ExpenseIntegrationClient integration,
                             @Value(
                                     "${fl.expense.project-linkage-enabled:false}")
                             boolean projectLinkageEnabled,
                             @Value(
                                     "${fl.expense.budget-check-enabled:false}")
                             boolean budgetCheckEnabled,
                             @Value(
                                     "${fl.expense.budget-account-code:6602}")
                             String budgetAccountCode) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
        this.domainEventPublisher = domainEventPublisher;
        this.employeeService = employeeService;
        this.transactionTemplate = transactionTemplate;
        this.integration = integration;
        this.projectLinkageEnabled = projectLinkageEnabled;
        this.budgetCheckEnabled = budgetCheckEnabled;
        this.budgetAccountCode = budgetAccountCode;
    }

    @GetMapping({"/api/v1/expense/employee/me", "/api/expense/employee/me"})
    @RequirePermission({"expense.report.submit"})
    public ApiResponse<ExpenseEmployeeService.EmployeeOrgView> currentEmployee() {
        return ApiResponse.ok(employeeService.view());
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    @AuthenticatedEndpoint
    @GetMapping({"/api/v1/expense/meta", "/api/expense/meta"})
    public ApiResponse<Map<String, String>> meta() {
        return ApiResponse.ok(Map.of(
                "appId", "fl-exp",
                "name", "丰麟云财务·费用报销",
                "domain", "EXP",
                "brand", "丰麟云财务",
                "version", "0.1.0",
                "tenantId", TenantContext.tenantId() == null ? "" : TenantContext.tenantId()));
    }

    /**
     * 报销单分页列表。
     *
     * <p>原实现无分页，5 万行时单次查询把连接池打满（docs/perf/10 §5.1 P0）。
     * 现在固定走 {@code LIMIT/OFFSET}：不传分页参数时按「首页 + 20 条 + 总数」返回，
     * 旧调用方仍能拿到数据，但响应体从数组变为 {@code items/total/page/size/pages}，
     * 前端已同步（web/expense-app）。</p>
     */
    @GetMapping({"/api/v1/expense/reports", "/api/expense/reports"})
    @RequirePermission({"expense.report.read"})
    public ApiResponse<ReportPage> list(
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        String tenantId = requireTenant();
        int currentPage = page(page);
        int pageSize = size(size);
        int offset = (currentPage - 1) * pageSize;
        String normalizedStatus = blankToNull(status);
        String like = blankToNull(keyword) == null ? null
                : "%" + keyword.trim().toLowerCase() + "%";

        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (normalizedStatus != null) {
            where.append(" AND status = ?");
            args.add(normalizedStatus);
        }
        if (like != null) {
            where.append(" AND (LOWER(report_no) LIKE ? OR LOWER(applicant) LIKE ?"
                    + " OR LOWER(category) LIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM expense_report" + where,
                Long.class, args.toArray());
        long totalRows = total == null ? 0 : total;
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add(offset);
        List<ReportView> rows = jdbc.query(
                "SELECT id, report_no, applicant, amount, currency, category, status, submitted_at"
                        + " FROM expense_report" + where
                        + " ORDER BY submitted_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new ReportView(rs.getString("id"), rs.getString("report_no"),
                        rs.getString("applicant"), rs.getBigDecimal("amount"),
                        rs.getString("currency"), rs.getString("category"), rs.getString("status"),
                        rs.getTimestamp("submitted_at").toInstant().toString()),
                pageArgs.toArray());
        int pages = pageSize == 0 ? 0 : (int) ((totalRows + pageSize - 1) / pageSize);
        return ApiResponse.ok(new ReportPage(rows, totalRows, currentPage, pageSize, pages));
    }

    private static int page(String value) {
        int page = parseInt(value, 1);
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    private static int size(String value) {
        int size = parseInt(value, 20);
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("分页参数必须为整数：" + value);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping({"/api/v1/expense/reports", "/api/expense/reports"})
    @RequirePermission({"expense.report.submit"})
    public ApiResponse<ReportView> submit(@Valid @RequestBody SubmitRequest request) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("金额必须大于 0");
        }
        if (request.category() == null || request.category().isBlank()) {
            throw ApiException.badRequest("费用类型不能为空");
        }
        rejectManualOrgFields(request);
        String tenantId = requireTenant();
        // 员工档案与审批人的解析可能回源 HCM/租户服务（HTTP）。放在事务外：原实现
        // 在 @Transactional 内做这次远程调用，一次 HTTP 全程占着一条连接，
        // 200 VU 时 40 条连接被“等 HTTP”占满，写 P95 被抬到 833ms（docs/perf/10 §5.1）。
        ExpenseEmployeeService.SubmissionEmployee resolved =
                employeeService.requireForSubmit(request.amount());
        EmployeeProjectionService.Projection employee = resolved.employee();
        ExpenseEmployeeService.Approver approver = resolved.approver();

        String id = "exp_" + Long.toHexString(System.nanoTime());
        String reportNo = "EXP" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
        String applicant = employee.name();
        Timestamp now = Timestamp.from(Instant.now());
        String projectId = blankToNull(request.projectId());
        String projectNo = null;
        if (projectId != null && projectLinkageEnabled) {
            projectNo = integration.requireProject(tenantId, projectId);
        }
        final String targetProjectId = projectId;
        final String targetProjectNo = projectNo;

        // 事务只包住「单据 + 审计 Outbox + 领域事件 Outbox」这三步本地写，保证同事务原子性
        return transactionTemplate.execute(status -> {
            jdbc.update("""
                            INSERT INTO expense_report (id, tenant_id, report_no, applicant, amount,
                                currency, category, status, submitted_at, employee_id, department_id,
                                department_name, cost_center, manager_id, manager_name, approver_id,
                                approver_name, approver_source, project_id, project_no, budget_status)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    id, tenantId, reportNo, applicant, request.amount(),
                    request.currency() == null ? "CNY" : request.currency(),
                    request.category(), "PENDING", now, employee.employeeId(),
                    employee.departmentId(), employee.departmentName(), employee.costCenter(),
                    employee.managerId(), employee.managerName(), approver.approverId(),
                    approver.approverName(), approver.approverSource(), targetProjectId,
                    targetProjectNo, budgetCheckEnabled ? "PENDING" : "DISABLED");
            if (budgetCheckEnabled) {
                Map<String, Object> budget = new LinkedHashMap<>();
                budget.put("businessType", "EXPENSE_REPORT");
                budget.put("businessId", id);
                budget.put("businessNo", reportNo);
                budget.put("accountCode", budgetAccountCode);
                budget.put("periodNo", YearMonth.now().toString());
                budget.put("costCenter", employee.costCenter());
                budget.put("department", employee.departmentName());
                budget.put("project", targetProjectId);
                budget.put("amount", request.amount());
                budget.put("description", "报销单 " + reportNo + " 提交占用预算");
                integration.commitBudget(tenantId, budget);
                jdbc.update("UPDATE expense_report SET budget_status = 'COMMITTED'"
                        + " WHERE tenant_id = ? AND id = ?", tenantId, id);
            }
            auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(), applicant,
                    TenantContext.clientId(), "EXPENSE_REPORT_SUBMIT", "expense_report", id,
                    "SUCCESS", "提交报销单 " + reportNo + "，金额 " + request.amount()
                            + "，部门=" + employee.departmentName()
                            + "，审批人=" + approver.approverName(), null, null, Instant.now()));

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("reportId", id);
            payload.put("reportNo", reportNo);
            payload.put("tenantId", tenantId);
            payload.put("applicant", applicant);
            payload.put("amount", request.amount());
            payload.put("currency", request.currency() == null ? "CNY" : request.currency());
            payload.put("category", request.category());
            payload.put("status", "PENDING");
            payload.put("employeeId", employee.employeeId());
            payload.put("departmentId", employee.departmentId());
            payload.put("departmentName", employee.departmentName());
            payload.put("costCenter", employee.costCenter());
            payload.put("managerId", employee.managerId());
            payload.put("managerName", employee.managerName());
            payload.put("approverId", approver.approverId());
            payload.put("approverName", approver.approverName());
            payload.put("approverSource", approver.approverSource());
            payload.put("projectId", targetProjectId);
            payload.put("projectNo", targetProjectNo);
            payload.put("glAccountCode", budgetAccountCode);
            payload.put("costCenterId", employee.costCenter());
            payload.put("submittedAt", now.toInstant().toString());
            domainEventPublisher.publish(REPORT_SUBMITTED_TOPIC, REPORT_SUBMITTED_TOPIC, payload);

            return ApiResponse.ok(new ReportView(id, reportNo, applicant, request.amount(),
                    request.currency() == null ? "CNY" : request.currency(),
                    request.category(), "PENDING", now.toInstant().toString()));
        });
    }

    /**
     * 组织字段只允许由 HCM 投影带出，客户端手工提交一律拒绝，避免绕过组织数据口径。
     */
    private static void rejectManualOrgFields(SubmitRequest request) {
        if (notBlank(request.employeeId()) || notBlank(request.departmentId())
                || notBlank(request.departmentName()) || notBlank(request.costCenter())
                || notBlank(request.managerId()) || notBlank(request.managerName())
                || notBlank(request.approverId())) {
            throw ApiException.unprocessable("部门、成本中心、直属上级与审批人由组织架构自动带出，不允许手工修改");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @GetMapping({"/api/v1/expense/summary", "/api/expense/summary"})
    @RequirePermission({"expense.report.read"})
    public ApiResponse<Summary> summary() {
        String tenantId = requireTenant();
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM expense_report WHERE tenant_id = ?", Long.class, tenantId);
        Long pending = jdbc.queryForObject(
                "SELECT COUNT(*) FROM expense_report WHERE tenant_id = ? AND status = 'PENDING'",
                Long.class, tenantId);
        BigDecimal total = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM expense_report WHERE tenant_id = ?",
                BigDecimal.class, tenantId);
        return ApiResponse.ok(new Summary(count == null ? 0 : count,
                pending == null ? 0 : pending, total == null ? BigDecimal.ZERO : total));
    }

    private static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    /**
     * 费用报销视图对象，仅承载对外展示字段。
     */
    public record ReportView(String id, String reportNo, String applicant, BigDecimal amount,
                             String currency, String category, String status, String submittedAt) {
    }

    /** 分页响应：items/total/page/size/pages（门禁 3 契约）。 */
    public record ReportPage(List<ReportView> items, long total, int page, int size, int pages) {
    }

    /**
     * 费用报销请求体，字段与契约 schema 一一对应。
     */
    public record SubmitRequest(BigDecimal amount, String currency, String category, String remark,
                                String projectId, String employeeId, String departmentId,
                                String departmentName, String costCenter, String managerId,
                                String managerName, String approverId) {
    }

    /**
     * 费用报销记录，作为费用报销域内部传递的数据载体。
     */
    public record Summary(long count, long pending, BigDecimal totalAmount) {
    }
}
