package com.fenglin.cloud.oac.dao;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.oac.service.OacSupport;

/**
 * 知识库持久化行模型与结果集映射：字段与 V4__archive_knowledge.sql 一一对应。
 */
public final class OacKnowledgeRepository {

    private OacKnowledgeRepository() {
    }

    /**
     * SpaceRow 行模型。
     */
    public record SpaceRow(String id, String code, String name, String description, String visibility,
                           String departmentId, String ownerId, String ownerName, String status,
                           int articleCount, String createdAt, String updatedAt) {
    }

    /**
     * CategoryRow 行模型。
     */
    public record CategoryRow(String id, String spaceId, String name, int sortOrder) {
    }

    /**
     * ArticleRow 行模型。
     */
    public record ArticleRow(String id, String spaceId, String spaceName, String categoryId,
                             String categoryName, String title, String summary, String content,
                             String keywords, String visibility, String departmentId, String authorId,
                             String authorName, int currentVersion, String status, String publishedAt,
                             String reviewerId, String reviewerName, String reviewedAt,
                             String rejectReason, int viewCount, String createdAt, String updatedAt) {
    }

    /**
     * ArticleVersionRow 行模型。
     */
    public record ArticleVersionRow(int versionNo, String title, String content, String changeNote,
                                    String createdBy, String createdByName, String createdAt) {
    }

    /**
     * CommentRow 行模型。
     */
    public record CommentRow(String id, String articleId, String authorId, String authorName,
                             String content, String createdAt) {
    }

    public static final RowMapper<SpaceRow> SPACE_MAPPER = (rs, index) -> new SpaceRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("description"), rs.getString("visibility"),
            rs.getString("department_id"), rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getString("status"), rs.getInt("article_count"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<CategoryRow> CATEGORY_MAPPER = (rs, index) -> new CategoryRow(
            rs.getString("id"), rs.getString("space_id"), rs.getString("name"),
            rs.getInt("sort_order"));

    public static final RowMapper<ArticleRow> ARTICLE_MAPPER = (rs, index) -> new ArticleRow(
            rs.getString("id"), rs.getString("space_id"), rs.getString("space_name"),
            rs.getString("category_id"), rs.getString("category_name"), rs.getString("title"),
            rs.getString("summary"), rs.getString("content"), rs.getString("keywords"),
            rs.getString("visibility"), rs.getString("department_id"), rs.getString("author_id"),
            rs.getString("author_name"), rs.getInt("current_version"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("published_at")), rs.getString("reviewer_id"),
            rs.getString("reviewer_name"), OacSupport.iso(rs.getTimestamp("reviewed_at")),
            rs.getString("reject_reason"), rs.getInt("view_count"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ArticleVersionRow> ARTICLE_VERSION_MAPPER = (rs, index) ->
            new ArticleVersionRow(rs.getInt("version_no"), rs.getString("title"),
                    rs.getString("content"), rs.getString("change_note"),
                    rs.getString("created_by"), rs.getString("created_by_name"),
                    OacSupport.iso(rs.getTimestamp("created_at")));

    public static final RowMapper<CommentRow> COMMENT_MAPPER = (rs, index) -> new CommentRow(
            rs.getString("id"), rs.getString("article_id"), rs.getString("author_id"),
            rs.getString("author_name"), rs.getString("content"),
            OacSupport.iso(rs.getTimestamp("created_at")));
}
