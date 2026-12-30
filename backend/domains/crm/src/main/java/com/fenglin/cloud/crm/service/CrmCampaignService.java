package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.CampaignMemberRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.CampaignRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.MarketingEventRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.MemberRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.MetricRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.SegmentRow;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Campaign;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMember;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMemberRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMetric;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignRoi;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MarketingEvent;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MarketingEventRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MetricRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Segment;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.SegmentRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 营销活动、客群分群、活动成员、ROI 指标与营销事件。
 *
 * <p>活动状态：{@code DRAFT → LAUNCHED → COMPLETED}，未启动活动可 {@code CANCELLED}；
 * 启动发布 {@code fl.crm.campaign.launched.v1}，重复启动返回 409 且不重复投递事件。
 * ROI =（收入 − 成本）/ 成本，成本为 0 时 ROI 记为 0。</p>
 */
@Service
public class CrmCampaignService {

    private final JdbcTemplate jdbc;
    private final CrmMemberService memberService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmCampaignService(JdbcTemplate jdbc, CrmMemberService memberService,
                              DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.memberService = memberService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 客群分群

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Segment> segments() {
        String tenantId = CrmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, segment_no, name, criteria, member_count, status, created_by, "
                + "created_at, updated_at FROM crm_member_segment WHERE tenant_id = ?"
                        + " ORDER BY segment_no", CrmMarketingRepository.SEGMENT_MAPPER, tenantId)
                .stream().map(this::toSegment).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Segment createSegment(SegmentRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("客群信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "客群名称");
        int memberCount = request.memberCount() == null ? 0
                : CrmSupport.intValue(request.memberCount(), 0, "客群人数", 0, 10_000_000);
        String id = CrmSupport.id("seg");
        String segmentNo = nextNo(tenantId, "crm_member_segment", "segment_no", "SEG");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_member_segment (id, tenant_id, segment_no, name, criteria,
                        member_count, status, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, segmentNo, name, CrmSupport.trimToNull(request.criteria()),
                    memberCount, CrmSupport.enumValue(request.status(),
                            CrmSupport.MEMBER_STATUSES, "客群状态", "ACTIVE"),
                    CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("客群编号已存在：" + segmentNo);
        }
        audit(tenantId, "CRM_SEGMENT_CREATE", id, "新建客群 " + segmentNo + "，人数 " + memberCount);
        return toSegment(requireSegment(tenantId, id));
    }

    // ---------------------------------------------------------------- 活动

    /**
     * 处理相关数据，入参依次为检索关键字、状态、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public CampaignPage campaigns(String keyword, String status, String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(campaign_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_campaign" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Campaign> items = jdbc.query("SELECT id, tenant_id, campaign_no, name, type, channel, segment_id, "
                + "status, budget, start_date, end_date, goal, description, launched_at, launched_by, created_by, "
                + "created_at, updated_at FROM crm_campaign" + where
                        + " ORDER BY campaign_no DESC LIMIT ? OFFSET ?",
                CrmMarketingRepository.CAMPAIGN_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toCampaign(tenantId, row)).toList();
        return new CampaignPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 明细
     */
    public Campaign detail(String campaignId) {
        String tenantId = CrmSupport.requireTenant();
        return toCampaign(tenantId, requireCampaign(tenantId, campaignId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Campaign create(CampaignRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("营销活动信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "活动名称");
        String segmentId = CrmSupport.trimToNull(request.segmentId());
        if (segmentId != null) {
            requireSegment(tenantId, segmentId);
        }
        BigDecimal budget = CrmSupport.amount(request.budget());
        if (budget.signum() < 0) {
            throw ApiException.badRequest("活动预算不能为负数");
        }
        Integer goal = request.goal() == null ? null
                : CrmSupport.intValue(request.goal(), 0, "活动目标", 0, 10_000_000);
        String id = CrmSupport.id("camp");
        String campaignNo = nextNo(tenantId, "crm_campaign", "campaign_no", "MC");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_campaign (id, tenant_id, campaign_no, name, type, channel,
                        segment_id, status, budget, start_date, end_date, goal, description,
                        launched_at, launched_by, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, NULL, NULL, ?, ?, ?)
                    """, id, tenantId, campaignNo, name,
                    CrmSupport.enumValue(request.type(), CrmSupport.CAMPAIGN_TYPES, "活动类型",
                            "PROMOTION"),
                    CrmSupport.trimToNull(request.channel()), segmentId, budget,
                    CrmSupport.date(request.startDate(), "开始日期", null),
                    CrmSupport.date(request.endDate(), "结束日期", null), goal,
                    CrmSupport.trimToNull(request.description()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("活动编号已存在：" + campaignNo);
        }
        audit(tenantId, "CRM_CAMPAIGN_CREATE", id, "新建营销活动 " + campaignNo);
        return detail(id);
    }

    /** 草稿 → 已启动；发布 {@code fl.crm.campaign.launched.v1}。 */
    @Transactional
    public Campaign launch(String campaignId) {
        String tenantId = CrmSupport.requireTenant();
        CampaignRow row = requireCampaign(tenantId, campaignId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿活动可以启动，当前状态："
                    + CrmSupport.campaignStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_campaign SET status = 'LAUNCHED', launched_at = ?, launched_by = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, CrmSupport.operatorId(), now, tenantId, campaignId);
        if (updated == 0) {
            throw CrmSupport.conflict("活动状态已变化，请刷新后重试");
        }
        CampaignRow launched = requireCampaign(tenantId, campaignId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("campaignId", launched.id());
        payload.put("campaignNo", launched.campaignNo());
        payload.put("name", launched.name());
        payload.put("tenantId", tenantId);
        payload.put("type", launched.type());
        payload.put("channel", launched.channel());
        payload.put("segmentId", launched.segmentId());
        payload.put("budget", CrmSupport.amount(launched.budget()));
        payload.put("goal", launched.goal());
        payload.put("launchedBy", launched.launchedBy());
        payload.put("launchedAt", CrmSupport.iso(launched.launchedAt()));
        eventPublisher.publish(CrmTopics.CAMPAIGN_LAUNCHED, CrmTopics.CAMPAIGN_LAUNCHED, payload);
        audit(tenantId, "CRM_CAMPAIGN_LAUNCH", campaignId,
                "启动营销活动 " + launched.campaignNo());
        return detail(campaignId);
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    public List<CampaignMember> campaignMembers(String campaignId) {
        String tenantId = CrmSupport.requireTenant();
        requireCampaign(tenantId, campaignId);
        return jdbc.query("""
                        SELECT id, tenant_id, campaign_id, member_id, member_no, member_name, status, joined_at,
                               remark, created_at FROM crm_campaign_member
                        WHERE tenant_id = ? AND campaign_id = ? ORDER BY joined_at, id
                        """, CrmMarketingRepository.CAMPAIGN_MEMBER_MAPPER, tenantId, campaignId)
                .stream().map(this::toCampaignMember).toList();
    }

    /**
     * 新增相关数据，入参依次为campaignId 入参、请求体。
     *
     * @param campaignId campaignId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CampaignMember addMember(String campaignId, CampaignMemberRequest request) {
        String tenantId = CrmSupport.requireTenant();
        CampaignRow campaign = requireCampaign(tenantId, campaignId);
        if ("CANCELLED".equals(campaign.status())) {
            throw CrmSupport.conflict("已取消活动不允许添加成员");
        }
        if (request == null) {
            throw ApiException.badRequest("活动成员信息不能为空");
        }
        MemberRow member = memberService.requireMember(tenantId,
                CrmSupport.requireText(request.memberId(), "会员"));
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("cm");
        try {
            jdbc.update("""
                    INSERT INTO crm_campaign_member (id, tenant_id, campaign_id, member_id,
                        member_no, member_name, status, joined_at, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'JOINED', ?, ?, ?)
                    """, id, tenantId, campaignId, member.id(), member.memberNo(), member.name(),
                    now, CrmSupport.trimToNull(request.remark()), now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("会员已加入该活动：" + member.memberNo());
        }
        audit(tenantId, "CRM_CAMPAIGN_MEMBER", campaignId,
                "活动 " + campaign.campaignNo() + " 新增成员 " + member.memberNo());
        return jdbc.query("SELECT id, tenant_id, campaign_id, member_id, member_no, member_name, status, joined_at, "
                + "remark, created_at FROM crm_campaign_member WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.CAMPAIGN_MEMBER_MAPPER, tenantId, id).stream()
                .findFirst().map(this::toCampaignMember)
                .orElseThrow(() -> ApiException.notFound("活动成员不存在：" + id));
    }

    // ---------------------------------------------------------------- ROI 与营销事件

    /**
     * 处理相关数据，入参依次为campaignId 入参、请求体。
     *
     * @param campaignId campaignId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CampaignMetric recordMetric(String campaignId, MetricRequest request) {
        String tenantId = CrmSupport.requireTenant();
        requireCampaign(tenantId, campaignId);
        if (request == null) {
            throw ApiException.badRequest("ROI 指标不能为空");
        }
        int impressions = CrmSupport.intValue(request.impressions(), 0, "曝光量", 0, 100_000_000);
        int clicks = CrmSupport.intValue(request.clicks(), 0, "点击量", 0, 100_000_000);
        int leads = CrmSupport.intValue(request.leads(), 0, "线索量", 0, 100_000_000);
        int conversions = CrmSupport.intValue(request.conversions(), 0, "转化量", 0, 100_000_000);
        BigDecimal cost = CrmSupport.amount(request.cost());
        BigDecimal revenue = CrmSupport.amount(request.revenue());
        if (cost.signum() < 0 || revenue.signum() < 0) {
            throw ApiException.badRequest("成本与收入不能为负数");
        }
        String id = CrmSupport.id("cmet");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO crm_campaign_metric (id, tenant_id, campaign_id, metric_date,
                    impressions, clicks, leads, conversions, cost, revenue, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, campaignId,
                CrmSupport.date(request.metricDate(), "统计日期", LocalDate.now()), impressions,
                clicks, leads, conversions, cost, revenue, now);
        audit(tenantId, "CRM_CAMPAIGN_METRIC", campaignId,
                "记录活动 ROI 指标，成本 " + cost + "，收入 " + revenue);
        return jdbc.query("SELECT id, tenant_id, campaign_id, metric_date, impressions, clicks, leads, conversions, "
                + "cost, revenue, created_at FROM crm_campaign_metric WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.METRIC_MAPPER, tenantId, id).stream().findFirst()
                .map(this::toMetric)
                .orElseThrow(() -> ApiException.notFound("ROI 指标不存在：" + id));
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    public CampaignRoi roi(String campaignId) {
        String tenantId = CrmSupport.requireTenant();
        CampaignRow campaign = requireCampaign(tenantId, campaignId);
        List<MetricRow> rows = jdbc.query("""
                        SELECT id, tenant_id, campaign_id, metric_date, impressions, clicks, leads, conversions,
                               cost, revenue, created_at FROM crm_campaign_metric
                        WHERE tenant_id = ? AND campaign_id = ? ORDER BY metric_date, id
                        """, CrmMarketingRepository.METRIC_MAPPER, tenantId, campaignId);
        BigDecimal cost = rows.stream().map(MetricRow::cost)
                .reduce(CrmSupport.ZERO_AMOUNT, BigDecimal::add);
        BigDecimal revenue = rows.stream().map(MetricRow::revenue)
                .reduce(CrmSupport.ZERO_AMOUNT, BigDecimal::add);
        cost = CrmSupport.amount(cost);
        revenue = CrmSupport.amount(revenue);
        BigDecimal roi = cost.signum() == 0 ? CrmSupport.ZERO_AMOUNT
                : revenue.subtract(cost).divide(cost, 4, RoundingMode.HALF_UP);
        int impressions = rows.stream().mapToInt(MetricRow::impressions).sum();
        int clicks = rows.stream().mapToInt(MetricRow::clicks).sum();
        int leads = rows.stream().mapToInt(MetricRow::leads).sum();
        int conversions = rows.stream().mapToInt(MetricRow::conversions).sum();
        return new CampaignRoi(campaign.id(), campaign.campaignNo(), campaign.name(),
                campaign.status(), CrmSupport.campaignStatusLabel(campaign.status()),
                CrmSupport.amount(campaign.budget()), memberCount(tenantId, campaignId), cost,
                revenue, roi, impressions, clicks, leads, conversions,
                rows.stream().map(this::toMetric).toList());
    }

    /**
     * 处理营销，入参依次为campaignId 入参、memberId 入参、limit 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @param memberId memberId 入参
     *
     * @param limit limit 入参
     *
     * @return 营销
     */
    public List<MarketingEvent> marketingEvents(String campaignId, String memberId, String limit) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campaignId != null && !campaignId.isBlank()) {
            where.append(" AND campaign_id = ?");
            args.add(campaignId.trim());
        }
        if (memberId != null && !memberId.isBlank()) {
            where.append(" AND member_id = ?");
            args.add(memberId.trim());
        }
        int max = parseLimit(limit);
        args.add(max);
        return jdbc.query("SELECT id, tenant_id, member_id, campaign_id, event_type, channel, occurred_at, payload, "
                + "created_at FROM crm_marketing_event" + where
                        + " ORDER BY occurred_at DESC, id DESC LIMIT ?",
                CrmMarketingRepository.MARKETING_EVENT_MAPPER, args.toArray()).stream()
                .map(this::toMarketingEvent).toList();
    }

    /**
     * 处理营销事件，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 营销事件
     */
    @Transactional
    public MarketingEvent recordMarketingEvent(MarketingEventRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("营销事件不能为空");
        }
        String eventType = CrmSupport.requireText(request.eventType(), "事件类型");
        String memberId = CrmSupport.trimToNull(request.memberId());
        if (memberId != null) {
            memberService.requireMember(tenantId, memberId);
        }
        String campaignId = CrmSupport.trimToNull(request.campaignId());
        if (campaignId != null) {
            requireCampaign(tenantId, campaignId);
        }
        Timestamp occurredAt = request.occurredAt() == null || request.occurredAt().isBlank()
                ? Timestamp.from(Instant.now())
                : Timestamp.from(CrmSupport.instant(request.occurredAt(), "事件时间",
                Instant.now()));
        String payload = CrmSupport.trimToNull(request.payload());
        if (payload != null && payload.length() > 1000) {
            throw ApiException.badRequest("事件载荷不能超过 1000 字符");
        }
        String id = CrmSupport.id("mev");
        jdbc.update("""
                INSERT INTO crm_marketing_event (id, tenant_id, member_id, campaign_id, event_type,
                    channel, occurred_at, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, memberId, campaignId, eventType,
                CrmSupport.trimToNull(request.channel()), occurredAt, payload,
                Timestamp.from(Instant.now()));
        audit(tenantId, "CRM_MARKETING_EVENT", id,
                "记录营销事件 " + eventType + "，会员 " + memberId + "，活动 " + campaignId);
        return jdbc.query("SELECT id, tenant_id, member_id, campaign_id, event_type, channel, occurred_at, payload, "
                + "created_at FROM crm_marketing_event WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.MARKETING_EVENT_MAPPER, tenantId, id).stream()
                .findFirst().map(this::toMarketingEvent)
                .orElseThrow(() -> ApiException.notFound("营销事件不存在：" + id));
    }

    // ---------------------------------------------------------------- 内部方法

    CampaignRow requireCampaign(String tenantId, String campaignId) {
        return jdbc.query("SELECT id, tenant_id, campaign_no, name, type, channel, segment_id, status, budget, "
                + "start_date, end_date, goal, description, launched_at, launched_by, created_by, created_at, "
                + "updated_at FROM crm_campaign WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.CAMPAIGN_MAPPER, tenantId, campaignId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("营销活动不存在：" + campaignId));
    }

    private SegmentRow requireSegment(String tenantId, String segmentId) {
        return jdbc.query("SELECT id, tenant_id, segment_no, name, criteria, member_count, status, created_by, "
                + "created_at, updated_at FROM crm_member_segment WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.SEGMENT_MAPPER, tenantId, segmentId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("客群不存在：" + segmentId));
    }

    private int memberCount(String tenantId, String campaignId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM crm_campaign_member"
                + " WHERE tenant_id = ? AND campaign_id = ?", Integer.class, tenantId, campaignId);
        return count == null ? 0 : count;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "LAUNCHED", "COMPLETED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_campaign WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Campaign toCampaign(String tenantId, CampaignRow row) {
        return new Campaign(row.id(), row.campaignNo(), row.name(), row.type(),
                CrmSupport.campaignTypeLabel(row.type()), row.channel(), row.segmentId(),
                row.status(), CrmSupport.campaignStatusLabel(row.status()),
                CrmSupport.amount(row.budget()), CrmSupport.dateText(row.startDate()),
                CrmSupport.dateText(row.endDate()), row.goal(), row.description(),
                CrmSupport.iso(row.launchedAt()), row.launchedBy(),
                memberCount(tenantId, row.id()), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private Segment toSegment(SegmentRow row) {
        return new Segment(row.id(), row.segmentNo(), row.name(), row.criteria(),
                row.memberCount(), row.status(), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private CampaignMember toCampaignMember(CampaignMemberRow row) {
        return new CampaignMember(row.id(), row.campaignId(), row.memberId(), row.memberNo(),
                row.memberName(), row.status(), campaignMemberStatusLabel(row.status()),
                CrmSupport.iso(row.joinedAt()), row.remark());
    }

    private CampaignMetric toMetric(MetricRow row) {
        return new CampaignMetric(row.id(), CrmSupport.dateText(row.metricDate()),
                row.impressions(), row.clicks(), row.leads(), row.conversions(),
                CrmSupport.amount(row.cost()), CrmSupport.amount(row.revenue()));
    }

    private MarketingEvent toMarketingEvent(MarketingEventRow row) {
        return new MarketingEvent(row.id(), row.memberId(), row.campaignId(), row.eventType(),
                row.channel(), CrmSupport.iso(row.occurredAt()), row.payload(),
                CrmSupport.iso(row.createdAt()));
    }

    private static String campaignMemberStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "INVITED" -> "已邀请";
            case "JOINED" -> "已参与";
            case "CONVERTED" -> "已转化";
            default -> status;
        };
    }

    private static int parseLimit(String limit) {
        if (limit == null || limit.isBlank()) {
            return 100;
        }
        try {
            int value = Integer.parseInt(limit.trim());
            if (value < 1 || value > 500) {
                throw ApiException.badRequest("limit 取值范围为 1-500");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("limit 必须为整数：" + limit);
        }
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_campaign",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
