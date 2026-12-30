package com.fenglin.cloud.workbench.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.workbench.dto.UnifiedTodoDtos;

/**
 * 统一待办投影数据访问：所有语句显式带 tenant_id，与 RLS 双保险。
 * 与历史 WorkbenchRepository 分开，避免改动既有审批视图的 SQL。
 */
@Repository
public class TodoProjectionRepository {

    private static final String COLUMNS = """
            id, tenant_id, type, title, status, priority, unread, source_app_id, source_app_name,
            applicant, amount, currency, business_id, business_no, category, submitted_at, due_at,
            summary, link, version, assignee_type, assignee_id, org_id, org_path, data_scope_json,
            sla_due_at, actions_json, source_key, source_event_id, claimed_by, claimed_at,
            resolved_at, resolution_action, resolution_operator, resolution_comment, created_at
            """;

    private final JdbcTemplate jdbc;

    public TodoProjectionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 查询相关数据，入参依次为租户标识、待办。
     *
     * @param tenantId 租户标识
     *
     * @param todoId 待办
     *
     * @return 相关数据
     */
    public Optional<TodoRow> findById(String tenantId, String todoId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM wb_todo WHERE tenant_id = ? AND id = ?",
                mapper(), tenantId, todoId).stream().findFirst();
    }

    /**
     * 锁定相关数据，入参依次为租户标识、待办。
     *
     * @param tenantId 租户标识
     *
     * @param todoId 待办
     *
     * @return 相关数据
     */
    public Optional<TodoRow> lockById(String tenantId, String todoId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM wb_todo WHERE tenant_id = ? AND id = ?"
                        + " FOR UPDATE",
                mapper(), tenantId, todoId).stream().findFirst();
    }

    /**
     * 查询来源，入参依次为租户标识、来源应用、来源密钥。
     *
     * @param tenantId 租户标识
     *
     * @param sourceAppId 来源应用
     *
     * @param sourceKey 来源密钥
     *
     * @return 来源
     */
    public Optional<TodoRow> findBySource(String tenantId, String sourceAppId, String sourceKey) {
        return jdbc.query("SELECT " + COLUMNS + " FROM wb_todo"
                        + " WHERE tenant_id = ? AND source_app_id = ? AND source_key = ?",
                mapper(), tenantId, sourceAppId, sourceKey).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 相关数据
     */
    public int insert(TodoRow row) {
        return jdbc.update("""
                        INSERT INTO wb_todo (id, tenant_id, type, title, status, priority, unread,
                            source_app_id, source_app_name, applicant, amount, currency, business_id,
                            business_no, category, submitted_at, due_at, summary, link, version,
                            assignee_type, assignee_id, org_id, org_path, data_scope_json,
                            sla_due_at, actions_json, source_key, source_event_id, claimed_by,
                            claimed_at, resolved_at, resolution_action, resolution_operator,
                            resolution_comment, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                row.id(), row.tenantId(), row.type(), row.title(), row.status(), row.priority(),
                row.unread(), row.sourceAppId(), row.sourceAppName(), row.applicant(), row.amount(),
                row.currency(), row.businessId(), row.businessNo(), row.category(),
                Timestamp.from(row.submittedAt()), timestamp(row.dueAt()), row.summary(), row.link(),
                row.version(), row.assigneeType(), row.assigneeId(), row.orgId(), row.orgPath(),
                row.dataScopeJson(), timestamp(row.slaDueAt()), row.actionsJson(), row.sourceKey(),
                row.sourceEventId(), row.claimedBy(), timestamp(row.claimedAt()),
                timestamp(row.resolvedAt()), row.resolutionAction(), row.resolutionOperator(),
                row.resolutionComment(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    /** 来源投影更新：版本已在服务层比较，保留已认领人（同状态）避免覆盖并发认领。 */
    public int updateProjection(TodoRow row) {
        return jdbc.update("""
                        UPDATE wb_todo SET type = ?, title = ?, status = ?, priority = ?, unread = ?,
                            source_app_name = ?, applicant = ?, amount = ?, currency = ?,
                            business_id = ?, business_no = ?, category = ?, submitted_at = ?,
                            due_at = ?, summary = ?, link = ?, version = ?, assignee_type = ?,
                            assignee_id = ?, org_id = ?, org_path = ?, data_scope_json = ?,
                            sla_due_at = ?, actions_json = ?, source_event_id = ?,
                            claimed_by = CASE WHEN ? = 'PENDING' THEN NULL ELSE claimed_by END,
                            claimed_at = CASE WHEN ? = 'PENDING' THEN NULL ELSE claimed_at END,
                            resolved_at = ?, resolution_action = ?, resolution_operator = ?,
                            resolution_comment = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND version <= ?
                        """,
                row.type(), row.title(), row.status(), row.priority(), row.unread(),
                row.sourceAppName(), row.applicant(), row.amount(), row.currency(), row.businessId(),
                row.businessNo(), row.category(), Timestamp.from(row.submittedAt()),
                timestamp(row.dueAt()), row.summary(), row.link(), row.version(),
                row.assigneeType(), row.assigneeId(), row.orgId(), row.orgPath(),
                row.dataScopeJson(), timestamp(row.slaDueAt()), row.actionsJson(),
                row.sourceEventId(), row.status(), row.status(), timestamp(row.resolvedAt()),
                row.resolutionAction(), row.resolutionOperator(), row.resolutionComment(),
                Timestamp.from(Instant.now()), row.tenantId(), row.id(), row.version());
    }

    public int transition(String tenantId, String todoId, long expectedVersion, String toStatus,
                          String claimedBy, Instant claimedAt, String resolutionAction,
                          String resolutionOperator, String resolutionComment, Instant resolvedAt,
                          String assigneeType, String assigneeId) {
        return jdbc.update("""
                        UPDATE wb_todo SET status = ?, version = version + 1, unread = FALSE,
                            claimed_by = ?, claimed_at = ?, resolution_action = ?,
                            resolution_operator = ?, resolution_comment = ?, resolved_at = ?,
                            assignee_type = COALESCE(?, assignee_type),
                            assignee_id = COALESCE(?, assignee_id), updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND version = ?
                        """,
                toStatus, claimedBy, timestamp(claimedAt), resolutionAction, resolutionOperator,
                resolutionComment, timestamp(resolvedAt), assigneeType, assigneeId,
                Timestamp.from(Instant.now()), tenantId, todoId, expectedVersion);
    }

    public int markRead(String tenantId, List<String> ids, String userId, Set<String> roles,
                        String orgPath) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        StringBuilder sql = new StringBuilder("UPDATE wb_todo SET unread = FALSE,"
                + " updated_at = ? WHERE tenant_id = ? AND unread = TRUE AND id IN (");
        sql.append(String.join(",", ids.stream().map(item -> "?").toList())).append(')');
        List<Object> params = new ArrayList<>();
        params.add(Timestamp.from(Instant.now()));
        params.add(tenantId);
        params.addAll(ids);
        appendVisibility(sql, params, userId, roles, orgPath);
        return jdbc.update(sql.toString(), params.toArray());
    }

    public List<TodoRow> list(String tenantId, String userId, Set<String> roles, String orgPath,
                              List<String> statuses, String type, String priority,
                              String sourceAppId, Instant dueBefore, String keyword, String sort,
                              int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = where(tenantId, userId, roles, orgPath, statuses, type, priority,
                sourceAppId, dueBefore, keyword, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + COLUMNS + " FROM wb_todo " + where + " ORDER BY "
                        + order(sort) + " LIMIT ? OFFSET ?",
                mapper(), params.toArray());
    }

    public int count(String tenantId, String userId, Set<String> roles, String orgPath,
                     List<String> statuses, String type, String priority, String sourceAppId,
                     Instant dueBefore, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = where(tenantId, userId, roles, orgPath, statuses, type, priority,
                sourceAppId, dueBefore, keyword, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM wb_todo " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    /**
     * 处理相关数据，入参依次为租户标识、用户标识、roles 入参、组织。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param roles roles 入参
     *
     * @param orgPath 组织
     *
     * @return 相关数据
     */
    public int[] stats(String tenantId, String userId, Set<String> roles, String orgPath) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT
                    COUNT(*) FILTER (WHERE status = 'PENDING') AS pending,
                    COUNT(*) FILTER (WHERE status = 'CLAIMED') AS claimed,
                    COUNT(*) FILTER (WHERE status IN ('PENDING','CLAIMED')
                        AND due_at IS NOT NULL AND due_at < ?) AS overdue,
                    COUNT(*) FILTER (WHERE unread = TRUE) AS unread
                FROM wb_todo WHERE tenant_id = ?
                """);
        params.add(Timestamp.from(Instant.now()));
        params.add(tenantId);
        appendVisibility(sql, params, userId, roles, orgPath);
        return jdbc.queryForObject(sql.toString(), (rs, i) -> new int[]{
                rs.getInt("pending"), rs.getInt("claimed"), rs.getInt("overdue"),
                rs.getInt("unread")}, params.toArray());
    }

    public List<UnifiedTodoDtos.AppCount> statsByApp(String tenantId, String userId,
                                                     Set<String> roles, String orgPath) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT source_app_id AS app_id, MAX(source_app_name) AS app_name, COUNT(*) AS cnt
                FROM wb_todo WHERE tenant_id = ? AND status IN ('PENDING','CLAIMED')
                """);
        params.add(tenantId);
        appendVisibility(sql, params, userId, roles, orgPath);
        sql.append(" GROUP BY source_app_id ORDER BY cnt DESC");
        return jdbc.query(sql.toString(), (rs, i) -> new UnifiedTodoDtos.AppCount(
                rs.getString("app_id"), rs.getString("app_name"), rs.getInt("cnt")),
                params.toArray());
    }

    public void logAction(String id, String tenantId, String todoId, String action, String operator,
                          String fromStatus, String toStatus, String comment) {
        jdbc.update("""
                        INSERT INTO wb_todo_action_log (id, tenant_id, todo_id, action, operator,
                            from_status, to_status, comment, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, id, tenantId, todoId, action, operator, fromStatus, toStatus,
                clip(comment, 500), Timestamp.from(Instant.now()));
    }

    /**
     * 统计相关数据，入参依次为租户标识、待办、action 入参、since 入参。
     *
     * @param tenantId 租户标识
     *
     * @param todoId 待办
     *
     * @param action action 入参
     *
     * @param since since 入参
     *
     * @return 相关数据
     */
    public int countActions(String tenantId, String todoId, String action, Instant since) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM wb_todo_action_log
                        WHERE tenant_id = ? AND todo_id = ? AND action = ? AND created_at >= ?
                        """, Integer.class, tenantId, todoId, action, Timestamp.from(since));
        return count == null ? 0 : count;
    }

    /**
     * 处理相关数据，入参依次为租户标识、待办、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param todoId 待办
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<UnifiedTodoDtos.HistoryItem> history(String tenantId, String todoId, int limit) {
        return jdbc.query("""
                        SELECT action, operator, comment, created_at FROM wb_todo_action_log
                        WHERE tenant_id = ? AND todo_id = ?
                        ORDER BY created_at DESC LIMIT ?
                        """,
                (rs, i) -> new UnifiedTodoDtos.HistoryItem(rs.getString("action"),
                        rs.getString("operator"), rs.getString("comment"),
                        iso(rs.getTimestamp("created_at"))),
                tenantId, todoId, limit);
    }

    private String where(String tenantId, String userId, Set<String> roles, String orgPath,
                         List<String> statuses, String type, String priority, String sourceAppId,
                         Instant dueBefore, String keyword, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (statuses != null && !statuses.isEmpty()) {
            where.append(" AND status IN (").append(String.join(",",
                    statuses.stream().map(item -> "?").toList())).append(')');
            params.addAll(statuses);
        }
        if (type != null && !type.isBlank()) {
            where.append(" AND type = ?");
            params.add(type);
        }
        if (priority != null && !priority.isBlank()) {
            where.append(" AND priority = ?");
            params.add(priority);
        }
        if (sourceAppId != null && !sourceAppId.isBlank()) {
            where.append(" AND source_app_id = ?");
            params.add(sourceAppId);
        }
        if (dueBefore != null) {
            where.append(" AND due_at IS NOT NULL AND due_at <= ?");
            params.add(Timestamp.from(dueBefore));
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(COALESCE(summary, '')) LIKE ?)");
            params.add(like);
            params.add(like);
        }
        appendVisibility(where, params, userId, roles, orgPath);
        return where.toString();
    }

    /**
     * 可见性：指派给本人 / 本人角色 / 本人组织及下级；历史数据无指派人时租户内可见。
     */
    private static void appendVisibility(StringBuilder where, List<Object> params, String userId,
                                         Set<String> roles, String orgPath) {
        where.append(" AND (assignee_id IS NULL OR assignee_id = ''");
        if (userId != null && !userId.isBlank()) {
            where.append(" OR (assignee_type = 'USER' AND assignee_id = ?)");
            params.add(userId);
        }
        if (roles != null && !roles.isEmpty()) {
            where.append(" OR (assignee_type = 'ROLE' AND assignee_id IN (")
                    .append(String.join(",", roles.stream().map(item -> "?").toList()))
                    .append("))");
            params.addAll(roles);
        }
        if (orgPath != null && !orgPath.isBlank()) {
            where.append(" OR org_path LIKE ? ESCAPE '\\'");
            params.add(orgPath.replace("\\", "\\\\").replace("%", "\\%")
                    .replace("_", "\\_") + "%");
        }
        where.append(')');
    }

    private static String order(String sort) {
        return switch (sort == null ? "" : sort) {
            case "SUBMITTED_DESC" -> "submitted_at DESC, id DESC";
            case "PRIORITY_DESC" -> "CASE priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3"
                    + " WHEN 'MEDIUM' THEN 2 ELSE 1 END DESC, submitted_at DESC, id DESC";
            default -> "due_at ASC NULLS LAST, submitted_at DESC, id DESC";
        };
    }

    private RowMapper<TodoRow> mapper() {
        return (rs, i) -> map(rs);
    }

    private static TodoRow map(ResultSet rs) throws SQLException {
        return new TodoRow(
                rs.getString("id"), rs.getString("tenant_id"), rs.getString("type"),
                rs.getString("title"), rs.getString("status"), rs.getString("priority"),
                rs.getBoolean("unread"), rs.getString("source_app_id"),
                rs.getString("source_app_name"), rs.getString("applicant"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("business_id"),
                rs.getString("business_no"), rs.getString("category"),
                instant(rs.getTimestamp("submitted_at")), instant(rs.getTimestamp("due_at")),
                rs.getString("summary"), rs.getString("link"), rs.getInt("version"),
                rs.getString("assignee_type"), rs.getString("assignee_id"),
                rs.getString("org_id"), rs.getString("org_path"), rs.getString("data_scope_json"),
                instant(rs.getTimestamp("sla_due_at")), rs.getString("actions_json"),
                rs.getString("source_key"), rs.getString("source_event_id"),
                rs.getString("claimed_by"), instant(rs.getTimestamp("claimed_at")),
                instant(rs.getTimestamp("resolved_at")), rs.getString("resolution_action"),
                rs.getString("resolution_operator"), rs.getString("resolution_comment"),
                instant(rs.getTimestamp("created_at")));
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    private static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    private static String clip(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoRow(String id, String tenantId, String type, String title, String status,
                          String priority, boolean unread, String sourceAppId,
                          String sourceAppName, String applicant, BigDecimal amount,
                          String currency, String businessId, String businessNo, String category,
                          Instant submittedAt, Instant dueAt, String summary, String link,
                          int version, String assigneeType, String assigneeId, String orgId,
                          String orgPath, String dataScopeJson, Instant slaDueAt,
                          String actionsJson, String sourceKey, String sourceEventId,
                          String claimedBy, Instant claimedAt, Instant resolvedAt,
                          String resolutionAction, String resolutionOperator,
                          String resolutionComment, Instant createdAt) {
    }
}
