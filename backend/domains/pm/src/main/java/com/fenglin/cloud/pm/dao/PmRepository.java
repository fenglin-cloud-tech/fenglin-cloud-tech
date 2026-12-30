package com.fenglin.cloud.pm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 项目域持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 * 业务读写 SQL 位于各领域服务，此处只保留跨服务复用的行记录与映射器。
 */
public final class PmRepository {

    private PmRepository() {
    }

    /**
     * ProjectRow 行模型。
     */
    public record ProjectRow(String id, String projectNo, String name, String projectType,
                      String customerId, String customerName, String managerId, String managerName,
                      String department, String status, String priority, LocalDate plannedStart,
                      LocalDate plannedEnd, BigDecimal contractAmount, BigDecimal budgetAmount,
                      BigDecimal defaultHourlyRate, String revenueMethod, String currency,
                      String description, String approvalNote, String approvedBy,
                      Timestamp approvedAt, String rejectReason, String createdBy,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * CharterRow 行模型。
     */
    public record CharterRow(String id, String projectId, int version, String background,
                      String objectives, String scope, String deliverables, String successCriteria,
                      String assumptions, String constraints, String status, String confirmedBy,
                      Timestamp confirmedAt, String createdBy,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * WbsRow 行模型。
     */
    public record WbsRow(String id, String projectId, String parentId, String code, String name,
                  int level, int sortOrder, BigDecimal weight, String description,
                  Timestamp createdAt) {
    }

    /**
     * TaskRow 行模型。
     */
    public record TaskRow(String id, String projectId, String wbsId, String taskNo, String name,
                   String assigneeId, String assigneeName, String status, String priority,
                   int progress, LocalDate plannedStart, LocalDate plannedEnd,
                   LocalDate actualStart, LocalDate actualEnd, BigDecimal estimatedHours,
                   BigDecimal actualHours, String description, String createdBy,
                   Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MilestoneRow 行模型。
     */
    public record MilestoneRow(String id, String projectId, String name, LocalDate plannedDate,
                        LocalDate actualDate, String status, BigDecimal weight,
                        BigDecimal revenueAmount, String description, String reachedBy,
                        Timestamp reachedAt, Timestamp createdAt,
                        Timestamp updatedAt) {
    }

    /**
     * DependencyRow 行模型。
     */
    public record DependencyRow(String id, String projectId, String predecessorType,
                         String predecessorId, String successorType, String successorId,
                         String dependencyType, int lagDays, Timestamp createdAt) {
    }

    /**
     * BaselineRow 行模型。
     */
    public record BaselineRow(String id, String projectId, int version, String name,
                       LocalDate baselineDate, String status, BigDecimal totalHours,
                       BigDecimal totalCost, String description, String approvedBy,
                       Timestamp approvedAt, String createdBy,
                       Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * BaselineItemRow 行模型。
     */
    public record BaselineItemRow(String id, String baselineId, String itemType, String itemId,
                           String itemName, LocalDate plannedStart, LocalDate plannedEnd,
                           BigDecimal plannedHours, BigDecimal plannedCost) {
    }

    /**
     * ResourceRow 行模型。
     */
    public record ResourceRow(String id, String projectId, String roleName, String userId,
                       String userName, BigDecimal plannedHours, BigDecimal hourlyRate,
                       BigDecimal plannedCost, LocalDate startDate, LocalDate endDate,
                       String remark, Timestamp createdAt) {
    }

    /**
     * BudgetRow 行模型。
     */
    public record BudgetRow(String id, String projectId, String category, BigDecimal budgetAmount,
                     String remark, Timestamp updatedAt) {
    }

    /**
     * TimesheetRow 行模型。
     */
    public record TimesheetRow(String id, String projectId, String timesheetNo, String userId,
                        String userName, LocalDate weekStart, LocalDate weekEnd, String status,
                        BigDecimal totalHours, BigDecimal laborCost, String approver,
                        Timestamp submittedAt, Timestamp approvedAt,
                        String rejectReason, String remark, String createdBy,
                        Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TimesheetEntryRow 行模型。
     */
    public record TimesheetEntryRow(String id, String taskId, String taskName, LocalDate workDate,
                             BigDecimal hours, BigDecimal hourlyRate, BigDecimal amount,
                             String workContent, boolean billable) {
    }

    /**
     * CostRow 行模型。
     */
    public record CostRow(String id, String projectId, String costNo, String costType, String sourceType,
                   String sourceId, BigDecimal amount, BigDecimal hours, LocalDate incurredOn,
                   String vendor, String description, String createdBy,
                   Timestamp createdAt) {
    }

    /**
     * RevenueRow 行模型。
     */
    public record RevenueRow(String id, String projectId, String revenueNo, String method,
                      String milestoneId, BigDecimal percent, BigDecimal amount,
                      LocalDate recognizedOn, String remark, String createdBy,
                      Timestamp createdAt) {
    }

    /**
     * InvoiceRow 行模型。
     */
    public record InvoiceRow(String id, String projectId, String milestoneId, int seqNo, String name,
                      BigDecimal amount, LocalDate planDate, String status, String invoiceNo,
                      Timestamp invoicedAt, String remark,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * IssueRow 行模型。
     */
    public record IssueRow(String id, String projectId, String taskId, String issueNo, String itemType,
                    String title, String description, String severity, String status,
                    String ownerId, String ownerName, LocalDate dueDate, LocalDate raisedOn,
                    LocalDate resolvedOn, String resolution, String createdBy,
                    Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ChangeRow 行模型。
     */
    public record ChangeRow(String id, String projectId, String crNo, String title, String description,
                     String impactScope, BigDecimal impactCost, int impactDays, String status,
                     String requesterId, String requesterName, String approver,
                     Timestamp decidedAt, String decisionNote,
                     Timestamp createdAt, Timestamp updatedAt) {
    }

    public static final RowMapper<ProjectRow> PROJECT_MAPPER = (rs, i) -> new ProjectRow(
            rs.getString("id"), rs.getString("project_no"), rs.getString("name"),
            rs.getString("project_type"), rs.getString("customer_id"),
            rs.getString("customer_name"), rs.getString("manager_id"),
            rs.getString("manager_name"), rs.getString("department"), rs.getString("status"),
            rs.getString("priority"), localDate(rs, "planned_start"),
            localDate(rs, "planned_end"), rs.getBigDecimal("contract_amount"),
            rs.getBigDecimal("budget_amount"), rs.getBigDecimal("default_hourly_rate"),
            rs.getString("revenue_method"), rs.getString("currency"), rs.getString("description"),
            rs.getString("approval_note"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<CharterRow> CHARTER_MAPPER = (rs, i) -> new CharterRow(
            rs.getString("id"), rs.getString("project_id"), rs.getInt("version"),
            rs.getString("background"), rs.getString("objectives"), rs.getString("scope_text"),
            rs.getString("deliverables"), rs.getString("success_criteria"),
            rs.getString("assumptions"), rs.getString("constraint_notes"), rs.getString("status"),
            rs.getString("confirmed_by"), rs.getTimestamp("confirmed_at"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<WbsRow> WBS_MAPPER = (rs, i) -> new WbsRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("parent_id"),
            rs.getString("code"), rs.getString("name"), rs.getInt("wbs_level"),
            rs.getInt("sort_order"), rs.getBigDecimal("weight"), rs.getString("description"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<TaskRow> TASK_MAPPER = (rs, i) -> new TaskRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("wbs_id"),
            rs.getString("task_no"), rs.getString("name"), rs.getString("assignee_id"),
            rs.getString("assignee_name"), rs.getString("status"), rs.getString("priority"),
            rs.getInt("progress"), localDate(rs, "planned_start"),
            localDate(rs, "planned_end"), localDate(rs, "actual_start"),
            localDate(rs, "actual_end"), rs.getBigDecimal("estimated_hours"),
            rs.getBigDecimal("actual_hours"), rs.getString("description"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<MilestoneRow> MILESTONE_MAPPER = (rs, i) -> new MilestoneRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("name"),
            localDate(rs, "planned_date"), localDate(rs, "actual_date"), rs.getString("status"),
            rs.getBigDecimal("weight"), rs.getBigDecimal("revenue_amount"),
            rs.getString("description"), rs.getString("reached_by"),
            rs.getTimestamp("reached_at"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<DependencyRow> DEPENDENCY_MAPPER = (rs, i) -> new DependencyRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("predecessor_type"),
            rs.getString("predecessor_id"), rs.getString("successor_type"),
            rs.getString("successor_id"), rs.getString("dependency_type"),
            rs.getInt("lag_days"), rs.getTimestamp("created_at"));

    public static final RowMapper<BaselineRow> BASELINE_MAPPER = (rs, i) -> new BaselineRow(
            rs.getString("id"), rs.getString("project_id"), rs.getInt("version"),
            rs.getString("name"), localDate(rs, "baseline_date"), rs.getString("status"),
            rs.getBigDecimal("total_hours"), rs.getBigDecimal("total_cost"),
            rs.getString("description"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<BaselineItemRow> BASELINE_ITEM_MAPPER = (rs, i) -> new BaselineItemRow(
            rs.getString("id"), rs.getString("baseline_id"), rs.getString("item_type"),
            rs.getString("item_id"), rs.getString("item_name"), localDate(rs, "planned_start"),
            localDate(rs, "planned_end"), rs.getBigDecimal("planned_hours"),
            rs.getBigDecimal("planned_cost"));

    public static final RowMapper<ResourceRow> RESOURCE_MAPPER = (rs, i) -> new ResourceRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("role_name"),
            rs.getString("user_id"), rs.getString("user_name"),
            rs.getBigDecimal("planned_hours"), rs.getBigDecimal("hourly_rate"),
            rs.getBigDecimal("planned_cost"), localDate(rs, "start_date"),
            localDate(rs, "end_date"), rs.getString("remark"), rs.getTimestamp("created_at"));

    public static final RowMapper<BudgetRow> BUDGET_MAPPER = (rs, i) -> new BudgetRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("category"),
            rs.getBigDecimal("budget_amount"), rs.getString("remark"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<TimesheetRow> TIMESHEET_MAPPER = (rs, i) -> new TimesheetRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("timesheet_no"),
            rs.getString("user_id"), rs.getString("user_name"), localDate(rs, "week_start"),
            localDate(rs, "week_end"), rs.getString("status"), rs.getBigDecimal("total_hours"),
            rs.getBigDecimal("labor_cost"), rs.getString("approver"),
            rs.getTimestamp("submitted_at"), rs.getTimestamp("approved_at"),
            rs.getString("reject_reason"), rs.getString("remark"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<TimesheetEntryRow> TIMESHEET_ENTRY_MAPPER = (rs, i) ->
            new TimesheetEntryRow(
                    rs.getString("id"), rs.getString("task_id"), rs.getString("task_name"),
                    localDate(rs, "work_date"), rs.getBigDecimal("hours"),
                    rs.getBigDecimal("hourly_rate"), rs.getBigDecimal("amount"),
                    rs.getString("work_content"), rs.getBoolean("billable"));

    public static final RowMapper<CostRow> COST_MAPPER = (rs, i) -> new CostRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("cost_no"),
            rs.getString("cost_type"), rs.getString("source_type"), rs.getString("source_id"),
            rs.getBigDecimal("amount"), rs.getBigDecimal("hours"),
            localDate(rs, "incurred_on"), rs.getString("vendor"), rs.getString("description"),
            rs.getString("created_by"), rs.getTimestamp("created_at"));

    public static final RowMapper<RevenueRow> REVENUE_MAPPER = (rs, i) -> new RevenueRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("revenue_no"),
            rs.getString("method"), rs.getString("milestone_id"),
            rs.getBigDecimal("percent_value"), rs.getBigDecimal("amount"),
            localDate(rs, "recognized_on"), rs.getString("remark"), rs.getString("created_by"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<InvoiceRow> INVOICE_MAPPER = (rs, i) -> new InvoiceRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("milestone_id"),
            rs.getInt("seq_no"), rs.getString("name"), rs.getBigDecimal("amount"),
            localDate(rs, "plan_date"), rs.getString("status"), rs.getString("invoice_no"),
            rs.getTimestamp("invoiced_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<IssueRow> ISSUE_MAPPER = (rs, i) -> new IssueRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("task_id"),
            rs.getString("issue_no"), rs.getString("item_type"), rs.getString("title"),
            rs.getString("description"), rs.getString("severity"), rs.getString("status"),
            rs.getString("owner_id"), rs.getString("owner_name"), localDate(rs, "due_date"),
            localDate(rs, "raised_on"), localDate(rs, "resolved_on"),
            rs.getString("resolution"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ChangeRow> CHANGE_MAPPER = (rs, i) -> new ChangeRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("cr_no"),
            rs.getString("title"), rs.getString("description"), rs.getString("impact_scope"),
            rs.getBigDecimal("impact_cost"), rs.getInt("impact_days"), rs.getString("status"),
            rs.getString("requester_id"), rs.getString("requester_name"),
            rs.getString("approver"), rs.getTimestamp("decided_at"),
            rs.getString("decision_note"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
