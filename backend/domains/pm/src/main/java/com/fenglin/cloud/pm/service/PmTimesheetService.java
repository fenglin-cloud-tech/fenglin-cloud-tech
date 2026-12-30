package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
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
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.TaskRow;
import com.fenglin.cloud.pm.dao.PmRepository.TimesheetEntryRow;
import com.fenglin.cloud.pm.dao.PmRepository.TimesheetRow;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Timesheet;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetEntry;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetEntryInput;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetPage;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 执行与工时（工时部分）：工时填报与审批。审批通过时按工时费率在同一事务内归集人工成本、
 * 回写任务实际工时，并投递 {@code fl.pm.timesheet.approved.v1} 与 {@code fl.pm.cost.posted.v1}；
 * 状态守卫保证重复审批返回 409 且事件不重复投递。
 */
@Service
public class PmTimesheetService {

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PmTimesheetService(JdbcTemplate jdbc, PmProjectService projectService,
                              DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    public TimesheetPage timesheets(String projectId, String status, String userId, String page,
                                    String size) {
        String tenantId = PmSupport.requireTenant();
        int currentPage = PmSupport.page(page);
        int pageSize = PmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (projectId != null && !projectId.isBlank()) {
            where.append(" AND project_id = ?");
            args.add(projectId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (userId != null && !userId.isBlank()) {
            where.append(" AND user_id = ?");
            args.add(userId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM pm_timesheet" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Timesheet> items = jdbc.query("SELECT id, tenant_id, project_id, timesheet_no, user_id, user_name, "
                + "week_start, week_end, status, total_hours, labor_cost, approver, submitted_at, approved_at, "
                + "reject_reason, remark, created_by, created_at, updated_at FROM pm_timesheet" + where
                        + " ORDER BY timesheet_no DESC LIMIT ? OFFSET ?",
                PmRepository.TIMESHEET_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toTimesheet(row, null)).toList();
        return new TimesheetPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为timesheetId 入参。
     *
     * @param timesheetId timesheetId 入参
     *
     * @return 明细
     */
    public Timesheet detail(String timesheetId) {
        String tenantId = PmSupport.requireTenant();
        TimesheetRow row = requireTimesheet(tenantId, timesheetId);
        return toTimesheet(row, entries(tenantId, timesheetId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Timesheet create(TimesheetRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, request.projectId());
        LocalDate weekStart = PmSupport.requireDate(request.weekStart(), "周开始日期");
        LocalDate weekEnd = weekStart.plusDays(6);
        List<TimesheetEntryInput> inputs = request.entries();
        if (inputs == null || inputs.isEmpty()) {
            throw ApiException.badRequest("工时单至少需要一条工时明细");
        }
        String userId = PmSupport.defaultIfBlank(request.userId(), PmSupport.operatorId());
        String userName = PmSupport.defaultIfBlank(request.userName(), PmSupport.operatorName());
        BigDecimal defaultRate = resourceRate(tenantId, project, userId);
        List<PreparedEntry> prepared = new ArrayList<>();
        BigDecimal totalHours = PmSupport.ZERO_HOURS;
        BigDecimal laborCost = PmSupport.ZERO_AMOUNT;
        for (TimesheetEntryInput input : inputs) {
            LocalDate workDate = PmSupport.requireDate(input.workDate(), "工作日期");
            if (workDate.isBefore(weekStart) || workDate.isAfter(weekEnd)) {
                throw ApiException.badRequest("工作日期必须在 " + weekStart + " 至 " + weekEnd
                        + " 之间：" + workDate);
            }
            BigDecimal hours = PmSupport.entryHours(input.hours());
            String taskId = PmSupport.trimToNull(input.taskId());
            String taskName = null;
            if (taskId != null) {
                TaskRow task = jdbc.query("""
                                SELECT id, tenant_id, project_id, wbs_id, task_no, name, assignee_id, assignee_name,
                                       status, priority, progress, planned_start, planned_end, actual_start,
                                       actual_end, estimated_hours, actual_hours, description, created_by,
                                       created_at, updated_at FROM pm_task
                                WHERE tenant_id = ? AND project_id = ? AND id = ?
                                """, PmRepository.TASK_MAPPER, tenantId, project.id(), taskId)
                        .stream().findFirst()
                        .orElseThrow(() -> ApiException.badRequest("任务不属于该项目：" + taskId));
                taskName = task.name();
            }
            BigDecimal hourlyRate = input.hourlyRate() == null ? defaultRate
                    : PmSupport.rate(input.hourlyRate());
            BigDecimal amount = PmSupport.money(hours, hourlyRate);
            prepared.add(new PreparedEntry(taskId, taskName, workDate, hours, hourlyRate, amount,
                    PmSupport.trimToNull(input.workContent()),
                    input.billable() == null || input.billable()));
            totalHours = totalHours.add(hours);
            laborCost = laborCost.add(amount);
        }
        String id = PmSupport.id("ts");
        String timesheetNo = nextTimesheetNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_timesheet (id, tenant_id, project_id, timesheet_no, user_id,
                    user_name, week_start, week_end, status, total_hours, labor_cost, approver,
                    submitted_at, approved_at, reject_reason, remark, created_by, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, NULL, NULL, NULL, NULL, ?, ?, ?, ?)
                """, id, tenantId, project.id(), timesheetNo, userId, userName, weekStart, weekEnd,
                PmSupport.hours(totalHours), PmSupport.amount(laborCost),
                PmSupport.trimToNull(request.remark()), PmSupport.operatorId(), now, now);
        for (PreparedEntry entry : prepared) {
            jdbc.update("""
                    INSERT INTO pm_timesheet_entry (id, tenant_id, timesheet_id, project_id, task_id,
                        task_name, work_date, hours, hourly_rate, amount, work_content, billable,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, PmSupport.id("tse"), tenantId, id, project.id(), entry.taskId(),
                    entry.taskName(), entry.workDate(), entry.hours(), entry.hourlyRate(),
                    entry.amount(), entry.workContent(), entry.billable(), now);
        }
        audit(tenantId, "PM_TIMESHEET_CREATE", id,
                "项目 " + project.projectNo() + " 新建工时单 " + timesheetNo
                        + "，合计 " + totalHours + " 小时 / " + laborCost + " 元");
        return detail(id);
    }

    /**
     * 提交相关数据，入参依次为timesheetId 入参。
     *
     * @param timesheetId timesheetId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Timesheet submit(String timesheetId) {
        String tenantId = PmSupport.requireTenant();
        TimesheetRow row = requireTimesheet(tenantId, timesheetId);
        if (!"DRAFT".equals(row.status()) && !"REJECTED".equals(row.status())) {
            throw PmSupport.conflict("只有草稿或已驳回工时单可以提交，当前状态："
                    + PmSupport.timesheetStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_timesheet SET status = 'SUBMITTED', submitted_at = ?, reject_reason = NULL,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'REJECTED')
                """, now, now, tenantId, timesheetId);
        if (updated == 0) {
            throw PmSupport.conflict("工时单状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_TIMESHEET_SUBMIT", timesheetId,
                "工时单 " + row.timesheetNo() + " 提交审批");
        return detail(timesheetId);
    }

    /**
     * 工时审批通过：归集人工成本（唯一来源键防重复）、回写任务实际工时、投递两个领域事件。
     */
    @Transactional
    public Timesheet approve(String timesheetId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        TimesheetRow row = requireTimesheet(tenantId, timesheetId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批工时单可以审批，当前状态："
                    + PmSupport.timesheetStatusLabel(row.status()));
        }
        ProjectRow project = projectService.requireProject(tenantId, row.projectId());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_timesheet SET status = 'APPROVED', approver = ?, approved_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, PmSupport.operatorId(), now, now, tenantId, timesheetId);
        if (updated == 0) {
            throw PmSupport.conflict("工时单状态已变化，请刷新后重试");
        }
        List<TimesheetEntryRow> entries = entries(tenantId, timesheetId);
        for (TimesheetEntryRow entry : entries) {
            if (entry.taskId() != null) {
                jdbc.update("""
                        UPDATE pm_task SET actual_hours = actual_hours + ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, PmSupport.hours(entry.hours()), now, tenantId, entry.taskId());
            }
        }
        CostRow cost = insertLaborCost(tenantId, project, row, now);
        publishTimesheetApproved(tenantId, project, row);
        publishCostPosted(tenantId, project, cost);
        audit(tenantId, "PM_TIMESHEET_APPROVE", timesheetId,
                "工时单 " + row.timesheetNo() + " 审批通过，人工成本 " + row.laborCost() + " 元");
        return detail(timesheetId);
    }

    /**
     * 驳回相关数据，入参依次为timesheetId 入参、请求体。
     *
     * @param timesheetId timesheetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Timesheet reject(String timesheetId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        TimesheetRow row = requireTimesheet(tenantId, timesheetId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批工时单可以驳回，当前状态："
                    + PmSupport.timesheetStatusLabel(row.status()));
        }
        String reason = PmSupport.requireText(request == null ? null : request.reason(), "驳回原因");
        int updated = jdbc.update("""
                UPDATE pm_timesheet SET status = 'REJECTED', reject_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, reason, Timestamp.from(Instant.now()), tenantId, timesheetId);
        if (updated == 0) {
            throw PmSupport.conflict("工时单状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_TIMESHEET_REJECT", timesheetId,
                "工时单 " + row.timesheetNo() + " 驳回，原因：" + reason);
        return detail(timesheetId);
    }

    // ---------------------------------------------------------------- 内部方法

    private TimesheetRow requireTimesheet(String tenantId, String timesheetId) {
        return jdbc.query("SELECT id, tenant_id, project_id, timesheet_no, user_id, user_name, week_start, week_end, "
                + "status, total_hours, labor_cost, approver, submitted_at, approved_at, reject_reason, remark, "
                + "created_by, created_at, updated_at FROM pm_timesheet WHERE tenant_id = ? AND id = ?",
                        PmRepository.TIMESHEET_MAPPER, tenantId, timesheetId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("工时单不存在：" + timesheetId));
    }

    private List<TimesheetEntryRow> entries(String tenantId, String timesheetId) {
        return jdbc.query("""
                        SELECT id, tenant_id, timesheet_id, project_id, task_id, task_name, work_date, hours,
                               hourly_rate, amount, work_content, billable, created_at FROM pm_timesheet_entry
                        WHERE tenant_id = ? AND timesheet_id = ? ORDER BY work_date, id
                        """, PmRepository.TIMESHEET_ENTRY_MAPPER, tenantId, timesheetId);
    }

    private BigDecimal resourceRate(String tenantId, ProjectRow project, String userId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, role_name, user_id, user_name, planned_hours, hourly_rate,
                               planned_cost, start_date, end_date, remark, created_at,
                               updated_at FROM pm_resource_plan
                        WHERE tenant_id = ? AND project_id = ? AND user_id = ?
                        ORDER BY created_at LIMIT 1
                        """, PmRepository.RESOURCE_MAPPER, tenantId, project.id(), userId).stream()
                .findFirst()
                .map(row -> PmSupport.rate(row.hourlyRate()))
                .orElseGet(() -> PmSupport.rate(project.defaultHourlyRate()));
    }

    private CostRow insertLaborCost(String tenantId, ProjectRow project, TimesheetRow timesheet,
                                    Timestamp now) {
        String id = PmSupport.id("cost");
        String costNo = nextCostNo(tenantId);
        try {
            jdbc.update("""
                    INSERT INTO pm_cost_entry (id, tenant_id, project_id, cost_no, cost_type,
                        source_type, source_id, amount, hours, incurred_on, vendor, description,
                        created_by, created_at)
                    VALUES (?, ?, ?, ?, 'LABOR', 'TIMESHEET', ?, ?, ?, ?, NULL, ?, ?, ?)
                    """, id, tenantId, project.id(), costNo, timesheet.id(),
                    PmSupport.amount(timesheet.laborCost()), PmSupport.hours(timesheet.totalHours()),
                    timesheet.weekEnd(), "工时审批归集人工成本", PmSupport.operatorId(), now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("该工时单人工成本已归集，请勿重复入账");
        }
        return jdbc.query("SELECT id, tenant_id, project_id, cost_no, cost_type, source_type, source_id, amount, "
                + "hours, incurred_on, vendor, description, created_by, created_at, "
                + "voucher_no FROM pm_cost_entry WHERE tenant_id = ? AND id = ?",
                        PmRepository.COST_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("人工成本写入失败：" + id));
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

    private void publishTimesheetApproved(String tenantId, ProjectRow project, TimesheetRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("timesheetId", row.id());
        payload.put("timesheetNo", row.timesheetNo());
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("tenantId", tenantId);
        payload.put("userId", row.userId());
        payload.put("userName", row.userName());
        payload.put("weekStart", PmSupport.dateText(row.weekStart()));
        payload.put("weekEnd", PmSupport.dateText(row.weekEnd()));
        payload.put("totalHours", PmSupport.hours(row.totalHours()));
        payload.put("laborCost", PmSupport.amount(row.laborCost()));
        payload.put("currency", project.currency());
        payload.put("approvedBy", row.approver());
        payload.put("approvedAt", PmSupport.iso(row.approvedAt()));
        eventPublisher.publish(PmTopics.TIMESHEET_APPROVED, PmTopics.TIMESHEET_APPROVED, payload);
    }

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
        eventPublisher.publish(PmTopics.COST_POSTED, PmTopics.COST_POSTED, payload);
    }

    private Timesheet toTimesheet(TimesheetRow row, List<TimesheetEntryRow> entryRows) {
        List<TimesheetEntry> views = entryRows == null ? null : entryRows.stream()
                .map(entry -> new TimesheetEntry(entry.id(), entry.taskId(), entry.taskName(),
                        PmSupport.dateText(entry.workDate()), PmSupport.hours(entry.hours()),
                        PmSupport.rate(entry.hourlyRate()), PmSupport.amount(entry.amount()),
                        entry.workContent(), entry.billable()))
                .toList();
        return new Timesheet(row.id(), row.projectId(), row.timesheetNo(), row.userId(),
                row.userName(), PmSupport.dateText(row.weekStart()),
                PmSupport.dateText(row.weekEnd()), row.status(),
                PmSupport.timesheetStatusLabel(row.status()), PmSupport.hours(row.totalHours()),
                PmSupport.amount(row.laborCost()), row.approver(),
                PmSupport.iso(row.submittedAt()), PmSupport.iso(row.approvedAt()),
                row.rejectReason(), row.remark(), views, PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM pm_timesheet WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private String nextTimesheetNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_timesheet WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "TS-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsTimesheetNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "TS-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsTimesheetNo(String tenantId, String timesheetNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_timesheet WHERE tenant_id = ? AND timesheet_no = ?",
                Integer.class, tenantId, timesheetNo);
        return count != null && count > 0;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_timesheet",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedEntry(String taskId, String taskName, LocalDate workDate,
                                 BigDecimal hours, BigDecimal hourlyRate, BigDecimal amount,
                                 String workContent, boolean billable) {
    }
}
