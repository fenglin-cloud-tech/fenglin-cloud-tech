package com.fenglin.cloud.pm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 项目域接口数据传输对象：字段与 ecosystem/contracts/openapi/pm.yaml 一一对应。
 * 金额为 BigDecimal（DECIMAL(20,2)），工时为 DECIMAL(10,2)，比例为小数（0.20 = 20%）。
 */
public final class PmDtos {

    private PmDtos() {
    }

    /** 通用动作请求：审批意见 / 驳回、终止原因。 */
    public record ActionRequest(String comment, String reason) {
    }

    // ---------------------------------------------------------------- 立项与计划

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Project(String id, String projectNo, String name, String projectType,
                          String projectTypeLabel, String customerId, String customerName,
                          String managerId, String managerName, String department, String status,
                          String statusLabel, String priority, String priorityLabel,
                          String plannedStart, String plannedEnd, BigDecimal contractAmount,
                          BigDecimal budgetAmount, BigDecimal defaultHourlyRate,
                          String revenueMethod, String revenueMethodLabel, String currency,
                          String description, String approvalNote, String approvedBy,
                          String approvedAt, String rejectReason, String createdAt,
                          String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record ProjectRequest(@NotBlank String name, String projectType, String customerId,
                                 String customerName, String managerId, String managerName,
                                 String department, String priority, String plannedStart,
                                 String plannedEnd, BigDecimal contractAmount,
                                 BigDecimal budgetAmount, BigDecimal defaultHourlyRate,
                                 String revenueMethod, String description) {
    }

    /**
     * 分页记录，作为项目管理域内部传递的数据载体。
     */
    public record ProjectPage(List<Project> items, int total, int page, int size,
                              Map<String, Integer> statusCounts) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Charter(String id, String projectId, int version, String background,
                          String objectives, String scope, String deliverables,
                          String successCriteria, String assumptions, String constraints,
                          String status, String statusLabel, String confirmedBy,
                          String confirmedAt, String createdAt, String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record CharterRequest(String background, String objectives, String scope,
                                 String deliverables, String successCriteria, String assumptions,
                                 String constraints, String status) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record WbsNode(String id, String projectId, String parentId, String code, String name,
                          int level, int sortOrder, BigDecimal weight, String description,
                          String createdAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record WbsRequest(String parentId, @NotBlank String code, @NotBlank String name, BigDecimal weight,
                             String description) {
    }

    /**
     * 任务记录，作为项目管理域内部传递的数据载体。
     */
    public record Task(String id, String projectId, String wbsId, String taskNo, String name,
                       String assigneeId, String assigneeName, String status, String statusLabel,
                       String priority, String priorityLabel, int progress, String plannedStart,
                       String plannedEnd, String actualStart, String actualEnd,
                       BigDecimal estimatedHours, BigDecimal actualHours, String description,
                       String createdAt, String updatedAt) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record TaskRequest(String wbsId, @NotBlank String name, String assigneeId, String assigneeName,
                              String priority, Integer progress, String plannedStart,
                              String plannedEnd, BigDecimal estimatedHours, String description) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record TaskStatusRequest(String status, Integer progress, String comment) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Milestone(String id, String projectId, String name, String plannedDate,
                            String actualDate, String status, String statusLabel,
                            BigDecimal weight, BigDecimal revenueAmount, String description,
                            String reachedBy, String reachedAt, String createdAt,
                            String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record MilestoneRequest(@NotBlank String name, String plannedDate, BigDecimal weight,
                                   BigDecimal revenueAmount, String description) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record MilestoneReachRequest(String actualDate, String comment) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Dependency(String id, String projectId, String predecessorType,
                             String predecessorId, String predecessorName, String successorType,
                             String successorId, String successorName, String dependencyType,
                             int lagDays, String createdAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record DependencyRequest(String predecessorType, @NotBlank String predecessorId,
                                    String successorType, @NotBlank String successorId,
                                    String dependencyType, Integer lagDays) {
    }

    /**
     * 项目记录，作为项目管理域内部传递的数据载体。
     */
    public record BaselineItem(String id, String itemType, String itemId, String itemName,
                               String plannedStart, String plannedEnd, BigDecimal plannedHours,
                               BigDecimal plannedCost) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Baseline(String id, String projectId, int version, String name,
                           String baselineDate, String status, String statusLabel,
                           BigDecimal totalHours, BigDecimal totalCost, String description,
                           String approvedBy, String approvedAt, String createdAt,
                           List<BaselineItem> items) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record BaselineRequest(@NotBlank String name, String baselineDate, String description) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record ResourcePlan(String id, String projectId, String roleName, String userId,
                               String userName, BigDecimal plannedHours, BigDecimal hourlyRate,
                               BigDecimal plannedCost, String startDate, String endDate,
                               String remark, String createdAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record ResourcePlanRequest(@NotBlank String roleName, String userId, String userName,
                                      BigDecimal plannedHours, BigDecimal hourlyRate,
                                      String startDate, String endDate, String remark) {
    }

    /**
     * 预算记录，作为项目管理域内部传递的数据载体。
     */
    public record Budget(String id, String projectId, String category, String categoryLabel,
                         BigDecimal budgetAmount, String remark, String updatedAt) {
    }

    /**
     * 预算请求体，字段与契约 schema 一一对应。
     */
    public record BudgetRequest(String category, BigDecimal budgetAmount, String remark) {
    }

    // ---------------------------------------------------------------- 执行与工时

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record TimesheetEntryInput(String taskId, String workDate, BigDecimal hours,
                                      BigDecimal hourlyRate, String workContent,
                                      Boolean billable) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record TimesheetEntry(String id, String taskId, String taskName, String workDate,
                                 BigDecimal hours, BigDecimal hourlyRate, BigDecimal amount,
                                 String workContent, boolean billable) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record TimesheetRequest(String projectId, String userId, String userName,
                                   @NotBlank String weekStart, String remark,
                                   List<TimesheetEntryInput> entries) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Timesheet(String id, String projectId, String timesheetNo, String userId,
                            String userName, String weekStart, String weekEnd, String status,
                            String statusLabel, BigDecimal totalHours, BigDecimal laborCost,
                            String approver, String submittedAt, String approvedAt,
                            String rejectReason, String remark, List<TimesheetEntry> entries,
                            String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为项目管理域内部传递的数据载体。
     */
    public record TimesheetPage(List<Timesheet> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Issue(String id, String projectId, String taskId, String issueNo,
                        String itemType, String title, String description, String severity,
                        String status, String statusLabel, String ownerId, String ownerName,
                        String dueDate, String raisedOn, String resolvedOn, String resolution,
                        String createdAt, String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record IssueRequest(String taskId, String itemType, @NotBlank String title, String description,
                               String severity, String ownerId, String ownerName, String dueDate) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record IssueStatusRequest(String status, String resolution) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Change(String id, String projectId, String crNo, String title,
                         String description, String impactScope, BigDecimal impactCost,
                         int impactDays, String status, String statusLabel, String requesterId,
                         String requesterName, String approver, String decidedAt,
                         String decisionNote, String createdAt, String updatedAt) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record ChangeRequestInput(String title, String description, String impactScope,
                                     BigDecimal impactCost, Integer impactDays) {
    }

    // ---------------------------------------------------------------- 成本与收入

    /**
     * 成本记录，作为项目管理域内部传递的数据载体。
     */
    public record CostEntry(String id, String projectId, String costNo, String costType,
                            String costTypeLabel, String sourceType, String sourceId,
                            BigDecimal amount, BigDecimal hours, String incurredOn, String vendor,
                            String description, String createdAt) {
    }

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostRequest(String costType, BigDecimal amount, BigDecimal hours,
                              String incurredOn, String vendor, String description) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Revenue(String id, String projectId, String revenueNo, String method,
                          String methodLabel, String milestoneId, BigDecimal percent,
                          BigDecimal amount, String recognizedOn, String remark,
                          String createdAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record RevenueRequest(String method, String milestoneId, BigDecimal percent,
                                 BigDecimal amount, String recognizedOn, String remark) {
    }

    /**
     * 发票记录，作为项目管理域内部传递的数据载体。
     */
    public record InvoicePlan(String id, String projectId, String milestoneId, int seqNo,
                              String name, BigDecimal amount, String planDate, String status,
                              String statusLabel, String invoiceNo, String invoicedAt,
                              String remark, String createdAt, String updatedAt) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoicePlanRequest(String milestoneId, @NotBlank String name, BigDecimal amount,
                                     String planDate, String remark) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceIssuedRequest(String invoiceNo, String invoicedAt, String remark) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record ProfitLoss(String projectId, String projectNo, String name, String status,
                             String currency, BigDecimal contractAmount, BigDecimal budgetAmount,
                             BigDecimal recognizedRevenue, BigDecimal laborCost,
                             BigDecimal expenseCost, BigDecimal purchaseCost, BigDecimal otherCost,
                             BigDecimal totalCost, BigDecimal grossProfit, BigDecimal grossMargin,
                             BigDecimal invoicedAmount, BigDecimal budgetVariance,
                             List<Budget> budgets) {
    }
}
