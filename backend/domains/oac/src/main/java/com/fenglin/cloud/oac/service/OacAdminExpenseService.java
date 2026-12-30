package com.fenglin.cloud.oac.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.ClaimRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.ExpenseRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpense;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpenseClaim;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpenseRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ClaimCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ClaimSubmitRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.RejectRequest;

/**
 * 行政费用：费用申请提交与审批、按期间归集为报销批次。
 * 报销批次只登记 expense 域报销单引用（expense_report_id），本域不写入报销域任何表。
 */
@Service
public class OacAdminExpenseService {

    private static final String EXPENSE_COLUMNS = """
            id, expense_no, category, title, amount, occurred_on, department_id, applicant_id,
            applicant_name, status, description, approver_id, approver_name, approved_at,
            reject_reason, claim_id, submitted_at, created_at, updated_at
            """;

    private static final String CLAIM_COLUMNS = """
            id, claim_no, period, expense_count, total_amount, status, expense_report_id,
            submitted_at, reimbursed_at, remark, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacAdminExpenseService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                  OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 费用申请

    public AdminPage<AdminExpense> expenses(String status, String category, String page,
                                            String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_EXPENSE_STATUSES, "status",
                    null));
        }
        if (OacSupport.trimToNull(category) != null) {
            where.append(" AND category = ?");
            args.add(OacSupport.enumValue(category, OacSupport.ADMIN_EXPENSE_CATEGORIES,
                    "category", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_expense" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<AdminExpense> items = jdbc.query("SELECT " + EXPENSE_COLUMNS + " FROM oac_admin_expense"
                        + where + " ORDER BY occurred_on DESC, created_at DESC LIMIT ? OFFSET ?",
                OacAdminRepository.EXPENSE_MAPPER, pageArgs.toArray()).stream()
                .map(this::toExpense).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_expense", tenantId));
    }

    /**
     * 处理报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    public AdminExpense expense(String expenseId) {
        return toExpense(requireExpense(OacSupport.requireTenant(), expenseId));
    }

    /**
     * 创建报销，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 报销
     */
    @Transactional
    public AdminExpense createExpense(AdminExpenseRequest request) {
        String tenantId = OacSupport.requireTenant();
        LocalDate occurredOn = OacSupport.dateOrNull(request.occurredOn(), "occurredOn");
        if (occurredOn == null) {
            throw ApiException.badRequest("occurredOn 不能为空");
        }
        String id = OacSupport.id("aexp");
        String expenseNo = OacSupport.docNo("AE");
        String title = OacSupport.requireText(request.title(), "费用事由", 200);
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_expense (id, tenant_id, expense_no, category, title, amount,
                    occurred_on, department_id, applicant_id, applicant_name, status, description,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, id, tenantId, expenseNo,
                OacSupport.enumValue(request.category(), OacSupport.ADMIN_EXPENSE_CATEGORIES,
                        "category", null),
                title,
                OacSupport.decimal(request.amount(), "amount", 0.01, 99999999),
                Date.valueOf(occurredOn),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.optionalText(request.description(), 1000, "费用说明"), now, now);
        audit.record("OAC_ADMIN_EXPENSE_CREATE", "oac_admin_expense", id,
                "新建行政费用：" + expenseNo + "，" + title);
        return expense(id);
    }

    /**
     * 提交报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    @Transactional
    public AdminExpense submitExpense(String expenseId) {
        String tenantId = OacSupport.requireTenant();
        ExpenseRow current = requireExpense(tenantId, expenseId);
        if (!"DRAFT".equals(current.status())) {
            throw OacSupport.conflict("只有草稿费用可以提交，当前状态："
                    + OacSupport.adminExpenseStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_expense
                   SET status = 'PENDING', submitted_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, now, tenantId, expenseId);
        OacAdminSupport.requireUpdated(rows, "费用申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_EXPENSE_SUBMIT", "oac_admin_expense", expenseId,
                "提交费用审批：" + current.expenseNo());
        return expense(expenseId);
    }

    /**
     * 审批通过报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    @Transactional
    public AdminExpense approveExpense(String expenseId) {
        String tenantId = OacSupport.requireTenant();
        ExpenseRow current = requireExpense(tenantId, expenseId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批费用可以审批，当前状态："
                    + OacSupport.adminExpenseStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_expense
                   SET status = 'APPROVED', approver_id = ?, approver_name = ?, approved_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId,
                expenseId);
        OacAdminSupport.requireUpdated(rows, "费用申请已被处理，请刷新后重试");
        ExpenseRow approved = requireExpense(tenantId, expenseId);
        OacAdminSupport.publishApproved(eventPublisher, "EXPENSE", approved.id(),
                approved.expenseNo(), approved.title(), approved.applicantId(),
                approved.applicantName(), OacSupport.operatorId(), OacSupport.operatorName(),
                approved.amount(), now, tenantId);
        audit.record("OAC_ADMIN_EXPENSE_APPROVE", "oac_admin_expense", expenseId,
                "批准费用申请：" + approved.expenseNo());
        return toExpense(approved);
    }

    /**
     * 驳回报销，入参依次为报销、请求体。
     *
     * @param expenseId 报销
     *
     * @param request 请求体
     *
     * @return 报销
     */
    @Transactional
    public AdminExpense rejectExpense(String expenseId, RejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        ExpenseRow current = requireExpense(tenantId, expenseId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批费用可以驳回，当前状态："
                    + OacSupport.adminExpenseStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_expense
                   SET status = 'REJECTED', approver_id = ?, approver_name = ?, approved_at = ?,
                       reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, reason, now, tenantId,
                expenseId);
        OacAdminSupport.requireUpdated(rows, "费用申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_EXPENSE_REJECT", "oac_admin_expense", expenseId,
                "驳回费用申请：" + current.expenseNo());
        return expense(expenseId);
    }

    // ---------------------------------------------------------------- 报销归集

    /**
     * 处理相关数据，入参依次为期间、状态。
     *
     * @param period 期间
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<AdminExpenseClaim> claims(String period, String status) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(period) != null) {
            where.append(" AND period = ?");
            args.add(period.trim());
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_CLAIM_STATUSES, "status", null));
        }
        return jdbc.query("SELECT " + CLAIM_COLUMNS + " FROM oac_admin_expense_claim" + where
                                + " ORDER BY period DESC, created_at DESC",
                        OacAdminRepository.CLAIM_MAPPER, args.toArray()).stream()
                .map(row -> toClaim(row, true)).toList();
    }

    /**
     * 处理相关数据，入参依次为claimId 入参。
     *
     * @param claimId claimId 入参
     *
     * @return 相关数据
     */
    public AdminExpenseClaim claim(String claimId) {
        return claims(null, null).stream().filter(claim -> claim.id().equals(claimId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("报销批次不存在：" + claimId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AdminExpenseClaim createClaim(ClaimCreateRequest request) {
        String tenantId = OacSupport.requireTenant();
        String period = OacSupport.requireText(request == null ? null : request.period(), "period", 7);
        if (!period.matches("\\d{4}-\\d{2}")) {
            throw ApiException.badRequest("period 必须为 yyyy-MM 格式：" + period);
        }
        LocalDate monthStart = LocalDate.parse(period + "-01");
        LocalDate monthEnd = monthStart.plusMonths(1);
        List<ExpenseRow> candidates = jdbc.query("SELECT " + EXPENSE_COLUMNS
                        + " FROM oac_admin_expense WHERE tenant_id = ? AND status = 'APPROVED'"
                        + " AND claim_id IS NULL AND occurred_on >= ? AND occurred_on < ?"
                        + " ORDER BY occurred_on",
                OacAdminRepository.EXPENSE_MAPPER, tenantId, Date.valueOf(monthStart),
                Date.valueOf(monthEnd));
        if (candidates.isEmpty()) {
            throw ApiException.badRequest("该期间没有可归集的已批准行政费用：" + period);
        }
        BigDecimal totalAmount = candidates.stream().map(ExpenseRow::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String id = OacSupport.id("claim");
        String claimNo = OacSupport.docNo("AC");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_expense_claim (id, tenant_id, claim_no, period,
                    expense_count, total_amount, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'COLLECTED', ?, ?, ?)
                """, id, tenantId, claimNo, period, candidates.size(), totalAmount,
                OacSupport.optionalText(request == null ? null : request.remark(), 500, "备注"),
                now, now);
        jdbc.update("""
                UPDATE oac_admin_expense SET status = 'CLAIMED', claim_id = ?, updated_at = ?
                 WHERE tenant_id = ? AND status = 'APPROVED' AND claim_id IS NULL
                   AND occurred_on >= ? AND occurred_on < ?
                """, id, now, tenantId, Date.valueOf(monthStart), Date.valueOf(monthEnd));
        audit.record("OAC_ADMIN_CLAIM_CREATE", "oac_admin_expense_claim", id,
                "生成报销批次：" + claimNo + "，期间 " + period + "，共 " + candidates.size()
                        + " 笔");
        return claim(id);
    }

    /**
     * 提交相关数据，入参依次为claimId 入参、请求体。
     *
     * @param claimId claimId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AdminExpenseClaim submitClaim(String claimId, ClaimSubmitRequest request) {
        String tenantId = OacSupport.requireTenant();
        ClaimRow current = requireClaim(tenantId, claimId);
        if (!"COLLECTED".equals(current.status())) {
            throw OacSupport.conflict("只有已归集批次可以提交报销，当前状态："
                    + OacSupport.adminClaimStatusLabel(current.status()));
        }
        String reportId = OacSupport.requireText(request == null ? null : request.expenseReportId(),
                "expenseReportId", 64);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_expense_claim
                   SET status = 'SUBMITTED', expense_report_id = ?, submitted_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'COLLECTED'
                """, reportId, now, now, tenantId, claimId);
        OacAdminSupport.requireUpdated(rows, "报销批次已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_CLAIM_SUBMIT", "oac_admin_expense_claim", claimId,
                "提交报销批次：" + current.claimNo() + "，报销单 " + reportId);
        return claim(claimId);
    }

    // ---------------------------------------------------------------- 内部方法

    private ExpenseRow requireExpense(String tenantId, String expenseId) {
        String resolved = OacSupport.requireText(expenseId, "expenseId");
        return jdbc.query("SELECT " + EXPENSE_COLUMNS + " FROM oac_admin_expense"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.EXPENSE_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("行政费用不存在：" + resolved));
    }

    private ClaimRow requireClaim(String tenantId, String claimId) {
        return jdbc.query("SELECT " + CLAIM_COLUMNS + " FROM oac_admin_expense_claim"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.CLAIM_MAPPER, tenantId, claimId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("报销批次不存在：" + claimId));
    }

    private AdminExpenseClaim toClaim(ClaimRow row, boolean withExpenses) {
        List<AdminExpense> expenses = withExpenses ? jdbc.query("SELECT " + EXPENSE_COLUMNS
                        + " FROM oac_admin_expense WHERE tenant_id = ? AND claim_id = ?"
                        + " ORDER BY occurred_on",
                OacAdminRepository.EXPENSE_MAPPER, OacSupport.requireTenant(), row.id()).stream()
                .map(this::toExpense).toList() : List.of();
        return new AdminExpenseClaim(row.id(), row.claimNo(), row.period(), row.expenseCount(),
                row.totalAmount(), row.status(), OacSupport.adminClaimStatusLabel(row.status()),
                row.expenseReportId(), row.submittedAt(), row.reimbursedAt(), row.remark(),
                row.createdAt(), row.updatedAt(), expenses);
    }

    private AdminExpense toExpense(ExpenseRow row) {
        return new AdminExpense(row.id(), row.expenseNo(), row.category(),
                OacSupport.adminExpenseCategoryLabel(row.category()), row.title(), row.amount(),
                row.occurredOn(), row.departmentId(), row.applicantId(), row.applicantName(),
                row.status(), OacSupport.adminExpenseStatusLabel(row.status()), row.description(),
                row.approverId(), row.approverName(), row.approvedAt(), row.rejectReason(),
                row.claimId(), row.submittedAt(), row.createdAt(), row.updatedAt());
    }
}
