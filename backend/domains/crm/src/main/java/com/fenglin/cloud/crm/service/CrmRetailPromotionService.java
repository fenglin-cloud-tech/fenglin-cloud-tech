package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRetailRepository;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.CampaignRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PromoRuleRow;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceAllocation;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceCalcRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceCalcResult;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceLineResult;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Promotion;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PromotionRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PromotionRule;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PromotionRuleInput;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 促销、价格与优惠分摊引擎。
 *
 * <p>支持满减（FULL_REDUCTION）、折扣（PERCENT_DISCOUNT）、阶梯折扣（THRESHOLD_DISCOUNT）。
 * 活动按 priority 降序、campaign_no 升序执行；非叠加活动命中后跳过后续非叠加活动。
 * 优惠按行金额比例分摊，末行吸收尾差，保证行分摊合计等于订单优惠总额。</p>
 */
@Service
public class CrmRetailPromotionService {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmRetailPromotionService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                     AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 活动维护

    /**
     * 处理相关数据，入参依次为状态、存储。
     *
     * @param status 状态
     *
     * @param storeId 存储
     *
     * @return 相关数据
     */
    public List<Promotion> promotions(String status, String storeId) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, campaign_no, name, type, status, priority, "
                + "stackable, store_id, start_at, end_at, min_amount, discount_rate, reduce_amount, description, "
                + "created_by, created_at, updated_at FROM crm_promo_campaign WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(CrmSupport.enumValue(status, CrmRetailSupport.PROMO_STATUSES, "活动状态", null));
        }
        if (storeId != null && !storeId.isBlank()) {
            sql.append(" AND (store_id IS NULL OR store_id = ?)");
            args.add(storeId.trim());
        }
        sql.append(" ORDER BY priority DESC, campaign_no");
        return jdbc.query(sql.toString(), CrmRetailRepository.CAMPAIGN_MAPPER, args.toArray())
                .stream().map(row -> toPromotion(row, rules(tenantId, row.id()))).toList();
    }

    /**
     * 处理相关数据，入参依次为promotionId 入参。
     *
     * @param promotionId promotionId 入参
     *
     * @return 相关数据
     */
    public Promotion promotion(String promotionId) {
        String tenantId = CrmSupport.requireTenant();
        CampaignRow row = requireCampaign(tenantId, promotionId);
        return toPromotion(row, rules(tenantId, promotionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Promotion create(PromotionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("促销活动请求不能为空");
        }
        String type = CrmSupport.enumValue(request.type(), CrmRetailSupport.PROMO_TYPES, "活动类型",
                null);
        String name = CrmSupport.requireText(request.name(), "活动名称");
        String campaignNo = CrmSupport.trimToNull(request.campaignNo());
        if (campaignNo == null) {
            campaignNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_promo_campaign",
                    "campaign_no", "PR");
        }
        Integer duplicate = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_promo_campaign WHERE tenant_id = ? AND campaign_no = ?
                """, Integer.class, tenantId, campaignNo);
        if (duplicate != null && duplicate > 0) {
            throw CrmSupport.conflict("促销活动编号已存在：" + campaignNo);
        }
        int priority = CrmSupport.intValue(request.priority(), 0, "优先级", 0, 9999);
        boolean stackable = Boolean.TRUE.equals(request.stackable());
        BigDecimal minAmount = CrmRetailSupport.nonNegativeAmount(request.minAmount(), "门槛金额");
        BigDecimal discountRate = CrmRetailSupport.optionalRate(request.discountRate(), "折扣率");
        BigDecimal reduceAmount = request.reduceAmount() == null ? null
                : CrmRetailSupport.nonNegativeAmount(request.reduceAmount(), "优惠金额");
        validatePricing(type, discountRate, reduceAmount, request.rules());
        Timestamp startAt = request.startAt() == null || request.startAt().isBlank() ? null
                : Timestamp.from(CrmSupport.instant(request.startAt(), "开始时间", Instant.now()));
        Timestamp endAt = request.endAt() == null || request.endAt().isBlank() ? null
                : Timestamp.from(CrmSupport.instant(request.endAt(), "结束时间", Instant.now()));
        validateWindow(startAt, endAt);
        String storeId = CrmSupport.trimToNull(request.storeId());
        if (storeId != null) {
            requireStore(tenantId, storeId);
        }
        Timestamp now = Timestamp.from(Instant.now());
        String campaignId = CrmSupport.id("promo");
        jdbc.update("""
                INSERT INTO crm_promo_campaign (id, tenant_id, campaign_no, name, type, status,
                    priority, stackable, store_id, start_at, end_at, min_amount, discount_rate,
                    reduce_amount, description, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, campaignId, tenantId, campaignNo, name, type, priority, stackable, storeId,
                startAt, endAt, minAmount, discountRate, reduceAmount,
                CrmSupport.trimToNull(request.description()), CrmSupport.operatorId(), now, now);
        if (request.rules() != null) {
            for (PromotionRuleInput input : request.rules()) {
                insertRule(tenantId, campaignId, input, now);
            }
        }
        audit(tenantId, "CRM_PROMO_CREATE", campaignId, "新建促销活动 " + campaignNo);
        return promotion(campaignId);
    }

    /**
     * 发布相关数据，入参依次为promotionId 入参。
     *
     * @param promotionId promotionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Promotion publish(String promotionId) {
        String tenantId = CrmSupport.requireTenant();
        CampaignRow row = requireCampaign(tenantId, promotionId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿活动可以发布，当前状态："
                    + CrmRetailSupport.promoStatusLabel(row.status()));
        }
        List<PromoRuleRow> ruleRows = rules(tenantId, promotionId);
        if (ruleRows.isEmpty()
                && !"FULL_REDUCTION".equals(row.type()) && row.discountRate() == null) {
            throw ApiException.badRequest("折扣类活动必须配置折扣率或规则");
        }
        if (ruleRows.isEmpty() && "FULL_REDUCTION".equals(row.type())
                && row.reduceAmount() == null) {
            throw ApiException.badRequest("满减活动必须配置优惠金额");
        }
        validateConflict(tenantId, row);
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_promo_campaign SET status = 'ACTIVE', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, tenantId, promotionId);
        if (updated == 0) {
            throw CrmSupport.conflict("活动状态已变化，请刷新后重试");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("campaignId", row.id());
        payload.put("campaignNo", row.campaignNo());
        payload.put("tenantId", tenantId);
        payload.put("name", row.name());
        payload.put("type", row.type());
        payload.put("priority", row.priority());
        payload.put("storeId", row.storeId());
        payload.put("startAt", CrmSupport.iso(row.startAt()));
        payload.put("endAt", CrmSupport.iso(row.endAt()));
        eventPublisher.publish(CrmTopics.PROMOTION_PUBLISHED, CrmTopics.PROMOTION_PUBLISHED,
                payload);
        audit(tenantId, "CRM_PROMO_PUBLISH", promotionId, "发布促销活动 " + row.campaignNo());
        return promotion(promotionId);
    }

    // ---------------------------------------------------------------- 价格试算

    /**
     * 计算相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PriceCalcResult calculate(PriceCalcRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("价格试算请求不能为空");
        }
        String storeId = CrmSupport.trimToNull(request.storeId());
        String memberId = CrmSupport.trimToNull(request.memberId());
        Instant at = request.at() == null || request.at().isBlank() ? Instant.now()
                : CrmSupport.instant(request.at(), "试算时间", Instant.now());
        PricePlan plan = price(tenantId, storeId, memberId, at, request.lines(), null);
        PriceCalcResult result = new PriceCalcResult(storeId, memberId, plan.subtotal(),
                plan.discount(), plan.total(), CrmSupport.CURRENCY, plan.lines(),
                plan.appliedCampaigns());
        saveCalcLog(tenantId, storeId, memberId, request, result);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("storeId", storeId);
        payload.put("memberId", memberId);
        payload.put("lineCount", plan.lines().size());
        payload.put("discountAmount", plan.discount());
        payload.put("totalAmount", plan.total());
        payload.put("currency", CrmSupport.CURRENCY);
        eventPublisher.publish(CrmTopics.PRICE_CALCULATED, CrmTopics.PRICE_CALCULATED, payload);
        return result;
    }

    /** POS/全渠道订单内部定价入口：不写试算日志、不发事件，由调用方落单。 */
    public PricePlan price(String tenantId, String storeId, String memberId, Instant at,
                           List<PriceLineInput> inputs, List<String> promotionIds) {
        if (inputs == null || inputs.isEmpty()) {
            throw ApiException.badRequest("订单至少包含一行明细");
        }
        List<MutableLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (int i = 0; i < inputs.size(); i++) {
            PriceLineInput input = inputs.get(i);
            String skuCode = CrmSupport.requireText(input.skuCode(), "SKU");
            BigDecimal quantity = CrmRetailSupport.positiveQty(input.quantity(), "数量");
            BigDecimal unitPrice = CrmSupport.unitPrice(input.unitPrice(), "单价");
            BigDecimal listPrice = input.listPrice() == null ? unitPrice
                    : CrmSupport.unitPrice(input.listPrice(), "原价");
            BigDecimal lineAmount = CrmSupport.money(quantity, unitPrice);
            lines.add(new MutableLine(i, skuCode,
                    CrmSupport.trimToNull(input.skuName()) == null ? skuCode : input.skuName().trim(),
                    quantity, listPrice, unitPrice, lineAmount));
            subtotal = subtotal.add(lineAmount);
        }
        List<CampaignRow> campaigns = activeCampaigns(tenantId, storeId, at, promotionIds);
        boolean blockedByNonStackable = false;
        Set<String> applied = new LinkedHashSet<>();
        for (CampaignRow campaign : campaigns) {
            if (blockedByNonStackable && !campaign.stackable()) {
                continue;
            }
            List<PromoRuleRow> ruleRows = rules(tenantId, campaign.id());
            if (ruleRows.isEmpty()) {
                ruleRows = List.of(new PromoRuleRow(null, campaign.id(), null, BigDecimal.ZERO,
                        BigDecimal.ZERO, campaign.discountRate(), campaign.reduceAmount()));
            }
            List<MutableLine> matched = new ArrayList<>();
            for (MutableLine line : lines) {
                if (line.remainingDiscountable().signum() <= 0) {
                    continue;
                }
                PromoRuleRow rule = matchingRule(ruleRows, line);
                if (rule != null) {
                    line.matchedRule = rule;
                    matched.add(line);
                }
            }
            if (matched.isEmpty()) {
                continue;
            }
            BigDecimal matchedTotal = matched.stream().map(line -> line.lineAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (campaign.minAmount() != null
                    && matchedTotal.compareTo(CrmSupport.amount(campaign.minAmount())) < 0) {
                continue;
            }
            BigDecimal discount = campaignDiscount(campaign, matched, matchedTotal);
            discount = discount.min(matched.stream().map(MutableLine::remainingDiscountable)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            if (discount.signum() <= 0) {
                continue;
            }
            List<BigDecimal> weights = matched.stream().map(MutableLine::remainingDiscountable)
                    .toList();
            List<BigDecimal> shares = CrmRetailSupport.allocate(discount, weights);
            for (int i = 0; i < matched.size(); i++) {
                MutableLine line = matched.get(i);
                BigDecimal share = shares.get(i);
                if (share.signum() <= 0) {
                    continue;
                }
                line.discount = line.discount.add(share);
                PromoRuleRow rule = line.matchedRule;
                line.allocations.add(new PriceAllocation(campaign.id(), campaign.name(),
                        rule == null ? null : rule.id(), share));
            }
            applied.add(campaign.id());
            if (!campaign.stackable()) {
                blockedByNonStackable = true;
            }
        }
        BigDecimal totalDiscount = BigDecimal.ZERO;
        List<PriceLineResult> results = new ArrayList<>();
        for (MutableLine line : lines) {
            BigDecimal discount = CrmSupport.amount(line.discount);
            totalDiscount = totalDiscount.add(discount);
            results.add(new PriceLineResult(line.skuCode, line.skuName, line.quantity,
                    line.unitPrice, CrmSupport.amount(line.lineAmount), discount,
                    CrmSupport.amount(line.lineAmount.subtract(discount)),
                    List.copyOf(line.allocations)));
        }
        BigDecimal total = CrmSupport.amount(subtotal.subtract(totalDiscount));
        return new PricePlan(CrmSupport.amount(subtotal), CrmSupport.amount(totalDiscount), total,
                results, List.copyOf(applied));
    }

    private List<CampaignRow> activeCampaigns(String tenantId, String storeId, Instant at,
                                              List<String> promotionIds) {
        List<CampaignRow> rows = jdbc.query("""
                SELECT id, tenant_id, campaign_no, name, type, status, priority, stackable, store_id, start_at,
                       end_at, min_amount, discount_rate, reduce_amount, description, created_by, created_at,
                       updated_at FROM crm_promo_campaign WHERE tenant_id = ? AND status = 'ACTIVE'
                ORDER BY priority DESC, campaign_no
                """, CrmRetailRepository.CAMPAIGN_MAPPER, tenantId);
        Set<String> allowed = promotionIds == null || promotionIds.isEmpty() ? null
                : new LinkedHashSet<>(promotionIds);
        List<CampaignRow> result = rows.stream()
                .filter(row -> row.storeId() == null || (storeId != null
                        && row.storeId().equals(storeId)))
                .filter(row -> row.startAt() == null || !at.isBefore(row.startAt().toInstant()))
                .filter(row -> row.endAt() == null || !at.isAfter(row.endAt().toInstant()))
                .filter(row -> allowed == null || allowed.contains(row.id()))
                .sorted(Comparator.comparingInt(CampaignRow::priority).reversed()
                        .thenComparing(CampaignRow::campaignNo))
                .toList();
        if (allowed != null && result.isEmpty()) {
            throw ApiException.badRequest("指定的促销活动不存在、未发布或不在有效期");
        }
        return result;
    }

    private PromoRuleRow matchingRule(List<PromoRuleRow> rules, MutableLine line) {
        return rules.stream()
                .filter(rule -> rule.skuCode() == null || rule.skuCode().equals(line.skuCode))
                .filter(rule -> line.quantity.compareTo(
                        rule.minQuantity() == null ? BigDecimal.ZERO : rule.minQuantity()) >= 0)
                .filter(rule -> rule.skuCode() != null
                        ? line.lineAmount.compareTo(rule.minAmount() == null
                        ? BigDecimal.ZERO : rule.minAmount()) >= 0
                        : true)
                .sorted(Comparator.comparing((PromoRuleRow rule) -> rule.skuCode() == null)
                        .thenComparing(rule -> rule.id() == null ? "" : rule.id()))
                .findFirst().orElse(null);
    }

    private BigDecimal campaignDiscount(CampaignRow campaign, List<MutableLine> matched,
                                        BigDecimal matchedTotal) {
        PromoRuleRow rule = matched.get(0).matchedRule;
        if ("FULL_REDUCTION".equals(campaign.type())) {
            BigDecimal reduce = rule != null && rule.reduceAmount() != null ? rule.reduceAmount()
                    : campaign.reduceAmount();
            if (reduce == null) {
                return BigDecimal.ZERO;
            }
            return CrmSupport.amount(reduce);
        }
        BigDecimal rate = rule != null && rule.discountRate() != null ? rule.discountRate()
                : campaign.discountRate();
        if (rate == null) {
            return BigDecimal.ZERO;
        }
        return CrmSupport.amount(matchedTotal.multiply(rate));
    }

    // ---------------------------------------------------------------- 内部工具

    private CampaignRow requireCampaign(String tenantId, String campaignId) {
        return jdbc.query("SELECT id, tenant_id, campaign_no, name, type, status, priority, stackable, store_id, "
                + "start_at, end_at, min_amount, discount_rate, reduce_amount, description, created_by, created_at, "
                + "updated_at FROM crm_promo_campaign WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.CAMPAIGN_MAPPER, tenantId, campaignId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("促销活动不存在"));
    }

    private List<PromoRuleRow> rules(String tenantId, String campaignId) {
        return jdbc.query("""
                SELECT id, tenant_id, campaign_id, sku_code, min_quantity, min_amount, discount_rate, reduce_amount,
                       created_at FROM crm_promo_rule WHERE tenant_id = ? AND campaign_id = ?
                ORDER BY created_at, id
                """, CrmRetailRepository.PROMO_RULE_MAPPER, tenantId, campaignId);
    }

    private void insertRule(String tenantId, String campaignId, PromotionRuleInput input,
                            Timestamp now) {
        String skuCode = CrmSupport.trimToNull(input.skuCode());
        BigDecimal minQuantity = CrmRetailSupport.nonNegativeQty(input.minQuantity(), "最小数量");
        BigDecimal minAmount = CrmRetailSupport.nonNegativeAmount(input.minAmount(), "最小金额");
        BigDecimal rate = CrmRetailSupport.optionalRate(input.discountRate(), "折扣率");
        BigDecimal reduce = input.reduceAmount() == null ? null
                : CrmRetailSupport.nonNegativeAmount(input.reduceAmount(), "优惠金额");
        jdbc.update("""
                INSERT INTO crm_promo_rule (id, tenant_id, campaign_id, sku_code, min_quantity,
                    min_amount, discount_rate, reduce_amount, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, CrmSupport.id("promorule"), tenantId, campaignId, skuCode, minQuantity,
                minAmount, rate, reduce, now);
    }

    private void validatePricing(String type, BigDecimal discountRate, BigDecimal reduceAmount,
                                 List<PromotionRuleInput> rules) {
        if ("FULL_REDUCTION".equals(type) && reduceAmount == null
                && (rules == null || rules.stream().allMatch(rule -> rule.reduceAmount() == null))) {
            throw ApiException.badRequest("满减活动必须配置优惠金额");
        }
        if (!"FULL_REDUCTION".equals(type) && discountRate == null
                && (rules == null || rules.stream().allMatch(rule -> rule.discountRate() == null))) {
            throw ApiException.badRequest("折扣活动必须配置折扣率");
        }
    }

    private void validateWindow(Timestamp startAt, Timestamp endAt) {
        if (startAt != null && endAt != null && startAt.after(endAt)) {
            throw ApiException.badRequest("活动开始时间不能晚于结束时间");
        }
    }

    private void validateConflict(String tenantId, CampaignRow row) {
        List<CampaignRow> active = jdbc.query("""
                SELECT id, tenant_id, campaign_no, name, type, status, priority, stackable, store_id, start_at,
                       end_at, min_amount, discount_rate, reduce_amount, description, created_by, created_at,
                       updated_at FROM crm_promo_campaign WHERE tenant_id = ? AND status = 'ACTIVE'
                    AND priority = ?
                """, CrmRetailRepository.CAMPAIGN_MAPPER, tenantId, row.priority());
        for (CampaignRow other : active) {
            boolean sameStore = (other.storeId() == null && row.storeId() == null)
                    || (other.storeId() != null && other.storeId().equals(row.storeId()));
            boolean overlap = (row.startAt() == null || other.endAt() == null
                    || !row.startAt().after(other.endAt()))
                    && (row.endAt() == null || other.startAt() == null
                    || !row.endAt().before(other.startAt()));
            if (sameStore && overlap) {
                throw CrmSupport.conflict("同门店、同优先级且时间重叠的活动已生效："
                        + other.campaignNo());
            }
        }
    }

    private void requireStore(String tenantId, String storeId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_retail_store WHERE tenant_id = ? AND id = ?",
                Integer.class, tenantId, storeId);
        if (count == null || count == 0) {
            throw ApiException.notFound("门店不存在：" + storeId);
        }
    }

    private void saveCalcLog(String tenantId, String storeId, String memberId,
                             PriceCalcRequest request, PriceCalcResult result) {
        try {
            jdbc.update("""
                    INSERT INTO crm_price_calc_log (id, tenant_id, store_id, member_id,
                        request_json, result_json, total_discount, total_payable, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("calc"), tenantId, storeId, memberId,
                    truncate(JSON.writeValueAsString(request)),
                    truncate(JSON.writeValueAsString(result)), result.discountAmount(),
                    result.totalAmount(), Timestamp.from(Instant.now()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("价格试算日志序列化失败", ex);
        }
    }

    private static String truncate(String value) {
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }

    private Promotion toPromotion(CampaignRow row, List<PromoRuleRow> ruleRows) {
        List<PromotionRule> rules = ruleRows.stream()
                .map(rule -> new PromotionRule(rule.id(), rule.skuCode(),
                        CrmSupport.qty(rule.minQuantity()), CrmSupport.amount(rule.minAmount()),
                        rule.discountRate() == null ? null : rule.discountRate(),
                        rule.reduceAmount() == null ? null : CrmSupport.amount(rule.reduceAmount())))
                .toList();
        return new Promotion(row.id(), row.campaignNo(), row.name(), row.type(),
                CrmRetailSupport.promoTypeLabel(row.type()), row.status(),
                CrmRetailSupport.promoStatusLabel(row.status()), row.priority(), row.stackable(),
                row.storeId(), CrmSupport.iso(row.startAt()), CrmSupport.iso(row.endAt()),
                CrmSupport.amount(row.minAmount()), row.discountRate(),
                row.reduceAmount() == null ? null : CrmSupport.amount(row.reduceAmount()),
                row.description(), rules, CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action,
                "crm_promo_campaign", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    /** 定价结果：供 POS/全渠道落单直接使用。 */
    public record PricePlan(BigDecimal subtotal, BigDecimal discount, BigDecimal total,
                            List<PriceLineResult> lines, List<String> appliedCampaigns) {
    }

    private static final class MutableLine {
        private final int index;
        private final String skuCode;
        private final String skuName;
        private final BigDecimal quantity;
        private final BigDecimal listPrice;
        private final BigDecimal unitPrice;
        private final BigDecimal lineAmount;
        private BigDecimal discount = BigDecimal.ZERO;
        private PromoRuleRow matchedRule;
        private final List<PriceAllocation> allocations = new ArrayList<>();

        private MutableLine(int index, String skuCode, String skuName, BigDecimal quantity,
                            BigDecimal listPrice, BigDecimal unitPrice, BigDecimal lineAmount) {
            this.index = index;
            this.skuCode = skuCode;
            this.skuName = skuName;
            this.quantity = quantity;
            this.listPrice = listPrice;
            this.unitPrice = unitPrice;
            this.lineAmount = lineAmount;
        }

        private BigDecimal remainingDiscountable() {
            return lineAmount.subtract(discount);
        }
    }
}
