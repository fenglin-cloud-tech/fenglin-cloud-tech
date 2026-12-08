package com.fenglin.service.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.PageResult;
import com.fenglin.service.ServiceErrorCode;
import com.fenglin.service.mapper.CommonsMapper;
import com.fenglin.service.mapper.ConfigMapper;
import com.fenglin.service.support.Rows;
import com.fenglin.service.support.ServiceAudit;
import com.fenglin.service.support.ServiceContext;
import com.fenglin.service.support.ServiceMaps;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

/**
 * 知识库：分类、文章、搜索、反馈与推荐。
 */
@Service
@Transactional
public class KbService {

    private final ConfigMapper configMapper;
    private final CommonsMapper commonsMapper;
    private final ServiceAudit audit;

    public KbService(ConfigMapper configMapper, CommonsMapper commonsMapper, ServiceAudit audit) {
        this.configMapper = configMapper;
        this.commonsMapper = commonsMapper;
        this.audit = audit;
    }

    public List<Map<String, Object>> categories() {
        return configMapper.listKbCategories(ServiceContext.tenantId());
    }

    public Map<String, Object> createCategory(Map<String, Object> body) {
        long tenantId = ServiceContext.tenantId();
        long id = IdWorker.getId();
        configMapper.insertKbCategory(id, tenantId,
                ServiceContext.requireText(ServiceContext.string(body.get("name"))),
                body.get("parent_id") == null ? null : ServiceContext.requireLong(body.get("parent_id")),
                body.get("sort_no") == null ? 0 : (int) ServiceContext.requireLong(body.get("sort_no")),
                ServiceContext.userId());
        return ServiceMaps.of("id", id);
    }

    public PageResult<Map<String, Object>> list(String status, Long categoryId, String keyword,
                                                Integer page, Integer size) {
        long tenantId = ServiceContext.tenantId();
        int limit = ServiceContext.size(size);
        int offset = ServiceContext.offset(page, size);
        List<Map<String, Object>> rows = configMapper.listArticles(tenantId, blank(status), categoryId,
                blank(keyword), limit, offset);
        long total = configMapper.countArticles(tenantId, blank(status), categoryId, blank(keyword));
        return PageResult.of(rows, total, ServiceContext.page(page), limit);
    }

    public Map<String, Object> detail(long id) {
        long tenantId = ServiceContext.tenantId();
        Map<String, Object> article = configMapper.findArticle(tenantId, id);
        if (article == null) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"PUBLISHED".equals(Rows.str(article, "status"))) {
            throw new BizException(ServiceErrorCode.KB_NOT_PUBLISHED);
        }
        configMapper.increaseView(tenantId, id);
        return ServiceMaps.parse(article, "keywords");
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        long tenantId = ServiceContext.tenantId();
        long userId = ServiceContext.userId();
        long id = IdWorker.getId();
        int versionNo = body.get("version_no") == null ? 1
                : (int) ServiceContext.requireLong(body.get("version_no"));
        String status = body.get("status") == null ? "DRAFT" : ServiceContext.string(body.get("status")).toUpperCase();
        Timestamp publishedAt = "PUBLISHED".equals(status) ? commonsMapper.now() : null;
        configMapper.insertArticle(id, tenantId,
                body.get("category_id") == null ? null : ServiceContext.requireLong(body.get("category_id")),
                ServiceContext.requireText(ServiceContext.string(body.get("title"))),
                ServiceContext.string(body.get("summary")),
                ServiceContext.requireText(ServiceContext.string(body.get("content"))),
                ServiceMaps.json(body.get("keywords")), versionNo,
                body.get("visibility") == null ? "PUBLIC" : ServiceContext.string(body.get("visibility")),
                status, userId, publishedAt, "kb-" + id);
        audit.low("kb.save", "kb_article", id);
        return ServiceMaps.of("id", id, "status", status);
    }

    /**
     * 编辑已有文章：原地更新，不再新增一条记录（此前 POST 带 id 会被当成新建，导致改名后出现两条）。
     */
    @Transactional
    public Map<String, Object> update(long id, Map<String, Object> body) {
        long tenantId = ServiceContext.tenantId();
        String status = body.get("status") == null ? "DRAFT" : ServiceContext.string(body.get("status")).toUpperCase();
        int updated = configMapper.updateArticle(id, tenantId,
                body.get("category_id") == null ? null : ServiceContext.requireLong(body.get("category_id")),
                ServiceContext.requireText(ServiceContext.string(body.get("title"))),
                ServiceContext.string(body.get("summary")),
                ServiceContext.requireText(ServiceContext.string(body.get("content"))),
                ServiceMaps.json(body.get("keywords")),
                body.get("visibility") == null ? "PUBLIC" : ServiceContext.string(body.get("visibility")),
                status, ServiceContext.userId());
        if (updated == 0) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        audit.low("kb.update", "kb_article", id);
        return ServiceMaps.of("id", id, "status", status);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        int removed = configMapper.deleteArticle(ServiceContext.tenantId(), id, ServiceContext.userId());
        if (removed == 0) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        audit.high("kb.delete", "kb_article", id);
        return ServiceMaps.of("id", id, "deleted", true);
    }

    public PageResult<Map<String, Object>> feedbackList(long id, Integer page, Integer size) {
        long tenantId = ServiceContext.tenantId();
        Map<String, Object> article = configMapper.findArticle(tenantId, id);
        if (article == null) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        int limit = ServiceContext.size(size);
        int offset = ServiceContext.offset(page, size);
        List<Map<String, Object>> rows = configMapper.listKbFeedback(tenantId, id, limit, offset);
        long total = configMapper.countKbFeedback(tenantId, id);
        return PageResult.of(rows, total, ServiceContext.page(page), limit);
    }

    @Transactional
    public Map<String, Object> feedback(long id, Map<String, Object> body) {
        long tenantId = ServiceContext.tenantId();
        long userId = ServiceContext.userId();
        Map<String, Object> article = configMapper.findArticle(tenantId, id);
        if (article == null) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        boolean helpful = Boolean.TRUE.equals(body.get("helpful"));
        configMapper.insertKbFeedback(IdWorker.getId(), tenantId, id, userId, helpful,
                ServiceContext.string(body.get("reason")),
                body.get("ticket_id") == null ? null : ServiceContext.requireLong(body.get("ticket_id")));
        if (helpful) {
            configMapper.increaseHelpful(tenantId, id);
        }
        return ServiceMaps.of("article_id", id, "helpful", helpful);
    }

    public List<Map<String, Object>> suggest(Long ticketId, String keyword, Integer limit) {
        long tenantId = ServiceContext.tenantId();
        String text = ServiceContext.string(keyword);
        List<Map<String, Object>> rows = configMapper.suggestArticles(tenantId,
                text == null ? "" : text, limit == null ? 5 : Math.min(Math.max(limit, 1), 20));
        return ServiceMaps.parseAll(rows, "keywords");
    }

    /** 已发布文章全文检索：标题/摘要权重高于正文，按命中权重与有用数排序。 */
    public PageResult<Map<String, Object>> search(String keyword, Long categoryId, Integer page, Integer size) {
        String text = ServiceContext.requireText(ServiceContext.string(keyword));
        long tenantId = ServiceContext.tenantId();
        int limit = ServiceContext.size(size);
        int offset = ServiceContext.offset(page, size);
        List<Map<String, Object>> rows = configMapper.searchArticles(tenantId, categoryId, text, limit, offset);
        long total = configMapper.countSearchArticles(tenantId, categoryId, text);
        return PageResult.of(rows, total, ServiceContext.page(page), limit);
    }

    /** 撤销反馈：本人可撤销自己的反馈，具备编辑权限的管理员可撤销任意反馈。 */
    @Transactional
    public Map<String, Object> revokeFeedback(String permissions, long articleId, long feedbackId) {
        long tenantId = ServiceContext.tenantId();
        long userId = ServiceContext.userId();
        Map<String, Object> feedback = configMapper.findKbFeedback(tenantId, articleId, feedbackId);
        if (feedback == null) {
            throw new BizException(ServiceErrorCode.RESOURCE_NOT_FOUND);
        }
        boolean owner = Rows.lngVal(feedback, "userId") == userId;
        boolean canManage = permissions != null && java.util.Arrays.stream(permissions.split(","))
                .map(String::trim).anyMatch(item -> "*".equals(item) || "service:kb:edit".equals(item));
        if (!owner && !canManage) {
            throw new BizException(ServiceErrorCode.NO_PERMISSION, "只能撤销本人的知识反馈");
        }
        configMapper.deleteKbFeedback(tenantId, articleId, feedbackId);
        if (Boolean.TRUE.equals(feedback.get("helpful"))) {
            configMapper.decreaseHelpful(tenantId, articleId);
        }
        audit.low("kb.feedback.revoke", "kb_article", articleId);
        return ServiceMaps.of("article_id", articleId, "feedback_id", feedbackId, "revoked", true);
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
