package com.fenglin.collab.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 管理端治理查询：会话审计。
 */
@Mapper
public interface AdminMapper {

    @Select("""
            SELECT CAST(c.id AS varchar) AS "convId", c.title AS "title", c.conv_type AS "convType",
                   c.member_count AS "memberCount", c.status AS "status",
                   (EXTRACT(EPOCH FROM c.created_at) * 1000)::bigint AS "createdAt",
                   EXISTS (SELECT 1 FROM collab_setting s
                           WHERE s.tenant_id = c.tenant_id AND s.deleted = 0
                             AND s.setting_key = 'im.conv.ban.' || CAST(c.id AS varchar)
                             AND (s.content ->> 'banned')::boolean) AS "banned",
                   (SELECT count(1) FROM collab_message m
                    WHERE m.tenant_id = c.tenant_id AND m.conversation_id = c.id AND m.deleted = 0) AS "msgCount"
            FROM collab_conversation c
            WHERE c.tenant_id = #{tenantId} AND c.deleted = 0
              AND (CAST(#{keyword,jdbcType=VARCHAR} AS varchar) IS NULL
                   OR c.title ILIKE '%' || #{keyword} || '%')
              AND (CAST(#{startAt,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                   OR c.created_at >= #{startAt})
              AND (CAST(#{endAt,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                   OR c.created_at < #{endAt})
            ORDER BY c.created_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listConversationsForAudit(@Param("tenantId") long tenantId,
                                                        @Param("keyword") String keyword,
                                                        @Param("startAt") OffsetDateTime startAt,
                                                        @Param("endAt") OffsetDateTime endAt,
                                                        @Param("offset") int offset,
                                                        @Param("size") int size);

    @Select("""
            SELECT count(1)
            FROM collab_conversation c
            WHERE c.tenant_id = #{tenantId} AND c.deleted = 0
              AND (CAST(#{keyword,jdbcType=VARCHAR} AS varchar) IS NULL
                   OR c.title ILIKE '%' || #{keyword} || '%')
              AND (CAST(#{startAt,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                   OR c.created_at >= #{startAt})
              AND (CAST(#{endAt,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                   OR c.created_at < #{endAt})
            """)
    long countConversationsForAudit(@Param("tenantId") long tenantId,
                                    @Param("keyword") String keyword,
                                    @Param("startAt") OffsetDateTime startAt,
                                    @Param("endAt") OffsetDateTime endAt);

    /**
     * 单会话导出元数据：不查询 content_cipher / summary 等正文相关列。
     */
    @Select("""
            SELECT CAST(c.id AS varchar) AS "convId", c.title AS "title", c.conv_type AS "convType",
                   c.status AS "status", c.member_count AS "memberCount", c.owner_id AS "ownerId",
                   (EXTRACT(EPOCH FROM c.created_at) * 1000)::bigint AS "createdAt",
                   (EXTRACT(EPOCH FROM c.last_message_at) * 1000)::bigint AS "lastMessageAt"
            FROM collab_conversation c
            WHERE c.tenant_id = #{tenantId} AND c.id = CAST(#{conversationId} AS uuid) AND c.deleted = 0
            """)
    Map<String, Object> findConversationForExport(@Param("tenantId") long tenantId,
                                                  @Param("conversationId") String conversationId);

    @Select("""
            SELECT member_id AS "memberId", role AS "role", member_status AS "memberStatus",
                   mute AS "muted", (EXTRACT(EPOCH FROM join_at) * 1000)::bigint AS "joinAt"
            FROM collab_conversation_member
            WHERE tenant_id = #{tenantId} AND conversation_id = CAST(#{conversationId} AS uuid) AND deleted = 0
            ORDER BY member_id
            """)
    List<Map<String, Object>> listMembersForExport(@Param("tenantId") long tenantId,
                                                   @Param("conversationId") String conversationId);

    @Select("""
            SELECT count(1) AS "total",
                   count(1) FILTER (WHERE msg_type = 'TEXT') AS "text",
                   count(1) FILTER (WHERE msg_type IN ('FILE', 'IMAGE', 'AUDIO', 'VIDEO')) AS "file",
                   count(1) FILTER (WHERE msg_type = 'SYSTEM') AS "system",
                   count(1) FILTER (WHERE revoked = 1) AS "revoked",
                   (EXTRACT(EPOCH FROM min(sent_at)) * 1000)::bigint AS "firstSentAt",
                   (EXTRACT(EPOCH FROM max(sent_at)) * 1000)::bigint AS "lastSentAt"
            FROM collab_message
            WHERE tenant_id = #{tenantId} AND conversation_id = CAST(#{conversationId} AS uuid) AND deleted = 0
            """)
    Map<String, Object> messageStatsForExport(@Param("tenantId") long tenantId,
                                              @Param("conversationId") String conversationId);
}
