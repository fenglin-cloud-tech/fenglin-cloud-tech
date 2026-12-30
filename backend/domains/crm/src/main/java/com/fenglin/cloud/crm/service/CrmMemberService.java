package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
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
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.CouponRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.MemberLevelRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.MemberRow;
import com.fenglin.cloud.crm.dao.CrmMarketingRepository.PointsRow;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Coupon;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CouponPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CouponRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.LevelRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Member;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberLevel;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.PointsLedgerEntry;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.PointsRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 会员档案、等级、积分台账与优惠券。
 *
 * <p>会员等级由累计积分（totalPoints）阈值自动推导，积分兑换只扣减可用余额；
 * 等级变化（积分升级或人工调整）发布 {@code fl.crm.member.level_changed.v1}，
 * 同等级重复调整返回 409 且不重复投递事件。</p>
 */
@Service
public class CrmMemberService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmMemberService(JdbcTemplate jdbc, CrmAccountService accountService,
                            DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 会员档案

    public MemberPage members(String keyword, String levelCode, String status, String page,
                              String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(member_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(mobile) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (levelCode != null && !levelCode.isBlank()) {
            where.append(" AND level_code = ?");
            args.add(levelCode.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_member" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Member> items = jdbc.query("SELECT id, tenant_id, member_no, name, mobile, email, gender, birthday, "
                + "account_id, account_name, level_code, points_balance, total_points, status, join_date, tags, "
                + "remark, created_by, created_at, updated_at FROM crm_member" + where
                        + " ORDER BY member_no DESC LIMIT ? OFFSET ?",
                CrmMarketingRepository.MEMBER_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toMember(tenantId, row)).toList();
        return new MemberPage(items, total == null ? 0 : total, currentPage, pageSize,
                levelCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为memberId 入参。
     *
     * @param memberId memberId 入参
     *
     * @return 明细
     */
    public Member detail(String memberId) {
        String tenantId = CrmSupport.requireTenant();
        return toMember(tenantId, requireMember(tenantId, memberId));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<MemberLevel> levels() {
        String tenantId = CrmSupport.requireTenant();
        return levels(tenantId).stream().map(this::toLevel).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Member create(MemberRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("会员信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "会员姓名");
        AccountRow account = request.accountId() == null || request.accountId().isBlank() ? null
                : accountService.requireAccount(tenantId, request.accountId());
        MemberLevelRow level = resolveLevel(tenantId, 0);
        String id = CrmSupport.id("mem");
        String memberNo = nextNo(tenantId, "crm_member", "member_no", "MB");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_member (id, tenant_id, member_no, name, mobile, email, gender,
                        birthday, account_id, account_name, level_code, points_balance, total_points,
                        status, join_date, tags, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, memberNo, name, CrmSupport.trimToNull(request.mobile()),
                    CrmSupport.trimToNull(request.email()), CrmSupport.trimToNull(request.gender()),
                    CrmSupport.date(request.birthday(), "生日", null),
                    account == null ? null : account.id(),
                    account == null ? null : account.name(), level.code(),
                    CrmSupport.enumValue(request.status(), CrmSupport.MEMBER_STATUSES, "会员状态",
                            "ACTIVE"),
                    LocalDate.now(), CrmSupport.joinTags(request.tags()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("会员编号已存在：" + memberNo);
        }
        audit(tenantId, "CRM_MEMBER_CREATE", id, "新建会员 " + memberNo + "，姓名 " + name);
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为memberId 入参、请求体。
     *
     * @param memberId memberId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Member update(String memberId, MemberRequest request) {
        String tenantId = CrmSupport.requireTenant();
        MemberRow row = requireMember(tenantId, memberId);
        if (request == null) {
            throw ApiException.badRequest("会员信息不能为空");
        }
        AccountRow account = request.accountId() == null || request.accountId().isBlank() ? null
                : accountService.requireAccount(tenantId, request.accountId());
        jdbc.update("""
                UPDATE crm_member SET name = ?, mobile = ?, email = ?, gender = ?, birthday = ?,
                    account_id = ?, account_name = ?, status = ?, tags = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.mobile() == null ? row.mobile() : CrmSupport.trimToNull(request.mobile()),
                request.email() == null ? row.email() : CrmSupport.trimToNull(request.email()),
                request.gender() == null ? row.gender() : CrmSupport.trimToNull(request.gender()),
                request.birthday() == null ? row.birthday()
                        : CrmSupport.date(request.birthday(), "生日", row.birthday()),
                account == null ? row.accountId() : account.id(),
                account == null ? row.accountName() : account.name(),
                request.status() == null || request.status().isBlank() ? row.status()
                        : CrmSupport.enumValue(request.status(), CrmSupport.MEMBER_STATUSES,
                        "会员状态", row.status()),
                request.tags() == null ? row.tags() : CrmSupport.joinTags(request.tags()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, memberId);
        audit(tenantId, "CRM_MEMBER_UPDATE", memberId, "修改会员 " + row.memberNo());
        return detail(memberId);
    }

    // ---------------------------------------------------------------- 积分与等级

    /**
     * 处理相关数据，入参依次为memberId 入参、请求体。
     *
     * @param memberId memberId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Member adjustPoints(String memberId, PointsRequest request) {
        String tenantId = CrmSupport.requireTenant();
        MemberRow row = requireMember(tenantId, memberId);
        if (request == null) {
            throw ApiException.badRequest("积分变更请求不能为空");
        }
        String changeType = CrmSupport.enumValue(request.changeType(),
                CrmSupport.POINTS_CHANGE_TYPES, "积分变更类型", null);
        int points = request.points() == null ? 0 : request.points();
        if (points == 0) {
            throw ApiException.badRequest("积分变动值不能为 0");
        }
        int delta;
        switch (changeType) {
            case "EARN" -> {
                if (points <= 0) {
                    throw ApiException.badRequest("获取积分必须为正数");
                }
                delta = points;
            }
            case "REDEEM", "EXPIRE" -> {
                if (points <= 0) {
                    throw ApiException.badRequest("扣减积分必须为正数");
                }
                delta = -points;
            }
            default -> delta = points;
        }
        int balance = row.pointsBalance() + delta;
        if (balance < 0) {
            throw ApiException.badRequest("积分余额不足，当前余额：" + row.pointsBalance());
        }
        int totalPoints = row.totalPoints() + (delta > 0 ? delta : 0);
        MemberLevelRow newLevel = resolveLevel(tenantId, totalPoints);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_member SET points_balance = ?, total_points = ?, level_code = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, balance, totalPoints, newLevel.code(), now, tenantId, memberId);
        jdbc.update("""
                INSERT INTO crm_member_points_ledger (id, tenant_id, member_id, change_type, points,
                    balance_after, source, business_no, remark, operator, occurred_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, CrmSupport.id("pl"), tenantId, memberId, changeType, delta, balance,
                CrmSupport.trimToNull(request.source()), CrmSupport.trimToNull(request.businessNo()),
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        if (!newLevel.code().equals(row.levelCode())) {
            publishLevelChanged(tenantId, row, newLevel, totalPoints, "积分变动自动升级");
        }
        audit(tenantId, "CRM_MEMBER_POINTS", memberId,
                "会员 " + row.memberNo() + " " + changeType + " " + delta + "，余额 " + balance);
        return detail(memberId);
    }

    /**
     * 处理相关数据，入参依次为memberId 入参、请求体。
     *
     * @param memberId memberId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Member changeLevel(String memberId, LevelRequest request) {
        String tenantId = CrmSupport.requireTenant();
        MemberRow row = requireMember(tenantId, memberId);
        if (request == null) {
            throw ApiException.badRequest("等级调整请求不能为空");
        }
        MemberLevelRow level = requireLevel(tenantId,
                CrmSupport.requireText(request.levelCode(), "会员等级"));
        if (level.code().equals(row.levelCode())) {
            throw CrmSupport.conflict("会员已处于该等级：" + level.name());
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_member SET level_code = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, level.code(), now, tenantId, memberId);
        publishLevelChanged(tenantId, row, level, row.totalPoints(),
                CrmSupport.trimToNull(request.reason()));
        audit(tenantId, "CRM_MEMBER_LEVEL", memberId,
                "会员 " + row.memberNo() + " 等级调整为 " + level.code());
        return detail(memberId);
    }

    /**
     * 处理相关数据，入参依次为memberId 入参、limit 入参。
     *
     * @param memberId memberId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<PointsLedgerEntry> pointsLedger(String memberId, String limit) {
        String tenantId = CrmSupport.requireTenant();
        requireMember(tenantId, memberId);
        int max = parseLimit(limit);
        return jdbc.query("""
                        SELECT id, tenant_id, member_id, change_type, points, balance_after, source, business_no,
                               remark, operator, occurred_at, created_at FROM crm_member_points_ledger
                        WHERE tenant_id = ? AND member_id = ?
                        ORDER BY occurred_at DESC, id DESC LIMIT ?
                        """, CrmMarketingRepository.POINTS_MAPPER, tenantId, memberId, max).stream()
                .map(this::toPoints).toList();
    }

    // ---------------------------------------------------------------- 优惠券

    public CouponPage coupons(String keyword, String status, String memberId, String page,
                              String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(coupon_code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (memberId != null && !memberId.isBlank()) {
            where.append(" AND member_id = ?");
            args.add(memberId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_coupon" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Coupon> items = jdbc.query("SELECT id, tenant_id, coupon_code, name, type, face_value, discount_rate, "
                + "min_amount, member_id, campaign_id, status, valid_from, valid_to, issued_at, used_at, remark, "
                + "created_at FROM crm_coupon" + where
                        + " ORDER BY coupon_code DESC LIMIT ? OFFSET ?",
                CrmMarketingRepository.COUPON_MAPPER, pageArgs.toArray()).stream()
                .map(this::toCoupon).toList();
        return new CouponPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Coupon issueCoupon(CouponRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("优惠券信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "优惠券名称");
        String type = CrmSupport.enumValue(request.type(), CrmSupport.COUPON_TYPES, "优惠券类型",
                "AMOUNT");
        BigDecimal faceValue = CrmSupport.amount(request.faceValue());
        BigDecimal discountRate = CrmSupport.rate(request.discountRate(), "折扣率");
        if ("AMOUNT".equals(type) && faceValue.signum() <= 0) {
            throw ApiException.badRequest("满减券面额必须大于 0");
        }
        if ("DISCOUNT".equals(type)
                && (discountRate.signum() <= 0 || discountRate.compareTo(BigDecimal.ONE) >= 0)) {
            throw ApiException.badRequest("折扣券折扣率取值范围为 (0,1)");
        }
        String memberId = CrmSupport.trimToNull(request.memberId());
        if (memberId != null) {
            requireMember(tenantId, memberId);
        }
        String campaignId = CrmSupport.trimToNull(request.campaignId());
        if (campaignId != null) {
            requireCampaign(tenantId, campaignId);
        }
        String couponCode = request.couponCode() == null || request.couponCode().isBlank()
                ? nextNo(tenantId, "crm_coupon", "coupon_code", "CP") : request.couponCode().trim();
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("cp");
        try {
            jdbc.update("""
                    INSERT INTO crm_coupon (id, tenant_id, coupon_code, name, type, face_value,
                        discount_rate, min_amount, member_id, campaign_id, status, valid_from,
                        valid_to, issued_at, used_at, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'UNUSED', ?, ?, ?, NULL, ?, ?)
                    """, id, tenantId, couponCode, name, type, faceValue, discountRate,
                    CrmSupport.amount(request.minAmount()), memberId, campaignId,
                    CrmSupport.date(request.validFrom(), "生效日期", null),
                    CrmSupport.date(request.validTo(), "失效日期", null), now,
                    CrmSupport.trimToNull(request.remark()), now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("优惠券编码已存在：" + couponCode);
        }
        audit(tenantId, "CRM_COUPON_ISSUE", id, "发放优惠券 " + couponCode);
        return toCoupon(requireCoupon(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为couponId 入参。
     *
     * @param couponId couponId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Coupon redeemCoupon(String couponId) {
        String tenantId = CrmSupport.requireTenant();
        CouponRow row = requireCoupon(tenantId, couponId);
        if (!"UNUSED".equals(row.status())) {
            throw CrmSupport.conflict("优惠券当前状态不可使用："
                    + CrmSupport.couponStatusLabel(row.status()));
        }
        LocalDate today = LocalDate.now();
        if (row.validTo() != null && row.validTo().isBefore(today)) {
            jdbc.update("UPDATE crm_coupon SET status = 'EXPIRED' WHERE tenant_id = ? AND id = ?",
                    tenantId, couponId);
            throw CrmSupport.conflict("优惠券已过期：" + row.couponCode());
        }
        int updated = jdbc.update("""
                UPDATE crm_coupon SET status = 'USED', used_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'UNUSED'
                """, Timestamp.from(Instant.now()), tenantId, couponId);
        if (updated == 0) {
            throw CrmSupport.conflict("优惠券状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_COUPON_REDEEM", couponId, "核销优惠券 " + row.couponCode());
        return toCoupon(requireCoupon(tenantId, couponId));
    }

    // ---------------------------------------------------------------- 内部方法

    MemberRow requireMember(String tenantId, String memberId) {
        return jdbc.query("SELECT id, tenant_id, member_no, name, mobile, email, gender, birthday, account_id, "
                + "account_name, level_code, points_balance, total_points, status, join_date, tags, remark, "
                + "created_by, created_at, updated_at FROM crm_member WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.MEMBER_MAPPER, tenantId, memberId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("会员不存在：" + memberId));
    }

    CouponRow requireCoupon(String tenantId, String couponId) {
        return jdbc.query("SELECT id, tenant_id, coupon_code, name, type, face_value, discount_rate, min_amount, "
                + "member_id, campaign_id, status, valid_from, valid_to, issued_at, used_at, remark, "
                + "created_at FROM crm_coupon WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.COUPON_MAPPER, tenantId, couponId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("优惠券不存在：" + couponId));
    }

    private CrmMarketingRepository.CampaignRow requireCampaign(String tenantId, String campaignId) {
        return jdbc.query("SELECT id, tenant_id, campaign_no, name, type, channel, segment_id, status, budget, "
                + "start_date, end_date, goal, description, launched_at, launched_by, created_by, created_at, "
                + "updated_at FROM crm_campaign WHERE tenant_id = ? AND id = ?",
                        CrmMarketingRepository.CAMPAIGN_MAPPER, tenantId, campaignId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("营销活动不存在：" + campaignId));
    }

    private List<MemberLevelRow> levels(String tenantId) {
        return jdbc.query("SELECT id, tenant_id, code, name, min_points, discount_rate, sort_order, description, "
                + "created_at FROM crm_member_level WHERE tenant_id = ?"
                + " ORDER BY min_points, sort_order", CrmMarketingRepository.LEVEL_MAPPER, tenantId);
    }

    private MemberLevelRow resolveLevel(String tenantId, int totalPoints) {
        List<MemberLevelRow> levels = levels(tenantId);
        if (levels.isEmpty()) {
            throw ApiException.badRequest("当前租户尚未配置会员等级");
        }
        MemberLevelRow resolved = levels.get(0);
        for (MemberLevelRow level : levels) {
            if (totalPoints >= level.minPoints()) {
                resolved = level;
            }
        }
        return resolved;
    }

    private MemberLevelRow requireLevel(String tenantId, String code) {
        String normalized = code.trim().toUpperCase();
        return levels(tenantId).stream().filter(level -> level.code().equals(normalized))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("会员等级不存在：" + code));
    }

    private void publishLevelChanged(String tenantId, MemberRow previous, MemberLevelRow current,
                                     int totalPoints, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("memberId", previous.id());
        payload.put("memberNo", previous.memberNo());
        payload.put("tenantId", tenantId);
        payload.put("previousLevelCode", previous.levelCode());
        payload.put("currentLevelCode", current.code());
        payload.put("currentLevelName", current.name());
        payload.put("totalPoints", totalPoints);
        payload.put("reason", reason);
        payload.put("changedAt", Instant.now().toString());
        eventPublisher.publish(CrmTopics.MEMBER_LEVEL_CHANGED, CrmTopics.MEMBER_LEVEL_CHANGED,
                payload);
    }

    private Map<String, Integer> levelCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (MemberLevelRow level : levels(tenantId)) {
            counts.put(level.code(), 0);
        }
        jdbc.query("SELECT level_code, COUNT(*) total FROM crm_member WHERE tenant_id = ?"
                + " GROUP BY level_code", rs -> {
                    counts.put(rs.getString("level_code"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Member toMember(String tenantId, MemberRow row) {
        MemberLevelRow level = levels(tenantId).stream()
                .filter(item -> item.code().equals(row.levelCode())).findFirst().orElse(null);
        return new Member(row.id(), row.memberNo(), row.name(), row.mobile(), row.email(),
                row.gender(), CrmSupport.dateText(row.birthday()), row.accountId(),
                row.accountName(), row.levelCode(), level == null ? row.levelCode() : level.name(),
                level == null ? BigDecimal.ONE : level.discountRate(), row.pointsBalance(),
                row.totalPoints(), row.status(), CrmSupport.memberStatusLabel(row.status()),
                CrmSupport.dateText(row.joinDate()), CrmSupport.splitTags(row.tags()),
                row.remark(), CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private MemberLevel toLevel(MemberLevelRow row) {
        return new MemberLevel(row.id(), row.code(), row.name(), row.minPoints(),
                row.discountRate(), row.sortOrder(), row.description());
    }

    private PointsLedgerEntry toPoints(PointsRow row) {
        return new PointsLedgerEntry(row.id(), row.memberId(), row.changeType(), row.points(),
                row.balanceAfter(), row.source(), row.businessNo(), row.remark(), row.operator(),
                CrmSupport.iso(row.occurredAt()), CrmSupport.iso(row.createdAt()));
    }

    private Coupon toCoupon(CouponRow row) {
        return new Coupon(row.id(), row.couponCode(), row.name(), row.type(),
                CrmSupport.couponTypeLabel(row.type()), CrmSupport.amount(row.faceValue()),
                row.discountRate(), CrmSupport.amount(row.minAmount()), row.memberId(),
                row.campaignId(), row.status(), CrmSupport.couponStatusLabel(row.status()),
                CrmSupport.dateText(row.validFrom()), CrmSupport.dateText(row.validTo()),
                CrmSupport.iso(row.issuedAt()), CrmSupport.iso(row.usedAt()), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private static int parseLimit(String limit) {
        if (limit == null || limit.isBlank()) {
            return 50;
        }
        try {
            int value = Integer.parseInt(limit.trim());
            if (value < 1 || value > 200) {
                throw ApiException.badRequest("limit 取值范围为 1-200");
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
                TenantContext.userName(), TenantContext.clientId(), action, "crm_member",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
