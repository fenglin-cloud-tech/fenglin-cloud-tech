package com.fenglin.cloud.workbench.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.workbench.dto.WorkbenchDtos.MessageCounts;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TodoCounts;

/**
 * 工作台数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 */
@Repository
public class WorkbenchRepository {

    private static final String TODO_COLUMNS = """
            id, tenant_id, type, title, status, priority, unread, source_app_id, source_app_name,
            applicant, department, amount, currency, business_id, business_no, category, submitted_at,
            due_at, summary, resolved_at, resolution_action, resolution_operator, resolution_comment,
            approver_id, approver_name, approver_source, source_key, assignee_type, assignee_id,
            org_id, org_path, link, actions_json, version, claimed_by
            """;

    private static final String TYPES = "EXPENSE_APPROVAL,SYSTEM_TASK";

    private final JdbcTemplate jdbc;

    public WorkbenchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 待办

    public List<TodoRow> findTodos(String tenantId, String type, List<String> statuses,
                                   String priority, String sourceAppId, Instant dueBefore,
                                   String keyword, String sort, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = todoWhere(tenantId, type, statuses, priority, sourceAppId, dueBefore,
                keyword, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + TODO_COLUMNS + " FROM wb_todo " + where
                        + " ORDER BY " + todoOrder(sort) + " LIMIT ? OFFSET ?",
                (rs, i) -> mapTodo(rs), params.toArray());
    }

    public int countTodos(String tenantId, String type, List<String> statuses, String priority,
                          String sourceAppId, Instant dueBefore, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = todoWhere(tenantId, type, statuses, priority, sourceAppId, dueBefore,
                keyword, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM wb_todo " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String todoWhere(String tenantId, String type, List<String> statuses, String priority,
                             String sourceAppId, Instant dueBefore, String keyword,
                             List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (type != null && !"ALL".equals(type)) {
            where.append(" AND type = ?");
            params.add(type);
        }
        if (statuses != null && !statuses.isEmpty()) {
            where.append(" AND status IN (").append(String.join(",", statuses.stream()
                    .map(item -> "?").toList())).append(')');
            params.addAll(statuses);
        }
        if (priority != null && !"ALL".equals(priority)) {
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
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(COALESCE(summary, '')) LIKE ?"
                    + " OR LOWER(applicant) LIKE ? OR LOWER(source_app_name) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    private static String todoOrder(String sort) {
        return switch (sort == null ? "" : sort) {
            case "DUE_ASC" -> "due_at ASC NULLS LAST, submitted_at DESC, id DESC";
            case "PRIORITY_DESC" -> "CASE priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3"
                    + " WHEN 'MEDIUM' THEN 2 ELSE 1 END DESC, submitted_at DESC, id DESC";
            default -> "submitted_at DESC, id DESC";
        };
    }

    /**
     * 查询待办，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 待办
     */
    public Optional<TodoRow> findTodo(String tenantId, String id) {
        return jdbc.query("SELECT " + TODO_COLUMNS + " FROM wb_todo WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapTodo(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询待办，入参依次为租户标识、businessId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param businessId businessId 入参
     *
     * @return 待办
     */
    public Optional<TodoRow> findTodoByBusiness(String tenantId, String businessId) {
        return jdbc.query("SELECT " + TODO_COLUMNS
                        + " FROM wb_todo WHERE tenant_id = ? AND business_id = ?",
                (rs, i) -> mapTodo(rs), tenantId, businessId).stream().findFirst();
    }

    /**
     * 首页统计/列表计数的数据版本：待办、消息的最后更新时间 + 应用与订阅数量。
     *
     * <p>单次查询、全走索引（wb_todo/wb_message 上的 (tenant_id, updated_at)，应用/订阅是小表），
     * 用于读缓存的即时失效判断：任何待办/消息写入或订阅变化都会改变版本。</p>
     */
    public DataVersion dataVersion(String tenantId) {
        return jdbc.queryForObject("""
                        SELECT (SELECT MAX(updated_at) FROM wb_todo WHERE tenant_id = ?) AS todo_v,
                               (SELECT MAX(updated_at) FROM wb_message WHERE tenant_id = ?) AS msg_v,
                               (SELECT COUNT(*) FROM wb_app_subscription
                                WHERE tenant_id = ?) AS sub_c,
                               (SELECT COUNT(*) FROM wb_app WHERE tenant_id = ?) AS app_c
                        """,
                (rs, i) -> new DataVersion(
                        rs.getTimestamp("todo_v") == null ? 0L
                                : rs.getTimestamp("todo_v").toInstant().toEpochMilli(),
                        rs.getTimestamp("msg_v") == null ? 0L
                                : rs.getTimestamp("msg_v").toInstant().toEpochMilli(),
                        rs.getInt("sub_c"), rs.getInt("app_c")),
                tenantId, tenantId, tenantId, tenantId);
    }

    /**
     * 首页统计的**单次聚合**：把原来 5 条独立查询（待办状态、待办类型、消息分类、
     * 应用总数、已订阅应用）合并成一条 UNION ALL，只占一次连接往返。
     *
     * <p>压测证据（docs/perf/10 §4.3）：/api/workbench/summary 在 50 VU 下 P95 626ms，
     * 根因是每次请求 6~8 条全表聚合，5 万行待办/消息规模下每条都是独立往返 + 独立扫描。
     * 合并后连接占用与网络往返降到 1/5，配合 V101/V102 索引把扫描变成索引扫描。</p>
     */
    public SummaryCounts summaryCounts(String tenantId) {
        Map<String, Integer> byStatus = new LinkedHashMap<>();
        Map<String, Integer> unreadByStatus = new LinkedHashMap<>();
        Map<String, Integer> byType = new LinkedHashMap<>();
        for (String type : TYPES.split(",")) {
            byType.put(type, 0);
        }
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        for (String category : new String[]{"APPROVAL", "SYSTEM", "ANNOUNCEMENT", "SECURITY"}) {
            byCategory.put(category, 0);
        }
        int[] messageTotal = {0};
        int[] messageUnread = {0};
        int[] apps = {0};
        int[] subscribed = {0};

        jdbc.query("""
                        SELECT 'TODO_STATUS' AS kind, status AS k,
                               COUNT(*) AS c1, COUNT(*) FILTER (WHERE unread) AS c2
                        FROM wb_todo WHERE tenant_id = ? GROUP BY status
                        UNION ALL
                        SELECT 'TODO_TYPE', type, COUNT(*), 0
                        FROM wb_todo WHERE tenant_id = ? AND status = 'PENDING' GROUP BY type
                        UNION ALL
                        SELECT 'MESSAGE', category, COUNT(*),
                               COUNT(*) FILTER (WHERE is_read = FALSE)
                        FROM wb_message WHERE tenant_id = ? GROUP BY category
                        UNION ALL
                        SELECT 'APP', 'ALL', COUNT(*), 0
                        FROM wb_app WHERE tenant_id = ?
                        UNION ALL
                        SELECT 'APP_SUBSCRIBED', 'ALL', COUNT(*), 0
                        FROM wb_app a WHERE a.tenant_id = ?
                          AND EXISTS (SELECT 1 FROM wb_app_subscription s
                                      WHERE s.tenant_id = a.tenant_id AND s.app_id = a.app_id
                                        AND s.status = 'SUBSCRIBED')
                        """,
                rs -> {
                    String kind = rs.getString("kind");
                    String key = rs.getString("k");
                    int c1 = rs.getInt("c1");
                    int c2 = rs.getInt("c2");
                    switch (kind) {
                        case "TODO_STATUS" -> {
                            byStatus.put(key, c1);
                            unreadByStatus.put(key, c2);
                        }
                        case "TODO_TYPE" -> byType.put(key, c1);
                        case "MESSAGE" -> {
                            byCategory.put(key, c1);
                            messageTotal[0] += c1;
                            messageUnread[0] += c2;
                        }
                        case "APP" -> apps[0] = c1;
                        case "APP_SUBSCRIBED" -> subscribed[0] = c1;
                        default -> {
                        }
                    }
                }, tenantId, tenantId, tenantId, tenantId, tenantId);

        int todoTotal = byStatus.values().stream().mapToInt(Integer::intValue).sum();
        int todoUnread = unreadByStatus.values().stream().mapToInt(Integer::intValue).sum();
        TodoCounts todo = new TodoCounts(todoTotal,
                byStatus.getOrDefault("PENDING", 0), todoUnread,
                byStatus.getOrDefault("APPROVED", 0),
                byStatus.getOrDefault("REJECTED", 0), byType);
        MessageCounts message = new MessageCounts(messageTotal[0], messageUnread[0], byCategory);
        return new SummaryCounts(todo, message, apps[0], subscribed[0]);
    }

    /**
     * 处理待办，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 待办
     */
    public TodoCounts todoCounts(String tenantId) {
        Map<String, Integer> byStatus = new LinkedHashMap<>();
        // 一次聚合同时得到「按状态计数」与「未读数」，避免对 5 万行待办做两次全量扫描
        int[] unread = {0};
        jdbc.query("""
                        SELECT status, COUNT(*) AS cnt, COUNT(*) FILTER (WHERE unread) AS unread_cnt
                        FROM wb_todo WHERE tenant_id = ? GROUP BY status
                        """,
                rs -> {
                    byStatus.put(rs.getString("status"), rs.getInt("cnt"));
                    unread[0] += rs.getInt("unread_cnt");
                }, tenantId);
        int total = byStatus.values().stream().mapToInt(Integer::intValue).sum();

        Map<String, Integer> byType = new LinkedHashMap<>();
        for (String type : TYPES.split(",")) {
            byType.put(type, 0);
        }
        jdbc.query("""
                        SELECT type, COUNT(*) AS cnt FROM wb_todo
                        WHERE tenant_id = ? AND status = 'PENDING' GROUP BY type
                        """,
                rs -> {
                    byType.put(rs.getString("type"), rs.getInt("cnt"));
                }, tenantId);

        return new TodoCounts(total, byStatus.getOrDefault("PENDING", 0), unread[0],
                byStatus.getOrDefault("APPROVED", 0),
                byStatus.getOrDefault("REJECTED", 0), byType);
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countUnreadTodos(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wb_todo WHERE tenant_id = ? AND unread = TRUE",
                Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 处理待办，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 待办
     */
    public boolean markTodoRead(String tenantId, String id) {
        return jdbc.update("""
                UPDATE wb_todo SET unread = FALSE, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now()), tenantId, id) > 0;
    }

    public boolean resolveTodo(String tenantId, String id, String action, String operator,
                               String comment, Instant resolvedAt) {
        return jdbc.update("""
                        UPDATE wb_todo SET status = ?, unread = FALSE, resolved_at = ?,
                            resolution_action = ?, resolution_operator = ?, resolution_comment = ?,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                        """,
                action, Timestamp.from(resolvedAt), action, operator, comment,
                Timestamp.from(resolvedAt), tenantId, id) > 0;
    }

    /**
     * 写入待办，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertTodoIfAbsent(TodoRow row) {
        jdbc.update("""
                        INSERT INTO wb_todo (id, tenant_id, type, title, status, priority, unread,
                            source_app_id, source_app_name, applicant, department, amount, currency,
                            business_id, business_no, category, submitted_at, due_at, summary,
                            resolved_at, resolution_action, resolution_operator, resolution_comment,
                            approver_id, approver_name, approver_source, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                row.id(), row.tenantId(), row.type(), row.title(), row.status(), row.priority(),
                row.unread(), row.sourceAppId(), row.sourceAppName(), row.applicant(),
                row.department(), row.amount(), row.currency(), row.businessId(), row.businessNo(),
                row.category(), Timestamp.from(row.submittedAt()), timestamp(row.dueAt()),
                row.summary(), timestamp(row.resolvedAt()), row.resolutionAction(),
                row.resolutionOperator(), row.resolutionComment(), row.approverId(),
                row.approverName(), row.approverSource(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    // ---------------------------------------------------------------- 消息

    private static final String MESSAGE_COLUMNS = """
            id, tenant_id, category, title, body, level, is_read, link, created_at
            """;

    public List<MessageRow> findMessages(String tenantId, String category, String status,
                                         String keyword, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = messageWhere(tenantId, category, status, keyword, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + MESSAGE_COLUMNS + " FROM wb_message " + where
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapMessage(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、分类、状态、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param category 分类
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public int countMessages(String tenantId, String category, String status, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = messageWhere(tenantId, category, status, keyword, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM wb_message " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String messageWhere(String tenantId, String category, String status, String keyword,
                                List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (category != null && !"ALL".equals(category)) {
            where.append(" AND category = ?");
            params.add(category);
        }
        if ("UNREAD".equals(status)) {
            where.append(" AND is_read = FALSE");
        } else if ("READ".equals(status)) {
            where.append(" AND is_read = TRUE");
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(body) LIKE ?)");
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    /**
     * 查询消息，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 消息
     */
    public Optional<MessageRow> findMessage(String tenantId, String id) {
        return jdbc.query("SELECT " + MESSAGE_COLUMNS
                        + " FROM wb_message WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapMessage(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理消息，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 消息
     */
    public boolean markMessageRead(String tenantId, String id) {
        return jdbc.update("""
                UPDATE wb_message SET is_read = TRUE, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now()), tenantId, id) > 0;
    }

    /**
     * 处理相关数据，入参依次为租户标识、分类。
     *
     * @param tenantId 租户标识
     *
     * @param category 分类
     *
     * @return 相关数据
     */
    public int markAllMessagesRead(String tenantId, String category) {
        Timestamp now = Timestamp.from(Instant.now());
        if (category == null || "ALL".equals(category)) {
            return jdbc.update("""
                    UPDATE wb_message SET is_read = TRUE, updated_at = ?
                    WHERE tenant_id = ? AND is_read = FALSE
                    """, now, tenantId);
        }
        return jdbc.update("""
                UPDATE wb_message SET is_read = TRUE, updated_at = ?
                WHERE tenant_id = ? AND category = ? AND is_read = FALSE
                """, now, tenantId, category);
    }

    /**
     * 处理消息，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 消息
     */
    public MessageCounts messageCounts(String tenantId) {
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        for (String category : new String[]{"APPROVAL", "SYSTEM", "ANNOUNCEMENT", "SECURITY"}) {
            byCategory.put(category, 0);
        }
        int[] total = {0};
        int[] unread = {0};
        // 一次聚合同时得到分类计数与未读数，避免对 5 万行消息做两次全量扫描
        jdbc.query("""
                        SELECT category, COUNT(*) AS cnt,
                               COUNT(*) FILTER (WHERE is_read = FALSE) AS unread_cnt
                        FROM wb_message WHERE tenant_id = ? GROUP BY category
                        """,
                rs -> {
                    byCategory.put(rs.getString("category"), rs.getInt("cnt"));
                    total[0] += rs.getInt("cnt");
                    unread[0] += rs.getInt("unread_cnt");
                }, tenantId);
        return new MessageCounts(total[0], unread[0], byCategory);
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countUnreadMessages(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wb_message WHERE tenant_id = ? AND is_read = FALSE",
                Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 写入消息，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertMessageIfAbsent(MessageRow row) {
        jdbc.update("""
                        INSERT INTO wb_message (id, tenant_id, category, title, body, level, is_read,
                            link, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                row.id(), row.tenantId(), row.category(), row.title(), row.body(), row.level(),
                row.read(), row.link(), Timestamp.from(row.createdAt()),
                Timestamp.from(Instant.now()));
    }

    // ---------------------------------------------------------------- 应用

    /**
     * 查询相关数据，入参依次为租户标识、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<AppRow> findApps(String tenantId, String keyword) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT a.app_id, a.name, a.brand, a.domain, a.description, a.availability,
                       a.entry_path, a.sort_order, a.unit_code, s.status AS sub_status,
                       s.last_used_at, s.mock_flag
                FROM wb_app a
                LEFT JOIN wb_app_subscription s
                       ON s.tenant_id = a.tenant_id AND s.app_id = a.app_id
                WHERE a.tenant_id = ?
                """);
        params.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(a.name) LIKE ? OR LOWER(a.brand) LIKE ?"
                    + " OR LOWER(a.description) LIKE ? OR LOWER(a.domain) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY a.sort_order");
        return jdbc.query(sql.toString(), (rs, i) -> mapApp(rs), params.toArray());
    }

    /**
     * 查询应用，入参依次为租户标识、应用。
     *
     * @param tenantId 租户标识
     *
     * @param appId 应用
     *
     * @return 应用
     */
    public Optional<AppRow> findApp(String tenantId, String appId) {
        return jdbc.query("""
                        SELECT a.app_id, a.name, a.brand, a.domain, a.description, a.availability,
                               a.entry_path, a.sort_order, a.unit_code, s.status AS sub_status,
                               s.last_used_at, s.mock_flag
                        FROM wb_app a
                        LEFT JOIN wb_app_subscription s
                               ON s.tenant_id = a.tenant_id AND s.app_id = a.app_id
                        WHERE a.tenant_id = ? AND a.app_id = ?
                        """,
                (rs, i) -> mapApp(rs), tenantId, appId).stream().findFirst();
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countApps(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wb_app WHERE tenant_id = ?", Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countSubscribedApps(String tenantId) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM wb_app a
                        WHERE a.tenant_id = ?
                          AND EXISTS (SELECT 1 FROM wb_app_subscription s
                                      WHERE s.tenant_id = a.tenant_id AND s.app_id = a.app_id
                                        AND s.status = 'SUBSCRIBED')
                        """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 写入订阅，入参依次为租户标识、应用、模拟。
     *
     * @param tenantId 租户标识
     *
     * @param appId 应用
     *
     * @param mock 模拟
     */
    public void insertSubscription(String tenantId, String appId, boolean mock) {
        jdbc.update("""
                        INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag,
                            subscribed_at, last_used_at)
                        VALUES (?, ?, 'SUBSCRIBED', ?, ?, NULL)
                        """, tenantId, appId, mock, Timestamp.from(Instant.now()));
    }

    /**
     * 处理应用用量，入参依次为租户标识、应用。
     *
     * @param tenantId 租户标识
     *
     * @param appId 应用
     */
    public void touchAppUsage(String tenantId, String appId) {
        jdbc.update("""
                UPDATE wb_app_subscription SET last_used_at = ?
                WHERE tenant_id = ? AND app_id = ? AND status = 'SUBSCRIBED'
                """, Timestamp.from(Instant.now()), tenantId, appId);
    }

    // ---------------------------------------------------------------- 动态

    /**
     * 查询相关数据，入参依次为租户标识、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<ActivityRow> findActivities(String tenantId, int limit) {
        return jdbc.query("""
                        SELECT id, tenant_id, app_id, app_name, actor, action, object_id, occurred_at
                        FROM wb_activity WHERE tenant_id = ?
                        ORDER BY occurred_at DESC, id DESC LIMIT ?
                        """,
                (rs, i) -> mapActivity(rs), tenantId, limit);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertActivityIfAbsent(ActivityRow row) {
        jdbc.update("""
                        INSERT INTO wb_activity (id, tenant_id, app_id, app_name, actor, action,
                            object_id, occurred_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                row.id(), row.tenantId(), row.appId(), row.appName(), row.actor(), row.action(),
                row.objectId(), Timestamp.from(row.occurredAt()));
    }

    // ---------------------------------------------------------------- 映射

    private TodoRow mapTodo(ResultSet rs) throws SQLException {
        return new TodoRow(
                rs.getString("id"), rs.getString("tenant_id"), rs.getString("type"),
                rs.getString("title"), rs.getString("status"), rs.getString("priority"),
                rs.getBoolean("unread"), rs.getString("source_app_id"),
                rs.getString("source_app_name"), rs.getString("applicant"),
                rs.getString("department"), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("business_id"), rs.getString("business_no"), rs.getString("category"),
                instant(rs.getTimestamp("submitted_at")), instant(rs.getTimestamp("due_at")),
                rs.getString("summary"), instant(rs.getTimestamp("resolved_at")),
                rs.getString("resolution_action"), rs.getString("resolution_operator"),
                rs.getString("resolution_comment"), rs.getString("approver_id"),
                rs.getString("approver_name"), rs.getString("approver_source"),
                rs.getString("source_key"), rs.getString("assignee_type"),
                rs.getString("assignee_id"), rs.getString("org_id"), rs.getString("org_path"),
                rs.getString("link"), rs.getString("actions_json"), rs.getInt("version"),
                rs.getString("claimed_by"));
    }

    private MessageRow mapMessage(ResultSet rs) throws SQLException {
        return new MessageRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("category"), rs.getString("title"), rs.getString("body"),
                rs.getString("level"), rs.getBoolean("is_read"), rs.getString("link"),
                instant(rs.getTimestamp("created_at")));
    }

    private AppRow mapApp(ResultSet rs) throws SQLException {
        return new AppRow(rs.getString("app_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("domain"), rs.getString("description"), rs.getString("availability"),
                rs.getString("entry_path"), rs.getInt("sort_order"), rs.getString("sub_status"),
                rs.getString("unit_code"), instant(rs.getTimestamp("last_used_at")),
                rs.getBoolean("mock_flag"));
    }

    private ActivityRow mapActivity(ResultSet rs) throws SQLException {
        return new ActivityRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("app_id"), rs.getString("app_name"), rs.getString("actor"),
                rs.getString("action"), rs.getString("object_id"),
                instant(rs.getTimestamp("occurred_at")));
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    /** 首页统计的单次聚合结果（待办、消息、应用与订阅数）。 */
    public record SummaryCounts(TodoCounts todo, MessageCounts message, int apps,
                                int subscribedApps) {
    }

    /** 读缓存的数据版本（毫秒时间戳 + 数量），任一分量变化即视为数据变更。 */
    public record DataVersion(long todoUpdatedAt, long messageUpdatedAt,
                              int subscriptions, int apps) {
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoRow(String id, String tenantId, String type, String title, String status,
                          String priority, boolean unread, String sourceAppId, String sourceAppName,
                          String applicant, String department, BigDecimal amount, String currency,
                          String businessId, String businessNo, String category, Instant submittedAt,
                          Instant dueAt, String summary, Instant resolvedAt, String resolutionAction,
                          String resolutionOperator, String resolutionComment, String approverId,
                          String approverName, String approverSource, String sourceKey,
                          String assigneeType, String assigneeId, String orgId, String orgPath,
                          String link, String actionsJson, int version, String claimedBy) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageRow(String id, String tenantId, String category, String title, String body,
                             String level, boolean read, String link, Instant createdAt) {
    }

    /**
     * 应用记录，作为统一工作台域内部传递的数据载体。
     */
    public record AppRow(String appId, String name, String brand, String domain, String description,
                         String availability, String entryPath, int sortOrder, String subscription,
                         String unitCode, Instant lastUsedAt, boolean mockFlag) {
        public boolean subscribed() {
            return "SUBSCRIBED".equals(subscription);
        }
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record ActivityRow(String id, String tenantId, String appId, String appName, String actor,
                              String action, String objectId, Instant occurredAt) {
    }
}
