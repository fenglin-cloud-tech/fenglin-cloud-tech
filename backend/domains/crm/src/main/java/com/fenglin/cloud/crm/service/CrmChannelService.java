package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Date;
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
import com.fenglin.cloud.crm.dao.CrmChannelRepository;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.ChannelOrderRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.DealerRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.InventoryRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.PolicyPriceRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.PolicyRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.RebateRuleRow;
import com.fenglin.cloud.crm.dao.CrmChannelRepository.SettlementRow;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ApproveRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ChannelOrder;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ChannelOrderRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Dealer;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.DealerPage;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.DealerRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.InventoryItem;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.InventoryItemInput;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.InventoryReportRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Policy;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PolicyPrice;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PolicyPriceInput;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PolicyRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PortalView;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RebateRule;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RebateRuleRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RejectRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Settlement;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.SettlementRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.SuspendRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 渠道与经销：经销商准入与等级、渠道政策与价格、返利规则与结算、渠道订单（独立单据，
 * 可选关联本域销售订单）、渠道库存上报与渠道门户数据视图。
 *
 * <p>经销商状态机：{@code PENDING → ACTIVE}（准入通过）或 {@code PENDING → REJECTED}；
 * {@code ACTIVE → SUSPENDED} 暂停合作。返利结算 {@code DRAFT → SETTLED}，
 * 结算发布 {@code fl.crm.channel.rebate.settled.v1}，重复结算返回 409 且不重复投递事件。</p>
 *
 * <p>返利金额 = 结算区间内渠道订单金额 × 返利比例；未达返利门槛时返利为 0，
 * 结算单仍保留订单金额供审计。</p>
 */
@Service
public class CrmChannelService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmChannelService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 经销商

    public DealerPage dealers(String keyword, String status, String level, String page,
                              String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(dealer_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(contact_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(level.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_channel_dealer" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Dealer> items = jdbc.query("SELECT id, tenant_id, dealer_no, name, short_name, level, region, "
                + "contact_name, phone, email, tax_no, address, qualification_no, credit_limit, status, approved_by, "
                + "approved_at, reject_reason, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_dealer" + where
                        + " ORDER BY dealer_no LIMIT ? OFFSET ?",
                CrmChannelRepository.DEALER_MAPPER, pageArgs.toArray()).stream()
                .map(this::toDealer).toList();
        return new DealerPage(items, total == null ? 0 : total, currentPage, pageSize,
                dealerStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为dealerId 入参。
     *
     * @param dealerId dealerId 入参
     *
     * @return 相关数据
     */
    public Dealer dealer(String dealerId) {
        String tenantId = CrmSupport.requireTenant();
        return toDealer(requireDealerRow(tenantId, dealerId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dealer createDealer(DealerRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("经销商信息不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "经销商名称");
        String level = CrmSupport.enumValue(request.level(), CrmSupport.DEALER_LEVELS,
                "经销商等级", "C");
        BigDecimal creditLimit = CrmSupport.amount(request.creditLimit());
        if (creditLimit.signum() < 0) {
            throw ApiException.badRequest("授信额度不能为负数");
        }
        String dealerNo = nextNo(tenantId, "crm_channel_dealer", "dealer_no", "DL");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("dl");
        try {
            jdbc.update("""
                    INSERT INTO crm_channel_dealer (id, tenant_id, dealer_no, name, short_name,
                        level, region, contact_name, phone, email, tax_no, address,
                        qualification_no, credit_limit, status, approved_by, approved_at,
                        reject_reason, owner_id, owner_name, remark, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', NULL, NULL, NULL,
                        ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, dealerNo, name, CrmSupport.trimToNull(request.shortName()),
                    level, CrmSupport.trimToNull(request.region()),
                    CrmSupport.trimToNull(request.contactName()),
                    CrmSupport.trimToNull(request.phone()), CrmSupport.trimToNull(request.email()),
                    CrmSupport.trimToNull(request.taxNo()), CrmSupport.trimToNull(request.address()),
                    CrmSupport.trimToNull(request.qualificationNo()), creditLimit,
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("经销商编号已存在：" + dealerNo);
        }
        audit(tenantId, "CRM_CHANNEL_DEALER_CREATE", id, "新建经销商准入申请 " + dealerNo);
        return toDealer(requireDealerRow(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为dealerId 入参、请求体。
     *
     * @param dealerId dealerId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dealer updateDealer(String dealerId, DealerRequest request) {
        String tenantId = CrmSupport.requireTenant();
        DealerRow row = requireDealerRow(tenantId, dealerId);
        if ("REJECTED".equals(row.status())) {
            throw CrmSupport.conflict("已驳回经销商不能修改");
        }
        if (request == null) {
            throw ApiException.badRequest("经销商信息不能为空");
        }
        String level = request.level() == null || request.level().isBlank() ? row.level()
                : CrmSupport.enumValue(request.level(), CrmSupport.DEALER_LEVELS, "经销商等级",
                row.level());
        BigDecimal creditLimit = request.creditLimit() == null ? row.creditLimit()
                : CrmSupport.amount(request.creditLimit());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_channel_dealer SET name = ?, short_name = ?, level = ?, region = ?,
                    contact_name = ?, phone = ?, email = ?, tax_no = ?, address = ?,
                    qualification_no = ?, credit_limit = ?, owner_id = ?, owner_name = ?,
                    remark = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.shortName() == null ? row.shortName()
                        : CrmSupport.trimToNull(request.shortName()),
                level, request.region() == null ? row.region()
                        : CrmSupport.trimToNull(request.region()),
                request.contactName() == null ? row.contactName()
                        : CrmSupport.trimToNull(request.contactName()),
                request.phone() == null ? row.phone() : CrmSupport.trimToNull(request.phone()),
                request.email() == null ? row.email() : CrmSupport.trimToNull(request.email()),
                request.taxNo() == null ? row.taxNo() : CrmSupport.trimToNull(request.taxNo()),
                request.address() == null ? row.address()
                        : CrmSupport.trimToNull(request.address()),
                request.qualificationNo() == null ? row.qualificationNo()
                        : CrmSupport.trimToNull(request.qualificationNo()),
                creditLimit, request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                now, tenantId, dealerId);
        audit(tenantId, "CRM_CHANNEL_DEALER_UPDATE", dealerId,
                "修改经销商 " + row.dealerNo());
        return toDealer(requireDealerRow(tenantId, dealerId));
    }

    /** 准入通过：待审核 → 合作中。 */
    @Transactional
    public Dealer approveDealer(String dealerId, ApproveRequest request) {
        String tenantId = CrmSupport.requireTenant();
        DealerRow row = requireDealerRow(tenantId, dealerId);
        if (!"PENDING".equals(row.status())) {
            throw CrmSupport.conflict("只有待审核经销商可以准入，当前状态："
                    + CrmSupport.dealerStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_channel_dealer SET status = 'ACTIVE', approved_by = ?, approved_at = ?,
                    remark = COALESCE(?, remark), updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, CrmSupport.operatorId(), now,
                request == null ? null : CrmSupport.trimToNull(request.remark()), now, tenantId,
                dealerId);
        if (updated == 0) {
            throw CrmSupport.conflict("经销商状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_CHANNEL_DEALER_APPROVE", dealerId,
                "经销商准入通过 " + row.dealerNo());
        return toDealer(requireDealerRow(tenantId, dealerId));
    }

    /** 准入驳回：待审核 → 已驳回，必须填写原因。 */
    @Transactional
    public Dealer rejectDealer(String dealerId, RejectRequest request) {
        String tenantId = CrmSupport.requireTenant();
        DealerRow row = requireDealerRow(tenantId, dealerId);
        if (!"PENDING".equals(row.status())) {
            throw CrmSupport.conflict("只有待审核经销商可以驳回，当前状态："
                    + CrmSupport.dealerStatusLabel(row.status()));
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(),
                "驳回原因");
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_channel_dealer SET status = 'REJECTED', reject_reason = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, reason, now, tenantId, dealerId);
        if (updated == 0) {
            throw CrmSupport.conflict("经销商状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_CHANNEL_DEALER_REJECT", dealerId,
                "经销商准入驳回 " + row.dealerNo() + "，原因：" + reason);
        return toDealer(requireDealerRow(tenantId, dealerId));
    }

    /** 暂停合作：合作中 → 已暂停。 */
    @Transactional
    public Dealer suspendDealer(String dealerId, SuspendRequest request) {
        String tenantId = CrmSupport.requireTenant();
        DealerRow row = requireDealerRow(tenantId, dealerId);
        if (!"ACTIVE".equals(row.status())) {
            throw CrmSupport.conflict("只有合作中经销商可以暂停，当前状态："
                    + CrmSupport.dealerStatusLabel(row.status()));
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(),
                "暂停原因");
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_channel_dealer SET status = 'SUSPENDED', remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                """, reason, now, tenantId, dealerId);
        if (updated == 0) {
            throw CrmSupport.conflict("经销商状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_CHANNEL_DEALER_SUSPEND", dealerId,
                "经销商暂停合作 " + row.dealerNo() + "，原因：" + reason);
        return toDealer(requireDealerRow(tenantId, dealerId));
    }

    // ---------------------------------------------------------------- 渠道政策与价格

    /**
     * 处理相关数据，入参依次为检索关键字、状态、dealerLevel 入参。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param dealerLevel dealerLevel 入参
     *
     * @return 相关数据
     */
    public List<Policy> policies(String keyword, String status, String dealerLevel) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(policy_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (dealerLevel != null && !dealerLevel.isBlank()) {
            where.append(" AND dealer_level = ?");
            args.add(dealerLevel.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, policy_no, name, dealer_level, product_category, discount_rate, "
                + "min_amount, start_date, end_date, status, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_policy" + where + " ORDER BY policy_no",
                        CrmChannelRepository.POLICY_MAPPER, args.toArray()).stream()
                .map(row -> toPolicy(row, policyPrices(tenantId, row.id()))).toList();
    }

    /**
     * 处理策略，入参依次为策略。
     *
     * @param policyId 策略
     *
     * @return 策略
     */
    public Policy policy(String policyId) {
        String tenantId = CrmSupport.requireTenant();
        PolicyRow row = requirePolicyRow(tenantId, policyId);
        return toPolicy(row, policyPrices(tenantId, policyId));
    }

    /**
     * 创建策略，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 策略
     */
    @Transactional
    public Policy createPolicy(PolicyRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("渠道政策信息不能为空");
        }
        String level = CrmSupport.enumValue(request.dealerLevel(), CrmSupport.DEALER_LEVELS,
                "适用经销商等级", "B");
        BigDecimal discountRate = CrmSupport.rate(request.discountRate(), "渠道折扣率");
        BigDecimal minAmount = CrmSupport.amount(request.minAmount());
        if (minAmount.signum() < 0) {
            throw ApiException.badRequest("政策起订金额不能为负数");
        }
        String status = CrmSupport.enumValue(request.status(), CrmSupport.CHANNEL_POLICY_STATUSES,
                "渠道政策状态", "DRAFT");
        String policyNo = nextNo(tenantId, "crm_channel_policy", "policy_no", "CP");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("pol");
        try {
            jdbc.update("""
                    INSERT INTO crm_channel_policy (id, tenant_id, policy_no, name, dealer_level,
                        product_category, discount_rate, min_amount, start_date, end_date, status,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, policyNo,
                    CrmSupport.requireText(request.name(), "渠道政策名称"), level,
                    CrmSupport.trimToNull(request.productCategory()), discountRate, minAmount,
                    CrmSupport.date(request.startDate(), "政策开始日期", null),
                    CrmSupport.date(request.endDate(), "政策结束日期", null), status,
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("渠道政策编号已存在：" + policyNo);
        }
        if (request.prices() != null) {
            for (PolicyPriceInput input : request.prices()) {
                insertPolicyPrice(tenantId, id, input, now);
            }
        }
        audit(tenantId, "CRM_CHANNEL_POLICY_CREATE", id, "新建渠道政策 " + policyNo);
        return toPolicy(requirePolicyRow(tenantId, id), policyPrices(tenantId, id));
    }

    // ---------------------------------------------------------------- 返利规则

    /**
     * 处理相关数据，入参依次为状态、dealerLevel 入参。
     *
     * @param status 状态
     *
     * @param dealerLevel dealerLevel 入参
     *
     * @return 相关数据
     */
    public List<RebateRule> rebateRules(String status, String dealerLevel) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (dealerLevel != null && !dealerLevel.isBlank()) {
            where.append(" AND dealer_level = ?");
            args.add(dealerLevel.trim().toUpperCase());
        }
        return jdbc.query("SELECT id, tenant_id, rule_no, name, dealer_level, basis, rebate_rate, min_amount, "
                + "period_type, start_date, end_date, status, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_rebate_rule" + where + " ORDER BY rule_no",
                        CrmChannelRepository.REBATE_RULE_MAPPER, args.toArray()).stream()
                .map(this::toRebateRule).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RebateRule createRebateRule(RebateRuleRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("返利规则信息不能为空");
        }
        String level = CrmSupport.enumValue(request.dealerLevel(), CrmSupport.DEALER_LEVELS,
                "适用经销商等级", "B");
        String basis = CrmSupport.enumValue(request.basis(), CrmSupport.REBATE_BASES,
                "返利基数", "ORDER_AMOUNT");
        BigDecimal rebateRate = CrmSupport.rate(request.rebateRate(), "返利比例");
        BigDecimal minAmount = CrmSupport.amount(request.minAmount());
        if (minAmount.signum() < 0) {
            throw ApiException.badRequest("返利门槛金额不能为负数");
        }
        String periodType = CrmSupport.enumValue(request.periodType(), CrmSupport.PERIOD_TYPES,
                "结算周期", "MONTHLY");
        String status = CrmSupport.enumValue(request.status(), CrmSupport.REBATE_RULE_STATUSES,
                "返利规则状态", "ACTIVE");
        String ruleNo = nextNo(tenantId, "crm_channel_rebate_rule", "rule_no", "RB");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("rr");
        try {
            jdbc.update("""
                    INSERT INTO crm_channel_rebate_rule (id, tenant_id, rule_no, name, dealer_level,
                        basis, rebate_rate, min_amount, period_type, start_date, end_date, status,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, ruleNo,
                    CrmSupport.requireText(request.name(), "返利规则名称"), level, basis, rebateRate,
                    minAmount, periodType,
                    CrmSupport.date(request.startDate(), "规则开始日期", null),
                    CrmSupport.date(request.endDate(), "规则结束日期", null), status,
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("返利规则编号已存在：" + ruleNo);
        }
        audit(tenantId, "CRM_CHANNEL_REBATE_RULE_CREATE", id, "新建返利规则 " + ruleNo);
        return toRebateRule(requireRebateRuleRow(tenantId, id));
    }

    // ---------------------------------------------------------------- 返利结算

    public Map<String, Object> settlements(String keyword, String status, String dealerId,
                                           String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(settlement_no) LIKE ? OR LOWER(dealer_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (dealerId != null && !dealerId.isBlank()) {
            where.append(" AND dealer_id = ?");
            args.add(dealerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_channel_rebate_settlement"
                + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Settlement> items = jdbc.query("SELECT id, tenant_id, settlement_no, dealer_id, dealer_name, rule_id, "
                + "rule_name, period, period_start, period_end, order_amount, rebate_rate, rebate_amount, currency, "
                + "status, settled_at, settled_by, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_rebate_settlement" + where
                        + " ORDER BY settlement_no DESC LIMIT ? OFFSET ?",
                CrmChannelRepository.SETTLEMENT_MAPPER, pageArgs.toArray()).stream()
                .map(this::toSettlement).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total == null ? 0 : total);
        result.put("page", currentPage);
        result.put("size", pageSize);
        result.put("statusCounts", settlementStatusCounts(tenantId));
        return result;
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    public Settlement settlement(String settlementId) {
        String tenantId = CrmSupport.requireTenant();
        return toSettlement(requireSettlementRow(tenantId, settlementId));
    }

    /** 生成返利结算单：按规则与区间汇总渠道订单金额并计算返利。 */
    @Transactional
    public Settlement createSettlement(SettlementRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("返利结算信息不能为空");
        }
        DealerRow dealer = requireDealerRow(tenantId,
                CrmSupport.requireText(request.dealerId(), "经销商"));
        if (!"ACTIVE".equals(dealer.status())) {
            throw CrmSupport.conflict("只有合作中经销商可以结算返利，当前状态："
                    + CrmSupport.dealerStatusLabel(dealer.status()));
        }
        RebateRuleRow rule = requireRebateRuleRow(tenantId,
                CrmSupport.requireText(request.ruleId(), "返利规则"));
        if (!"ACTIVE".equals(rule.status())) {
            throw CrmSupport.conflict("返利规则未生效，无法结算");
        }
        LocalDate periodStart = CrmSupport.date(request.periodStart(), "结算开始日期", null);
        LocalDate periodEnd = CrmSupport.date(request.periodEnd(), "结算结束日期", null);
        if (periodStart == null || periodEnd == null) {
            throw ApiException.badRequest("结算区间不能为空");
        }
        if (periodEnd.isBefore(periodStart)) {
            throw ApiException.badRequest("结算结束日期不能早于开始日期");
        }
        BigDecimal orderAmount = CrmSupport.amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM crm_channel_order
                WHERE tenant_id = ? AND dealer_id = ? AND order_date BETWEEN ? AND ?
                  AND status IN ('SUBMITTED', 'CONFIRMED', 'SHIPPED', 'CLOSED')
                """, BigDecimal.class, tenantId, dealer.id(),
                Date.valueOf(periodStart), Date.valueOf(periodEnd)));
        BigDecimal rebateAmount = orderAmount.compareTo(rule.minAmount()) < 0
                ? CrmSupport.ZERO_AMOUNT
                : CrmSupport.amount(orderAmount.multiply(rule.rebateRate()));
        String settlementNo = nextNo(tenantId, "crm_channel_rebate_settlement",
                "settlement_no", "RS");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("rs");
        jdbc.update("""
                INSERT INTO crm_channel_rebate_settlement (id, tenant_id, settlement_no, dealer_id,
                    dealer_name, rule_id, rule_name, period, period_start, period_end, order_amount,
                    rebate_rate, rebate_amount, currency, status, settled_at, settled_by, remark,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, ?, ?, ?, ?)
                """, id, tenantId, settlementNo, dealer.id(), dealer.name(), rule.id(), rule.name(),
                periodLabel(rule.periodType(), periodStart), Date.valueOf(periodStart),
                Date.valueOf(periodEnd), orderAmount, rule.rebateRate(), rebateAmount,
                CrmSupport.CURRENCY, CrmSupport.trimToNull(request.remark()),
                CrmSupport.operatorId(), now, now);
        audit(tenantId, "CRM_CHANNEL_SETTLEMENT_CREATE", id,
                "生成返利结算单 " + settlementNo + "，订单金额 " + orderAmount);
        return toSettlement(requireSettlementRow(tenantId, id));
    }

    /** 确认结算：待结算 → 已结算，发布 {@code fl.crm.channel.rebate.settled.v1}。 */
    @Transactional
    public Settlement settle(String settlementId) {
        String tenantId = CrmSupport.requireTenant();
        SettlementRow row = requireSettlementRow(tenantId, settlementId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有待结算单据可以确认结算，当前状态："
                    + CrmSupport.settlementStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_channel_rebate_settlement SET status = 'SETTLED', settled_at = ?,
                    settled_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, CrmSupport.operatorId(), now, tenantId, settlementId);
        if (updated == 0) {
            throw CrmSupport.conflict("结算单状态已变化，请刷新后重试");
        }
        SettlementRow settled = requireSettlementRow(tenantId, settlementId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("settlementId", settled.id());
        payload.put("settlementNo", settled.settlementNo());
        payload.put("tenantId", tenantId);
        payload.put("dealerId", settled.dealerId());
        payload.put("dealerName", settled.dealerName());
        payload.put("ruleId", settled.ruleId());
        payload.put("ruleName", settled.ruleName());
        payload.put("period", settled.period());
        payload.put("periodStart", CrmSupport.dateText(settled.periodStart()));
        payload.put("periodEnd", CrmSupport.dateText(settled.periodEnd()));
        payload.put("orderAmount", CrmSupport.amount(settled.orderAmount()));
        payload.put("rebateRate", settled.rebateRate());
        payload.put("rebateAmount", CrmSupport.amount(settled.rebateAmount()));
        payload.put("currency", settled.currency());
        payload.put("settledBy", settled.settledBy());
        payload.put("settledAt", CrmSupport.iso(settled.settledAt()));
        eventPublisher.publish(CrmTopics.CHANNEL_REBATE_SETTLED,
                CrmTopics.CHANNEL_REBATE_SETTLED, payload);
        audit(tenantId, "CRM_CHANNEL_SETTLEMENT_SETTLE", settlementId,
                "返利结算确认 " + settled.settlementNo() + "，返利 " + settled.rebateAmount());
        return toSettlement(settled);
    }

    // ---------------------------------------------------------------- 渠道订单

    public Map<String, Object> orders(String keyword, String status, String dealerId, String page,
                                      String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(channel_order_no) LIKE ? OR LOWER(dealer_name) LIKE ?"
                    + " OR LOWER(product_summary) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (dealerId != null && !dealerId.isBlank()) {
            where.append(" AND dealer_id = ?");
            args.add(dealerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_channel_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ChannelOrder> items = jdbc.query("SELECT id, tenant_id, channel_order_no, dealer_id, dealer_name, "
                + "order_date, currency, total_amount, status, crm_order_id, product_summary, owner_id, owner_name, "
                + "remark, created_by, created_at, updated_at FROM crm_channel_order" + where
                        + " ORDER BY channel_order_no DESC LIMIT ? OFFSET ?",
                CrmChannelRepository.CHANNEL_ORDER_MAPPER, pageArgs.toArray()).stream()
                .map(this::toChannelOrder).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total == null ? 0 : total);
        result.put("page", currentPage);
        result.put("size", pageSize);
        result.put("statusCounts", channelOrderStatusCounts(tenantId));
        return result;
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public ChannelOrder order(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        return toChannelOrder(requireChannelOrderRow(tenantId, orderId));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public ChannelOrder createOrder(ChannelOrderRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("渠道订单信息不能为空");
        }
        DealerRow dealer = requireDealerRow(tenantId,
                CrmSupport.requireText(request.dealerId(), "经销商"));
        if (!"ACTIVE".equals(dealer.status())) {
            throw CrmSupport.conflict("只有合作中经销商可以下单，当前状态："
                    + CrmSupport.dealerStatusLabel(dealer.status()));
        }
        BigDecimal totalAmount = CrmSupport.amount(request.totalAmount());
        if (totalAmount.signum() <= 0) {
            throw ApiException.badRequest("渠道订单金额必须大于 0");
        }
        String crmOrderId = CrmSupport.trimToNull(request.crmOrderId());
        if (crmOrderId != null) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM crm_sales_order"
                    + " WHERE tenant_id = ? AND id = ?", Integer.class, tenantId, crmOrderId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("关联销售订单不存在：" + crmOrderId);
            }
        }
        String orderNo = nextNo(tenantId, "crm_channel_order", "channel_order_no", "CO");
        Timestamp now = Timestamp.from(Instant.now());
        String id = CrmSupport.id("co");
        try {
            jdbc.update("""
                    INSERT INTO crm_channel_order (id, tenant_id, channel_order_no, dealer_id,
                        dealer_name, order_date, currency, total_amount, status, crm_order_id,
                        product_summary, owner_id, owner_name, remark, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, orderNo, dealer.id(), dealer.name(),
                    CrmSupport.date(request.orderDate(), "订单日期", LocalDate.now()),
                    CrmSupport.CURRENCY, totalAmount, crmOrderId,
                    CrmSupport.trimToNull(request.productSummary()),
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("渠道订单编号已存在：" + orderNo);
        }
        audit(tenantId, "CRM_CHANNEL_ORDER_CREATE", id,
                "新建渠道订单 " + orderNo + "，金额 " + totalAmount);
        return toChannelOrder(requireChannelOrderRow(tenantId, id));
    }

    /** 已报单 → 已确认。 */
    @Transactional
    public ChannelOrder confirmOrder(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        ChannelOrderRow row = requireChannelOrderRow(tenantId, orderId);
        if (!"SUBMITTED".equals(row.status())) {
            throw CrmSupport.conflict("只有已报单渠道订单可以确认，当前状态："
                    + CrmSupport.channelOrderStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_channel_order SET status = 'CONFIRMED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, now, tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("渠道订单状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_CHANNEL_ORDER_CONFIRM", orderId,
                "确认渠道订单 " + row.channelOrderNo());
        return toChannelOrder(requireChannelOrderRow(tenantId, orderId));
    }

    // ---------------------------------------------------------------- 渠道库存上报

    /**
     * 处理库存，入参依次为dealerId 入参、limit 入参。
     *
     * @param dealerId dealerId 入参
     *
     * @param limit limit 入参
     *
     * @return 库存
     */
    public List<InventoryItem> inventoryReports(String dealerId, String limit) {
        String tenantId = CrmSupport.requireTenant();
        int size = CrmSupport.size(limit);
        if (dealerId == null || dealerId.isBlank()) {
            return jdbc.query("SELECT id, tenant_id, report_no, dealer_id, dealer_name, report_date, product_code, "
                    + "product_name, quantity_on_hand, quantity_in_transit, quantity_sold, warehouse_name, remark, "
                    + "created_at FROM crm_channel_inventory_report WHERE tenant_id = ?"
                            + " ORDER BY report_date DESC, product_code LIMIT ?",
                    CrmChannelRepository.INVENTORY_MAPPER, tenantId, size).stream()
                    .map(this::toInventory).toList();
        }
        requireDealerRow(tenantId, dealerId.trim());
        return jdbc.query("SELECT id, tenant_id, report_no, dealer_id, dealer_name, report_date, product_code, "
                + "product_name, quantity_on_hand, quantity_in_transit, quantity_sold, warehouse_name, remark, "
                + "created_at FROM crm_channel_inventory_report WHERE tenant_id = ?"
                        + " AND dealer_id = ? ORDER BY report_date DESC, product_code LIMIT ?",
                CrmChannelRepository.INVENTORY_MAPPER, tenantId, dealerId.trim(), size).stream()
                .map(this::toInventory).toList();
    }

    /**
     * 处理库存，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 库存
     */
    @Transactional
    public List<InventoryItem> reportInventory(InventoryReportRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("渠道库存上报信息不能为空");
        }
        DealerRow dealer = requireDealerRow(tenantId,
                CrmSupport.requireText(request.dealerId(), "经销商"));
        if (!"ACTIVE".equals(dealer.status())) {
            throw CrmSupport.conflict("只有合作中经销商可以上报库存，当前状态："
                    + CrmSupport.dealerStatusLabel(dealer.status()));
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw ApiException.badRequest("库存上报至少包含一条产品明细");
        }
        LocalDate reportDate = CrmSupport.date(request.reportDate(), "上报日期", LocalDate.now());
        String reportNo = nextNo(tenantId, "crm_channel_inventory_report", "report_no", "CI");
        Timestamp now = Timestamp.from(Instant.now());
        List<String> ids = new ArrayList<>();
        for (InventoryItemInput input : request.items()) {
            String id = CrmSupport.id("inv");
            jdbc.update("""
                    INSERT INTO crm_channel_inventory_report (id, tenant_id, report_no, dealer_id,
                        dealer_name, report_date, product_code, product_name, quantity_on_hand,
                        quantity_in_transit, quantity_sold, warehouse_name, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, reportNo, dealer.id(), dealer.name(),
                    Date.valueOf(reportDate),
                    CrmSupport.requireText(input.productCode(), "产品编码"),
                    CrmSupport.requireText(input.productName(), "产品名称"),
                    CrmSupport.qty(input.quantityOnHand()),
                    CrmSupport.qty(input.quantityInTransit()),
                    CrmSupport.qty(input.quantitySold()),
                    CrmSupport.trimToNull(input.warehouseName()),
                    CrmSupport.trimToNull(input.remark()), now);
            ids.add(id);
        }
        audit(tenantId, "CRM_CHANNEL_INVENTORY_REPORT", dealer.id(),
                "经销商 " + dealer.name() + " 上报渠道库存 " + reportNo);
        return ids.stream().map(id -> toInventory(requireInventoryRow(tenantId, id))).toList();
    }

    // ---------------------------------------------------------------- 渠道门户视图

    /**
     * 处理相关数据，入参依次为dealerId 入参。
     *
     * @param dealerId dealerId 入参
     *
     * @return 相关数据
     */
    public PortalView portal(String dealerId) {
        String tenantId = CrmSupport.requireTenant();
        DealerRow dealer = requireDealerRow(tenantId,
                CrmSupport.requireText(dealerId, "经销商"));
        Integer orderCount = jdbc.queryForObject("SELECT COUNT(*) FROM crm_channel_order"
                        + " WHERE tenant_id = ? AND dealer_id = ? AND status <> 'CANCELLED'",
                Integer.class, tenantId, dealer.id());
        BigDecimal orderAmount = CrmSupport.amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM crm_channel_order
                WHERE tenant_id = ? AND dealer_id = ?
                  AND status IN ('SUBMITTED', 'CONFIRMED', 'SHIPPED', 'CLOSED')
                """, BigDecimal.class, tenantId, dealer.id()));
        BigDecimal settledRebate = CrmSupport.amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(rebate_amount), 0) FROM crm_channel_rebate_settlement
                WHERE tenant_id = ? AND dealer_id = ? AND status = 'SETTLED'
                """, BigDecimal.class, tenantId, dealer.id()));
        BigDecimal pendingRebate = CrmSupport.amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(rebate_amount), 0) FROM crm_channel_rebate_settlement
                WHERE tenant_id = ? AND dealer_id = ? AND status = 'DRAFT'
                """, BigDecimal.class, tenantId, dealer.id()));
        List<ChannelOrder> recentOrders = jdbc.query("SELECT id, tenant_id, channel_order_no, dealer_id, "
                + "dealer_name, order_date, currency, total_amount, status, crm_order_id, product_summary, owner_id, "
                + "owner_name, remark, created_by, created_at, updated_at FROM crm_channel_order"
                        + " WHERE tenant_id = ? AND dealer_id = ? ORDER BY order_date DESC,"
                        + " channel_order_no DESC LIMIT 5",
                CrmChannelRepository.CHANNEL_ORDER_MAPPER, tenantId, dealer.id()).stream()
                .map(this::toChannelOrder).toList();
        List<InventoryItem> latestInventory = jdbc.query("""
                        SELECT id, tenant_id, report_no, dealer_id, dealer_name, report_date, product_code,
                               product_name, quantity_on_hand, quantity_in_transit, quantity_sold, warehouse_name,
                               remark, created_at FROM crm_channel_inventory_report
                        WHERE tenant_id = ? AND dealer_id = ?
                          AND report_date = (SELECT MAX(report_date)
                                             FROM crm_channel_inventory_report
                                             WHERE tenant_id = ? AND dealer_id = ?)
                        ORDER BY product_code
                        """, CrmChannelRepository.INVENTORY_MAPPER, tenantId, dealer.id(), tenantId,
                dealer.id()).stream().map(this::toInventory).toList();
        List<Policy> activePolicies = jdbc.query("""
                        SELECT id, tenant_id, policy_no, name, dealer_level, product_category, discount_rate,
                               min_amount, start_date, end_date, status, remark, created_by, created_at,
                               updated_at FROM crm_channel_policy
                        WHERE tenant_id = ? AND status = 'ACTIVE' AND dealer_level = ?
                        ORDER BY policy_no
                        """, CrmChannelRepository.POLICY_MAPPER, tenantId, dealer.level()).stream()
                .map(row -> toPolicy(row, policyPrices(tenantId, row.id()))).toList();
        return new PortalView(toDealer(dealer), orderCount == null ? 0 : orderCount, orderAmount,
                settledRebate, pendingRebate, recentOrders, latestInventory, activePolicies);
    }

    // ---------------------------------------------------------------- 内部查询

    private DealerRow requireDealerRow(String tenantId, String dealerId) {
        return jdbc.query("SELECT id, tenant_id, dealer_no, name, short_name, level, region, contact_name, phone, "
                + "email, tax_no, address, qualification_no, credit_limit, status, approved_by, approved_at, "
                + "reject_reason, owner_id, owner_name, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_dealer WHERE tenant_id = ? AND id = ?",
                        CrmChannelRepository.DEALER_MAPPER, tenantId, dealerId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("经销商不存在：" + dealerId));
    }

    private PolicyRow requirePolicyRow(String tenantId, String policyId) {
        return jdbc.query("SELECT id, tenant_id, policy_no, name, dealer_level, product_category, discount_rate, "
                + "min_amount, start_date, end_date, status, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_policy WHERE tenant_id = ? AND id = ?",
                        CrmChannelRepository.POLICY_MAPPER, tenantId, policyId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("渠道政策不存在：" + policyId));
    }

    private RebateRuleRow requireRebateRuleRow(String tenantId, String ruleId) {
        return jdbc.query("SELECT id, tenant_id, rule_no, name, dealer_level, basis, rebate_rate, min_amount, "
                + "period_type, start_date, end_date, status, remark, created_by, created_at, "
                + "updated_at FROM crm_channel_rebate_rule WHERE tenant_id = ? AND id = ?",
                        CrmChannelRepository.REBATE_RULE_MAPPER, tenantId, ruleId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("返利规则不存在：" + ruleId));
    }

    private SettlementRow requireSettlementRow(String tenantId, String settlementId) {
        return jdbc.query("SELECT id, tenant_id, settlement_no, dealer_id, dealer_name, rule_id, rule_name, period, "
                + "period_start, period_end, order_amount, rebate_rate, rebate_amount, currency, status, settled_at, "
                + "settled_by, remark, created_by, created_at, updated_at FROM crm_channel_rebate_settlement"
                        + " WHERE tenant_id = ? AND id = ?",
                CrmChannelRepository.SETTLEMENT_MAPPER, tenantId, settlementId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("返利结算单不存在：" + settlementId));
    }

    private ChannelOrderRow requireChannelOrderRow(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, channel_order_no, dealer_id, dealer_name, order_date, currency, "
                + "total_amount, status, crm_order_id, product_summary, owner_id, owner_name, remark, created_by, "
                + "created_at, updated_at FROM crm_channel_order WHERE tenant_id = ? AND id = ?",
                        CrmChannelRepository.CHANNEL_ORDER_MAPPER, tenantId, orderId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("渠道订单不存在：" + orderId));
    }

    private InventoryRow requireInventoryRow(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, report_no, dealer_id, dealer_name, report_date, product_code, "
                + "product_name, quantity_on_hand, quantity_in_transit, quantity_sold, warehouse_name, remark, "
                + "created_at FROM crm_channel_inventory_report"
                        + " WHERE tenant_id = ? AND id = ?",
                CrmChannelRepository.INVENTORY_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("渠道库存上报不存在：" + id));
    }

    private List<PolicyPriceRow> policyPrices(String tenantId, String policyId) {
        return jdbc.query("SELECT id, tenant_id, policy_id, product_code, product_name, list_price, channel_price, "
                + "min_price, remark, created_at FROM crm_channel_policy_price WHERE tenant_id = ?"
                        + " AND policy_id = ? ORDER BY product_code",
                CrmChannelRepository.POLICY_PRICE_MAPPER, tenantId, policyId);
    }

    private void insertPolicyPrice(String tenantId, String policyId, PolicyPriceInput input,
                                   Timestamp now) {
        BigDecimal listPrice = CrmSupport.unitPrice(input.listPrice(), "标准价");
        BigDecimal channelPrice = CrmSupport.unitPrice(input.channelPrice(), "渠道价");
        BigDecimal minPrice = CrmSupport.unitPrice(input.minPrice(), "最低价");
        if (channelPrice.compareTo(listPrice) > 0) {
            throw ApiException.badRequest("渠道价不能高于标准价：" + input.productName());
        }
        if (minPrice.compareTo(channelPrice) > 0) {
            throw ApiException.badRequest("最低价不能高于渠道价：" + input.productName());
        }
        jdbc.update("""
                INSERT INTO crm_channel_policy_price (id, tenant_id, policy_id, product_code,
                    product_name, list_price, channel_price, min_price, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, CrmSupport.id("cpp"), tenantId, policyId,
                CrmSupport.requireText(input.productCode(), "产品编码"),
                CrmSupport.requireText(input.productName(), "产品名称"), listPrice, channelPrice,
                minPrice, CrmSupport.trimToNull(input.remark()), now);
    }

    private Map<String, Integer> dealerStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("PENDING", "ACTIVE", "SUSPENDED", "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_channel_dealer WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Map<String, Integer> settlementStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SETTLED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_channel_rebate_settlement"
                + " WHERE tenant_id = ? GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Map<String, Integer> channelOrderStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "CONFIRMED", "SHIPPED", "CLOSED",
                "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_channel_order WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    // ---------------------------------------------------------------- 视图转换

    private Dealer toDealer(DealerRow row) {
        return new Dealer(row.id(), row.dealerNo(), row.name(), row.shortName(), row.level(),
                CrmSupport.dealerLevelLabel(row.level()), row.region(), row.contactName(),
                row.phone(), row.email(), row.taxNo(), row.address(), row.qualificationNo(),
                CrmSupport.amount(row.creditLimit()), row.status(),
                CrmSupport.dealerStatusLabel(row.status()), row.approvedBy(),
                CrmSupport.iso(row.approvedAt()), row.rejectReason(), row.ownerId(),
                row.ownerName(), row.remark(), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private Policy toPolicy(PolicyRow row, List<PolicyPriceRow> priceRows) {
        List<PolicyPrice> prices = priceRows.stream().map(price -> new PolicyPrice(price.id(),
                price.productCode(), price.productName(),
                CrmSupport.unitPriceValue(price.listPrice()),
                CrmSupport.unitPriceValue(price.channelPrice()),
                CrmSupport.unitPriceValue(price.minPrice()), price.remark())).toList();
        return new Policy(row.id(), row.policyNo(), row.name(), row.dealerLevel(),
                CrmSupport.dealerLevelLabel(row.dealerLevel()), row.productCategory(),
                CrmSupport.rate(row.discountRate(), "渠道折扣率"),
                CrmSupport.amount(row.minAmount()), CrmSupport.dateText(row.startDate()),
                CrmSupport.dateText(row.endDate()), row.status(),
                CrmSupport.channelPolicyStatusLabel(row.status()), row.remark(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()), prices);
    }

    private RebateRule toRebateRule(RebateRuleRow row) {
        return new RebateRule(row.id(), row.ruleNo(), row.name(), row.dealerLevel(),
                CrmSupport.dealerLevelLabel(row.dealerLevel()), row.basis(),
                CrmSupport.rebateBasisLabel(row.basis()), row.rebateRate(),
                CrmSupport.amount(row.minAmount()), row.periodType(),
                CrmSupport.periodTypeLabel(row.periodType()), CrmSupport.dateText(row.startDate()),
                CrmSupport.dateText(row.endDate()), row.status(),
                CrmSupport.rebateRuleStatusLabel(row.status()), row.remark(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private Settlement toSettlement(SettlementRow row) {
        return new Settlement(row.id(), row.settlementNo(), row.dealerId(), row.dealerName(),
                row.ruleId(), row.ruleName(), row.period(), CrmSupport.dateText(row.periodStart()),
                CrmSupport.dateText(row.periodEnd()), CrmSupport.amount(row.orderAmount()),
                row.rebateRate(), CrmSupport.amount(row.rebateAmount()), row.currency(),
                row.status(), CrmSupport.settlementStatusLabel(row.status()),
                CrmSupport.iso(row.settledAt()), row.settledBy(), row.remark(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private ChannelOrder toChannelOrder(ChannelOrderRow row) {
        return new ChannelOrder(row.id(), row.channelOrderNo(), row.dealerId(), row.dealerName(),
                CrmSupport.dateText(row.orderDate()), row.currency(),
                CrmSupport.amount(row.totalAmount()), row.status(),
                CrmSupport.channelOrderStatusLabel(row.status()), row.crmOrderId(),
                row.productSummary(), row.ownerId(), row.ownerName(), row.remark(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private InventoryItem toInventory(InventoryRow row) {
        return new InventoryItem(row.id(), row.reportNo(), row.dealerId(), row.dealerName(),
                CrmSupport.dateText(row.reportDate()), row.productCode(), row.productName(),
                CrmSupport.qty(row.quantityOnHand()), CrmSupport.qty(row.quantityInTransit()),
                CrmSupport.qty(row.quantitySold()), row.warehouseName(), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private String periodLabel(String periodType, LocalDate periodStart) {
        return switch (periodType == null ? "" : periodType) {
            case "MONTHLY" -> periodStart.getYear() + "-"
                    + String.format("%02d", periodStart.getMonthValue());
            case "QUARTERLY" -> periodStart.getYear() + "-Q"
                    + ((periodStart.getMonthValue() - 1) / 3 + 1);
            case "YEARLY" -> String.valueOf(periodStart.getYear());
            default -> periodStart.toString();
        };
    }

    // ---------------------------------------------------------------- 通用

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

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_channel",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
