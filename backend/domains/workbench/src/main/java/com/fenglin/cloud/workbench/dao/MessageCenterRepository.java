package com.fenglin.cloud.workbench.dao;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 消息中心数据访问：收件人维度已读/归档优先，历史租户级消息（无收件人行）回退到 is_read。
 * 查询统一以 LEFT JOIN 本人收件人行为准，保证「已读」按用户隔离。
 */
@Repository
public class MessageCenterRepository {

    private static final String FROM_WHERE = """
            FROM wb_message m
            LEFT JOIN wb_message_recipient r ON r.tenant_id = m.tenant_id
                AND r.message_id = m.id AND r.user_id = ?
            WHERE m.tenant_id = ? AND (m.expire_at IS NULL OR m.expire_at > ?)
              AND (r.id IS NOT NULL OR NOT EXISTS (SELECT 1 FROM wb_message_recipient rx
                   WHERE rx.tenant_id = m.tenant_id AND rx.message_id = m.id))
            """;

    private final JdbcTemplate jdbc;

    public MessageCenterRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<MessageViewRow> list(String tenantId, String userId, List<String> categories,
                                     String status, String level, Boolean unreadOnly,
                                     Boolean archived, String keyword, int limit, int offset) {
        Query query = query(tenantId, userId, categories, status, level, unreadOnly, archived,
                keyword);
        query.params().add(limit);
        query.params().add(offset);
        return jdbc.query("""
                        SELECT m.id, m.category, m.title, m.body, m.level, m.link, m.created_at,
                               m.is_read, r.id AS recipient_id, r.read_at, r.archived_at
                        """ + query.sql() + " ORDER BY m.created_at DESC, m.id DESC LIMIT ? OFFSET ?",
                mapper(), query.params().toArray());
    }

    public int count(String tenantId, String userId, List<String> categories, String status,
                     String level, Boolean unreadOnly, Boolean archived, String keyword) {
        Query query = query(tenantId, userId, categories, status, level, unreadOnly, archived,
                keyword);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) " + query.sql(), Integer.class,
                query.params().toArray());
        return count == null ? 0 : count;
    }

    /**
     * 处理相关数据，入参依次为租户标识、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Map<String, Object> counts(String tenantId, String userId) {
        int total = count(tenantId, userId, null, null, null, null, null, null);
        int unread = count(tenantId, userId, null, null, null, true, null, null);
        Query query = query(tenantId, userId, null, null, null, true, null, null);
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        jdbc.query("SELECT m.category, COUNT(*) AS cnt " + query.sql() + " GROUP BY m.category",
                rs -> {
                    byCategory.put(rs.getString("category"), rs.getInt("cnt"));
                }, query.params().toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        result.put("unread", unread);
        result.put("approval", byCategory.getOrDefault("APPROVAL", 0));
        result.put("system", byCategory.getOrDefault("SYSTEM", 0));
        result.put("business", byCategory.getOrDefault("BUSINESS", 0));
        return result;
    }

    /**
     * 查询相关数据，入参依次为租户标识、消息、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param messageId 消息
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Optional<MessageViewRow> find(String tenantId, String messageId, String userId) {
        return jdbc.query("""
                        SELECT m.id, m.category, m.title, m.body, m.level, m.link, m.created_at,
                               m.is_read, r.id AS recipient_id, r.read_at, r.archived_at
                        FROM wb_message m
                        LEFT JOIN wb_message_recipient r ON r.tenant_id = m.tenant_id
                            AND r.message_id = m.id AND r.user_id = ?
                        WHERE m.tenant_id = ? AND m.id = ?
                          AND (r.id IS NOT NULL OR NOT EXISTS (
                               SELECT 1 FROM wb_message_recipient rx
                               WHERE rx.tenant_id = m.tenant_id AND rx.message_id = m.id))
                        """, mapper(), userId, tenantId, messageId).stream().findFirst();
    }

    /** 内部去重回读：不按调用者可见性裁剪，避免同一 dedupeKey 被重复投递。 */
    public Optional<MessageViewRow> findAny(String tenantId, String messageId) {
        return jdbc.query("""
                        SELECT id, category, title, body, level, link, created_at
                        FROM wb_message WHERE tenant_id = ? AND id = ?
                        """,
                (rs, i) -> new MessageViewRow(rs.getString("id"), rs.getString("category"),
                        rs.getString("title"), rs.getString("body"), rs.getString("level"),
                        rs.getString("link"),
                        rs.getTimestamp("created_at") == null ? null
                                : rs.getTimestamp("created_at").toInstant(),
                        false, false, null, false),
                tenantId, messageId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、消息、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param messageId 消息
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public boolean markRead(String tenantId, String messageId, String userId) {
        Timestamp now = Timestamp.from(Instant.now());
        int recipients = jdbc.update("""
                UPDATE wb_message_recipient SET read_at = ?
                WHERE tenant_id = ? AND message_id = ? AND user_id = ? AND read_at IS NULL
                """, now, tenantId, messageId, userId);
        if (recipients > 0) {
            return true;
        }
        Boolean hasRecipient = jdbc.queryForObject("""
                        SELECT COUNT(*) > 0 FROM wb_message_recipient
                        WHERE tenant_id = ? AND message_id = ? AND user_id = ?
                        """, Boolean.class, tenantId, messageId, userId);
        if (Boolean.TRUE.equals(hasRecipient)) {
            return true;
        }
        int legacy = jdbc.update("""
                UPDATE wb_message m SET is_read = TRUE
                WHERE m.tenant_id = ? AND m.id = ?
                  AND NOT EXISTS (SELECT 1 FROM wb_message_recipient r
                                  WHERE r.tenant_id = m.tenant_id AND r.message_id = m.id)
                """, tenantId, messageId);
        if (legacy > 0) {
            return true;
        }
        Boolean exists = jdbc.queryForObject(
                "SELECT COUNT(*) > 0 FROM wb_message WHERE tenant_id = ? AND id = ?",
                Boolean.class, tenantId, messageId);
        return Boolean.TRUE.equals(exists);
    }

    /**
     * 处理相关数据，入参依次为租户标识、用户标识、分类。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param category 分类
     *
     * @return 相关数据
     */
    public int readAll(String tenantId, String userId, String category) {
        Timestamp now = Timestamp.from(Instant.now());
        boolean filtered = category != null && !category.isBlank() && !"ALL".equals(category);
        List<Object> params = new ArrayList<>(List.of(now, tenantId, userId));
        String categoryFilter = "";
        if (filtered) {
            categoryFilter = " AND message_id IN (SELECT id FROM wb_message"
                    + " WHERE tenant_id = ? AND category = ?)";
            params.add(tenantId);
            params.add(category);
        }
        int recipients = jdbc.update("UPDATE wb_message_recipient SET read_at = ?"
                + " WHERE tenant_id = ? AND user_id = ? AND read_at IS NULL" + categoryFilter,
                params.toArray());

        List<Object> legacyParams = new ArrayList<>(List.of(tenantId));
        String legacyCategory = "";
        if (filtered) {
            legacyCategory = " AND m.category = ?";
            legacyParams.add(category);
        }
        int legacy = jdbc.update("UPDATE wb_message m SET is_read = TRUE"
                + " WHERE m.tenant_id = ? AND m.is_read = FALSE"
                + " AND NOT EXISTS (SELECT 1 FROM wb_message_recipient r"
                + " WHERE r.tenant_id = m.tenant_id AND r.message_id = m.id)"
                + legacyCategory, legacyParams.toArray());
        return recipients + legacy;
    }

    /**
     * 归档相关数据，入参依次为租户标识、消息、用户标识、archived 入参。
     *
     * @param tenantId 租户标识
     *
     * @param messageId 消息
     *
     * @param userId 用户标识
     *
     * @param archived archived 入参
     *
     * @return 相关数据
     */
    public boolean archive(String tenantId, String messageId, String userId, boolean archived) {
        if (ensureRecipient(tenantId, messageId, userId) == 0) {
            return false;
        }
        jdbc.update("UPDATE wb_message_recipient SET archived_at = ?"
                        + " WHERE tenant_id = ? AND message_id = ? AND user_id = ?",
                archived ? Timestamp.from(Instant.now()) : null, tenantId, messageId, userId);
        return true;
    }

    private int ensureRecipient(String tenantId, String messageId, String userId) {
        Boolean messageExists = jdbc.queryForObject(
                "SELECT COUNT(*) > 0 FROM wb_message WHERE tenant_id = ? AND id = ?",
                Boolean.class, tenantId, messageId);
        if (!Boolean.TRUE.equals(messageExists)) {
            return 0;
        }
        Boolean recipientExists = jdbc.queryForObject("""
                        SELECT COUNT(*) > 0 FROM wb_message_recipient
                        WHERE tenant_id = ? AND message_id = ? AND user_id = ?
                        """, Boolean.class, tenantId, messageId, userId);
        if (Boolean.TRUE.equals(recipientExists)) {
            return 1;
        }
        try {
            jdbc.update("""
                            INSERT INTO wb_message_recipient (id, tenant_id, message_id, user_id,
                                channels_json, delivered_json, created_at)
                            VALUES (?, ?, ?, ?, 'INBOX', 'INBOX', ?)
                            """, "mr_" + UUID.randomUUID().toString().replace("-", ""), tenantId,
                    messageId, userId, Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 并发归档：收件人已存在
        }
        return 1;
    }

    /**
     * 查询相关数据，入参依次为租户标识、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Optional<String> findPreference(String tenantId, String userId) {
        return jdbc.query("SELECT prefs_json FROM wb_message_preference"
                        + " WHERE tenant_id = ? AND user_id = ?",
                (rs, i) -> rs.getString("prefs_json"), tenantId, userId).stream().findFirst();
    }

    /**
     * 保存相关数据，入参依次为租户标识、用户标识、JSON。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param json JSON
     */
    public void savePreference(String tenantId, String userId, String json) {
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("UPDATE wb_message_preference SET prefs_json = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND user_id = ?", json, now, tenantId, userId);
        if (updated == 0) {
            try {
                jdbc.update("""
                                INSERT INTO wb_message_preference (tenant_id, user_id, prefs_json,
                                    updated_at) VALUES (?, ?, ?, ?)
                                """, tenantId, userId, json, now);
            } catch (DuplicateKeyException ignored) {
                jdbc.update("UPDATE wb_message_preference SET prefs_json = ?, updated_at = ?"
                        + " WHERE tenant_id = ? AND user_id = ?", json, now, tenantId, userId);
            }
        }
    }

    /**
     * 查询相关数据，入参依次为编码。
     *
     * @param templateCode 编码
     *
     * @return 相关数据
     */
    public Optional<TemplateRow> findTemplate(String templateCode) {
        return jdbc.query("""
                        SELECT template_code, category, title_tpl, body_tpl, channels, level,
                               variables FROM wb_message_template WHERE template_code = ?
                        """,
                (rs, i) -> new TemplateRow(rs.getString("template_code"),
                        rs.getString("category"), rs.getString("title_tpl"),
                        rs.getString("body_tpl"), rs.getString("channels"),
                        rs.getString("level"), rs.getString("variables")),
                templateCode).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、密钥、since 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dedupeKey 密钥
     *
     * @param since since 入参
     *
     * @return 相关数据
     */
    public Optional<String> findDedupe(String tenantId, String dedupeKey, Instant since) {
        return jdbc.query("""
                        SELECT id FROM wb_message
                        WHERE tenant_id = ? AND dedupe_key = ? AND created_at >= ?
                        """, (rs, i) -> rs.getString("id"), tenantId, dedupeKey,
                Timestamp.from(since)).stream().findFirst();
    }

    public void insertMessage(String id, String tenantId, String category, String title, String body,
                              String level, String link, String templateCode, String dedupeKey,
                              String payloadJson, String sender, Instant expireAt,
                              Instant createdAt) {
        jdbc.update("""
                        INSERT INTO wb_message (id, tenant_id, category, title, body, level, is_read,
                            link, template_code, dedupe_key, expire_at, payload_json, sender,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, FALSE, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, id, tenantId, category, title, body, level, link, templateCode,
                dedupeKey, expireAt == null ? null : Timestamp.from(expireAt), payloadJson,
                sender, Timestamp.from(createdAt), Timestamp.from(createdAt));
    }

    public void insertRecipient(String id, String tenantId, String messageId, String userId,
                                String channels, String delivered) {
        try {
            jdbc.update("""
                            INSERT INTO wb_message_recipient (id, tenant_id, message_id, user_id,
                                channels_json, delivered_json, created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """, id, tenantId, messageId, userId, channels, delivered,
                    Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 收件人去重
        }
    }

    public void insertReceipt(String id, String tenantId, String messageId, String userId,
                              String channel, String status) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO wb_message_receipt (id, tenant_id, message_id, user_id, channel,
                            status, attempts, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)
                        """, id, tenantId, messageId, userId, channel, status, now, now);
    }

    /**
     * 统计相关数据，入参依次为租户标识、用户标识、since 入参。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param since since 入参
     *
     * @return 相关数据
     */
    public int countRecentMessages(String tenantId, String userId, Instant since) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM wb_message m
                        JOIN wb_message_recipient r ON r.tenant_id = m.tenant_id
                            AND r.message_id = m.id
                        WHERE m.tenant_id = ? AND r.user_id = ? AND m.created_at >= ?
                          AND m.category <> 'ALERT'
                        """, Integer.class, tenantId, userId, Timestamp.from(since));
        return count == null ? 0 : count;
    }

    private Query query(String tenantId, String userId, List<String> categories, String status,
                        String level, Boolean unreadOnly, Boolean archived, String keyword) {
        StringBuilder sql = new StringBuilder(FROM_WHERE);
        List<Object> params = new ArrayList<>(List.of(userId, tenantId,
                Timestamp.from(Instant.now())));
        if (categories != null && !categories.isEmpty() && !categories.contains("ALL")) {
            sql.append(" AND m.category IN (")
                    .append(String.join(",", categories.stream().map(item -> "?").toList()))
                    .append(')');
            params.addAll(categories);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            if ("UNREAD".equalsIgnoreCase(status)) {
                sql.append(" AND ").append(unreadExpression());
            } else if ("READ".equalsIgnoreCase(status)) {
                sql.append(" AND NOT ").append(unreadExpression());
            }
        }
        if (level != null && !level.isBlank() && !"ALL".equals(level)) {
            sql.append(" AND m.level = ?");
            params.add(level);
        }
        if (Boolean.TRUE.equals(unreadOnly)) {
            sql.append(" AND ").append(unreadExpression());
        }
        if (Boolean.TRUE.equals(archived)) {
            sql.append(" AND r.archived_at IS NOT NULL");
        } else {
            sql.append(" AND r.archived_at IS NULL");
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(m.title) LIKE ? OR LOWER(m.body) LIKE ?)");
            params.add(like);
            params.add(like);
        }
        return new Query(sql.toString(), params);
    }

    private static String unreadExpression() {
        return "((r.id IS NOT NULL AND r.read_at IS NULL)"
                + " OR (r.id IS NULL AND m.is_read = FALSE))";
    }

    private RowMapper<MessageViewRow> mapper() {
        return (rs, i) -> new MessageViewRow(rs.getString("id"), rs.getString("category"),
                rs.getString("title"), rs.getString("body"), rs.getString("level"),
                rs.getString("link"),
                rs.getTimestamp("created_at") == null ? null
                        : rs.getTimestamp("created_at").toInstant(),
                rs.getString("recipient_id") != null, rs.getBoolean("is_read"),
                rs.getTimestamp("read_at") == null ? null
                        : rs.getTimestamp("read_at").toInstant(),
                rs.getTimestamp("archived_at") != null);
    }

    private record Query(String sql, List<Object> params) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageViewRow(String id, String category, String title, String body,
                                 String level, String link, Instant createdAt, boolean recipient,
                                 boolean legacyRead, Instant readAt, boolean archived) {
        /** 有收件人行按 read_at；历史消息无收件人时回退到租户级 is_read。 */
        public boolean read() {
            return recipient ? readAt != null : legacyRead;
        }
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record TemplateRow(String templateCode, String category, String titleTemplate,
                              String bodyTemplate, String channels, String level,
                              String variables) {
    }
}
