package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacKnowledgeRepository;
import com.fenglin.cloud.oac.dao.OacKnowledgeRepository.ArticleRow;
import com.fenglin.cloud.oac.dao.OacKnowledgeRepository.SpaceRow;
import com.fenglin.cloud.oac.dto.OacDtos.Attachment;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleDetail;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticlePage;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleSummary;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.ArticleVersion;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCategory;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCategoryRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeComment;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeCommentRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeMetaOptions;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeSpace;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.KnowledgeSpaceRequest;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.Option;
import com.fenglin.cloud.oac.dto.OacKnowledgeDtos.RejectRequest;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 知识库：空间、分类、文章与版本、评论、附件元数据、审核发布、全文检索与可见性。
 * 可见性（公开/部门/私有）在列表、检索、详情三处一致校验；发布是唯一发布事件源。
 */
@Service
public class OacKnowledgeService {

    private static final String ARTICLE_COLUMNS = """
            a.id, a.space_id, s.name AS space_name, a.category_id, c.name AS category_name,
            a.title, a.summary, a.content, a.keywords, a.visibility, a.department_id,
            a.author_id, a.author_name, a.current_version, a.status, a.published_at,
            a.reviewer_id, a.reviewer_name, a.reviewed_at, a.reject_reason, a.view_count,
            a.created_at, a.updated_at
            """;

    private static final String ARTICLE_FROM = """
            FROM oac_knowledge_article a
            LEFT JOIN oac_knowledge_space s
              ON s.tenant_id = a.tenant_id AND s.id = a.space_id
            LEFT JOIN oac_knowledge_category c
              ON c.tenant_id = a.tenant_id AND c.id = a.category_id
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAttachmentService attachmentService;
    private final OacAudit audit;

    public OacKnowledgeService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                               OacAttachmentService attachmentService, OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.attachmentService = attachmentService;
        this.audit = audit;
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public KnowledgeMetaOptions metaOptions() {
        return new KnowledgeMetaOptions(
                options(OacSupport.VISIBILITIES, OacSupport::visibilityLabel),
                options(OacSupport.KNOWLEDGE_STATUSES, OacSupport::knowledgeStatusLabel),
                options(OacSupport.VISIBILITIES, OacSupport::visibilityLabel));
    }

    // ---------------------------------------------------------------- 空间与分类

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<KnowledgeSpace> spaces() {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE s.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (!OacSupport.isPlatformAdmin()) {
            where.append(" AND (s.owner_id = ? OR s.visibility = 'PUBLIC'");
            args.add(OacSupport.operatorId());
            if (OacSupport.canWrite("oac:knowledge:write")) {
                where.append(" OR s.visibility = 'DEPARTMENT'");
            }
            where.append(")");
        }
        return jdbc.query("SELECT s.id, s.code, s.name, s.description, s.visibility,"
                        + " s.department_id, s.owner_id, s.owner_name, s.status,"
                        + " (SELECT COUNT(*) FROM oac_knowledge_article a"
                        + "   WHERE a.tenant_id = s.tenant_id AND a.space_id = s.id) AS article_count,"
                        + " s.created_at, s.updated_at FROM oac_knowledge_space s" + where
                        + " ORDER BY s.created_at, s.code",
                OacKnowledgeRepository.SPACE_MAPPER, args.toArray()).stream()
                .map(this::toSpace)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public KnowledgeSpace createSpace(KnowledgeSpaceRequest request) {
        String tenantId = OacSupport.requireTenant();
        String code = OacSupport.requireText(request.code(), "空间编码", 32).toUpperCase();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_knowledge_space"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("知识空间编码已存在：" + code);
        }
        String visibility = OacSupport.enumValue(request.visibility(), OacSupport.VISIBILITIES,
                "visibility", OacSupport.VISIBILITY_PUBLIC);
        String departmentId = OacSupport.optionalText(request.departmentId(), 32, "departmentId");
        if (OacSupport.VISIBILITY_DEPARTMENT.equals(visibility) && departmentId == null) {
            throw ApiException.badRequest("部门可见的知识空间必须指定 departmentId");
        }
        String id = OacSupport.id("ksp");
        String name = OacSupport.requireText(request.name(), "空间名称", 128);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_knowledge_space (id, tenant_id, code, name, description, visibility,
                    department_id, owner_id, owner_name, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """, id, tenantId, code, name,
                OacSupport.optionalText(request.description(), 500, "空间说明"), visibility,
                departmentId, OacSupport.operatorId(), OacSupport.operatorName(), now, now);
        audit.record("OAC_KNOWLEDGE_SPACE_CREATE", "oac_knowledge_space", id,
                "新建知识空间：" + code + " " + name);
        return toSpace(requireSpace(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为spaceId 入参。
     *
     * @param spaceId spaceId 入参
     *
     * @return 相关数据
     */
    public List<KnowledgeCategory> categories(String spaceId) {
        String tenantId = OacSupport.requireTenant();
        SpaceRow space = requireSpace(tenantId, spaceId);
        requireSpaceReadable(space);
        return jdbc.query("SELECT id, space_id, name, sort_order FROM oac_knowledge_category"
                        + " WHERE tenant_id = ? AND space_id = ? ORDER BY sort_order, name",
                OacKnowledgeRepository.CATEGORY_MAPPER, tenantId, spaceId).stream()
                .map(row -> new KnowledgeCategory(row.id(), row.spaceId(), row.name(),
                        row.sortOrder()))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为spaceId 入参、请求体。
     *
     * @param spaceId spaceId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public KnowledgeCategory createCategory(String spaceId, KnowledgeCategoryRequest request) {
        String tenantId = OacSupport.requireTenant();
        SpaceRow space = requireSpace(tenantId, spaceId);
        requireSpaceReadable(space);
        if (!OacSupport.isPlatformAdmin() && !space.ownerId().equals(OacSupport.operatorId())
                && !OacSupport.canWrite("oac:knowledge:write")) {
            throw ApiException.forbidden("无权维护该知识空间的分类");
        }
        String name = OacSupport.requireText(request.name(), "分类名称", 64);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_knowledge_category"
                + " WHERE tenant_id = ? AND space_id = ? AND name = ?", Integer.class, tenantId,
                spaceId, name);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("同一知识空间下分类名称已存在：" + name);
        }
        String id = OacSupport.id("kcat");
        int sortOrder = OacSupport.intValue(request.sortOrder(), 100, "sortOrder", 0, 9999);
        jdbc.update("""
                INSERT INTO oac_knowledge_category (id, tenant_id, space_id, name, sort_order,
                    created_at) VALUES (?, ?, ?, ?, ?, ?)
                """, id, tenantId, spaceId, name, sortOrder, Timestamp.from(Instant.now()));
        audit.record("OAC_KNOWLEDGE_CATEGORY_CREATE", "oac_knowledge_category", id,
                "新建知识分类：" + name);
        return new KnowledgeCategory(id, spaceId, name, sortOrder);
    }

    // ---------------------------------------------------------------- 文章

    public ArticlePage list(String spaceId, String categoryId, String status, String visibility,
                            String keyword, String page, String size) {
        return query(spaceId, categoryId, status, visibility, keyword, page, size);
    }

    /**
     * 检索相关数据，入参依次为检索关键字、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public ArticlePage search(String keyword, String page, String size) {
        String resolved = OacSupport.requireText(keyword, "搜索关键字");
        return query(null, null, null, null, resolved, page, size);
    }

    /**
     * 处理明细，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 明细
     */
    @Transactional
    public ArticleDetail detail(String articleId) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow row = require(tenantId, articleId);
        requireReadable(row);
        jdbc.update("UPDATE oac_knowledge_article SET view_count = view_count + 1"
                + " WHERE tenant_id = ? AND id = ?", tenantId, articleId);
        row = require(tenantId, articleId);
        List<Attachment> attachments = attachmentService.list(tenantId, "KNOWLEDGE_ARTICLE",
                articleId);
        return toDetail(row, attachments);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArticleDetail create(ArticleRequest request) {
        String tenantId = OacSupport.requireTenant();
        String spaceId = OacSupport.requireText(request.spaceId(), "知识空间");
        SpaceRow space = requireSpace(tenantId, spaceId);
        requireSpaceReadable(space);
        if (!OacSupport.isPlatformAdmin() && !space.ownerId().equals(OacSupport.operatorId())
                && !OacSupport.canWrite("oac:knowledge:write")) {
            throw ApiException.forbidden("无权在该知识空间创建文章");
        }
        String categoryId = resolveCategory(tenantId, spaceId, request.categoryId());
        String visibility = OacSupport.enumValue(request.visibility(), OacSupport.VISIBILITIES,
                "visibility", space.visibility());
        String departmentId = request.departmentId() == null ? space.departmentId()
                : OacSupport.optionalText(request.departmentId(), 32, "departmentId");
        if (OacSupport.VISIBILITY_DEPARTMENT.equals(visibility) && departmentId == null) {
            throw ApiException.badRequest("部门可见的知识文章必须指定 departmentId");
        }
        String id = OacSupport.id("kar");
        String title = OacSupport.requireText(request.title(), "文章标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_knowledge_article (id, tenant_id, space_id, category_id, title,
                    summary, content, keywords, visibility, department_id, author_id, author_name,
                    current_version, status, published_at, reviewer_id, reviewer_name, reviewed_at,
                    reject_reason, view_count, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 'DRAFT', NULL, NULL, NULL, NULL,
                    NULL, 0, ?, ?)
                """, id, tenantId, spaceId, categoryId, title,
                OacSupport.optionalText(request.summary(), 500, "摘要"),
                OacSupport.requireText(request.content(), "文章正文", 8000),
                OacSupport.optionalText(request.keywords(), 200, "关键词"), visibility,
                departmentId, OacSupport.operatorId(), OacSupport.operatorName(), now, now);
        insertVersion(tenantId, id, 1, request.title(), request.content(),
                OacSupport.optionalText(request.changeNote(), 500, "变更说明"), now);
        audit.record("OAC_KNOWLEDGE_ARTICLE_CREATE", "oac_knowledge_article", id,
                "新建知识文章：" + title);
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为articleId 入参、请求体。
     *
     * @param articleId articleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArticleDetail update(String articleId, ArticleRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow current = require(tenantId, articleId);
        requireEditable(current);
        String spaceId = request.spaceId() == null ? current.spaceId()
                : OacSupport.requireText(request.spaceId(), "知识空间");
        if (!spaceId.equals(current.spaceId())) {
            SpaceRow space = requireSpace(tenantId, spaceId);
            requireSpaceReadable(space);
        }
        String categoryId = request.categoryId() == null ? current.categoryId()
                : resolveCategory(tenantId, spaceId, request.categoryId());
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "文章标题", 200);
        String content = request.content() == null ? current.content()
                : OacSupport.requireText(request.content(), "文章正文", 8000);
        String visibility = request.visibility() == null ? current.visibility()
                : OacSupport.enumValue(request.visibility(), OacSupport.VISIBILITIES,
                        "visibility", null);
        String departmentId = request.departmentId() == null ? current.departmentId()
                : OacSupport.optionalText(request.departmentId(), 32, "departmentId");
        if (OacSupport.VISIBILITY_DEPARTMENT.equals(visibility) && departmentId == null) {
            throw ApiException.badRequest("部门可见的知识文章必须指定 departmentId");
        }
        int version = current.currentVersion();
        Timestamp now = Timestamp.from(Instant.now());
        boolean contentChanged = !title.equals(current.title())
                || !content.equals(current.content());
        if (contentChanged) {
            version = version + 1;
            insertVersion(tenantId, articleId, version, title, content,
                    OacSupport.optionalText(request.changeNote(), 500, "变更说明"), now);
        }
        String status = current.status();
        String rejectReason = current.rejectReason();
        if (OacSupport.KNOWLEDGE_REJECTED.equals(status) && contentChanged) {
            status = OacSupport.KNOWLEDGE_DRAFT;
            rejectReason = null;
        }
        jdbc.update("""
                UPDATE oac_knowledge_article
                   SET space_id = ?, category_id = ?, title = ?, summary = ?, content = ?,
                       keywords = ?, visibility = ?, department_id = ?, current_version = ?,
                       status = ?, reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, spaceId, categoryId, title,
                request.summary() == null ? current.summary()
                        : OacSupport.optionalText(request.summary(), 500, "摘要"),
                content,
                request.keywords() == null ? current.keywords()
                        : OacSupport.optionalText(request.keywords(), 200, "关键词"),
                visibility, departmentId, version, status, rejectReason, now, tenantId, articleId);
        audit.record("OAC_KNOWLEDGE_ARTICLE_UPDATE", "oac_knowledge_article", articleId,
                "更新知识文章：" + title + "（v" + version + "）");
        return detail(articleId);
    }

    /**
     * 提交相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ArticleDetail submit(String articleId) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow current = require(tenantId, articleId);
        requireEditable(current);
        if (!OacSupport.KNOWLEDGE_DRAFT.equals(current.status())
                && !OacSupport.KNOWLEDGE_REJECTED.equals(current.status())) {
            throw OacSupport.conflict("只有草稿或已驳回文章可以提交审核，当前状态："
                    + OacSupport.knowledgeStatusLabel(current.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_knowledge_article SET status = 'IN_REVIEW', reject_reason = NULL,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, now, tenantId, articleId);
        audit.record("OAC_KNOWLEDGE_ARTICLE_SUBMIT", "oac_knowledge_article", articleId,
                "提交知识文章审核：" + current.title());
        return detail(articleId);
    }

    /**
     * 发布相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ArticleDetail publish(String articleId) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow current = require(tenantId, articleId);
        if (OacSupport.KNOWLEDGE_PUBLISHED.equals(current.status())) {
            throw OacSupport.conflict("文章已发布，请勿重复发布");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_knowledge_article
                   SET status = 'PUBLISHED', published_at = ?, reviewer_id = ?,
                       reviewer_name = ?, reviewed_at = ?, reject_reason = NULL, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status <> 'PUBLISHED'
                """, now, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId,
                articleId);
        publishEvent(tenantId, current, now);
        audit.record("OAC_KNOWLEDGE_ARTICLE_PUBLISH", "oac_knowledge_article", articleId,
                "发布知识文章：" + current.title());
        return detail(articleId);
    }

    /**
     * 驳回相关数据，入参依次为articleId 入参、请求体。
     *
     * @param articleId articleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArticleDetail reject(String articleId, RejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow current = require(tenantId, articleId);
        if (!OacSupport.KNOWLEDGE_IN_REVIEW.equals(current.status())) {
            throw OacSupport.conflict("只有审核中的文章可以驳回，当前状态："
                    + OacSupport.knowledgeStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_knowledge_article SET status = 'REJECTED', reviewer_id = ?,
                    reviewer_name = ?, reviewed_at = ?, reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'IN_REVIEW'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, reason, now,
                tenantId, articleId);
        audit.record("OAC_KNOWLEDGE_ARTICLE_REJECT", "oac_knowledge_article", articleId,
                "驳回知识文章：" + current.title());
        return detail(articleId);
    }

    /**
     * 处理相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    public List<ArticleVersion> versions(String articleId) {
        String tenantId = OacSupport.requireTenant();
        requireReadable(require(tenantId, articleId));
        return listVersions(tenantId, articleId);
    }

    /**
     * 处理相关数据，入参依次为articleId 入参、versionNo 入参。
     *
     * @param articleId articleId 入参
     *
     * @param versionNo versionNo 入参
     *
     * @return 相关数据
     */
    public ArticleVersion version(String articleId, int versionNo) {
        String tenantId = OacSupport.requireTenant();
        requireReadable(require(tenantId, articleId));
        return jdbc.query("""
                        SELECT version_no, title, content, change_note, created_by,
                               created_by_name, created_at
                        FROM oac_knowledge_article_version
                        WHERE tenant_id = ? AND article_id = ? AND version_no = ?
                        """, OacKnowledgeRepository.ARTICLE_VERSION_MAPPER, tenantId, articleId,
                        versionNo).stream()
                .findFirst()
                .map(row -> new ArticleVersion(row.versionNo(), row.title(), row.content(),
                        row.changeNote(), row.createdBy(), row.createdByName(), row.createdAt()))
                .orElseThrow(() -> ApiException.notFound("文章版本不存在：" + versionNo));
    }

    // ---------------------------------------------------------------- 评论

    /**
     * 处理相关数据，入参依次为articleId 入参。
     *
     * @param articleId articleId 入参
     *
     * @return 相关数据
     */
    public List<KnowledgeComment> comments(String articleId) {
        String tenantId = OacSupport.requireTenant();
        requireReadable(require(tenantId, articleId));
        return listComments(tenantId, articleId);
    }

    /**
     * 处理相关数据，入参依次为articleId 入参、请求体。
     *
     * @param articleId articleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public KnowledgeComment comment(String articleId, KnowledgeCommentRequest request) {
        String tenantId = OacSupport.requireTenant();
        ArticleRow article = require(tenantId, articleId);
        requireReadable(article);
        if (!OacSupport.isPlatformAdmin() && !OacSupport.canWrite("oac:knowledge:write")) {
            throw ApiException.forbidden("缺少知识库维护权限，无法评论");
        }
        String id = OacSupport.id("kcm");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_knowledge_comment (id, tenant_id, article_id, author_id,
                    author_name, content, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, articleId, OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.requireText(request.content(), "评论内容", 1000), now);
        audit.record("OAC_KNOWLEDGE_COMMENT_CREATE", "oac_knowledge_comment", id,
                "知识文章评论：" + article.title());
        return listComments(tenantId, articleId).stream()
                .filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("评论写入失败，请重试"));
    }

    // ---------------------------------------------------------------- 内部方法

    private ArticlePage query(String spaceId, String categoryId, String status, String visibility,
                              String keyword, String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE a.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        appendVisibility(where, args);
        if (OacSupport.trimToNull(spaceId) != null) {
            where.append(" AND a.space_id = ?");
            args.add(spaceId.trim());
        }
        if (OacSupport.trimToNull(categoryId) != null) {
            where.append(" AND a.category_id = ?");
            args.add(categoryId.trim());
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND a.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.KNOWLEDGE_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(visibility) != null) {
            where.append(" AND a.visibility = ?");
            args.add(OacSupport.enumValue(visibility, OacSupport.VISIBILITIES, "visibility", null));
        }
        if (OacSupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(a.title) LIKE ? OR LOWER(a.summary) LIKE ?"
                    + " OR LOWER(a.keywords) LIKE ? OR LOWER(a.content) LIKE ?"
                    + " OR EXISTS (SELECT 1 FROM oac_knowledge_article_version v"
                    + " WHERE v.tenant_id = a.tenant_id AND v.article_id = a.id"
                    + " AND v.version_no = a.current_version AND LOWER(v.content) LIKE ?))");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + ARTICLE_FROM + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ArticleSummary> items = jdbc.query("SELECT " + ARTICLE_COLUMNS + ARTICLE_FROM + where
                        + " ORDER BY a.updated_at DESC LIMIT ? OFFSET ?",
                OacKnowledgeRepository.ARTICLE_MAPPER, pageArgs.toArray()).stream()
                .map(this::summary)
                .toList();
        return new ArticlePage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    private void appendVisibility(StringBuilder where, List<Object> args) {
        if (OacSupport.isPlatformAdmin()) {
            return;
        }
        boolean writer = OacSupport.canWrite("oac:knowledge:write");
        where.append(" AND (a.author_id = ? OR (a.status = 'PUBLISHED'"
                + " AND (s.visibility = 'PUBLIC'");
        args.add(OacSupport.operatorId());
        if (writer) {
            where.append(" OR s.visibility = 'DEPARTMENT'");
        }
        where.append(") AND (a.visibility = 'PUBLIC'");
        if (writer) {
            where.append(" OR a.visibility = 'DEPARTMENT'");
        }
        where.append(")))");
    }

    private SpaceRow requireSpace(String tenantId, String spaceId) {
        return jdbc.query("SELECT s.id, s.code, s.name, s.description, s.visibility,"
                                + " s.department_id, s.owner_id, s.owner_name, s.status,"
                                + " (SELECT COUNT(*) FROM oac_knowledge_article a"
                                + "   WHERE a.tenant_id = s.tenant_id AND a.space_id = s.id)"
                                + "   AS article_count, s.created_at, s.updated_at"
                                + " FROM oac_knowledge_space s WHERE s.tenant_id = ? AND s.id = ?",
                        OacKnowledgeRepository.SPACE_MAPPER, tenantId, spaceId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("知识空间不存在：" + spaceId));
    }

    private void requireSpaceReadable(SpaceRow space) {
        if (OacSupport.isPlatformAdmin() || space.ownerId().equals(OacSupport.operatorId())) {
            return;
        }
        boolean allowed = OacSupport.VISIBILITY_PUBLIC.equals(space.visibility())
                || (OacSupport.VISIBILITY_DEPARTMENT.equals(space.visibility())
                && OacSupport.canWrite("oac:knowledge:write"));
        if (!allowed) {
            throw ApiException.forbidden("无权访问该知识空间：" + space.name());
        }
    }

    private ArticleRow require(String tenantId, String articleId) {
        return jdbc.query("SELECT " + ARTICLE_COLUMNS + ARTICLE_FROM
                                + " WHERE a.tenant_id = ? AND a.id = ?",
                        OacKnowledgeRepository.ARTICLE_MAPPER, tenantId, articleId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("知识文章不存在：" + articleId));
    }

    private void requireReadable(ArticleRow row) {
        if (OacSupport.isPlatformAdmin() || row.authorId().equals(OacSupport.operatorId())) {
            return;
        }
        requireSpaceReadable(requireSpace(OacSupport.requireTenant(), row.spaceId()));
        if (!OacSupport.KNOWLEDGE_PUBLISHED.equals(row.status())) {
            throw ApiException.forbidden("无权访问该知识文章：" + row.title());
        }
        boolean allowed = OacSupport.VISIBILITY_PUBLIC.equals(row.visibility())
                || (OacSupport.VISIBILITY_DEPARTMENT.equals(row.visibility())
                && OacSupport.canWrite("oac:knowledge:write"));
        if (!allowed) {
            throw ApiException.forbidden("无权访问该知识文章：" + row.title());
        }
    }

    private void requireEditable(ArticleRow row) {
        if (OacSupport.isPlatformAdmin() || row.authorId().equals(OacSupport.operatorId())) {
            return;
        }
        if (!OacSupport.VISIBILITY_PRIVATE.equals(row.visibility())
                && OacSupport.canWrite("oac:knowledge:write")) {
            return;
        }
        throw ApiException.forbidden("无权修改该知识文章：" + row.title());
    }

    private String resolveCategory(String tenantId, String spaceId, String categoryId) {
        String resolved = OacSupport.trimToNull(categoryId);
        if (resolved == null) {
            return null;
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM oac_knowledge_category"
                + " WHERE tenant_id = ? AND space_id = ? AND id = ?", Integer.class, tenantId,
                spaceId, resolved);
        if (count == null || count == 0) {
            throw ApiException.badRequest("知识分类不存在或不属于该空间：" + resolved);
        }
        return resolved;
    }

    private ArticleDetail toDetail(ArticleRow row, List<Attachment> attachments) {
        String tenantId = OacSupport.requireTenant();
        return new ArticleDetail(row.id(), row.spaceId(), row.spaceName(), row.categoryId(),
                row.categoryName(), row.title(), row.summary(), row.content(), row.keywords(),
                row.visibility(), OacSupport.visibilityLabel(row.visibility()),
                row.departmentId(), row.authorId(), row.authorName(), row.currentVersion(),
                row.status(), OacSupport.knowledgeStatusLabel(row.status()), row.publishedAt(),
                row.reviewerId(), row.reviewerName(), row.reviewedAt(), row.rejectReason(),
                row.viewCount(), row.createdAt(), row.updatedAt(),
                listVersions(tenantId, row.id()), attachments,
                listComments(tenantId, row.id()));
    }

    private List<ArticleVersion> listVersions(String tenantId, String articleId) {
        return jdbc.query("""
                        SELECT version_no, title, content, change_note, created_by,
                               created_by_name, created_at
                        FROM oac_knowledge_article_version
                        WHERE tenant_id = ? AND article_id = ?
                        ORDER BY version_no DESC
                        """, OacKnowledgeRepository.ARTICLE_VERSION_MAPPER, tenantId, articleId)
                .stream()
                .map(row -> new ArticleVersion(row.versionNo(), row.title(), row.content(),
                        row.changeNote(), row.createdBy(), row.createdByName(), row.createdAt()))
                .toList();
    }

    private ArticleSummary summary(ArticleRow row) {
        return new ArticleSummary(row.id(), row.spaceId(), row.spaceName(), row.categoryId(),
                row.categoryName(), row.title(), row.summary(), row.keywords(), row.visibility(),
                OacSupport.visibilityLabel(row.visibility()), row.authorId(), row.authorName(),
                row.currentVersion(), row.status(),
                OacSupport.knowledgeStatusLabel(row.status()), row.publishedAt(), row.viewCount(),
                row.updatedAt());
    }

    private KnowledgeSpace toSpace(SpaceRow row) {
        return new KnowledgeSpace(row.id(), row.code(), row.name(), row.description(),
                row.visibility(), OacSupport.visibilityLabel(row.visibility()),
                row.departmentId(), row.ownerId(), row.ownerName(), row.status(),
                row.articleCount(), row.createdAt(), row.updatedAt());
    }

    private List<KnowledgeComment> listComments(String tenantId, String articleId) {
        return jdbc.query("""
                        SELECT id, article_id, author_id, author_name, content, created_at
                        FROM oac_knowledge_comment
                        WHERE tenant_id = ? AND article_id = ?
                        ORDER BY created_at
                        """, OacKnowledgeRepository.COMMENT_MAPPER, tenantId, articleId).stream()
                .map(row -> new KnowledgeComment(row.id(), row.articleId(), row.authorId(),
                        row.authorName(), row.content(), row.createdAt()))
                .toList();
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of(OacSupport.KNOWLEDGE_DRAFT, OacSupport.KNOWLEDGE_IN_REVIEW,
                OacSupport.KNOWLEDGE_PUBLISHED, OacSupport.KNOWLEDGE_REJECTED)) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) AS total FROM oac_knowledge_article"
                        + " WHERE tenant_id = ? GROUP BY status",
                (RowCallbackHandler) rs ->
                        counts.put(rs.getString("status"), rs.getInt("total")), tenantId);
        return counts;
    }

    private void insertVersion(String tenantId, String articleId, int versionNo, String title,
                               String content, String changeNote, Timestamp now) {
        jdbc.update("""
                INSERT INTO oac_knowledge_article_version (id, tenant_id, article_id, version_no,
                    title, content, change_note, created_by, created_by_name, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, OacSupport.id("kver"), tenantId, articleId, versionNo,
                OacSupport.requireText(title, "文章标题", 200),
                OacSupport.requireText(content, "文章正文", 8000), changeNote,
                OacSupport.operatorId(), OacSupport.operatorName(), now);
    }

    private void publishEvent(String tenantId, ArticleRow row, Timestamp publishedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("articleId", row.id());
        payload.put("tenantId", tenantId);
        payload.put("spaceId", row.spaceId());
        payload.put("spaceName", row.spaceName());
        payload.put("categoryId", row.categoryId());
        payload.put("title", row.title());
        payload.put("summary", row.summary());
        payload.put("keywords", row.keywords());
        payload.put("visibility", row.visibility());
        payload.put("authorId", row.authorId());
        payload.put("authorName", row.authorName());
        payload.put("versionNo", row.currentVersion());
        payload.put("reviewerId", OacSupport.operatorId());
        payload.put("publishedAt", publishedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.KNOWLEDGE_PUBLISHED, OacTopics.KNOWLEDGE_PUBLISHED,
                payload);
    }

    private static List<Option> options(Set<String> codes,
                                        Function<String, String> labeler) {
        return codes.stream().sorted().map(code -> new Option(code, labeler.apply(code))).toList();
    }
}
