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
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.AnnouncementRow;
import com.fenglin.cloud.oac.dao.OacRepository.CategoryRow;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementCategory;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementDetail;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementPage;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementRequest;
import com.fenglin.cloud.oac.dto.OacDtos.AnnouncementSummary;
import com.fenglin.cloud.oac.dto.OacDtos.Attachment;
import com.fenglin.cloud.oac.dto.OacDtos.MetaOptions;
import com.fenglin.cloud.oac.dto.OacDtos.Option;
import com.fenglin.cloud.oac.dto.OacDtos.ReadReceipt;
import com.fenglin.cloud.oac.dto.OacDtos.ReadReceiptRecord;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 公告：分类、草稿编辑、发布/撤回、置顶、已读回执与附件元数据。
 * 发布是唯一状态跃迁事件源，发布事件经事务性 Outbox 投递，重复发布被状态机拒绝。
 */
@Service
public class OacAnnouncementService {

    private static final String COLUMNS = """
            a.id, a.category_id, c.name AS category_name, a.title, a.summary, a.content,
            a.status, a.pinned, a.publisher_id, a.publisher_name, a.published_at,
            a.withdrawn_at, a.view_count, a.created_at, a.updated_at,
            (SELECT COUNT(*) FROM oac_announcement_read r
              WHERE r.tenant_id = a.tenant_id AND r.announcement_id = a.id) AS read_count,
            (SELECT COUNT(*) FROM oac_announcement_read r2
              WHERE r2.tenant_id = a.tenant_id AND r2.announcement_id = a.id
                AND r2.user_id = ?) AS read_by_me
            """;

    private static final String FROM = """
            FROM oac_announcement a
            LEFT JOIN oac_announcement_category c
              ON c.tenant_id = a.tenant_id AND c.id = a.category_id
            """;

    private static final RowMapper<AnnouncementRow> ANNOUNCEMENT_WITH_READ = (rs, index) ->
            new AnnouncementRow(rs.getString("id"), rs.getString("category_id"),
                    rs.getString("category_name"), rs.getString("title"),
                    rs.getString("summary"), rs.getString("content"), rs.getString("status"),
                    rs.getBoolean("pinned"), rs.getString("publisher_id"),
                    rs.getString("publisher_name"),
                    OacSupport.iso(rs.getTimestamp("published_at")),
                    OacSupport.iso(rs.getTimestamp("withdrawn_at")), rs.getInt("view_count"),
                    rs.getInt("read_count"), rs.getBoolean("read_by_me"),
                    OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAttachmentService attachmentService;
    private final OacAudit audit;

    public OacAnnouncementService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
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
    public MetaOptions metaOptions() {
        List<Option> categories = new ArrayList<>();
        for (CategoryRow row : jdbc.query("SELECT id, code, name, sort_order"
                + " FROM oac_announcement_category WHERE tenant_id = ? ORDER BY sort_order, code",
                OacRepository.CATEGORY_MAPPER, OacSupport.requireTenant())) {
            categories.add(new Option(row.id(), row.name()));
        }
        return new MetaOptions(categories,
                options(OacSupport.VISIBILITIES, OacSupport::visibilityLabel),
                options(OacSupport.ANNOUNCEMENT_STATUSES, OacSupport::announcementStatusLabel),
                options(OacSupport.TASK_STATUSES, OacSupport::taskStatusLabel),
                List.of(new Option("PERSONAL", "个人任务"), new Option("TEAM", "团队任务")),
                options(OacSupport.PRIORITIES, code -> switch (code) {
                    case "LOW" -> "低";
                    case "MEDIUM" -> "中";
                    case "HIGH" -> "高";
                    default -> code;
                }),
                options(OacSupport.MEETING_STATUSES, OacSupport::meetingStatusLabel),
                List.of(new Option("INVITED", "待确认"), new Option("ACCEPTED", "已接受"),
                        new Option("DECLINED", "已拒绝")),
                List.of(new Option("ANNOUNCEMENT", "公告附件"), new Option("DOCUMENT", "文档附件"),
                        new Option("MEETING", "会议附件"), new Option("TASK", "任务附件"),
                        new Option("ARCHIVE_RECORD", "档案附件"),
                        new Option("KNOWLEDGE_ARTICLE", "知识文章附件")));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<AnnouncementCategory> categories() {
        String tenantId = OacSupport.requireTenant();
        return jdbc.query("SELECT id, code, name, sort_order FROM oac_announcement_category"
                        + " WHERE tenant_id = ? ORDER BY sort_order, code",
                OacRepository.CATEGORY_MAPPER, tenantId).stream()
                .map(row -> new AnnouncementCategory(row.id(), row.code(), row.name(),
                        row.sortOrder()))
                .toList();
    }

    public AnnouncementPage list(String categoryId, String status, String keyword,
                                 boolean pinnedFirst, String page, String size) {
        String tenantId = OacSupport.requireTenant();
        String userId = OacSupport.operatorId();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE a.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(tenantId);
        if (OacSupport.trimToNull(categoryId) != null) {
            where.append(" AND a.category_id = ?");
            args.add(categoryId.trim());
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND a.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ANNOUNCEMENT_STATUSES, "status", null));
        }
        if (OacSupport.trimToNull(keyword) != null) {
            where.append(" AND (LOWER(a.title) LIKE ? OR LOWER(a.summary) LIKE ?)");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            args.add(like);
            args.add(like);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + FROM + where, Integer.class,
                args.subList(1, args.size()).toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        String order = pinnedFirst ? " ORDER BY a.pinned DESC, a.published_at DESC, a.created_at DESC"
                : " ORDER BY a.created_at DESC";
        List<AnnouncementSummary> items = jdbc.query("SELECT " + COLUMNS + FROM + where + order
                        + " LIMIT ? OFFSET ?", ANNOUNCEMENT_WITH_READ, pageArgs.toArray()).stream()
                .map(this::summary)
                .toList();
        return new AnnouncementPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 明细
     */
    @Transactional
    public AnnouncementDetail detail(String announcementId) {
        String tenantId = OacSupport.requireTenant();
        jdbc.update("UPDATE oac_announcement SET view_count = view_count + 1"
                + " WHERE tenant_id = ? AND id = ?", tenantId, announcementId);
        AnnouncementRow row = require(tenantId, announcementId);
        List<Attachment> attachments = attachmentService.list(tenantId, "ANNOUNCEMENT",
                announcementId);
        return new AnnouncementDetail(row.id(), row.categoryId(), row.categoryName(), row.title(),
                row.summary(), row.content(), row.status(),
                OacSupport.announcementStatusLabel(row.status()), row.pinned(), row.publisherId(),
                row.publisherName(), row.publishedAt(), row.withdrawnAt(), row.viewCount(),
                row.readCount(), row.readByCurrentUser(), row.createdAt(), row.updatedAt(),
                attachments);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AnnouncementDetail create(AnnouncementRequest request) {
        String tenantId = OacSupport.requireTenant();
        String categoryId = resolveCategory(tenantId, request.categoryId());
        String id = OacSupport.id("ann");
        String title = OacSupport.requireText(request.title(), "标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_announcement (id, tenant_id, category_id, title, summary, content,
                    status, pinned, publisher_id, publisher_name, published_at, withdrawn_at,
                    view_count, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, NULL, NULL, NULL, NULL, 0, ?, ?)
                """, id, tenantId, categoryId, title,
                OacSupport.optionalText(request.summary(), 500, "摘要"),
                OacSupport.requireText(request.content(), "正文", 8000),
                Boolean.TRUE.equals(request.pinned()), now, now);
        audit.record("OAC_ANNOUNCEMENT_CREATE", "oac_announcement", id, "新建公告：" + title);
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为announcementId 入参、请求体。
     *
     * @param announcementId announcementId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AnnouncementDetail update(String announcementId, AnnouncementRequest request) {
        String tenantId = OacSupport.requireTenant();
        AnnouncementRow current = require(tenantId, announcementId);
        if (OacSupport.ANNOUNCEMENT_WITHDRAWN.equals(current.status())) {
            throw OacSupport.conflict("已撤回的公告不可编辑");
        }
        String categoryId = request.categoryId() == null ? current.categoryId()
                : resolveCategory(tenantId, request.categoryId());
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "标题", 200);
        jdbc.update("""
                UPDATE oac_announcement
                   SET category_id = ?, title = ?, summary = ?, content = ?, pinned = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, categoryId, title,
                request.summary() == null ? current.summary()
                        : OacSupport.optionalText(request.summary(), 500, "摘要"),
                request.content() == null ? current.content()
                        : OacSupport.requireText(request.content(), "正文", 8000),
                request.pinned() == null ? current.pinned() : request.pinned(),
                Timestamp.from(Instant.now()), tenantId, announcementId);
        audit.record("OAC_ANNOUNCEMENT_UPDATE", "oac_announcement", announcementId,
                "更新公告：" + title);
        return detail(announcementId);
    }

    /**
     * 发布相关数据，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AnnouncementDetail publish(String announcementId) {
        String tenantId = OacSupport.requireTenant();
        AnnouncementRow current = require(tenantId, announcementId);
        if (OacSupport.ANNOUNCEMENT_PUBLISHED.equals(current.status())) {
            throw OacSupport.conflict("公告已发布，请勿重复发布");
        }
        if (OacSupport.ANNOUNCEMENT_WITHDRAWN.equals(current.status())) {
            throw OacSupport.conflict("公告已撤回，不可再次发布，请新建公告");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_announcement
                   SET status = 'PUBLISHED', publisher_id = ?, publisher_name = ?,
                       published_at = ?, withdrawn_at = NULL, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId,
                announcementId);
        publishEvent(tenantId, current, now);
        audit.record("OAC_ANNOUNCEMENT_PUBLISH", "oac_announcement", announcementId,
                "发布公告：" + current.title());
        return detail(announcementId);
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参、变更原因。
     *
     * @param announcementId announcementId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public AnnouncementDetail withdraw(String announcementId, String reason) {
        String tenantId = OacSupport.requireTenant();
        AnnouncementRow current = require(tenantId, announcementId);
        if (!OacSupport.ANNOUNCEMENT_PUBLISHED.equals(current.status())) {
            throw OacSupport.conflict("只有已发布的公告可以撤回，当前状态："
                    + OacSupport.announcementStatusLabel(current.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE oac_announcement
                   SET status = 'WITHDRAWN', withdrawn_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, announcementId);
        audit.record("OAC_ANNOUNCEMENT_WITHDRAW", "oac_announcement", announcementId,
                "撤回公告：" + current.title());
        return detail(announcementId);
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参、pinned 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @param pinned pinned 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AnnouncementDetail pin(String announcementId, Boolean pinned) {
        String tenantId = OacSupport.requireTenant();
        AnnouncementRow current = require(tenantId, announcementId);
        if (OacSupport.ANNOUNCEMENT_WITHDRAWN.equals(current.status())) {
            throw OacSupport.conflict("已撤回的公告不可置顶");
        }
        boolean target = pinned == null || pinned;
        jdbc.update("UPDATE oac_announcement SET pinned = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", target, Timestamp.from(Instant.now()),
                tenantId, announcementId);
        audit.record("OAC_ANNOUNCEMENT_PIN", "oac_announcement", announcementId,
                (target ? "置顶公告：" : "取消置顶公告：") + current.title());
        return detail(announcementId);
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ReadReceipt markRead(String announcementId) {
        String tenantId = OacSupport.requireTenant();
        AnnouncementRow current = require(tenantId, announcementId);
        String userId = OacSupport.operatorId();
        boolean alreadyRead = !jdbc.query("""
                        SELECT user_id FROM oac_announcement_read
                        WHERE tenant_id = ? AND announcement_id = ? AND user_id = ?
                        """, (rs, index) -> rs.getString("user_id"), tenantId, announcementId, userId)
                .isEmpty();
        Timestamp now = Timestamp.from(Instant.now());
        if (!alreadyRead) {
            jdbc.update("""
                    INSERT INTO oac_announcement_read (tenant_id, announcement_id, user_id,
                        user_name, read_at) VALUES (?, ?, ?, ?, ?)
                    """, tenantId, announcementId, userId, OacSupport.operatorName(), now);
        }
        int readCount = countReads(tenantId, announcementId);
        String readAt = jdbc.query("""
                        SELECT read_at FROM oac_announcement_read
                        WHERE tenant_id = ? AND announcement_id = ? AND user_id = ?
                        """, (rs, index) -> OacSupport.iso(rs.getTimestamp("read_at")), tenantId,
                        announcementId, userId).stream().findFirst().orElse(OacSupport.iso(now));
        if (!alreadyRead) {
            audit.record("OAC_ANNOUNCEMENT_READ", "oac_announcement", announcementId,
                    "公告已读回执：" + current.title());
        }
        return new ReadReceipt(announcementId, userId, OacSupport.operatorName(), readAt,
                alreadyRead, readCount);
    }

    /**
     * 处理相关数据，入参依次为announcementId 入参。
     *
     * @param announcementId announcementId 入参
     *
     * @return 相关数据
     */
    public List<ReadReceiptRecord> receipts(String announcementId) {
        String tenantId = OacSupport.requireTenant();
        require(tenantId, announcementId);
        return jdbc.query("""
                        SELECT user_id, user_name, read_at FROM oac_announcement_read
                        WHERE tenant_id = ? AND announcement_id = ? ORDER BY read_at
                        """, OacRepository.READ_MAPPER, tenantId, announcementId).stream()
                .map(row -> new ReadReceiptRecord(row.userId(), row.userName(), row.readAt()))
                .toList();
    }

    private int countReads(String tenantId, String announcementId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM oac_announcement_read"
                + " WHERE tenant_id = ? AND announcement_id = ?", Integer.class, tenantId,
                announcementId);
        return value == null ? 0 : value;
    }

    private AnnouncementRow require(String tenantId, String announcementId) {
        return jdbc.query("SELECT " + COLUMNS + FROM + " WHERE a.tenant_id = ? AND a.id = ?",
                        ANNOUNCEMENT_WITH_READ, OacSupport.operatorId(), tenantId, announcementId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("公告不存在：" + announcementId));
    }

    private String resolveCategory(String tenantId, String categoryId) {
        String resolved = OacSupport.requireText(categoryId, "公告分类");
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM oac_announcement_category"
                + " WHERE tenant_id = ? AND id = ?", Integer.class, tenantId, resolved);
        if (count == null || count == 0) {
            throw ApiException.badRequest("公告分类不存在：" + resolved);
        }
        return resolved;
    }

    private AnnouncementSummary summary(AnnouncementRow row) {
        return new AnnouncementSummary(row.id(), row.categoryId(), row.categoryName(), row.title(),
                row.summary(), row.status(), OacSupport.announcementStatusLabel(row.status()),
                row.pinned(), row.publisherName(), row.publishedAt(), row.viewCount(),
                row.readCount(), row.readByCurrentUser());
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of(OacSupport.ANNOUNCEMENT_DRAFT,
                OacSupport.ANNOUNCEMENT_PUBLISHED, OacSupport.ANNOUNCEMENT_WITHDRAWN)) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) AS total FROM oac_announcement"
                + " WHERE tenant_id = ? GROUP BY status",
                (RowCallbackHandler) rs ->
                        counts.put(rs.getString("status"), rs.getInt("total")), tenantId);
        return counts;
    }

    private void publishEvent(String tenantId, AnnouncementRow row, Timestamp publishedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("announcementId", row.id());
        payload.put("tenantId", tenantId);
        payload.put("categoryId", row.categoryId());
        payload.put("categoryName", row.categoryName());
        payload.put("title", row.title());
        payload.put("pinned", row.pinned());
        payload.put("publisherId", OacSupport.operatorId());
        payload.put("publisherName", OacSupport.operatorName());
        payload.put("publishedAt", publishedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.ANNOUNCEMENT_PUBLISHED,
                OacTopics.ANNOUNCEMENT_PUBLISHED, payload);
    }

    private static List<Option> options(Set<String> codes,
                                       Function<String, String> labeler) {
        return codes.stream().sorted().map(code -> new Option(code, labeler.apply(code))).toList();
    }
}
