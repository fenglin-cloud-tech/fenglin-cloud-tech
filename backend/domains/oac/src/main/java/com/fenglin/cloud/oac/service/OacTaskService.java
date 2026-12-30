package com.fenglin.cloud.oac.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.CommentRow;
import com.fenglin.cloud.oac.dao.OacRepository.TaskRow;
import com.fenglin.cloud.oac.dto.OacDtos.CommentRequest;
import com.fenglin.cloud.oac.dto.OacDtos.TaskComment;
import com.fenglin.cloud.oac.dto.OacDtos.TaskDetail;
import com.fenglin.cloud.oac.dto.OacDtos.TaskPage;
import com.fenglin.cloud.oac.dto.OacDtos.TaskRequest;
import com.fenglin.cloud.oac.dto.OacDtos.TaskSummary;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 任务：个人/团队任务、负责人、截止日期、状态流转与评论。
 * 状态机：待处理 → 进行中 → 待验收 → 已完成；待验收可退回进行中，待处理/进行中可取消，
 * 已完成与已取消为终态。
 * 首次指派与改派发布 fl.oac.task.assigned.v1，其他字段修改不重复发布。
 */
@Service
public class OacTaskService {

    private static final String TASK_COLUMNS = """
            t.id, t.title, t.description, t.task_type, t.creator_id, t.creator_name,
            t.assignee_id, t.assignee_name, t.department_id, t.priority, t.status, t.due_date,
            t.completed_at, t.created_at, t.updated_at,
            (SELECT COUNT(*) FROM oac_task_comment c
              WHERE c.tenant_id = t.tenant_id AND c.task_id = t.id) AS comment_count
            """;

    private static final RowMapper<TaskRow> TASK_WITH_COMMENTS = (rs, index) -> new TaskRow(
            rs.getString("id"), rs.getString("title"), rs.getString("description"),
            rs.getString("task_type"), rs.getString("creator_id"), rs.getString("creator_name"),
            rs.getString("assignee_id"), rs.getString("assignee_name"),
            rs.getString("department_id"), rs.getString("priority"), rs.getString("status"),
            rs.getDate("due_date") == null ? null : rs.getDate("due_date").toLocalDate(),
            OacSupport.iso(rs.getTimestamp("completed_at")), rs.getInt("comment_count"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacTaskService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher, OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    public TaskPage list(String status, String assigneeId, String taskType, String keyword,
                         String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE t.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND t.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.TASK_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(assigneeId) != null) {
            where.append(" AND t.assignee_id = ?");
            args.add(assigneeId.trim());
        }
        if (OacSupport.trimToNull(taskType) != null) {
            where.append(" AND t.task_type = ?");
            args.add(OacSupport.enumValue(taskType, OacSupport.TASK_TYPES, "taskType", null));
        }
        if (OacSupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(t.title) LIKE ? OR LOWER(t.description) LIKE ?)");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            args.add(like);
            args.add(like);
        }
        appendPersonalScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_task t" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TaskSummary> items = jdbc.query("SELECT " + TASK_COLUMNS + " FROM oac_task t" + where
                        + " ORDER BY CASE t.status WHEN 'TODO' THEN 0 WHEN 'IN_PROGRESS' THEN 1"
                        + " WHEN 'DONE' THEN 2 ELSE 3 END, t.due_date, t.created_at"
                        + " LIMIT ? OFFSET ?", TASK_WITH_COMMENTS, pageArgs.toArray()).stream()
                .map(this::summary)
                .toList();
        return new TaskPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 明细
     */
    public TaskDetail detail(String taskId) {
        String tenantId = OacSupport.requireTenant();
        TaskRow row = require(tenantId, taskId);
        requireVisible(row);
        return detailDto(row, comments(tenantId, taskId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TaskDetail create(TaskRequest request) {
        String tenantId = OacSupport.requireTenant();
        String taskType = OacSupport.enumValue(request.taskType(), OacSupport.TASK_TYPES,
                "taskType", "PERSONAL");
        String assigneeId = OacSupport.trimToNull(request.assigneeId());
        if (assigneeId == null) {
            assigneeId = OacSupport.operatorId();
        }
        String assigneeName = OacSupport.trimToNull(request.assigneeName());
        if (assigneeName == null) {
            assigneeName = assigneeId.equals(OacSupport.operatorId()) ? OacSupport.operatorName()
                    : assigneeId;
        }
        String id = OacSupport.id("task");
        String title = OacSupport.requireText(request.title(), "任务标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        LocalDate dueDate = OacSupport.dateOrNull(request.dueDate(), "截止日期");
        String priority = OacSupport.enumValue(request.priority(), OacSupport.PRIORITIES,
                "priority", "MEDIUM");
        jdbc.update("""
                INSERT INTO oac_task (id, tenant_id, title, description, task_type, creator_id,
                    creator_name, assignee_id, assignee_name, department_id, priority, status,
                    due_date, completed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'TODO', ?, NULL, ?, ?)
                """, id, tenantId, title,
                OacSupport.optionalText(request.description(), 2000, "任务描述"), taskType,
                OacSupport.operatorId(), OacSupport.operatorName(), assigneeId, assigneeName,
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"), priority,
                dueDate == null ? null : Date.valueOf(dueDate), now, now);
        TaskRow created = require(tenantId, id);
        publishAssigned(tenantId, created);
        audit.record("OAC_TASK_CREATE", "oac_task", id, "新建任务：" + title);
        return detailDto(created, List.of());
    }

    /**
     * 更新相关数据，入参依次为任务、请求体。
     *
     * @param taskId 任务
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TaskDetail update(String taskId, TaskRequest request) {
        String tenantId = OacSupport.requireTenant();
        TaskRow current = require(tenantId, taskId);
        requireVisible(current);
        String status = current.status();
        if (OacSupport.trimToNull(request.status()) != null) {
            status = OacSupport.enumValue(request.status(), OacSupport.TASK_STATUSES, "status",
                    null);
            requireTransition(current.status(), status);
        }
        String assigneeId = OacSupport.trimToNull(request.assigneeId());
        boolean reassigned = assigneeId != null && !assigneeId.equals(current.assigneeId());
        String resolvedAssigneeId = reassigned ? assigneeId : current.assigneeId();
        String resolvedAssigneeName = reassigned
                ? (OacSupport.trimToNull(request.assigneeName()) == null ? assigneeId
                : request.assigneeName().trim())
                : current.assigneeName();
        LocalDate dueDate = request.dueDate() == null ? current.dueDate()
                : OacSupport.dateOrNull(request.dueDate(), "截止日期");
        String priority = request.priority() == null ? current.priority()
                : OacSupport.enumValue(request.priority(), OacSupport.PRIORITIES, "priority", null);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_task
                   SET title = ?, description = ?, task_type = ?, assignee_id = ?,
                       assignee_name = ?, department_id = ?, priority = ?, status = ?,
                       due_date = ?,
                       completed_at = CASE WHEN ? = 'DONE' THEN COALESCE(completed_at, ?)
                                           ELSE NULL END,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, request.title() == null ? current.title()
                                : OacSupport.requireText(request.title(), "任务标题", 200),
                request.description() == null ? current.description()
                        : OacSupport.optionalText(request.description(), 2000, "任务描述"),
                request.taskType() == null ? current.taskType()
                        : OacSupport.enumValue(request.taskType(), OacSupport.TASK_TYPES,
                        "taskType", null),
                resolvedAssigneeId, resolvedAssigneeName,
                request.departmentId() == null ? current.departmentId()
                        : OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                priority, status,
                dueDate == null ? null : Date.valueOf(dueDate),
                status, now, now, tenantId, taskId);
        TaskRow updated = require(tenantId, taskId);
        if (reassigned) {
            publishAssigned(tenantId, updated);
        }
        audit.record("OAC_TASK_UPDATE", "oac_task", taskId,
                "更新任务：" + updated.title() + "，状态："
                        + OacSupport.taskStatusLabel(updated.status()));
        return detailDto(updated, comments(tenantId, taskId));
    }

    /**
     * 处理相关数据，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 相关数据
     */
    public List<TaskComment> comments(String taskId) {
        String tenantId = OacSupport.requireTenant();
        requireVisible(require(tenantId, taskId));
        return comments(tenantId, taskId);
    }

    /**
     * 处理相关数据，入参依次为任务、请求体。
     *
     * @param taskId 任务
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TaskComment comment(String taskId, CommentRequest request) {
        String tenantId = OacSupport.requireTenant();
        TaskRow task = require(tenantId, taskId);
        requireVisible(task);
        String id = OacSupport.id("tcm");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_task_comment (id, tenant_id, task_id, author_id, author_name,
                    content, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, taskId, OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.requireText(request.content(), "评论内容", 1000), now);
        audit.record("OAC_TASK_COMMENT", "oac_task", taskId, "任务评论：" + task.title());
        return comments(tenantId, taskId).stream().filter(item -> item.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ApiException.conflict("评论写入失败，请重试"));
    }

    // ---------------------------------------------------------------- 内部方法

    private void appendPersonalScope(StringBuilder where, List<Object> args) {
        if (OacSupport.isPlatformAdmin()) {
            return;
        }
        where.append(" AND (t.task_type = 'TEAM' OR t.creator_id = ? OR t.assignee_id = ?)");
        args.add(OacSupport.operatorId());
        args.add(OacSupport.operatorId());
    }

    private TaskRow require(String tenantId, String taskId) {
        return jdbc.query("SELECT " + TASK_COLUMNS + " FROM oac_task t"
                                + " WHERE t.tenant_id = ? AND t.id = ?", TASK_WITH_COMMENTS, tenantId,
                        taskId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("任务不存在：" + taskId));
    }

    private void requireVisible(TaskRow row) {
        if (OacSupport.isPlatformAdmin() || "TEAM".equals(row.taskType())) {
            return;
        }
        String userId = OacSupport.operatorId();
        if (!row.creatorId().equals(userId) && !row.assigneeId().equals(userId)) {
            throw ApiException.forbidden("无权访问该个人任务：" + row.title());
        }
    }

    private void requireTransition(String from, String to) {
        if (from.equals(to)) {
            return;
        }
        boolean allowed = switch (from) {
            case OacSupport.TASK_TODO -> Set.of(OacSupport.TASK_IN_PROGRESS,
                    OacSupport.TASK_CANCELLED).contains(to);
            case OacSupport.TASK_IN_PROGRESS -> Set.of(OacSupport.TASK_REVIEW,
                    OacSupport.TASK_DONE, OacSupport.TASK_CANCELLED).contains(to);
            case OacSupport.TASK_REVIEW -> Set.of(OacSupport.TASK_DONE,
                    OacSupport.TASK_IN_PROGRESS, OacSupport.TASK_CANCELLED).contains(to);
            default -> false;
        };
        if (!allowed) {
            throw OacSupport.conflict("任务状态不允许从 " + OacSupport.taskStatusLabel(from)
                    + " 变更为 " + OacSupport.taskStatusLabel(to));
        }
    }

    private List<TaskComment> comments(String tenantId, String taskId) {
        return jdbc.query("""
                        SELECT id, task_id, author_id, author_name, content, created_at
                        FROM oac_task_comment
                        WHERE tenant_id = ? AND task_id = ?
                        ORDER BY created_at
                        """, OacRepository.COMMENT_MAPPER, tenantId, taskId).stream()
                .map(this::commentDto)
                .toList();
    }

    private TaskSummary summary(TaskRow row) {
        return new TaskSummary(row.id(), row.title(), row.taskType(), row.creatorId(),
                row.creatorName(), row.assigneeId(), row.assigneeName(), row.priority(),
                row.status(), OacSupport.taskStatusLabel(row.status()),
                OacSupport.text(row.dueDate()), row.completedAt(), row.commentCount(),
                row.createdAt(), row.updatedAt());
    }

    private TaskDetail detailDto(TaskRow row, List<TaskComment> comments) {
        return new TaskDetail(row.id(), row.title(), row.description(), row.taskType(),
                row.creatorId(), row.creatorName(), row.assigneeId(), row.assigneeName(),
                row.departmentId(), row.priority(), row.status(),
                OacSupport.taskStatusLabel(row.status()), OacSupport.text(row.dueDate()),
                row.completedAt(), row.createdAt(), row.updatedAt(), comments);
    }

    private TaskComment commentDto(CommentRow row) {
        return new TaskComment(row.id(), row.taskId(), row.authorId(), row.authorName(),
                row.content(), row.createdAt());
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of(OacSupport.TASK_TODO, OacSupport.TASK_IN_PROGRESS,
                OacSupport.TASK_REVIEW, OacSupport.TASK_DONE, OacSupport.TASK_CANCELLED)) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) AS total FROM oac_task WHERE tenant_id = ?"
                        + " GROUP BY status",
                (RowCallbackHandler) rs ->
                        counts.put(rs.getString("status"), rs.getInt("total")), tenantId);
        return counts;
    }

    private void publishAssigned(String tenantId, TaskRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", row.id());
        payload.put("tenantId", tenantId);
        payload.put("title", row.title());
        payload.put("taskType", row.taskType());
        payload.put("assigneeId", row.assigneeId());
        payload.put("assigneeName", row.assigneeName());
        payload.put("assignerId", OacSupport.operatorId());
        payload.put("assignerName", OacSupport.operatorName());
        payload.put("dueDate", OacSupport.text(row.dueDate()));
        payload.put("priority", row.priority());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.TASK_ASSIGNED, OacTopics.TASK_ASSIGNED, payload);
    }
}
