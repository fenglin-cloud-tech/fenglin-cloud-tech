package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmTmsRepository;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightCalcLineRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightCalcRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightRateRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightReconLineRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightReconRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightRuleRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.FreightSurchargeRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsOrderRow;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlement;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalc;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcLine;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRate;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRateInput;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRecon;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconImportLine;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconLine;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRule;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRuleDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRuleRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightSurcharge;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightSurchargeInput;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * SCM-V03 运费计费与对账：版本化规则、六种计费方式、附加费、税费、尾差平衡、
 * 客户/承运商双向对账与抛账。
 *
 * <p>口径：金额 DECIMAL(20,4) 存储、对外 2 位 HALF_UP；中间计算 6 位；
 * 明细合计与计费单总额通过 {@code ROUNDING_DIFF} 行强制平衡（PRD §3.2.9）。
 * 结算汇总仍由 SCM-04 {@code scm_freight_settlement} 承载，应收/应付由 FIN 承载，
 * 本服务只生成金额与抛账引用。</p>
 */
@Service
public class ScmFreightService {

    static final Set<String> DIRECTIONS = Set.of("CUSTOMER", "CARRIER");
    static final Set<String> MODES = Set.of("BY_WEIGHT", "BY_VOLUME", "BY_VOLUME_WEIGHT", "BY_KM",
            "BY_TRIP", "STAIR");
    static final Set<String> STAIR_MODES = Set.of("PROGRESSIVE", "FLAT");
    static final Set<String> RATE_UNITS = Set.of("KG", "M3", "KM", "TRIP", "CHARGEABLE_KG");
    static final Set<String> SURCHARGE_TYPES = Set.of("FUEL", "WAITING", "LOADING", "UNLOADING",
            "MULTI_STOP", "TEMP_CONTROL", "OTHER");
    static final Set<String> CALC_METHODS = Set.of("PERCENT_OF_BASE", "PER_KM", "PER_HOUR",
            "PER_STOP", "FIXED");
    static final Set<String> CALC_STATUSES = Set.of("DRAFT", "CONFIRMED", "VOID");
    static final Set<String> RECON_STATUSES = Set.of("DRAFT", "MATCHING", "CONFIRMING", "CONFIRMED",
            "DISPUTED");
    static final Set<String> RESOLUTIONS = Set.of("ACCEPTED_PARTY", "ADJUSTED_PARTY",
            "WRITTEN_OFF", "REJECTED", "HOLD");
    static final Set<String> DIFF_TYPES = Set.of("AMOUNT_DIFF", "WEIGHT_DIFF", "RULE_DIFF",
            "MISSING_IN_PARTY", "MISSING_IN_SYSTEM", "SURCHARGE_DIFF");

    private static final BigDecimal DEFAULT_RATIO = new BigDecimal("167.00");
    private static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.090000");
    private static final BigDecimal CONFIRM_THRESHOLD = new BigDecimal("50000");
    private static final BigDecimal MATCH_TOLERANCE = new BigDecimal("0.01");
    private static final BigDecimal WRITE_OFF_MAX_AMOUNT = new BigDecimal("1");
    private static final BigDecimal WRITE_OFF_MAX_RATE = new BigDecimal("0.005");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ScmLogisticsService logisticsService;

    public ScmFreightService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             AuditClient auditClient, ScmLogisticsService logisticsService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.logisticsService = logisticsService;
    }

    // ---------------------------------------------------------------- 规则

    /**
     * 处理相关数据，入参依次为direction 入参、partyId 入参、状态。
     *
     * @param direction direction 入参
     *
     * @param partyId partyId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<FreightRule> rules(String direction, String partyId, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, rule_code, rule_name, rule_version, direction, "
                + "party_id, party_name, contract_id, legal_entity_id, lane_id, transport_mode, vehicle_type, "
                + "goods_category, freight_mode, stair_mode, volume_weight_ratio, min_charge, currency, tax_code, "
                + "tax_rate, effective_from, effective_to, priority, status, published_at, published_by, "
                + "replaced_by_rule_id, diff_summary, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_freight_rule WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            sql.append(" AND direction = ?");
            args.add(direction.trim().toUpperCase());
        }
        if (partyId != null && !partyId.isBlank()) {
            sql.append(" AND party_id = ?");
            args.add(partyId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY rule_code, rule_version DESC");
        return jdbc.query(sql.toString(), ScmTmsRepository.RULE_MAPPER, args.toArray()).stream()
                .map(this::toRule).toList();
    }

    /**
     * 处理明细，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 明细
     */
    public FreightRuleDetail ruleDetail(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        ScmTmsSupport.requireLegalEntity(rule.legalEntityId());
        return new FreightRuleDetail(toRule(rule), rates(ruleId), surcharges(ruleId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FreightRuleDetail createRule(FreightRuleRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String legalEntityId = ScmSupport.trimToNull(request.legalEntityId());
        if (legalEntityId == null) {
            legalEntityId = ScmTmsSupport.legalEntities().stream().findFirst().orElse("le_default");
        }
        ScmTmsSupport.requireLegalEntity(legalEntityId);
        String code = ScmSupport.requireText(request.ruleCode(), "规则编码");
        String direction = ScmSupport.enumValue(request.direction(), DIRECTIONS, "计费方向",
                "CUSTOMER");
        String freightMode = ScmSupport.enumValue(request.freightMode(), MODES, "计费方式",
                "BY_WEIGHT");
        String stairMode = "STAIR".equals(freightMode)
                ? ScmSupport.enumValue(request.stairMode(), STAIR_MODES, "阶梯模式", "PROGRESSIVE")
                : null;
        String id = ScmSupport.id("frr");
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                INSERT INTO scm_freight_rule (id, tenant_id, rule_code, rule_name, rule_version,
                    direction, party_id, party_name, contract_id, legal_entity_id, lane_id,
                    transport_mode, vehicle_type, goods_category, freight_mode, stair_mode,
                    volume_weight_ratio, min_charge, currency, tax_code, tax_rate, effective_from,
                    effective_to, priority, status, version, created_at, created_by, updated_at,
                    updated_by)
                VALUES (?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    ?, 'DRAFT', 0, ?, ?, ?, ?
                )
                """, id, tenantId, code, ScmSupport.requireText(request.ruleName(), "规则名称"),
                direction, ScmSupport.requireText(request.partyId(), "计费主体"),
                ScmSupport.trimToNull(request.partyName()) == null ? request.partyId()
                        : request.partyName(), ScmSupport.trimToNull(request.contractId()),
                legalEntityId, ScmSupport.trimToNull(request.laneId()),
                ScmSupport.enumValue(request.transportMode(), Set.of("TRUCK"), "运输方式", "TRUCK"),
                ScmSupport.trimToNull(request.vehicleType()),
                ScmSupport.trimToNull(request.goodsCategory()), freightMode, stairMode,
                request.volumeWeightRatio() == null ? DEFAULT_RATIO : request.volumeWeightRatio(),
                ScmTmsSupport.nonNegative(request.minCharge(), "最低收费",
                        ScmTmsSupport.ERR_RULE_INVALID),
                ScmSupport.trimToNull(request.currency()) == null ? ScmSupport.CURRENCY
                        : request.currency(),
                ScmSupport.trimToNull(request.taxCode()) == null ? "JYFW_9" : request.taxCode(),
                request.taxRate() == null ? DEFAULT_TAX_RATE : request.taxRate(),
                ScmTmsSupport.date(request.effectiveFrom(), "生效起日",
                        ScmTmsSupport.ERR_RULE_INVALID, LocalDate.now()),
                ScmTmsSupport.date(request.effectiveTo(), "生效止日",
                        ScmTmsSupport.ERR_RULE_INVALID, null),
                request.priority() == null ? 100 : request.priority(), now,
                ScmTmsSupport.operatorId(), now, ScmTmsSupport.operatorId());
        audit(tenantId, "SCM_FREIGHT_RULE_CREATE", id, "新建计费规则 " + code);
        return ruleDetail(id);
    }

    /**
     * 更新相关数据，入参依次为ruleId 入参、请求体、版本号。
     *
     * @param ruleId ruleId 入参
     *
     * @param request 请求体
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public FreightRuleDetail updateRule(String ruleId, FreightRuleRequest request, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        ScmTmsSupport.requireLegalEntity(rule.legalEntityId());
        if (!"DRAFT".equals(rule.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS,
                    "已发布规则不可编辑，请发新版");
        }
        int current = request.version() == null ? version == null ? rule.version() : version
                : request.version();
        if (current != rule.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_VERSION,
                    "规则已被他人更新，请刷新后重试");
        }
        String freightMode = ScmSupport.enumValue(request.freightMode(), MODES, "计费方式",
                rule.freightMode());
        jdbc.update("""
                UPDATE scm_freight_rule SET rule_name = ?, lane_id = ?, vehicle_type = ?,
                    goods_category = ?, freight_mode = ?, stair_mode = ?, volume_weight_ratio = ?,
                    min_charge = ?, tax_code = ?, tax_rate = ?, effective_from = ?, effective_to = ?,
                    priority = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, request.ruleName() == null ? rule.ruleName()
                        : ScmSupport.requireText(request.ruleName(), "规则名称"),
                request.laneId() == null ? rule.laneId() : ScmSupport.trimToNull(request.laneId()),
                request.vehicleType() == null ? rule.vehicleType()
                        : ScmSupport.trimToNull(request.vehicleType()),
                request.goodsCategory() == null ? rule.goodsCategory()
                        : ScmSupport.trimToNull(request.goodsCategory()),
                freightMode, "STAIR".equals(freightMode)
                        ? ScmSupport.enumValue(request.stairMode(), STAIR_MODES, "阶梯模式",
                        rule.stairMode() == null ? "PROGRESSIVE" : rule.stairMode()) : null,
                request.volumeWeightRatio() == null ? rule.volumeWeightRatio()
                        : request.volumeWeightRatio(),
                request.minCharge() == null ? rule.minCharge() : request.minCharge(),
                request.taxCode() == null ? rule.taxCode() : request.taxCode(),
                request.taxRate() == null ? rule.taxRate() : request.taxRate(),
                request.effectiveFrom() == null ? rule.effectiveFrom()
                        : ScmTmsSupport.date(request.effectiveFrom(), "生效起日",
                        ScmTmsSupport.ERR_RULE_INVALID, rule.effectiveFrom()),
                request.effectiveTo() == null ? rule.effectiveTo()
                        : ScmTmsSupport.date(request.effectiveTo(), "生效止日",
                        ScmTmsSupport.ERR_RULE_INVALID, null),
                request.priority() == null ? rule.priority() : request.priority(),
                ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId, ruleId, current);
        return ruleDetail(ruleId);
    }

    /**
     * 处理相关数据，入参依次为ruleId 入参、inputs 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @param inputs inputs 入参
     *
     * @return 相关数据
     */
    @Transactional
    public List<FreightRate> replaceRates(String ruleId, List<FreightRateInput> inputs) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        if (!"DRAFT".equals(rule.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS, "仅草稿规则可维护费率");
        }
        List<FreightRateInput> list = ScmSupport.emptyIfNull(inputs);
        if (list.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID, "费率行不能为空");
        }
        list.sort(Comparator.comparing(item -> item.seq() == null ? 0 : item.seq()));
        BigDecimal expectedLower = BigDecimal.ZERO;
        for (int i = 0; i < list.size(); i++) {
            FreightRateInput rate = list.get(i);
            if (rate.lowerBound() == null || rate.lowerBound().compareTo(expectedLower) != 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID,
                        "阶梯区间必须从 0 开始且首尾相接，第 " + (i + 1) + " 档不连续");
            }
            BigDecimal unitPrice = rate.unitPrice();
            if (unitPrice == null || unitPrice.signum() < 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID, "阶梯单价不能为负");
            }
            if (rate.upperBound() != null
                    && rate.upperBound().compareTo(rate.lowerBound()) <= 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID, "阶梯上界必须大于下界");
            }
            if (i < list.size() - 1 && rate.upperBound() == null) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID, "仅末档允许无上界");
            }
            expectedLower = rate.upperBound() == null ? expectedLower : rate.upperBound();
        }
        jdbc.update("DELETE FROM scm_freight_rate WHERE tenant_id = ? AND rule_id = ?", tenantId,
                ruleId);
        Timestamp now = ScmTmsSupport.now();
        int seq = 1;
        for (FreightRateInput rate : list) {
            jdbc.update("""
                    INSERT INTO scm_freight_rate (id, tenant_id, rule_id, seq, lower_bound,
                        upper_bound, unit_price, base_charge, rate_unit, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("frt"), tenantId, ruleId, seq++, rate.lowerBound(),
                    rate.upperBound(), rate.unitPrice(),
                    ScmTmsSupport.nonNegative(rate.baseCharge(), "起步价",
                            ScmTmsSupport.ERR_RULE_INVALID),
                    ScmSupport.enumValue(rate.rateUnit(), RATE_UNITS, "费率单位",
                            defaultRateUnit(rule.freightMode())), now);
        }
        return rates(ruleId);
    }

    @Transactional
    public List<FreightSurcharge> replaceSurcharges(String ruleId,
                                                    List<FreightSurchargeInput> inputs) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        if (!"DRAFT".equals(rule.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS, "仅草稿规则可维护附加费");
        }
        jdbc.update("DELETE FROM scm_freight_surcharge WHERE tenant_id = ? AND rule_id = ?",
                tenantId, ruleId);
        Timestamp now = ScmTmsSupport.now();
        int seq = 1;
        for (FreightSurchargeInput input : ScmSupport.emptyIfNull(inputs)) {
            int lineSeq = input.seq() == null ? seq : input.seq();
            jdbc.update("""
                    INSERT INTO scm_freight_surcharge (id, tenant_id, rule_id, seq, surcharge_type,
                        calc_method, rate, free_minutes, free_stops, min_amount, max_amount,
                        is_taxable, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("fsr"), tenantId, ruleId, lineSeq,
                    ScmSupport.enumValue(input.surchargeType(), SURCHARGE_TYPES, "附加费类型",
                            "OTHER"), ScmSupport.enumValue(input.calcMethod(), CALC_METHODS,
                            "附加费计算方式", "FIXED"),
                    input.rate() == null ? BigDecimal.ZERO : input.rate(), input.freeMinutes(),
                    input.freeStops(), input.minAmount(), input.maxAmount(),
                    input.isTaxable() == null || input.isTaxable(), now);
            seq++;
        }
        return surcharges(ruleId);
    }

    /**
     * 发布相关数据，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public FreightRuleDetail publish(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        ScmTmsSupport.requireLegalEntity(rule.legalEntityId());
        if (!"DRAFT".equals(rule.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS, "仅草稿规则可以发布");
        }
        if (rates(ruleId).isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_RULE_INVALID, "发布前必须维护费率行");
        }
        for (FreightRuleRow other : publishedRules(tenantId, rule)) {
            boolean overlap = !other.effectiveFrom().isAfter(
                    rule.effectiveTo() == null ? LocalDate.of(9999, 12, 31) : rule.effectiveTo())
                    && (other.effectiveTo() == null
                    || !other.effectiveTo().isBefore(rule.effectiveFrom()));
            if (overlap) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_RULE_CONFLICT,
                        "同组合规则生效期重叠：" + other.ruleCode() + "#" + other.ruleVersion());
            }
        }
        Integer maxVersion = jdbc.queryForObject("SELECT COALESCE(MAX(rule_version), 0)"
                + " FROM scm_freight_rule WHERE tenant_id = ? AND rule_code = ?", Integer.class,
                tenantId, rule.ruleCode());
        int newVersion = (maxVersion == null ? 0 : maxVersion) + 1;
        Timestamp now = ScmTmsSupport.now();
        String diff = ScmTmsSupport.json(Map.of("fromStatus", rule.status(), "toStatus",
                "PUBLISHED", "rateCount", rates(ruleId).size(), "surchargeCount",
                surcharges(ruleId).size()));
        jdbc.update("""
                UPDATE scm_freight_rule SET status = 'PUBLISHED', rule_version = ?,
                    published_at = ?, published_by = ?, diff_summary = ?, version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, newVersion, now, ScmTmsSupport.operatorId(), diff, now,
                ScmTmsSupport.operatorId(), tenantId, ruleId);
        FreightRuleRow published = requireRule(tenantId, ruleId);
        publishRuleChanged(tenantId, published, "PUBLISHED", null);
        audit(tenantId, "SCM_FREIGHT_RULE_PUBLISH", ruleId, "发布规则 " + rule.ruleCode()
                + "#" + newVersion);
        return ruleDetail(ruleId);
    }

    /**
     * 处理相关数据，入参依次为ruleId 入参、replacedByRuleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @param replacedByRuleId replacedByRuleId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public FreightRuleDetail supersede(String ruleId, String replacedByRuleId) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = requireRule(tenantId, ruleId);
        FreightRuleRow replacement = requireRule(tenantId,
                ScmSupport.requireText(replacedByRuleId, "替代规则"));
        if (!"PUBLISHED".equals(rule.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS, "仅已发布规则可被替代");
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_freight_rule SET status = 'SUPERSEDED', replaced_by_rule_id = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, replacement.id(), now, ScmTmsSupport.operatorId(), tenantId, ruleId);
        publishRuleChanged(tenantId, requireRule(tenantId, ruleId), "SUPERSEDED", replacement.id());
        return ruleDetail(ruleId);
    }

    // ---------------------------------------------------------------- 试算与正式计费

    /** 供 SCM-V01a 建单试算使用；无命中规则返回 null（降级不阻断建单）。 */
    public FreightQuote quote(String direction, String partyId, String legalEntityId,
                              String freightMode, BigDecimal weight, BigDecimal volume,
                              BigDecimal distanceKm, int waitingMinutes, int stops,
                              boolean tempControlled, LocalDate billDate, String siteId) {
        String tenantId = ScmSupport.requireTenant();
        FreightRuleRow rule = matchRule(tenantId, direction, partyId, freightMode, billDate, null);
        if (rule == null) {
            return null;
        }
        Computation computation = compute(rule, weight, volume, distanceKm, waitingMinutes, stops,
                tempControlled, billDate);
        return new FreightQuote(rule.id(), rule.ruleVersion(), computation.chargeableWeight,
                computation.total);
    }

    /**
     * 计算相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FreightCalcDetail calculate(FreightCalcRequest request) {
        String tenantId = ScmSupport.requireTenant();
        boolean dryRun = Boolean.TRUE.equals(request.dryRun());
        String direction = ScmSupport.enumValue(request.direction(), DIRECTIONS, "计费方向",
                "CUSTOMER");
        LocalDate billDate = ScmTmsSupport.date(request.billDate(), "计费业务日",
                ScmTmsSupport.ERR_FREIGHT_PARAM, LocalDate.now());
        BigDecimal weight = request.weightKg();
        BigDecimal volume = request.volumeM3();
        BigDecimal distance = request.distanceKm();
        int waiting = request.waitingMinutes() == null ? 0 : request.waitingMinutes();
        int stops = request.loadingStops() == null ? 0 : request.loadingStops();
        boolean tempControlled = Boolean.TRUE.equals(request.tempControlled());
        String partyId = ScmSupport.trimToNull(request.partyId());
        String shipmentId = ScmSupport.trimToNull(request.shipmentId());
        String orderId = ScmSupport.trimToNull(request.orderId());
        String freightMode = null;
        String legalEntityId = ScmTmsSupport.legalEntities().stream().findFirst()
                .orElse("le_default");
        String dispatchId = null;
        String laneId = null;
        String contractId = null;
        if (shipmentId != null) {
            ShipmentDetail detail = logisticsService.shipmentDetail(shipmentId);
            weight = weight == null ? detail.shipment().totalWeight() : weight;
            volume = volume == null ? detail.shipment().totalVolume() : volume;
            if (partyId == null) {
                partyId = "CUSTOMER".equals(direction) ? detail.shipment().carrierId()
                        : detail.shipment().carrierId();
            }
            laneId = detail.shipment().laneId();
            TmsOrderRow order = orderOfShipment(tenantId, shipmentId);
            if (order != null) {
                orderId = order.id();
                freightMode = order.freightMode();
                contractId = order.contractId();
                legalEntityId = order.legalEntityId();
                if ("CUSTOMER".equals(direction)) {
                    partyId = order.customerId();
                }
                tempControlled = order.isTempControlled();
                dispatchId = jdbc.query("SELECT dispatch_id FROM scm_tms_dispatch_line"
                                + " WHERE tenant_id = ? AND shipment_id = ?", (rs, i) -> rs.getString(1),
                        tenantId, shipmentId).stream().findFirst().orElse(null);
                if (dispatchId != null) {
                    Map<String, Object> facts = jdbc.query("SELECT actual_distance_km,"
                                    + " waiting_minutes FROM scm_tms_dispatch"
                                    + " WHERE tenant_id = ? AND id = ?",
                            rs -> {
                                if (!rs.next()) {
                                    return new LinkedHashMap<String, Object>();
                                }
                                Map<String, Object> row = new LinkedHashMap<>();
                                row.put("distance", rs.getBigDecimal(1));
                                row.put("waiting", rs.getInt(2));
                                return row;
                            }, tenantId, dispatchId);
                    if (distance == null && facts.get("distance") != null) {
                        distance = (BigDecimal) facts.get("distance");
                    }
                    if (request.waitingMinutes() == null && facts.get("waiting") != null) {
                        waiting = (Integer) facts.get("waiting");
                    }
                }
            }
            if (distance == null) {
                Integer loadCount = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_dispatch_line"
                        + " WHERE tenant_id = ? AND shipment_id = ?", Integer.class, tenantId,
                        shipmentId);
                if (loadCount != null && loadCount > 0) {
                    Integer rd = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_route_stop"
                                    + " WHERE tenant_id = ? AND order_id IS NOT NULL",
                            Integer.class, tenantId);
                    distance = BigDecimal.ZERO;
                }
            }
        }
        if (orderId != null && freightMode == null) {
            String resolvedOrderId = orderId;
            TmsOrderRow order = jdbc.query("SELECT id, tenant_id, order_no, source_type, source_ref, "
                    + "source_unique_key, external_ref, legal_entity_id, region_id, site_id, customer_id, "
                    + "customer_name, contract_id, customer_contact_name, customer_contact_phone, origin_site_id, "
                    + "origin_address, origin_city, origin_lat, origin_lng, origin_contact, origin_phone, "
                    + "dest_site_id, dest_address, dest_city, dest_lat, dest_lng, dest_contact, dest_phone, "
                    + "required_pickup_at, required_delivery_at, is_timeout_accepted, is_temp_controlled, "
                    + "temp_min_c, temp_max_c, freight_mode, freight_rule_id, carrier_id, carrier_name, lane_id, "
                    + "pod_required, total_quantity, total_weight, total_volume, package_count, chargeable_weight, "
                    + "freight_estimate_amount, plan_id, plan_no, shipment_id, shipment_no, parent_order_id, status, "
                    + "submitted_at, confirmed_at, confirmed_by, dispatched_at, delivered_at, receiver, "
                    + "cancelled_at, cancel_reason, credit_override_by, remark, version, created_at, created_by, "
                    + "updated_at, updated_by, deleted_at, deleted_by FROM scm_tms_order WHERE tenant_id = ?"
                            + " AND id = ? AND deleted_at IS NULL",
                    ScmTmsRepository.ORDER_MAPPER, tenantId, orderId).stream().findFirst()
                    .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_ORDER_NOT_FOUND,
                            "运输订单不存在：" + resolvedOrderId));
            freightMode = order.freightMode();
            weight = weight == null ? order.totalWeight() : weight;
            volume = volume == null ? order.totalVolume() : volume;
            tempControlled = order.isTempControlled();
            legalEntityId = order.legalEntityId();
            if (partyId == null) {
                partyId = "CUSTOMER".equals(direction) ? order.customerId() : order.carrierId();
            }
            laneId = order.laneId();
            contractId = order.contractId();
        }
        if (freightMode == null) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FREIGHT_PARAM,
                    "计费必须指定订单或提供计费方式");
        }
        ScmTmsSupport.requireLegalEntity(legalEntityId);
        String resolvedParty = ScmSupport.requireText(partyId, "计费主体");
        BigDecimal actualWeight = ScmTmsSupport.nonNegative(weight, "计费重量",
                ScmTmsSupport.ERR_FREIGHT_PARAM);
        BigDecimal actualVolume = ScmTmsSupport.nonNegative(volume, "计费体积",
                ScmTmsSupport.ERR_FREIGHT_PARAM);
        if (actualWeight.signum() <= 0 && actualVolume.signum() <= 0) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FREIGHT_PARAM,
                    "重量与体积不能同时为 0，无法计费");
        }
        FreightRuleRow rule = matchRule(tenantId, direction, resolvedParty, freightMode, billDate,
                laneId);
        if (rule == null) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_RULE_NOT_MATCHED,
                    "无生效计费规则（方向 " + direction + "，主体 " + resolvedParty
                            + "，方式 " + freightMode + "），不静默兜底");
        }
        if (dryRun) {
            Computation computation = compute(rule, actualWeight, actualVolume, distance, waiting,
                    stops, tempControlled, billDate);
            return new FreightCalcDetail(toCalc(rule, direction, orderId, shipmentId, dispatchId,
                    resolvedParty, contractId, legalEntityId, billDate, actualWeight, actualVolume,
                    distance, computation, "DRAFT", false), draftLines(computation.lines), true,
                    computation.total);
        }
        String calcNo = ScmTmsSupport.nextDocNo(jdbc, tenantId, "scm_freight_calc", "calc_no",
                "FCL");
        String calcId = ScmSupport.id("fcl");
        Computation computation = compute(rule, actualWeight, actualVolume, distance, waiting,
                stops, tempControlled, billDate);
        String uniqueKey = shipmentId == null ? null : shipmentId + ":" + direction;
        try {
            jdbc.update("""
                    INSERT INTO scm_freight_calc (id, tenant_id, calc_no, calc_unique_key,
                        direction, order_id, shipment_id, dispatch_id, party_id, party_name,
                        contract_id, legal_entity_id, rule_id, rule_version, rate_snapshot,
                        input_snapshot, bill_date, actual_weight_kg, volume_m3,
                        chargeable_weight_kg, distance_km, base_amount, min_charge_adjust,
                        surcharge_amount, discount_amount, untaxed_amount, tax_rate, tax_amount,
                        total_amount, currency, status, calc_source, version, created_at,
                        created_by, updated_at, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, 0, ?, ?, ?, ?)
                    """, calcId, tenantId, calcNo, uniqueKey, direction, orderId, shipmentId,
                    dispatchId, resolvedParty, rule.partyName(), contractId, legalEntityId,
                    rule.id(), rule.ruleVersion(), ScmTmsSupport.json(rateSnapshot(rule)),
                    ScmTmsSupport.json(computation.inputSnapshot), Date.valueOf(billDate),
                    actualWeight, actualVolume, computation.chargeableWeight,
                    distance == null ? BigDecimal.ZERO : distance, computation.base,
                    computation.minAdjust, computation.surcharge, BigDecimal.ZERO,
                    computation.untaxed, rule.taxRate(), computation.tax, computation.total,
                    rule.currency(), dryRun ? "MANUAL" : "MANUAL", ScmTmsSupport.now(),
                    ScmTmsSupport.operatorId(), ScmTmsSupport.now(), ScmTmsSupport.operatorId());
        } catch (DuplicateKeyException ex) {
            FreightCalcRow existing = jdbc.query("SELECT id, tenant_id, calc_no, calc_unique_key, direction, "
                    + "order_id, shipment_id, dispatch_id, party_id, party_name, contract_id, legal_entity_id, "
                    + "rule_id, rule_version, rate_snapshot, input_snapshot, bill_date, actual_weight_kg, volume_m3, "
                    + "chargeable_weight_kg, distance_km, base_amount, min_charge_adjust, surcharge_amount, "
                    + "discount_amount, untaxed_amount, tax_rate, tax_amount, total_amount, currency, status, "
                    + "calc_source, confirmed_at, confirmed_by, void_reason, version, created_at, created_by, "
                    + "updated_at, updated_by FROM scm_freight_calc"
                            + " WHERE tenant_id = ? AND calc_unique_key = ?",
                    ScmTmsRepository.CALC_MAPPER, tenantId, uniqueKey).stream().findFirst()
                    .orElseThrow(() -> ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_VERSION,
                            "该运单已存在计费单"));
            return calcDetail(existing.id());
        }
        int seq = 1;
        for (LineDraft line : computation.lines) {
            insertCalcLine(tenantId, calcId, seq++, line);
        }
        publishCalculated(tenantId, requireCalc(tenantId, calcId));
        audit(tenantId, "SCM_FREIGHT_CALCULATE", calcId,
                "生成计费单 " + calcNo + "，金额 " + computation.total);
        return calcDetail(calcId);
    }

    @Transactional
    public Map<String, Object> batchCalculate(List<String> shipmentIds, String direction,
                                              String billDate) {
        int created = 0;
        List<String> calcIds = new ArrayList<>();
        for (String shipmentId : ScmSupport.emptyIfNull(shipmentIds)) {
            FreightCalcDetail detail = calculate(new FreightCalcRequest(shipmentId, null, direction,
                    null, false, billDate, null, null, null, null, null, null, null, null));
            created++;
            calcIds.add(detail.calc().id());
        }
        return Map.of("createdCount", created, "calcIds", calcIds);
    }

    public FreightCalcPage calcs(String billFrom, String billTo, String partyId, String status,
                                 String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (billFrom != null && !billFrom.isBlank()) {
            where.append(" AND bill_date >= ?");
            args.add(Date.valueOf(ScmTmsSupport.date(billFrom, "计费起日",
                    ScmTmsSupport.ERR_FREIGHT_PARAM, LocalDate.now())));
        }
        if (billTo != null && !billTo.isBlank()) {
            where.append(" AND bill_date <= ?");
            args.add(Date.valueOf(ScmTmsSupport.date(billTo, "计费止日",
                    ScmTmsSupport.ERR_FREIGHT_PARAM, LocalDate.now())));
        }
        if (partyId != null && !partyId.isBlank()) {
            where.append(" AND party_id = ?");
            args.add(partyId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_freight_calc" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<FreightCalc> items = jdbc.query("SELECT id, tenant_id, calc_no, calc_unique_key, direction, order_id, "
                + "shipment_id, dispatch_id, party_id, party_name, contract_id, legal_entity_id, rule_id, "
                + "rule_version, rate_snapshot, input_snapshot, bill_date, actual_weight_kg, volume_m3, "
                + "chargeable_weight_kg, distance_km, base_amount, min_charge_adjust, surcharge_amount, "
                + "discount_amount, untaxed_amount, tax_rate, tax_amount, total_amount, currency, status, "
                + "calc_source, confirmed_at, confirmed_by, void_reason, version, created_at, created_by, "
                + "updated_at, updated_by FROM scm_freight_calc" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                ScmTmsRepository.CALC_MAPPER, pageArgs.toArray()).stream().map(this::toCalc).toList();
        return new FreightCalcPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 计算明细，入参依次为calcId 入参。
     *
     * @param calcId calcId 入参
     *
     * @return 明细
     */
    public FreightCalcDetail calcDetail(String calcId) {
        String tenantId = ScmSupport.requireTenant();
        FreightCalcRow row = requireCalc(tenantId, calcId);
        ScmTmsSupport.requireLegalEntity(row.legalEntityId());
        List<FreightCalcLine> lines = calcLines(calcId);
        BigDecimal sum = lines.stream().map(FreightCalcLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        boolean balanced = sum.compareTo(row.totalAmount().setScale(2, RoundingMode.HALF_UP)) == 0;
        return new FreightCalcDetail(toCalc(row), lines, balanced, sum);
    }

    /**
     * 确认相关数据，入参依次为calcId 入参。
     *
     * @param calcId calcId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public FreightCalcDetail confirmCalc(String calcId) {
        String tenantId = ScmSupport.requireTenant();
        FreightCalcRow calc = requireCalc(tenantId, calcId);
        ScmTmsSupport.requireLegalEntity(calc.legalEntityId());
        if (!"DRAFT".equals(calc.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS,
                    "仅草稿计费单可以确认，当前状态：" + calc.status());
        }
        if (calc.totalAmount().compareTo(CONFIRM_THRESHOLD) > 0
                && !TenantContext.roles().contains("FINANCE_MANAGER")) {
            throw ScmTmsSupport.forbidden(ScmTmsSupport.ERR_FREIGHT_FORBIDDEN,
                    "单笔计费超过 5 万元，需财务经理复核");
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_freight_calc SET status = 'CONFIRMED', confirmed_at = ?,
                    confirmed_by = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, now, ScmTmsSupport.operatorId(), now, ScmTmsSupport.operatorId(), tenantId,
                calcId);
        FreightCalcRow confirmed = requireCalc(tenantId, calcId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("calcId", calcId);
        payload.put("calcNo", confirmed.calcNo());
        payload.put("shipmentId", confirmed.shipmentId());
        payload.put("totalAmount", ScmTmsSupport.amount(confirmed.totalAmount()));
        payload.put("confirmedAt", ScmSupport.iso(now));
        payload.put("revision", confirmed.version());
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.FREIGHT_CALC_CONFIRMED, ScmTopics.FREIGHT_CALC_CONFIRMED,
                payload);
        return calcDetail(calcId);
    }

    /**
     * 处理相关数据，入参依次为calcId 入参、adjustAmount 入参、变更原因。
     *
     * @param calcId calcId 入参
     *
     * @param adjustAmount adjustAmount 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public FreightCalcDetail adjustCalc(String calcId, BigDecimal adjustAmount, String reason) {
        String tenantId = ScmSupport.requireTenant();
        FreightCalcRow calc = requireCalc(tenantId, calcId);
        ScmTmsSupport.requireLegalEntity(calc.legalEntityId());
        if (!"DRAFT".equals(calc.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_STATUS, "仅草稿计费单可调整");
        }
        if (adjustAmount == null || adjustAmount.signum() == 0) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FREIGHT_PARAM, "调整金额不能为空或 0");
        }
        String note = ScmSupport.requireText(reason, "调整原因");
        BigDecimal untaxed = calc.untaxedAmount().add(adjustAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = untaxed.multiply(calc.taxRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = untaxed.add(tax).setScale(2, RoundingMode.HALF_UP);
        int seq = calcLines(calcId).size() + 1;
        insertCalcLine(tenantId, calcId, seq++, new LineDraft("ADJUSTMENT",
                "人工调整：" + note, null, null, null, null, adjustAmount,
                "人工调整 " + adjustAmount + "（" + note + "）", true));
        jdbc.update("UPDATE scm_freight_calc_line SET amount = ?"
                + " WHERE tenant_id = ? AND calc_id = ? AND line_type = 'TAX'", tax, tenantId, calcId);
        for (FreightCalcLineRow line : jdbc.query("SELECT id, tenant_id, calc_id, seq, line_type, surcharge_id, "
                + "description, quantity, unit, unit_price, rate, amount, formula, is_taxable, "
                + "created_at FROM scm_freight_calc_line"
                        + " WHERE tenant_id = ? AND calc_id = ? AND line_type = 'ROUNDING_DIFF'",
                ScmTmsRepository.CALC_LINE_MAPPER, tenantId, calcId)) {
            jdbc.update("DELETE FROM scm_freight_calc_line WHERE tenant_id = ? AND id = ?", tenantId,
                    line.id());
        }
        rebalance(tenantId, calcId, seq, total, calc.taxRate());
        jdbc.update("""
                UPDATE scm_freight_calc SET untaxed_amount = ?, tax_amount = ?, total_amount = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, untaxed, tax, total, ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId,
                calcId);
        return calcDetail(calcId);
    }

    /**
     * 处理相关数据，入参依次为calcId 入参、变更原因。
     *
     * @param calcId calcId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public FreightCalcDetail voidCalc(String calcId, String reason) {
        String tenantId = ScmSupport.requireTenant();
        FreightCalcRow calc = requireCalc(tenantId, calcId);
        if ("VOID".equals(calc.status())) {
            return calcDetail(calcId);
        }
        jdbc.update("""
                UPDATE scm_freight_calc SET status = 'VOID', calc_unique_key = NULL,
                    void_reason = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmSupport.requireText(reason, "作废原因"), ScmTmsSupport.now(),
                ScmTmsSupport.operatorId(), tenantId, calcId);
        return calcDetail(calcId);
    }

    // ---------------------------------------------------------------- 对账

    public FreightReconPage recons(String direction, String partyId, String status, String page,
                                   String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            where.append(" AND direction = ?");
            args.add(direction.trim().toUpperCase());
        }
        if (partyId != null && !partyId.isBlank()) {
            where.append(" AND party_id = ?");
            args.add(partyId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_freight_recon" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<FreightRecon> items = jdbc.query("SELECT id, tenant_id, recon_no, direction, party_id, party_name, "
                + "legal_entity_id, period_start, period_end, currency, line_count, matched_count, diff_count, "
                + "our_amount, party_amount, variance_amount, variance_rate, write_off_amount, status, post_status, "
                + "ar_ref, ap_ref, settlement_id, import_batch_id, confirmed_at, confirmed_by, dispute_reason, "
                + "version, created_at, created_by, updated_at, updated_by FROM scm_freight_recon" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                ScmTmsRepository.RECON_MAPPER, pageArgs.toArray()).stream().map(this::toRecon)
                .toList();
        return new FreightReconPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为reconId 入参。
     *
     * @param reconId reconId 入参
     *
     * @return 明细
     */
    public FreightReconDetail reconDetail(String reconId) {
        String tenantId = ScmSupport.requireTenant();
        FreightReconRow recon = requireRecon(tenantId, reconId);
        ScmTmsSupport.requireLegalEntity(recon.legalEntityId());
        return new FreightReconDetail(toRecon(recon), reconLines(tenantId, reconId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FreightReconDetail createRecon(FreightReconRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String direction = ScmSupport.enumValue(request.direction(), DIRECTIONS, "对账方向",
                "CUSTOMER");
        String partyId = ScmSupport.requireText(request.partyId(), "对账主体");
        String partyName = ScmSupport.trimToNull(request.partyName()) == null ? partyId
                : request.partyName();
        LocalDate periodStart = ScmTmsSupport.date(request.periodStart(), "账期起",
                ScmTmsSupport.ERR_FREIGHT_PARAM, LocalDate.now().withDayOfMonth(1));
        LocalDate periodEnd = ScmTmsSupport.date(request.periodEnd(), "账期止",
                ScmTmsSupport.ERR_FREIGHT_PARAM, periodStart.plusMonths(1).minusDays(1));
        if (periodEnd.isBefore(periodStart)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FREIGHT_PARAM, "账期止不能早于账期起");
        }
        String legalEntityId = ScmSupport.trimToNull(request.legalEntityId());
        if (legalEntityId == null) {
            legalEntityId = ScmTmsSupport.legalEntities().stream().findFirst().orElse("le_default");
        }
        ScmTmsSupport.requireLegalEntity(legalEntityId);
        List<FreightCalcRow> calcs = jdbc.query("""
                        SELECT id, tenant_id, calc_no, calc_unique_key, direction, order_id, shipment_id,
                               dispatch_id, party_id, party_name, contract_id, legal_entity_id, rule_id,
                               rule_version, rate_snapshot, input_snapshot, bill_date, actual_weight_kg, volume_m3,
                               chargeable_weight_kg, distance_km, base_amount, min_charge_adjust, surcharge_amount,
                               discount_amount, untaxed_amount, tax_rate, tax_amount, total_amount, currency, status,
                               calc_source, confirmed_at, confirmed_by, void_reason, version, created_at, created_by,
                               updated_at, updated_by FROM scm_freight_calc WHERE tenant_id = ? AND direction = ?
                          AND party_id = ? AND status = 'CONFIRMED'
                          AND bill_date >= ? AND bill_date <= ?
                        ORDER BY bill_date, calc_no
                        """, ScmTmsRepository.CALC_MAPPER, tenantId, direction, partyId,
                Date.valueOf(periodStart), Date.valueOf(periodEnd));
        Map<String, FreightReconImportLine> imports = new LinkedHashMap<>();
        for (FreightReconImportLine line : ScmSupport.emptyIfNull(request.lines())) {
            String key = ScmSupport.trimToNull(line.shipmentNo()) == null
                    ? ScmSupport.trimToNull(line.externalWaybillNo()) : line.shipmentNo().trim();
            if (key != null) {
                imports.put(key, line);
            }
        }
        String reconId = ScmSupport.id("frc");
        String reconNo = ScmTmsSupport.nextDocNo(jdbc, tenantId, "scm_freight_recon", "recon_no",
                "FRC");
        Timestamp now = ScmTmsSupport.now();
        String currency = ScmSupport.trimToNull(request.currency()) == null ? ScmSupport.CURRENCY
                : request.currency();
        jdbc.update("""
                INSERT INTO scm_freight_recon (id, tenant_id, recon_no, direction, party_id,
                    party_name, legal_entity_id, period_start, period_end, currency, line_count,
                    matched_count, diff_count, our_amount, party_amount, variance_amount,
                    variance_rate, write_off_amount, status, post_status, import_batch_id, version,
                    created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, 0, 0, 0, 0, 'DRAFT', 'NOT_POSTED',
                    ?, 0, ?, ?, ?, ?)
                """, reconId, tenantId, reconNo, direction, partyId, partyName, legalEntityId,
                Date.valueOf(periodStart), Date.valueOf(periodEnd), currency,
                ScmSupport.trimToNull(request.importBatchId()), now, ScmTmsSupport.operatorId(),
                now, ScmTmsSupport.operatorId());
        BigDecimal ourTotal = BigDecimal.ZERO;
        BigDecimal partyTotal = BigDecimal.ZERO;
        BigDecimal variance = BigDecimal.ZERO;
        int matched = 0;
        int diffCount = 0;
        int lineNo = 1;
        for (FreightCalcRow calc : calcs) {
            FreightReconImportLine imported = imports.remove(calc.shipmentId());
            if (imported == null && calc.shipmentId() != null) {
                imported = imports.remove(shipmentNo(tenantId, calc.shipmentId()));
            }
            BigDecimal our = ScmTmsSupport.amount(calc.totalAmount());
            BigDecimal party = imported == null || imported.partyAmount() == null ? our
                    : ScmTmsSupport.amount(imported.partyAmount());
            BigDecimal diff = party.subtract(our);
            boolean isMatched = diff.abs().compareTo(MATCH_TOLERANCE) <= 0;
            String diffType = isMatched ? "AMOUNT_DIFF"
                    : imported == null ? "MISSING_IN_PARTY" : "AMOUNT_DIFF";
            String resolution = isMatched ? "OPEN" : "OPEN";
            String lineKey = calc.shipmentId() + ":" + lineNo;
            jdbc.update("""
                    INSERT INTO scm_freight_recon_line (id, tenant_id, recon_id, line_key, calc_id,
                        shipment_id, shipment_no, external_waybill_no, ship_date, our_amount,
                        party_amount, diff_amount, diff_type, resolution, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("frl"), tenantId, reconId, lineKey, calc.id(),
                    calc.shipmentId(), shipmentNo(tenantId, calc.shipmentId()),
                    imported == null ? null : imported.externalWaybillNo(),
                    calc.billDate() == null ? null : Date.valueOf(calc.billDate()), our,
                    party, diff, diffType, resolution, now, now);
            ourTotal = ourTotal.add(our);
            partyTotal = partyTotal.add(party);
            if (isMatched) {
                matched++;
            } else {
                diffCount++;
                variance = variance.add(diff.abs());
            }
            lineNo++;
        }
        for (FreightReconImportLine orphan : imports.values()) {
            BigDecimal party = ScmTmsSupport.amount(orphan.partyAmount());
            jdbc.update("""
                    INSERT INTO scm_freight_recon_line (id, tenant_id, recon_id, line_key,
                        external_waybill_no, our_amount, party_amount, diff_amount, diff_type,
                        resolution, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 0, ?, ?, 'MISSING_IN_SYSTEM', 'OPEN', ?, ?)
                    """, ScmSupport.id("frl"), tenantId, reconId, "ext:" + lineNo++,
                    ScmSupport.trimToNull(orphan.externalWaybillNo()), party, party, now, now);
            partyTotal = partyTotal.add(party);
            diffCount++;
            variance = variance.add(party.abs());
        }
        BigDecimal rate = ourTotal.signum() == 0 ? BigDecimal.ZERO
                : variance.divide(ourTotal, 6, RoundingMode.HALF_UP);
        String status = diffCount == 0 ? "CONFIRMING" : "MATCHING";
        jdbc.update("""
                UPDATE scm_freight_recon SET line_count = ?, matched_count = ?, diff_count = ?,
                    our_amount = ?, party_amount = ?, variance_amount = ?, variance_rate = ?,
                    status = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, matched + diffCount, matched, diffCount, ScmTmsSupport.amount(ourTotal),
                ScmTmsSupport.amount(partyTotal), ScmTmsSupport.amount(variance), rate, status, now,
                ScmTmsSupport.operatorId(), tenantId, reconId);
        audit(tenantId, "SCM_FREIGHT_RECON_CREATE", reconId, "新建对账单 " + reconNo
                + "，差异 " + diffCount + " 笔");
        return reconDetail(reconId);
    }

    @Transactional
    public FreightReconDetail resolveLine(String reconId, String lineId, String resolution,
                                          String note, List<String> attachmentRefs) {
        String tenantId = ScmSupport.requireTenant();
        FreightReconRow recon = requireRecon(tenantId, reconId);
        ScmTmsSupport.requireLegalEntity(recon.legalEntityId());
        if ("CONFIRMED".equals(recon.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_RECON_STATUS, "已确认对账单不可修改差异");
        }
        String action = ScmSupport.enumValue(resolution, RESOLUTIONS, "差异处理动作", null);
        FreightReconLineRow line = reconLineRows(tenantId, reconId).stream()
                .filter(item -> item.id().equals(lineId)).findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_FREIGHT_NOT_FOUND,
                        "对账差异行不存在：" + lineId));
        String resolvedNote = ScmSupport.requireText(note, "处理说明");
        BigDecimal our = line.ourAmount();
        BigDecimal diff = line.diffAmount();
        BigDecimal writeOff = BigDecimal.ZERO;
        switch (action) {
            case "ACCEPTED_PARTY" -> {
                our = line.partyAmount() == null ? line.ourAmount() : line.partyAmount();
                diff = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }
            case "WRITTEN_OFF" -> {
                BigDecimal limit = line.ourAmount().multiply(WRITE_OFF_MAX_RATE)
                        .min(WRITE_OFF_MAX_AMOUNT);
                if (diff.abs().compareTo(limit) > 0) {
                    throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_RECON_OPEN,
                            "差异超出核销上限（≤1 元或 0.5%）");
                }
                writeOff = diff.abs();
                diff = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }
            case "REJECTED" -> diff = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            default -> {
            }
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_freight_recon_line SET our_amount = ?, diff_amount = ?, resolution = ?,
                    resolution_note = ?, attachment_refs = ?, resolved_by = ?, resolved_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, our, diff, action, resolvedNote, ScmTmsSupport.json(
                        attachmentRefs == null ? List.of() : attachmentRefs),
                ScmTmsSupport.operatorId(), now, now, tenantId, lineId);
        if (writeOff.signum() > 0) {
            jdbc.update("UPDATE scm_freight_recon SET write_off_amount = write_off_amount + ?"
                    + " WHERE tenant_id = ? AND id = ?", writeOff, tenantId, reconId);
        }
        refreshReconTotals(tenantId, reconId);
        return reconDetail(reconId);
    }

    @Transactional
    public FreightReconDetail confirmRecon(String reconId, String confirmNote,
                                           Boolean postToFinance, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        FreightReconRow recon = requireRecon(tenantId, reconId);
        ScmTmsSupport.requireLegalEntity(recon.legalEntityId());
        int current = version == null ? recon.version() : version;
        if (current != recon.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_FREIGHT_VERSION,
                    "对账单已被他人更新，请刷新后重试");
        }
        if (!"CONFIRMING".equals(recon.status())) {
            if ("CONFIRMED".equals(recon.status())) {
                return reconDetail(reconId);
            }
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_RECON_OPEN,
                    "存在未处理差异或对账单未进入待确认状态，当前状态：" + recon.status());
        }
        Integer blocking = jdbc.queryForObject("SELECT COUNT(*) FROM scm_freight_recon_line"
                        + " WHERE tenant_id = ? AND recon_id = ?"
                        + " AND resolution IN ('OPEN', 'HOLD', 'ADJUSTED_PARTY')", Integer.class,
                tenantId, reconId);
        if (blocking != null && blocking > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_RECON_OPEN,
                    "存在 " + blocking + " 笔未处理差异，不可确认对账");
        }
        assertDutySeparation(tenantId, reconId);
        Timestamp now = ScmTmsSupport.now();
        String postStatus = "POSTED";
        String arRef = null;
        String apRef = null;
        String settlementId = null;
        if (postToFinance == null || postToFinance) {
            if ("CUSTOMER".equals(recon.direction())) {
                arRef = "AR-" + recon.reconNo();
            } else {
                apRef = "AP-" + recon.reconNo();
                try {
                    FreightSettlement settlement = ensureSettlement(tenantId, recon);
                    settlementId = settlement == null ? null : settlement.id();
                    if (settlementId == null) {
                        postStatus = "PENDING";
                    }
                } catch (RuntimeException ex) {
                    postStatus = "PENDING";
                }
            }
        }
        jdbc.update("""
                UPDATE scm_freight_recon SET status = 'CONFIRMED', post_status = ?, ar_ref = ?,
                    ap_ref = ?, settlement_id = ?, confirmed_at = ?, confirmed_by = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, postStatus, arRef, apRef, settlementId, now, ScmTmsSupport.operatorId(), now,
                ScmTmsSupport.operatorId(), tenantId, reconId);
        FreightReconRow confirmed = requireRecon(tenantId, reconId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reconId", reconId);
        payload.put("reconNo", confirmed.reconNo());
        payload.put("direction", confirmed.direction());
        payload.put("partyId", confirmed.partyId());
        payload.put("periodStart", ScmSupport.dateText(confirmed.periodStart()));
        payload.put("periodEnd", ScmSupport.dateText(confirmed.periodEnd()));
        payload.put("lineCount", confirmed.lineCount());
        payload.put("matchedCount", confirmed.matchedCount());
        payload.put("diffCount", confirmed.diffCount());
        payload.put("ourAmount", ScmTmsSupport.amount(confirmed.ourAmount()));
        payload.put("partyAmount", ScmTmsSupport.amount(confirmed.partyAmount()));
        payload.put("varianceAmount", ScmTmsSupport.amount(confirmed.varianceAmount()));
        payload.put("varianceRate", confirmed.varianceRate());
        payload.put("writeOffAmount", ScmTmsSupport.amount(confirmed.writeOffAmount()));
        payload.put("arRef", arRef);
        payload.put("apRef", apRef);
        payload.put("revision", confirmed.version());
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.FREIGHT_RECONCILED, ScmTopics.FREIGHT_RECONCILED,
                payload);
        for (FreightReconLineRow line : reconLineRows(tenantId, reconId).stream()
                .filter(item -> item.shipmentId() != null).toList()) {
            jdbc.update("""
                    UPDATE scm_tms_order SET status = 'CLOSED', version = version + 1,
                        updated_at = ?, updated_by = ?
                    WHERE tenant_id = ? AND shipment_id = ? AND status = 'DELIVERED'
                    """, now, ScmTmsSupport.operatorId(), tenantId, line.shipmentId());
        }
        audit(tenantId, "SCM_FREIGHT_RECON_CONFIRM", reconId, "确认对账 " + confirmed.reconNo()
                + (confirmNote == null ? "" : "：" + confirmNote));
        return reconDetail(reconId);
    }

    // ---------------------------------------------------------------- 计算

    private Computation compute(FreightRuleRow rule, BigDecimal weight, BigDecimal volume,
                                BigDecimal distanceKm, int waitingMinutes, int stops,
                                boolean tempControlled, LocalDate billDate) {
        List<FreightRateRow> rateRows = rateRows(rule.id());
        if (rateRows.isEmpty()) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_RULE_NOT_MATCHED, "计费规则缺少费率行");
        }
        BigDecimal volumeWeight = volume.multiply(rule.volumeWeightRatio())
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal chargeable = switch (rule.freightMode()) {
            case "BY_VOLUME" -> volume;
            case "BY_VOLUME_WEIGHT" -> weight.max(volumeWeight);
            default -> weight;
        };
        BigDecimal quantity = switch (rule.freightMode()) {
            case "BY_VOLUME" -> volume;
            case "BY_KM" -> distanceKm == null ? BigDecimal.ZERO : distanceKm;
            case "BY_TRIP" -> BigDecimal.ONE;
            case "BY_VOLUME_WEIGHT", "STAIR", "BY_WEIGHT" -> chargeable;
            default -> weight;
        };
        List<LineDraft> lines = new ArrayList<>();
        BigDecimal base = BigDecimal.ZERO;
        BigDecimal remaining = quantity;
        boolean progressive = "PROGRESSIVE".equals(rule.stairMode())
                || !"STAIR".equals(rule.freightMode());
        FreightRateRow matched = null;
        for (FreightRateRow rate : rateRows) {
            BigDecimal lower = rate.lowerBound();
            BigDecimal upper = rate.upperBound();
            boolean inTier = quantity.compareTo(lower) >= 0
                    && (upper == null || quantity.compareTo(upper) < 0);
            if (inTier) {
                matched = rate;
            }
        }
        if (matched == null) {
            matched = rateRows.get(rateRows.size() - 1);
        }
        if (progressive) {
            for (FreightRateRow rate : rateRows) {
                if (remaining.signum() <= 0) {
                    break;
                }
                BigDecimal tierEnd = rate.upperBound() == null ? quantity : rate.upperBound();
                BigDecimal tierQty = tierEnd.min(quantity).subtract(rate.lowerBound());
                if (tierQty.signum() <= 0) {
                    continue;
                }
                tierQty = tierQty.min(remaining);
                BigDecimal amount = tierQty.multiply(rate.unitPrice())
                        .setScale(2, RoundingMode.HALF_UP);
                base = base.add(amount);
                lines.add(new LineDraft("BASE", "基础运费 " + rate.lowerBound() + "-"
                        + (rate.upperBound() == null ? "∞" : rate.upperBound()) + " 档",
                        tierQty, rate.rateUnit(), rate.unitPrice(), null, amount,
                        tierQty + rate.rateUnit() + " × " + rate.unitPrice() + " = " + amount, true));
                remaining = remaining.subtract(tierQty);
            }
            if (matched.baseCharge() != null && matched.baseCharge().signum() > 0) {
                base = base.add(matched.baseCharge());
                lines.add(new LineDraft("BASE", "档位起步价", null, null, null, null,
                        ScmTmsSupport.amount(matched.baseCharge()),
                        "起步价 " + matched.baseCharge(), true));
            }
        } else {
            BigDecimal amount = quantity.multiply(matched.unitPrice())
                    .setScale(2, RoundingMode.HALF_UP);
            base = amount.add(matched.baseCharge() == null ? BigDecimal.ZERO : matched.baseCharge());
            lines.add(new LineDraft("BASE", "基础运费（全额落档）", quantity, matched.rateUnit(),
                    matched.unitPrice(), null, amount,
                    quantity + matched.rateUnit() + " × " + matched.unitPrice() + " = " + amount,
                    true));
        }
        base = ScmTmsSupport.amount(base);
        BigDecimal minAdjust = BigDecimal.ZERO;
        if (base.compareTo(rule.minCharge()) < 0) {
            minAdjust = ScmTmsSupport.amount(rule.minCharge().subtract(base));
            lines.add(new LineDraft("MIN_CHARGE_ADJUST", "最低收费补差", null, null, null, null,
                    minAdjust, rule.minCharge() + " - " + base + " = " + minAdjust, true));
        }
        BigDecimal surchargeTotal = BigDecimal.ZERO;
        BigDecimal baseForPercent = base.add(minAdjust);
        for (FreightSurchargeRow surcharge : surchargeRows(rule.id())) {
            BigDecimal amount = switch (surcharge.calcMethod()) {
                case "PERCENT_OF_BASE" -> baseForPercent.multiply(surcharge.rate());
                case "PER_KM" -> (distanceKm == null ? BigDecimal.ZERO : distanceKm)
                        .multiply(surcharge.rate());
                case "PER_HOUR" -> {
                    int billable = Math.max(0, waitingMinutes
                            - (surcharge.freeMinutes() == null ? 0 : surcharge.freeMinutes()));
                    yield new BigDecimal(billable).divide(new BigDecimal("60"), 6,
                            RoundingMode.HALF_UP).multiply(surcharge.rate());
                }
                case "PER_STOP" -> new BigDecimal(Math.max(0, stops
                        - (surcharge.freeStops() == null ? 0 : surcharge.freeStops())))
                        .multiply(surcharge.rate());
                default -> surcharge.rate();
            };
            amount = amount.setScale(2, RoundingMode.HALF_UP);
            if (surcharge.minAmount() != null && amount.compareTo(surcharge.minAmount()) < 0) {
                amount = ScmTmsSupport.amount(surcharge.minAmount());
            }
            if (surcharge.maxAmount() != null && amount.compareTo(surcharge.maxAmount()) > 0) {
                amount = ScmTmsSupport.amount(surcharge.maxAmount());
            }
            if ("TEMP_CONTROL".equals(surcharge.surchargeType()) && !tempControlled) {
                continue;
            }
            if (amount.signum() == 0) {
                continue;
            }
            surchargeTotal = surchargeTotal.add(amount);
            lines.add(new LineDraft("SURCHARGE_" + surcharge.surchargeType(),
                    "附加费 " + surcharge.surchargeType(), null, null, null, surcharge.rate(),
                    amount, surcharge.surchargeType() + " " + surcharge.calcMethod() + " "
                    + surcharge.rate() + " = " + amount, surcharge.isTaxable()));
        }
        surchargeTotal = ScmTmsSupport.amount(surchargeTotal);
        BigDecimal untaxed = ScmTmsSupport.amount(base.add(minAdjust).add(surchargeTotal));
        BigDecimal tax = untaxed.multiply(rule.taxRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = ScmTmsSupport.amount(untaxed.add(tax));
        lines.add(new LineDraft("TAX", "增值税 " + rule.taxRate().multiply(new BigDecimal("100"))
                .stripTrailingZeros().toPlainString() + "%", null, null, null, rule.taxRate(), tax,
                untaxed + " × " + rule.taxRate() + " = " + tax, false));
        BigDecimal linesSum = lines.stream().map(line -> line.amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rounding = total.subtract(linesSum).setScale(2, RoundingMode.HALF_UP);
        lines.add(new LineDraft("ROUNDING_DIFF", "尾差分配", null, null, null, null, rounding,
                rounding.signum() == 0 ? "无尾差" : "明细合计 " + linesSum + "，总额 " + total,
                false));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("actualWeightKg", weight);
        input.put("volumeM3", volume);
        input.put("volumeWeightKg", volumeWeight);
        input.put("chargeableWeightKg", chargeable);
        input.put("distanceKm", distanceKm);
        input.put("waitingMinutes", waitingMinutes);
        input.put("loadingStops", stops);
        input.put("tempControlled", tempControlled);
        input.put("billDate", billDate == null ? null : billDate.toString());
        Computation computation = new Computation();
        computation.chargeableWeight = chargeable.setScale(4, RoundingMode.HALF_UP);
        computation.base = base;
        computation.minAdjust = minAdjust;
        computation.surcharge = surchargeTotal;
        computation.untaxed = untaxed;
        computation.tax = tax;
        computation.total = total;
        computation.lines = lines;
        computation.inputSnapshot = input;
        return computation;
    }

    private FreightRuleRow matchRule(String tenantId, String direction, String partyId,
                                     String freightMode, LocalDate billDate, String laneId) {
        List<FreightRuleRow> rules = jdbc.query("""
                        SELECT id, tenant_id, rule_code, rule_name, rule_version, direction, party_id, party_name,
                               contract_id, legal_entity_id, lane_id, transport_mode, vehicle_type, goods_category,
                               freight_mode, stair_mode, volume_weight_ratio, min_charge, currency, tax_code,
                               tax_rate, effective_from, effective_to, priority, status, published_at, published_by,
                               replaced_by_rule_id, diff_summary, version, created_at, created_by, updated_at,
                               updated_by FROM scm_freight_rule WHERE tenant_id = ? AND direction = ?
                          AND party_id = ? AND status = 'PUBLISHED' AND effective_from <= ?
                        ORDER BY priority DESC, effective_from DESC
                        """, ScmTmsRepository.RULE_MAPPER, tenantId, direction, partyId,
                Date.valueOf(billDate));
        for (FreightRuleRow rule : rules) {
            if (rule.effectiveTo() != null && !billDate.isBefore(rule.effectiveTo())) {
                continue;
            }
            if (freightMode != null && !freightMode.equals(rule.freightMode())) {
                continue;
            }
            if (laneId != null && rule.laneId() != null && !laneId.equals(rule.laneId())) {
                continue;
            }
            return rule;
        }
        return null;
    }

    private List<FreightRuleRow> publishedRules(String tenantId, FreightRuleRow draft) {
        return jdbc.query("""
                        SELECT id, tenant_id, rule_code, rule_name, rule_version, direction, party_id, party_name,
                               contract_id, legal_entity_id, lane_id, transport_mode, vehicle_type, goods_category,
                               freight_mode, stair_mode, volume_weight_ratio, min_charge, currency, tax_code,
                               tax_rate, effective_from, effective_to, priority, status, published_at, published_by,
                               replaced_by_rule_id, diff_summary, version, created_at, created_by, updated_at,
                               updated_by FROM scm_freight_rule WHERE tenant_id = ? AND direction = ?
                          AND party_id = ? AND freight_mode = ? AND status = 'PUBLISHED'
                          AND COALESCE(lane_id, '') = COALESCE(?, '')
                        """, ScmTmsRepository.RULE_MAPPER, tenantId, draft.direction(),
                draft.partyId(), draft.freightMode(), draft.laneId());
    }

    private Map<String, Object> rateSnapshot(FreightRuleRow rule) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("ruleCode", rule.ruleCode());
        snapshot.put("ruleVersion", rule.ruleVersion());
        snapshot.put("freightMode", rule.freightMode());
        snapshot.put("stairMode", rule.stairMode());
        snapshot.put("volumeWeightRatio", rule.volumeWeightRatio());
        snapshot.put("minCharge", rule.minCharge());
        snapshot.put("taxRate", rule.taxRate());
        snapshot.put("rates", rates(rule.id()));
        snapshot.put("surcharges", surcharges(rule.id()));
        return snapshot;
    }

    private void rebalance(String tenantId, String calcId, int seq, BigDecimal total,
                           BigDecimal taxRate) {
        List<FreightCalcLineRow> lines = jdbc.query("SELECT id, tenant_id, calc_id, seq, line_type, surcharge_id, "
                + "description, quantity, unit, unit_price, rate, amount, formula, is_taxable, "
                + "created_at FROM scm_freight_calc_line"
                        + " WHERE tenant_id = ? AND calc_id = ? ORDER BY seq",
                ScmTmsRepository.CALC_LINE_MAPPER, tenantId, calcId);
        BigDecimal sum = lines.stream().map(FreightCalcLineRow::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal diff = total.subtract(sum).setScale(2, RoundingMode.HALF_UP);
        insertCalcLine(tenantId, calcId, seq, new LineDraft("ROUNDING_DIFF", "尾差分配", null, null,
                null, null, diff, diff.signum() == 0 ? "无尾差" : "调整后尾差 " + diff, false));
    }

    private void refreshReconTotals(String tenantId, String reconId) {
        List<FreightReconLineRow> lines = jdbc.query("SELECT id, tenant_id, recon_id, line_key, calc_id, "
                + "shipment_id, shipment_no, external_waybill_no, ship_date, our_amount, party_amount, diff_amount, "
                + "diff_type, resolution, resolution_note, attachment_refs, resolved_by, resolved_at, created_at, "
                + "updated_at FROM scm_freight_recon_line"
                        + " WHERE tenant_id = ? AND recon_id = ?", ScmTmsRepository.RECON_LINE_MAPPER,
                tenantId, reconId);
        BigDecimal our = BigDecimal.ZERO;
        BigDecimal party = BigDecimal.ZERO;
        BigDecimal variance = BigDecimal.ZERO;
        int matched = 0;
        int diff = 0;
        boolean blocking = false;
        for (FreightReconLineRow line : lines) {
            our = our.add(line.ourAmount());
            party = party.add(line.partyAmount() == null ? BigDecimal.ZERO : line.partyAmount());
            if (line.diffAmount().abs().compareTo(MATCH_TOLERANCE) > 0) {
                diff++;
                variance = variance.add(line.diffAmount().abs());
            } else {
                matched++;
            }
            if (Set.of("OPEN", "HOLD", "ADJUSTED_PARTY").contains(line.resolution())) {
                blocking = true;
            }
        }
        BigDecimal rate = our.signum() == 0 ? BigDecimal.ZERO
                : variance.divide(our, 6, RoundingMode.HALF_UP);
        String status = blocking ? "MATCHING" : "CONFIRMING";
        jdbc.update("""
                UPDATE scm_freight_recon SET line_count = ?, matched_count = ?, diff_count = ?,
                    our_amount = ?, party_amount = ?, variance_amount = ?, variance_rate = ?,
                    status = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND status <> 'CONFIRMED'
                """, lines.size(), matched, diff, ScmTmsSupport.amount(our),
                ScmTmsSupport.amount(party), ScmTmsSupport.amount(variance), rate, status,
                ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId, reconId);
    }

    private void assertDutySeparation(String tenantId, String reconId) {
        List<String> publishers = jdbc.query("""
                        SELECT DISTINCT r.published_by FROM scm_freight_recon_line l
                        JOIN scm_freight_calc c ON c.tenant_id = l.tenant_id AND c.id = l.calc_id
                        JOIN scm_freight_rule r ON r.tenant_id = c.tenant_id AND r.id = c.rule_id
                        WHERE l.tenant_id = ? AND l.recon_id = ? AND r.published_by IS NOT NULL
                        """, (rs, i) -> rs.getString(1), tenantId, reconId);
        if (publishers.contains(ScmTmsSupport.operatorId())) {
            throw ScmTmsSupport.forbidden(ScmTmsSupport.ERR_FREIGHT_FORBIDDEN,
                    "职责分离：规则发布人不得确认同一批次对账");
        }
    }

    private FreightSettlement ensureSettlement(String tenantId, FreightReconRow recon) {
        YearMonth period = YearMonth.from(recon.periodStart());
        List<FreightSettlement> existing = logisticsService.settlements(null, recon.partyId(),
                period.toString());
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        var detail = logisticsService.createSettlement(new FreightSettlementRequest(
                recon.partyId(), period.toString(), "TMS 对账 " + recon.reconNo()));
        return detail.settlement();
    }

    // ---------------------------------------------------------------- 内部读写

    private String shipmentNo(String tenantId, String shipmentId) {
        if (shipmentId == null) {
            return null;
        }
        return jdbc.query("SELECT shipment_no FROM scm_shipment WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, shipmentId).stream().findFirst()
                .orElse(null);
    }

    private TmsOrderRow orderOfShipment(String tenantId, String shipmentId) {
        return jdbc.query("SELECT id, tenant_id, order_no, source_type, source_ref, source_unique_key, external_ref, "
                + "legal_entity_id, region_id, site_id, customer_id, customer_name, contract_id, "
                + "customer_contact_name, customer_contact_phone, origin_site_id, origin_address, origin_city, "
                + "origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id, dest_address, dest_city, "
                + "dest_lat, dest_lng, dest_contact, dest_phone, required_pickup_at, required_delivery_at, "
                + "is_timeout_accepted, is_temp_controlled, temp_min_c, temp_max_c, freight_mode, freight_rule_id, "
                + "carrier_id, carrier_name, lane_id, pod_required, total_quantity, total_weight, total_volume, "
                + "package_count, chargeable_weight, freight_estimate_amount, plan_id, plan_no, shipment_id, "
                + "shipment_no, parent_order_id, status, submitted_at, confirmed_at, confirmed_by, dispatched_at, "
                + "delivered_at, receiver, cancelled_at, cancel_reason, credit_override_by, remark, version, "
                + "created_at, created_by, updated_at, updated_by, deleted_at, "
                + "deleted_by FROM scm_tms_order WHERE tenant_id = ? AND shipment_id = ?"
                        + " AND deleted_at IS NULL ORDER BY created_at LIMIT 1",
                ScmTmsRepository.ORDER_MAPPER, tenantId, shipmentId).stream().findFirst()
                .orElse(null);
    }

    private void insertCalcLine(String tenantId, String calcId, int seq, LineDraft line) {
        jdbc.update("""
                INSERT INTO scm_freight_calc_line (id, tenant_id, calc_id, seq, line_type,
                    description, quantity, unit, unit_price, rate, amount, formula, is_taxable,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ScmSupport.id("fcl"), tenantId, calcId, seq, line.lineType, line.description,
                line.quantity, line.unit, line.unitPrice, line.rate,
                ScmTmsSupport.amount(line.amount), line.formula, line.taxable,
                ScmTmsSupport.now());
    }

    private List<FreightCalcLine> calcLines(String calcId) {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, calc_id, seq, line_type, surcharge_id, description, quantity, unit, "
                + "unit_price, rate, amount, formula, is_taxable, "
                + "created_at FROM scm_freight_calc_line WHERE tenant_id = ? AND calc_id = ?"
                        + " ORDER BY seq", ScmTmsRepository.CALC_LINE_MAPPER, tenantId, calcId)
                .stream().map(line -> new FreightCalcLine(line.id(), line.seq(), line.lineType(),
                        line.description(), line.quantity(), line.unit(), line.unitPrice(),
                        line.rate(), ScmTmsSupport.amount(line.amount()), line.formula(),
                        line.isTaxable())).toList();
    }

    private List<FreightRate> rates(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, rule_id, seq, lower_bound, upper_bound, unit_price, base_charge, "
                + "rate_unit, created_at FROM scm_freight_rate WHERE tenant_id = ? AND rule_id = ?"
                        + " ORDER BY seq", ScmTmsRepository.RATE_MAPPER, tenantId, ruleId).stream()
                .map(row -> new FreightRate(row.id(), row.seq(), row.lowerBound(), row.upperBound(),
                        row.unitPrice(), row.baseCharge(), row.rateUnit())).toList();
    }

    private List<FreightRateRow> rateRows(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, rule_id, seq, lower_bound, upper_bound, unit_price, base_charge, "
                + "rate_unit, created_at FROM scm_freight_rate WHERE tenant_id = ? AND rule_id = ?"
                + " ORDER BY seq", ScmTmsRepository.RATE_MAPPER, tenantId, ruleId);
    }

    private List<FreightSurcharge> surcharges(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, rule_id, seq, surcharge_type, calc_method, rate, free_minutes, "
                + "free_stops, min_amount, max_amount, is_taxable, "
                + "created_at FROM scm_freight_surcharge WHERE tenant_id = ? AND rule_id = ?"
                        + " ORDER BY seq", ScmTmsRepository.SURCHARGE_MAPPER, tenantId, ruleId)
                .stream().map(row -> new FreightSurcharge(row.id(), row.seq(),
                        row.surchargeType(), row.calcMethod(), row.rate(), row.freeMinutes(),
                        row.freeStops(), row.minAmount(), row.maxAmount(), row.isTaxable()))
                .toList();
    }

    private List<FreightSurchargeRow> surchargeRows(String ruleId) {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, rule_id, seq, surcharge_type, calc_method, rate, free_minutes, "
                + "free_stops, min_amount, max_amount, is_taxable, "
                + "created_at FROM scm_freight_surcharge WHERE tenant_id = ? AND rule_id = ?"
                + " ORDER BY seq", ScmTmsRepository.SURCHARGE_MAPPER, tenantId, ruleId);
    }

    private List<FreightCalcLine> draftLines(List<LineDraft> drafts) {
        List<FreightCalcLine> lines = new ArrayList<>();
        int seq = 1;
        for (LineDraft line : drafts) {
            lines.add(new FreightCalcLine(null, seq++, line.lineType, line.description,
                    line.quantity, line.unit, line.unitPrice, line.rate,
                    ScmTmsSupport.amount(line.amount), line.formula, line.taxable));
        }
        return lines;
    }

    private List<FreightReconLine> reconLines(String tenantId, String reconId) {
        return reconLineRows(tenantId, reconId).stream()
                .map(row -> new FreightReconLine(row.id(), row.calcId(), row.shipmentId(),
                        row.shipmentNo(), row.externalWaybillNo(),
                        ScmSupport.dateText(row.shipDate()), ScmTmsSupport.amount(row.ourAmount()),
                        row.partyAmount() == null ? null
                                : ScmTmsSupport.amount(row.partyAmount()),
                        ScmTmsSupport.amount(row.diffAmount()), row.diffType(), row.resolution(),
                        row.resolutionNote(), row.resolvedBy(), ScmSupport.iso(row.resolvedAt())))
                .toList();
    }

    private List<FreightReconLineRow> reconLineRows(String tenantId, String reconId) {
        return jdbc.query("SELECT id, tenant_id, recon_id, line_key, calc_id, shipment_id, shipment_no, "
                + "external_waybill_no, ship_date, our_amount, party_amount, diff_amount, diff_type, resolution, "
                + "resolution_note, attachment_refs, resolved_by, resolved_at, created_at, "
                + "updated_at FROM scm_freight_recon_line WHERE tenant_id = ? AND recon_id = ?"
                        + " ORDER BY line_key", ScmTmsRepository.RECON_LINE_MAPPER, tenantId,
                reconId);
    }

    FreightRuleRow requireRule(String tenantId, String ruleId) {
        String resolved = ScmSupport.requireText(ruleId, "计费规则");
        return jdbc.query("SELECT id, tenant_id, rule_code, rule_name, rule_version, direction, party_id, "
                + "party_name, contract_id, legal_entity_id, lane_id, transport_mode, vehicle_type, goods_category, "
                + "freight_mode, stair_mode, volume_weight_ratio, min_charge, currency, tax_code, tax_rate, "
                + "effective_from, effective_to, priority, status, published_at, published_by, replaced_by_rule_id, "
                + "diff_summary, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_freight_rule WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.RULE_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_FREIGHT_NOT_FOUND,
                        "计费规则不存在：" + ruleId));
    }

    private FreightCalcRow requireCalc(String tenantId, String calcId) {
        String resolved = ScmSupport.requireText(calcId, "计费单");
        return jdbc.query("SELECT id, tenant_id, calc_no, calc_unique_key, direction, order_id, shipment_id, "
                + "dispatch_id, party_id, party_name, contract_id, legal_entity_id, rule_id, rule_version, "
                + "rate_snapshot, input_snapshot, bill_date, actual_weight_kg, volume_m3, chargeable_weight_kg, "
                + "distance_km, base_amount, min_charge_adjust, surcharge_amount, discount_amount, untaxed_amount, "
                + "tax_rate, tax_amount, total_amount, currency, status, calc_source, confirmed_at, confirmed_by, "
                + "void_reason, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_freight_calc WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.CALC_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_FREIGHT_NOT_FOUND,
                        "计费单不存在：" + calcId));
    }

    private FreightReconRow requireRecon(String tenantId, String reconId) {
        String resolved = ScmSupport.requireText(reconId, "对账单");
        return jdbc.query("SELECT id, tenant_id, recon_no, direction, party_id, party_name, legal_entity_id, "
                + "period_start, period_end, currency, line_count, matched_count, diff_count, our_amount, "
                + "party_amount, variance_amount, variance_rate, write_off_amount, status, post_status, ar_ref, "
                + "ap_ref, settlement_id, import_batch_id, confirmed_at, confirmed_by, dispute_reason, version, "
                + "created_at, created_by, updated_at, "
                + "updated_by FROM scm_freight_recon WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.RECON_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_FREIGHT_NOT_FOUND,
                        "对账单不存在：" + reconId));
    }

    private void publishRuleChanged(String tenantId, FreightRuleRow rule, String changeType,
                                    String replacedBy) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ruleId", rule.id());
        payload.put("ruleCode", rule.ruleCode());
        payload.put("ruleVersion", rule.ruleVersion());
        payload.put("changeType", changeType);
        payload.put("direction", rule.direction());
        payload.put("partyId", rule.partyId());
        payload.put("laneId", rule.laneId());
        payload.put("freightMode", rule.freightMode());
        payload.put("effectiveFrom", ScmSupport.dateText(rule.effectiveFrom()));
        payload.put("replacedByRuleId", replacedBy);
        payload.put("publishedBy", rule.publishedBy());
        payload.put("revision", rule.version());
        payload.put("effectiveAt", ScmSupport.iso(rule.publishedAt()));
        eventPublisher.publish(ScmTopics.FREIGHT_RULE_CHANGED, ScmTopics.FREIGHT_RULE_CHANGED,
                payload);
    }

    private void publishCalculated(String tenantId, FreightCalcRow calc) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("calcId", calc.id());
        payload.put("calcNo", calc.calcNo());
        payload.put("direction", calc.direction());
        payload.put("orderId", calc.orderId());
        payload.put("shipmentId", calc.shipmentId());
        payload.put("partyId", calc.partyId());
        payload.put("ruleId", calc.ruleId());
        payload.put("ruleVersion", calc.ruleVersion());
        payload.put("chargeableWeightKg", ScmSupport.qty(calc.chargeableWeightKg()));
        payload.put("distanceKm", calc.distanceKm());
        payload.put("untaxedAmount", ScmTmsSupport.amount(calc.untaxedAmount()));
        payload.put("taxAmount", ScmTmsSupport.amount(calc.taxAmount()));
        payload.put("totalAmount", ScmTmsSupport.amount(calc.totalAmount()));
        payload.put("currency", calc.currency());
        payload.put("billDate", ScmSupport.dateText(calc.billDate()));
        payload.put("revision", calc.version());
        payload.put("effectiveAt", calc.billDate() == null ? null
                : ScmTmsSupport.startOfDay(calc.billDate()).toInstant().toString());
        eventPublisher.publish(ScmTopics.FREIGHT_CALCULATED, ScmTopics.FREIGHT_CALCULATED, payload);
    }

    private FreightCalc toCalc(FreightRuleRow rule, String direction, String orderId,
                               String shipmentId, String dispatchId, String partyId,
                               String contractId, String legalEntityId, LocalDate billDate,
                               BigDecimal weight, BigDecimal volume, BigDecimal distance,
                               Computation computation, String status, boolean persisted) {
        return new FreightCalc(null, null, direction, orderId, shipmentId, dispatchId, partyId,
                rule.partyName(), legalEntityId, rule.id(), rule.ruleVersion(),
                ScmSupport.dateText(billDate), ScmSupport.qty(weight), ScmSupport.qty(volume),
                computation.chargeableWeight, distance, computation.base, computation.minAdjust,
                computation.surcharge, BigDecimal.ZERO, computation.untaxed, rule.taxRate(),
                computation.tax, computation.total, rule.currency(), status, "MANUAL", null, null,
                null, 0, null);
    }

    private FreightCalc toCalc(FreightCalcRow row) {
        return new FreightCalc(row.id(), row.calcNo(), row.direction(), row.orderId(),
                row.shipmentId(), row.dispatchId(), row.partyId(), row.partyName(),
                row.legalEntityId(), row.ruleId(), row.ruleVersion(),
                ScmSupport.dateText(row.billDate()), ScmSupport.qty(row.actualWeightKg()),
                ScmSupport.qty(row.volumeM3()), ScmSupport.qty(row.chargeableWeightKg()),
                row.distanceKm(), ScmTmsSupport.amount(row.baseAmount()),
                ScmTmsSupport.amount(row.minChargeAdjust()),
                ScmTmsSupport.amount(row.surchargeAmount()),
                ScmTmsSupport.amount(row.discountAmount()),
                ScmTmsSupport.amount(row.untaxedAmount()), row.taxRate(),
                ScmTmsSupport.amount(row.taxAmount()), ScmTmsSupport.amount(row.totalAmount()),
                row.currency(), row.status(), row.calcSource(), ScmSupport.iso(row.confirmedAt()),
                row.confirmedBy(), row.voidReason(), row.version(), ScmSupport.iso(row.createdAt()));
    }

    private FreightRule toRule(FreightRuleRow row) {
        return new FreightRule(row.id(), row.ruleCode(), row.ruleName(), row.ruleVersion(),
                row.direction(), row.partyId(), row.partyName(), row.contractId(),
                row.legalEntityId(), row.laneId(), row.transportMode(), row.vehicleType(),
                row.goodsCategory(), row.freightMode(), row.stairMode(),
                ScmSupport.qty(row.volumeWeightRatio()), ScmTmsSupport.amount(row.minCharge()),
                row.currency(), row.taxCode(), row.taxRate(),
                ScmSupport.dateText(row.effectiveFrom()), ScmSupport.dateText(row.effectiveTo()),
                row.priority(), row.status(), ScmSupport.iso(row.publishedAt()), row.publishedBy(),
                row.replacedByRuleId(), row.version(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private FreightRecon toRecon(FreightReconRow row) {
        return new FreightRecon(row.id(), row.reconNo(), row.direction(), row.partyId(),
                row.partyName(), row.legalEntityId(), ScmSupport.dateText(row.periodStart()),
                ScmSupport.dateText(row.periodEnd()), row.currency(), row.lineCount(),
                row.matchedCount(), row.diffCount(), ScmTmsSupport.amount(row.ourAmount()),
                ScmTmsSupport.amount(row.partyAmount()),
                ScmTmsSupport.amount(row.varianceAmount()), row.varianceRate(),
                ScmTmsSupport.amount(row.writeOffAmount()), row.status(), row.postStatus(),
                row.arRef(), row.apRef(), row.settlementId(), ScmSupport.iso(row.confirmedAt()),
                row.confirmedBy(), row.version(), ScmSupport.iso(row.createdAt()));
    }

    private static String defaultRateUnit(String freightMode) {
        return switch (freightMode) {
            case "BY_VOLUME" -> "M3";
            case "BY_KM" -> "KM";
            case "BY_TRIP" -> "TRIP";
            case "BY_VOLUME_WEIGHT" -> "CHARGEABLE_KG";
            default -> "KG";
        };
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, ScmTmsSupport.operatorId(),
                ScmTmsSupport.operatorName(), TenantContext.clientId(), action, "scm_freight",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    /** 试算结果（SCM-V01a 建单回填参考价）。 */
    public record FreightQuote(String ruleId, int ruleVersion, BigDecimal chargeableWeightKg,
                               BigDecimal totalAmount) {
    }

    private record LineDraft(String lineType, String description, BigDecimal quantity,
                             String unit, BigDecimal unitPrice, BigDecimal rate, BigDecimal amount,
                             String formula, boolean taxable) {
    }

    private static final class Computation {
        private BigDecimal chargeableWeight = BigDecimal.ZERO;
        private BigDecimal base = BigDecimal.ZERO;
        private BigDecimal minAdjust = BigDecimal.ZERO;
        private BigDecimal surcharge = BigDecimal.ZERO;
        private BigDecimal untaxed = BigDecimal.ZERO;
        private BigDecimal tax = BigDecimal.ZERO;
        private BigDecimal total = BigDecimal.ZERO;
        private List<LineDraft> lines = List.of();
        private Map<String, Object> inputSnapshot = Map.of();
    }
}
