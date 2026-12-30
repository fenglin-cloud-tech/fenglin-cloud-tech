package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.CostRow;
import com.fenglin.cloud.pm.dao.PmRepository.InvoiceRow;
import com.fenglin.cloud.pm.dao.PmRepository.MilestoneRow;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.RevenueRow;
import com.fenglin.cloud.pm.dto.PmDtos.Budget;
import com.fenglin.cloud.pm.dto.PmDtos.CostEntry;
import com.fenglin.cloud.pm.dto.PmDtos.CostRequest;
import com.fenglin.cloud.pm.dto.PmDtos.InvoiceIssuedRequest;
import com.fenglin.cloud.pm.dto.PmDtos.InvoicePlan;
import com.fenglin.cloud.pm.dto.PmDtos.InvoicePlanRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ProfitLoss;
import com.fenglin.cloud.pm.dto.PmDtos.Revenue;
import com.fenglin.cloud.pm.dto.PmDtos.RevenueRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 成本与收入：费用/采购成本录入、按里程碑或完工百分比确认收入、开票计划与项目损益。
 * 人工成本由工时审批自动归集，手工成本仅允许费用/采购/其他科目；同一里程碑只允许确认一次收入。
 */
@Service
public class PmFinanceService {

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final PmRevenueRecorder revenueRecorder;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PmFinanceService(JdbcTemplate jdbc, PmProjectService projectService,
                            PmRevenueRecorder revenueRecorder, DomainEventPublisher eventPublisher,
                            AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.revenueRecorder = revenueRecorder;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 成本归集

    /**
     * 处理相关数据，入参依次为项目标识、成本。
     *
     * @param projectId 项目标识
     *
     * @param costType 成本
     *
     * @return 相关数据
     */
    public List<CostEntry> costs(String projectId, String costType) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        String suffix = "";
        if (costType != null && !costType.isBlank()) {
            suffix = " AND cost_type = ?";
            args.add(costType.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, project_id, cost_no, cost_type, source_type, source_id, amount, "
                + "hours, incurred_on, vendor, description, created_by, created_at, "
                + "voucher_no FROM pm_cost_entry WHERE tenant_id = ? AND project_id = ?"
                        + suffix + " ORDER BY incurred_on DESC, cost_no", PmRepository.COST_MAPPER,
                args.toArray()).stream().map(this::toCost).toList();
    }

    /**
     * 创建成本，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 成本
     */
    @Transactional
    public CostEntry createCost(String projectId, CostRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String costType = PmSupport.enumValue(request.costType(), PmSupport.MANUAL_COST_TYPES,
                "成本类型", null);
        BigDecimal amount = PmSupport.requirePositiveAmount(request.amount(), "成本金额");
        BigDecimal hours = PmSupport.hours(request.hours());
        if (hours.signum() < 0) {
            throw ApiException.badRequest("工时数量不能为负数");
        }
        LocalDate incurredOn = PmSupport.date(request.incurredOn(), "发生日期", LocalDate.now());
        String id = PmSupport.id("cost");
        String costNo = nextCostNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_cost_entry (id, tenant_id, project_id, cost_no, cost_type,
                    source_type, source_id, amount, hours, incurred_on, vendor, description,
                    created_by, created_at)
                VALUES (?, ?, ?, ?, ?, 'MANUAL', ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, projectId, costNo, costType, "MANUAL-" + id, amount, hours,
                incurredOn, PmSupport.trimToNull(request.vendor()),
                PmSupport.trimToNull(request.description()), PmSupport.operatorId(), now);
        CostRow row = jdbc.query("SELECT id, tenant_id, project_id, cost_no, cost_type, source_type, source_id, "
                + "amount, hours, incurred_on, vendor, description, created_by, created_at, "
                + "voucher_no FROM pm_cost_entry WHERE tenant_id = ? AND id = ?",
                        PmRepository.COST_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("成本写入失败：" + id));
        publishCostPosted(tenantId, project, row);
        audit(tenantId, "PM_COST_POST", id,
                "项目 " + project.projectNo() + " 录入" + PmSupport.costTypeLabel(costType)
                        + " " + amount + " 元");
        return toCost(row);
    }

    /**
     * 报销审批通过后归集项目成本（C8）：source_type=EXPENSE、source_id=报表 ID，
     * 由唯一索引保证重复投递不重复入账。
     */
    @Transactional
    public CostEntry recordExternalExpenseCost(String tenantId, String projectId, String reportId,
                                               BigDecimal amount, LocalDate incurredOn,
                                               String employeeName, String reportNo) {
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String id = PmSupport.id("cost");
        String costNo = nextCostNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_cost_entry (id, tenant_id, project_id, cost_no, cost_type,
                    source_type, source_id, amount, hours, incurred_on, vendor, description,
                    created_by, created_at)
                VALUES (?, ?, ?, ?, 'EXPENSE', 'EXPENSE', ?, ?, 0, ?, ?, ?, ?, ?)
                """, id, tenantId, projectId, costNo, reportId, PmSupport.amount(amount),
                incurredOn == null ? LocalDate.now() : incurredOn, PmSupport.trimToNull(employeeName),
                "费用报销 " + (reportNo == null ? reportId : reportNo) + " 审批通过归集",
                "system", now);
        CostRow row = jdbc.query("SELECT id, tenant_id, project_id, cost_no, cost_type, source_type, source_id, "
                + "amount, hours, incurred_on, vendor, description, created_by, created_at, "
                + "voucher_no FROM pm_cost_entry WHERE tenant_id = ? AND id = ?",
                        PmRepository.COST_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("成本写入失败：" + id));
        publishCostPosted(tenantId, project, row);
        audit(tenantId, "PM_COST_POST", id, "报销 " + reportNo + " 归集到项目 "
                + project.projectNo() + "，金额 " + amount);
        return toCost(row);
    }

    // ---------------------------------------------------------------- 收入确认

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Revenue> revenues(String projectId) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, revenue_no, method, milestone_id, percent_value, amount,
                               recognized_on, remark, created_by,
                               created_at FROM pm_revenue WHERE tenant_id = ? AND project_id = ?
                        ORDER BY recognized_on DESC, revenue_no
                        """, PmRepository.REVENUE_MAPPER, tenantId, projectId).stream()
                .map(this::toRevenue).toList();
    }

    /**
     * 处理相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Revenue recognizeRevenue(String projectId, RevenueRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String method = PmSupport.enumValue(request.method(), PmSupport.REVENUE_METHODS,
                "收入确认方式", null);
        if (!method.equals(project.revenueMethod())) {
            throw ApiException.badRequest("收入确认方式与项目约定不一致，项目约定："
                    + PmSupport.revenueMethodLabel(project.revenueMethod()));
        }
        LocalDate recognizedOn = PmSupport.date(request.recognizedOn(), "确认日期", LocalDate.now());
        BigDecimal amount;
        BigDecimal percent;
        String milestoneId = PmSupport.trimToNull(request.milestoneId());
        if ("MILESTONE".equals(method)) {
            if (milestoneId == null) {
                throw ApiException.badRequest("按里程碑确认收入必须指定里程碑");
            }
            MilestoneRow milestone = jdbc.query("""
                            SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, weight,
                                   revenue_amount, description, reached_by, reached_at, created_at,
                                   updated_at FROM pm_milestone
                            WHERE tenant_id = ? AND project_id = ? AND id = ?
                            """, PmRepository.MILESTONE_MAPPER, tenantId, projectId, milestoneId)
                    .stream().findFirst()
                    .orElseThrow(() -> ApiException.badRequest("里程碑不存在：" + milestoneId));
            if (!"REACHED".equals(milestone.status())) {
                throw PmSupport.conflict("里程碑尚未达成，不能确认收入：" + milestone.name());
            }
            if (revenueRecorder.existsForMilestone(tenantId, projectId, milestoneId)) {
                throw PmSupport.conflict("该里程碑已确认收入，请勿重复确认");
            }
            percent = request.percent() == null ? milestone.weight()
                    : PmSupport.ratio(request.percent(), "确认比例");
            amount = request.amount() == null ? milestone.revenueAmount()
                    : PmSupport.requirePositiveAmount(request.amount(), "确认金额");
        } else {
            percent = PmSupport.ratio(request.percent(), "完工百分比");
            if (percent.signum() <= 0) {
                throw ApiException.badRequest("完工百分比必须大于 0");
            }
            BigDecimal cumulativePercent = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(percent_value), 0) FROM pm_revenue
                    WHERE tenant_id = ? AND project_id = ? AND method = 'PERCENTAGE'
                    """, BigDecimal.class, tenantId, projectId);
            BigDecimal used = cumulativePercent == null ? BigDecimal.ZERO : cumulativePercent;
            if (used.add(percent).compareTo(BigDecimal.ONE) > 0) {
                throw PmSupport.conflict("累计完工百分比不能超过 100%，已确认 "
                        + used.multiply(new BigDecimal("100")).stripTrailingZeros().toPlainString()
                        + "%");
            }
            amount = request.amount() == null
                    ? PmSupport.amount(project.contractAmount().multiply(percent))
                    : PmSupport.requirePositiveAmount(request.amount(), "确认金额");
        }
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("确认金额必须大于 0");
        }
        BigDecimal recognized = revenueRecorder.recognizedAmount(tenantId, projectId);
        if (project.contractAmount().signum() > 0
                && recognized.add(amount).compareTo(project.contractAmount()) > 0) {
            throw PmSupport.conflict("累计确认收入不能超过合同金额 " + project.contractAmount()
                    + "，已确认 " + recognized);
        }
        RevenueRow row = revenueRecorder.insert(tenantId, project, method, milestoneId, percent,
                amount, recognizedOn, request.remark());
        audit(tenantId, "PM_REVENUE_RECOGNIZE", row.id(),
                "项目 " + project.projectNo() + " 确认收入 " + amount + " 元（"
                        + PmSupport.revenueMethodLabel(method) + "）");
        return toRevenue(row);
    }

    // ---------------------------------------------------------------- 开票计划

    /**
     * 处理发票，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 发票
     */
    public List<InvoicePlan> invoicePlans(String projectId) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, milestone_id, seq_no, name, amount, plan_date, status,
                               invoice_no, invoiced_at, remark, created_at,
                               updated_at FROM pm_invoice_plan WHERE tenant_id = ? AND project_id = ?
                        ORDER BY seq_no
                        """, PmRepository.INVOICE_MAPPER, tenantId, projectId).stream()
                .map(this::toInvoice).toList();
    }

    /**
     * 创建发票，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public InvoicePlan createInvoicePlan(String projectId, InvoicePlanRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String name = PmSupport.requireText(request.name(), "开票节点名称");
        BigDecimal amount = PmSupport.requirePositiveAmount(request.amount(), "开票金额");
        String milestoneId = PmSupport.trimToNull(request.milestoneId());
        if (milestoneId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pm_milestone
                    WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, Integer.class, tenantId, projectId, milestoneId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("里程碑不属于该项目：" + milestoneId);
            }
        }
        Integer maxSeq = jdbc.queryForObject("""
                SELECT COALESCE(MAX(seq_no), 0) FROM pm_invoice_plan
                WHERE tenant_id = ? AND project_id = ?
                """, Integer.class, tenantId, projectId);
        String id = PmSupport.id("inv");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_invoice_plan (id, tenant_id, project_id, milestone_id, seq_no, name,
                    amount, plan_date, status, invoice_no, invoiced_at, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', NULL, NULL, ?, ?, ?)
                """, id, tenantId, projectId, milestoneId, (maxSeq == null ? 0 : maxSeq) + 1, name,
                amount, PmSupport.date(request.planDate(), "计划开票日期", null),
                PmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "PM_INVOICE_PLAN_CREATE", id,
                "项目 " + project.projectNo() + " 新增开票计划 " + name + " " + amount + " 元");
        return toInvoice(jdbc.query("SELECT id, tenant_id, project_id, milestone_id, seq_no, name, amount, "
                + "plan_date, status, invoice_no, invoiced_at, remark, created_at, "
                + "updated_at FROM pm_invoice_plan WHERE tenant_id = ? AND id = ?",
                        PmRepository.INVOICE_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("开票计划写入失败：" + id)));
    }

    /**
     * 处理发票，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public InvoicePlan markInvoiceIssued(String planId, InvoiceIssuedRequest request) {
        String tenantId = PmSupport.requireTenant();
        InvoiceRow row = jdbc.query("SELECT id, tenant_id, project_id, milestone_id, seq_no, name, amount, "
                + "plan_date, status, invoice_no, invoiced_at, remark, created_at, "
                + "updated_at FROM pm_invoice_plan WHERE tenant_id = ? AND id = ?",
                        PmRepository.INVOICE_MAPPER, tenantId, planId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("开票计划不存在：" + planId));
        if (!"PLANNED".equals(row.status())) {
            throw PmSupport.conflict("只有待开票计划可以开票，当前状态："
                    + PmSupport.invoiceStatusLabel(row.status()));
        }
        String invoiceNo = PmSupport.requireText(request == null ? null : request.invoiceNo(),
                "发票号");
        Timestamp invoicedAt = Timestamp.from(PmSupport.instant(
                request == null ? null : request.invoicedAt(), "开票时间", Instant.now()));
        int updated = jdbc.update("""
                UPDATE pm_invoice_plan SET status = 'INVOICED', invoice_no = ?, invoiced_at = ?,
                    remark = COALESCE(?, remark), updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PLANNED'
                """, invoiceNo, invoicedAt,
                request == null ? null : PmSupport.trimToNull(request.remark()), invoicedAt,
                tenantId, planId);
        if (updated == 0) {
            throw PmSupport.conflict("开票计划状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_INVOICE_ISSUED", planId, "开票计划已开票：" + invoiceNo);
        return toInvoice(jdbc.query("SELECT id, tenant_id, project_id, milestone_id, seq_no, name, amount, "
                + "plan_date, status, invoice_no, invoiced_at, remark, created_at, "
                + "updated_at FROM pm_invoice_plan WHERE tenant_id = ? AND id = ?",
                        PmRepository.INVOICE_MAPPER, tenantId, planId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("开票计划不存在：" + planId)));
    }

    // ---------------------------------------------------------------- 项目损益

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public ProfitLoss profitLoss(String projectId) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireProject(tenantId, projectId);
        BigDecimal revenue = revenueRecorder.recognizedAmount(tenantId, projectId);
        Map<String, BigDecimal> costs = new LinkedHashMap<>();
        for (String type : List.of("LABOR", "EXPENSE", "PURCHASE", "OTHER")) {
            costs.put(type, PmSupport.ZERO_AMOUNT);
        }
        jdbc.query("""
                SELECT cost_type, COALESCE(SUM(amount), 0) total FROM pm_cost_entry
                WHERE tenant_id = ? AND project_id = ? GROUP BY cost_type
                """, rs -> {
                    costs.put(rs.getString("cost_type"), PmSupport.amount(rs.getBigDecimal("total")));
                }, tenantId, projectId);
        BigDecimal totalCost = costs.values().stream().reduce(PmSupport.ZERO_AMOUNT,
                BigDecimal::add);
        BigDecimal grossProfit = revenue.subtract(totalCost);
        BigDecimal invoiced = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_invoice_plan
                WHERE tenant_id = ? AND project_id = ? AND status = 'INVOICED'
                """, BigDecimal.class, tenantId, projectId);
        List<Budget> budgets = jdbc.query("""
                        SELECT id, tenant_id, project_id, category, budget_amount, remark, created_at,
                               updated_at FROM pm_project_budget WHERE tenant_id = ? AND project_id = ?
                        ORDER BY category
                        """, PmRepository.BUDGET_MAPPER, tenantId, projectId).stream()
                .map(row -> projectService.toBudget(row)).toList();
        return new ProfitLoss(project.id(), project.projectNo(), project.name(), project.status(),
                project.currency(), PmSupport.amount(project.contractAmount()),
                PmSupport.amount(project.budgetAmount()), revenue, costs.get("LABOR"),
                costs.get("EXPENSE"), costs.get("PURCHASE"), costs.get("OTHER"),
                PmSupport.amount(totalCost), PmSupport.amount(grossProfit),
                PmSupport.margin(grossProfit, revenue), PmSupport.amount(invoiced),
                PmSupport.amount(project.budgetAmount().subtract(totalCost)), budgets);
    }

    // ---------------------------------------------------------------- 内部方法

    private void publishCostPosted(String tenantId, ProjectRow project, CostRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("costEntryId", row.id());
        payload.put("costNo", row.costNo());
        payload.put("tenantId", tenantId);
        payload.put("costType", row.costType());
        payload.put("sourceType", row.sourceType());
        payload.put("sourceId", row.sourceId());
        payload.put("amount", PmSupport.amount(row.amount()));
        payload.put("hours", PmSupport.hours(row.hours()));
        payload.put("incurredOn", PmSupport.dateText(row.incurredOn()));
        payload.put("currency", project.currency());
        payload.put("costCenterId", project.department());
        payload.put("vendor", row.vendor());
        payload.put("description", row.description());
        eventPublisher.publish(PmTopics.COST_POSTED, PmTopics.COST_POSTED, payload);
    }

    private String nextCostNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_cost_entry WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "COST-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsCostNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "COST-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsCostNo(String tenantId, String costNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_cost_entry WHERE tenant_id = ? AND cost_no = ?",
                Integer.class, tenantId, costNo);
        return count != null && count > 0;
    }

    private CostEntry toCost(CostRow row) {
        return new CostEntry(row.id(), row.projectId(), row.costNo(), row.costType(),
                PmSupport.costTypeLabel(row.costType()), row.sourceType(), row.sourceId(),
                PmSupport.amount(row.amount()), PmSupport.hours(row.hours()),
                PmSupport.dateText(row.incurredOn()), row.vendor(), row.description(),
                PmSupport.iso(row.createdAt()));
    }

    private Revenue toRevenue(RevenueRow row) {
        return new Revenue(row.id(), row.projectId(), row.revenueNo(), row.method(),
                PmSupport.revenueMethodLabel(row.method()), row.milestoneId(), row.percent(),
                PmSupport.amount(row.amount()), PmSupport.dateText(row.recognizedOn()),
                row.remark(), PmSupport.iso(row.createdAt()));
    }

    private InvoicePlan toInvoice(InvoiceRow row) {
        return new InvoicePlan(row.id(), row.projectId(), row.milestoneId(), row.seqNo(),
                row.name(), PmSupport.amount(row.amount()), PmSupport.dateText(row.planDate()),
                row.status(), PmSupport.invoiceStatusLabel(row.status()), row.invoiceNo(),
                PmSupport.iso(row.invoicedAt()), row.remark(), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_finance", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
