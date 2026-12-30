package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.ChangeRow;
import com.fenglin.cloud.pm.dao.PmRepository.IssueRow;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.TaskRow;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Change;
import com.fenglin.cloud.pm.dto.PmDtos.ChangeRequestInput;
import com.fenglin.cloud.pm.dto.PmDtos.Issue;
import com.fenglin.cloud.pm.dto.PmDtos.IssueRequest;
import com.fenglin.cloud.pm.dto.PmDtos.IssueStatusRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Task;
import com.fenglin.cloud.pm.dto.PmDtos.TaskRequest;
import com.fenglin.cloud.pm.dto.PmDtos.TaskStatusRequest;

/**
 * 执行与工时（执行部分）：任务状态与进度、问题/风险登记与处理、变更请求提交与审批。
 * 任务状态机 {@code TODO → IN_PROGRESS → DONE}，受阻状态 {@code BLOCKED} 可回到进行中；
 * 已完成任务不允许回退，重复推进不产生副作用。
 */
@Service
public class PmExecutionService {

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final AuditClient auditClient;

    public PmExecutionService(JdbcTemplate jdbc, PmProjectService projectService,
                              AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 任务

    /**
     * 处理相关数据，入参依次为项目标识、状态、assigneeId 入参。
     *
     * @param projectId 项目标识
     *
     * @param status 状态
     *
     * @param assigneeId assigneeId 入参
     *
     * @return 相关数据
     */
    public List<Task> tasks(String projectId, String status, String assigneeId) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND project_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (assigneeId != null && !assigneeId.isBlank()) {
            where.append(" AND assignee_id = ?");
            args.add(assigneeId.trim());
        }
        return jdbc.query("SELECT id, tenant_id, project_id, wbs_id, task_no, name, assignee_id, assignee_name, "
                + "status, priority, progress, planned_start, planned_end, actual_start, actual_end, "
                + "estimated_hours, actual_hours, description, created_by, "
                + "created_at, updated_at FROM pm_task" + where + " ORDER BY task_no",
                        PmRepository.TASK_MAPPER, args.toArray()).stream()
                .map(this::toTask).toList();
    }

    /**
     * 创建任务，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @Transactional
    public Task createTask(String projectId, TaskRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireProject(tenantId, projectId);
        String name = PmSupport.requireText(request.name(), "任务名称");
        String wbsId = PmSupport.trimToNull(request.wbsId());
        if (wbsId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pm_wbs_node
                    WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, Integer.class, tenantId, projectId, wbsId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("WBS 节点不属于该项目：" + wbsId);
            }
        }
        String priority = PmSupport.enumValue(request.priority(), PmSupport.PRIORITIES,
                "优先级", "MEDIUM");
        int progress = PmSupport.progress(request.progress(), 0);
        String status = progress >= 100 ? "DONE" : (progress > 0 ? "IN_PROGRESS" : "TODO");
        BigDecimal estimatedHours = PmSupport.hours(request.estimatedHours());
        String id = PmSupport.id("task");
        String taskNo = nextTaskNo(tenantId, projectId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_task (id, tenant_id, project_id, wbs_id, task_no, name, assignee_id,
                    assignee_name, status, priority, progress, planned_start, planned_end,
                    actual_start, actual_end, estimated_hours, actual_hours, description,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, 0, ?, ?, ?, ?)
                """, id, tenantId, projectId, wbsId, taskNo, name,
                PmSupport.trimToNull(request.assigneeId()),
                PmSupport.trimToNull(request.assigneeName()), status, priority, progress,
                PmSupport.date(request.plannedStart(), "计划开始日期", null),
                PmSupport.date(request.plannedEnd(), "计划结束日期", null),
                "IN_PROGRESS".equals(status) || "DONE".equals(status) ? LocalDate.now() : null,
                estimatedHours, PmSupport.trimToNull(request.description()),
                PmSupport.operatorId(), now, now);
        audit(tenantId, "PM_TASK_CREATE", id,
                "项目 " + project.projectNo() + " 新增任务 " + taskNo + " " + name);
        return toTask(requireTask(tenantId, id));
    }

    /**
     * 更新任务，入参依次为任务、请求体。
     *
     * @param taskId 任务
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @Transactional
    public Task updateTask(String taskId, TaskRequest request) {
        String tenantId = PmSupport.requireTenant();
        TaskRow row = requireTask(tenantId, taskId);
        ProjectRow project = projectService.requireProject(tenantId, row.projectId());
        String name = PmSupport.requireText(request.name(), "任务名称");
        String wbsId = PmSupport.trimToNull(request.wbsId());
        if (wbsId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pm_wbs_node
                    WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, Integer.class, tenantId, row.projectId(), wbsId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("WBS 节点不属于该项目：" + wbsId);
            }
        }
        String priority = PmSupport.enumValue(request.priority(), PmSupport.PRIORITIES,
                "优先级", row.priority());
        int progress = PmSupport.progress(request.progress(), row.progress());
        String status = progress >= 100 ? "DONE" : (progress > 0 ? "IN_PROGRESS" : "TODO");
        int updated = jdbc.update("""
                UPDATE pm_task SET wbs_id = ?, name = ?, assignee_id = ?, assignee_name = ?,
                    priority = ?, progress = ?, status = ?, planned_start = ?, planned_end = ?,
                    estimated_hours = ?, description = ?, actual_end = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, wbsId, name, PmSupport.trimToNull(request.assigneeId()),
                PmSupport.trimToNull(request.assigneeName()), priority, progress, status,
                PmSupport.date(request.plannedStart(), "计划开始日期", row.plannedStart()),
                PmSupport.date(request.plannedEnd(), "计划结束日期", row.plannedEnd()),
                PmSupport.hours(request.estimatedHours()), PmSupport.trimToNull(request.description()),
                "DONE".equals(status) ? (row.actualEnd() == null ? LocalDate.now()
                        : row.actualEnd()) : null,
                Timestamp.from(Instant.now()), tenantId, taskId);
        if (updated == 0) {
            throw PmSupport.conflict("任务状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_TASK_UPDATE", taskId,
                "项目 " + project.projectNo() + " 修改任务 " + row.taskNo());
        return toTask(requireTask(tenantId, taskId));
    }

    /**
     * 任务状态与进度：已完成不允许回退；完成时进度固定 100 并记录实际完成日期。
     */
    @Transactional
    public Task updateTaskStatus(String taskId, TaskStatusRequest request) {
        String tenantId = PmSupport.requireTenant();
        TaskRow row = requireTask(tenantId, taskId);
        String status = PmSupport.enumValue(request.status(), PmSupport.TASK_STATUSES,
                "任务状态", null);
        if ("DONE".equals(row.status()) && !"DONE".equals(status)) {
            throw PmSupport.conflict("已完成任务不可回退，如需返工请新建任务");
        }
        int progress;
        LocalDate actualStart = row.actualStart();
        LocalDate actualEnd = row.actualEnd();
        switch (status) {
            case "DONE" -> {
                progress = 100;
                actualStart = actualStart == null ? LocalDate.now() : actualStart;
                actualEnd = actualEnd == null ? LocalDate.now() : actualEnd;
            }
            case "IN_PROGRESS" -> {
                progress = request.progress() == null
                        ? (row.progress() == 0 ? 50 : row.progress()) : request.progress();
                if (progress >= 100) {
                    throw ApiException.badRequest("进行中任务进度必须小于 100");
                }
                actualStart = actualStart == null ? LocalDate.now() : actualStart;
                actualEnd = null;
            }
            case "BLOCKED" -> {
                progress = PmSupport.progress(request.progress(), row.progress());
                if (progress >= 100) {
                    throw ApiException.badRequest("受阻任务进度必须小于 100");
                }
                actualStart = actualStart == null ? LocalDate.now() : actualStart;
                actualEnd = null;
            }
            default -> {
                progress = 0;
                actualStart = null;
                actualEnd = null;
            }
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_task SET status = ?, progress = ?, actual_start = ?, actual_end = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, status, progress, actualStart, actualEnd, now, tenantId, taskId, row.status());
        if (updated == 0) {
            throw PmSupport.conflict("任务状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_TASK_STATUS", taskId,
                "任务 " + row.taskNo() + " 状态 " + row.status() + " → " + status
                        + "，进度 " + progress);
        return toTask(requireTask(tenantId, taskId));
    }

    // ---------------------------------------------------------------- 问题与风险

    /**
     * 处理相关数据，入参依次为项目标识、状态、项目。
     *
     * @param projectId 项目标识
     *
     * @param status 状态
     *
     * @param itemType 项目
     *
     * @return 相关数据
     */
    public List<Issue> issues(String projectId, String status, String itemType) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND project_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (itemType != null && !itemType.isBlank()) {
            where.append(" AND item_type = ?");
            args.add(itemType.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, project_id, task_id, issue_no, item_type, title, description, "
                + "severity, status, owner_id, owner_name, due_date, raised_on, resolved_on, resolution, created_by, "
                + "created_at, updated_at FROM pm_issue" + where + " ORDER BY raised_on DESC, id",
                        PmRepository.ISSUE_MAPPER, args.toArray()).stream()
                .map(this::toIssue).toList();
    }

    /**
     * 创建相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Issue createIssue(String projectId, IssueRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireProject(tenantId, projectId);
        String itemType = PmSupport.enumValue(request.itemType(), PmSupport.ISSUE_ITEM_TYPES,
                "登记类型", "ISSUE");
        String title = PmSupport.requireText(request.title(), "标题");
        String severity = PmSupport.enumValue(request.severity(), PmSupport.SEVERITIES,
                "严重程度", "MEDIUM");
        String taskId = PmSupport.trimToNull(request.taskId());
        if (taskId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pm_task WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, Integer.class, tenantId, projectId, taskId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("任务不属于该项目：" + taskId);
            }
        }
        String id = PmSupport.id("iss");
        String issueNo = nextIssueNo(tenantId, itemType);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_issue (id, tenant_id, project_id, task_id, issue_no, item_type,
                    title, description, severity, status, owner_id, owner_name, due_date,
                    raised_on, resolved_on, resolution, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?, NULL, NULL, ?, ?, ?)
                """, id, tenantId, projectId, taskId, issueNo, itemType, title,
                PmSupport.trimToNull(request.description()), severity,
                PmSupport.trimToNull(request.ownerId()),
                PmSupport.trimToNull(request.ownerName()),
                PmSupport.date(request.dueDate(), "期望完成日期", null), LocalDate.now(),
                PmSupport.operatorId(), now, now);
        audit(tenantId, "PM_ISSUE_CREATE", id,
                "项目 " + project.projectNo() + " 登记 " + itemType + " " + issueNo);
        return toIssue(requireIssue(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为issueId 入参、请求体。
     *
     * @param issueId issueId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Issue updateIssueStatus(String issueId, IssueStatusRequest request) {
        String tenantId = PmSupport.requireTenant();
        IssueRow row = requireIssue(tenantId, issueId);
        if ("CLOSED".equals(row.status())) {
            throw PmSupport.conflict("已关闭的登记不可变更状态");
        }
        String status = PmSupport.enumValue(request.status(), PmSupport.ISSUE_STATUSES,
                "处理状态", null);
        LocalDate resolvedOn = ("RESOLVED".equals(status) || "CLOSED".equals(status))
                ? LocalDate.now() : null;
        int updated = jdbc.update("""
                UPDATE pm_issue SET status = ?, resolved_on = ?, resolution = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status <> 'CLOSED'
                """, status, resolvedOn, PmSupport.trimToNull(request.resolution()),
                Timestamp.from(Instant.now()), tenantId, issueId);
        if (updated == 0) {
            throw PmSupport.conflict("登记状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_ISSUE_STATUS", issueId,
                "登记 " + row.issueNo() + " 状态 " + row.status() + " → " + status);
        return toIssue(requireIssue(tenantId, issueId));
    }

    // ---------------------------------------------------------------- 变更请求

    /**
     * 处理相关数据，入参依次为项目标识、状态。
     *
     * @param projectId 项目标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Change> changes(String projectId, String status) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        String suffix = "";
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        if (status != null && !status.isBlank()) {
            suffix = " AND status = ?";
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, project_id, cr_no, title, description, impact_scope, impact_cost, "
                + "impact_days, status, requester_id, requester_name, approver, decided_at, decision_note, "
                + "created_at, updated_at FROM pm_change_request WHERE tenant_id = ? AND project_id = ?"
                        + suffix + " ORDER BY created_at DESC, id",
                PmRepository.CHANGE_MAPPER, args.toArray()).stream()
                .map(this::toChange).toList();
    }

    /**
     * 创建相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Change createChange(String projectId, ChangeRequestInput request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireProject(tenantId, projectId);
        String title = PmSupport.requireText(request.title(), "变更标题");
        BigDecimal impactCost = PmSupport.nonNegativeAmount(request.impactCost(), "影响金额");
        int impactDays = request.impactDays() == null ? 0 : request.impactDays();
        if (impactDays < 0) {
            throw ApiException.badRequest("影响天数不能为负数");
        }
        String id = PmSupport.id("cr");
        String crNo = nextChangeNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_change_request (id, tenant_id, project_id, cr_no, title,
                    description, impact_scope, impact_cost, impact_days, status, requester_id,
                    requester_name, approver, decided_at, decision_note, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, NULL, NULL, NULL, ?, ?)
                """, id, tenantId, projectId, crNo, title,
                PmSupport.trimToNull(request.description()),
                PmSupport.trimToNull(request.impactScope()), impactCost, impactDays,
                PmSupport.operatorId(), PmSupport.operatorName(), now, now);
        audit(tenantId, "PM_CHANGE_CREATE", id,
                "项目 " + project.projectNo() + " 新建变更 " + crNo);
        return toChange(requireChange(tenantId, id));
    }

    /**
     * 提交相关数据，入参依次为changeId 入参、请求体。
     *
     * @param changeId changeId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Change submitChange(String changeId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        ChangeRow row = requireChange(tenantId, changeId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿变更可以提交，当前状态："
                    + PmSupport.changeStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE pm_change_request SET status = 'SUBMITTED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), tenantId, changeId);
        if (updated == 0) {
            throw PmSupport.conflict("变更状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_CHANGE_SUBMIT", changeId, "变更提交审批 " + row.crNo());
        return toChange(requireChange(tenantId, changeId));
    }

    /**
     * 处理相关数据，入参依次为changeId 入参、approve 入参、请求体。
     *
     * @param changeId changeId 入参
     *
     * @param approve approve 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Change decideChange(String changeId, boolean approve, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        ChangeRow row = requireChange(tenantId, changeId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批变更可以审批，当前状态："
                    + PmSupport.changeStatusLabel(row.status()));
        }
        String status = approve ? "APPROVED" : "REJECTED";
        String note = request == null ? null
                : (approve ? PmSupport.trimToNull(request.comment())
                        : PmSupport.trimToNull(request.reason()));
        if (!approve && note == null) {
            throw ApiException.badRequest("驳回原因不能为空");
        }
        String decisionNote = note == null ? "变更审批通过" : note;
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_change_request SET status = ?, approver = ?, decided_at = ?,
                    decision_note = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, status, PmSupport.operatorId(), now, decisionNote, now, tenantId, changeId);
        if (updated == 0) {
            throw PmSupport.conflict("变更状态已变化，请刷新后重试");
        }
        audit(tenantId, approve ? "PM_CHANGE_APPROVE" : "PM_CHANGE_REJECT", changeId,
                "变更 " + row.crNo() + (approve ? " 审批通过" : " 驳回"));
        return toChange(requireChange(tenantId, changeId));
    }

    // ---------------------------------------------------------------- 内部方法

    private TaskRow requireTask(String tenantId, String taskId) {
        return jdbc.query("SELECT id, tenant_id, project_id, wbs_id, task_no, name, assignee_id, assignee_name, "
                + "status, priority, progress, planned_start, planned_end, actual_start, actual_end, "
                + "estimated_hours, actual_hours, description, created_by, created_at, "
                + "updated_at FROM pm_task WHERE tenant_id = ? AND id = ?",
                        PmRepository.TASK_MAPPER, tenantId, taskId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("任务不存在：" + taskId));
    }

    private IssueRow requireIssue(String tenantId, String issueId) {
        return jdbc.query("SELECT id, tenant_id, project_id, task_id, issue_no, item_type, title, description, "
                + "severity, status, owner_id, owner_name, due_date, raised_on, resolved_on, resolution, created_by, "
                + "created_at, updated_at FROM pm_issue WHERE tenant_id = ? AND id = ?",
                        PmRepository.ISSUE_MAPPER, tenantId, issueId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("问题/风险不存在：" + issueId));
    }

    private ChangeRow requireChange(String tenantId, String changeId) {
        return jdbc.query("SELECT id, tenant_id, project_id, cr_no, title, description, impact_scope, impact_cost, "
                + "impact_days, status, requester_id, requester_name, approver, decided_at, decision_note, "
                + "created_at, updated_at FROM pm_change_request WHERE tenant_id = ? AND id = ?",
                        PmRepository.CHANGE_MAPPER, tenantId, changeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("变更请求不存在：" + changeId));
    }

    private String nextTaskNo(String tenantId, String projectId) {
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_task WHERE tenant_id = ? AND project_id = ?
                """, Integer.class, tenantId, projectId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = "T-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsTaskNo(tenantId, projectId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "T-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsTaskNo(String tenantId, String projectId, String taskNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_task WHERE tenant_id = ? AND project_id = ? AND task_no = ?
                """, Integer.class, tenantId, projectId, taskNo);
        return count != null && count > 0;
    }

    private String nextIssueNo(String tenantId, String itemType) {
        String prefix = "RISK".equals(itemType) ? "RISK" : "ISS";
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_issue WHERE tenant_id = ? AND item_type = ?
                """, Integer.class, tenantId, itemType);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsIssueNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsIssueNo(String tenantId, String issueNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_issue WHERE tenant_id = ? AND issue_no = ?",
                Integer.class, tenantId, issueNo);
        return count != null && count > 0;
    }

    private String nextChangeNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_change_request WHERE tenant_id = ?", Integer.class,
                tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "CR-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsChangeNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "CR-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsChangeNo(String tenantId, String crNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_change_request WHERE tenant_id = ? AND cr_no = ?
                """, Integer.class, tenantId, crNo);
        return count != null && count > 0;
    }

    private Task toTask(TaskRow row) {
        return new Task(row.id(), row.projectId(), row.wbsId(), row.taskNo(), row.name(),
                row.assigneeId(), row.assigneeName(), row.status(),
                PmSupport.taskStatusLabel(row.status()), row.priority(),
                PmSupport.priorityLabel(row.priority()), row.progress(),
                PmSupport.dateText(row.plannedStart()), PmSupport.dateText(row.plannedEnd()),
                PmSupport.dateText(row.actualStart()), PmSupport.dateText(row.actualEnd()),
                PmSupport.hours(row.estimatedHours()), PmSupport.hours(row.actualHours()),
                row.description(), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private Issue toIssue(IssueRow row) {
        return new Issue(row.id(), row.projectId(), row.taskId(), row.issueNo(), row.itemType(),
                row.title(), row.description(), row.severity(), row.status(),
                PmSupport.issueStatusLabel(row.status()), row.ownerId(), row.ownerName(),
                PmSupport.dateText(row.dueDate()), PmSupport.dateText(row.raisedOn()),
                PmSupport.dateText(row.resolvedOn()), row.resolution(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private Change toChange(ChangeRow row) {
        return new Change(row.id(), row.projectId(), row.crNo(), row.title(), row.description(),
                row.impactScope(), PmSupport.amount(row.impactCost()), row.impactDays(),
                row.status(), PmSupport.changeStatusLabel(row.status()), row.requesterId(),
                row.requesterName(), row.approver(), PmSupport.iso(row.decidedAt()),
                row.decisionNote(), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_task", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
