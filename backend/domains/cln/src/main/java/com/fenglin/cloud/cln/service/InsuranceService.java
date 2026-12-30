package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.ChargeLineRow;
import com.fenglin.cloud.cln.dao.ClnRows.ChargeRow;
import com.fenglin.cloud.cln.dao.ClnRows.SettlementRow;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeLineView;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePreview;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePreviewRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ClaimCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ClaimLineView;
import com.fenglin.cloud.cln.dto.FinDtos.ClaimView;
import com.fenglin.cloud.cln.dto.FinDtos.DrgSimulationView;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogPage;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogRequest;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceCatalogView;
import com.fenglin.cloud.cln.dto.FinDtos.InsuranceMappingRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ReceiptCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ReceiptView;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffPage;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffResolveRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ReconDiffView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementEstimateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementEstimateView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementLineView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPage;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPreviewRequest;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementPreviewView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementSegmentView;
import com.fenglin.cloud.cln.dto.FinDtos.SettlementView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 医保结算（FIN-V01b）：目录映射、本地试算、结算单、撤销冲正、申报、回款对账与 DRG 预演。
 *
 * <p>无医保平台时按可配置的本地规则试算并标记 source=LOCAL_RULE；有平台时金额以平台返回为准。
 * 结算按收费单唯一（撤销后释放 unique 占位），已申报结算禁止撤销，保证申报与结算一致。</p>
 */
@Service
public class InsuranceService {

    private final JdbcTemplate jdbc;
    private final ChargeService chargeService;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final BigDecimal defaultReimburseRatio;

    InsuranceService(JdbcTemplate jdbc, ChargeService chargeService, ClnSequence sequence,
                     DomainEventPublisher eventPublisher,
                     @Value("${fl.fin.medical.default-reimburse-ratio:0.55}")
                     BigDecimal defaultReimburseRatio) {
        this.jdbc = jdbc;
        this.chargeService = chargeService;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.defaultReimburseRatio = defaultReimburseRatio;
    }

    // ---------------------------------------------------------------- 目录

    public InsuranceCatalogPage catalogs(String regionCode, String policyVersion, String itemCode,
                                         String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (regionCode != null && !regionCode.isBlank()) {
            where.append(" AND region_code = ?");
            args.add(regionCode.trim());
        }
        if (policyVersion != null && !policyVersion.isBlank()) {
            where.append(" AND policy_version = ?");
            args.add(policyVersion.trim());
        }
        if (itemCode != null && !itemCode.isBlank()) {
            where.append(" AND item_code = ?");
            args.add(itemCode.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_insurance_catalog" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<InsuranceCatalogView> items = jdbc.query("SELECT id, tenant_id, region_code, policy_version, "
                + "catalog_type, insurance_code, item_code, reimburse_grade, self_pay_ratio, limit_amount, "
                + "effective_from, effective_to, status, created_at FROM fin_med_insurance_catalog" + where
                        + " ORDER BY region_code, policy_version, insurance_code LIMIT ? OFFSET ?",
                this::mapCatalog, pageArgs.toArray()).stream().map(this::toCatalogView).toList();
        int totalValue = total == null ? 0 : total;
        return new InsuranceCatalogPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 创建目录，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 目录
     */
    @Transactional
    public InsuranceCatalogView createCatalog(InsuranceCatalogRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String region = ClnSupport.requireText(request.regionCode(), "参保地");
        String policyVersion = ClnSupport.requireText(request.policyVersion(), "政策版本");
        String catalogType = ClnSupport.enumValue(request.catalogType(),
                Set.of("DRUG", "TREATMENT", "MATERIAL"), "目录类型", null);
        String insuranceCode = ClnSupport.requireText(request.insuranceCode(), "医保编码");
        String grade = ClnSupport.enumValue(request.reimburseGrade(), ClnSupport.INSURANCE_GRADES,
                "报销等级", null);
        BigDecimal selfPayRatio = ClnSupport.nonNegative(request.selfPayRatio(), "自付比例")
                .setScale(6, RoundingMode.HALF_UP);
        if (selfPayRatio.compareTo(BigDecimal.ONE) > 0) {
            throw ClnErrors.settlementParamInvalid("自付比例取值范围为 0-1");
        }
        LocalDate effectiveFrom = ClnSupport.date(request.effectiveFrom(), "生效日期",
                ClnSupport.today());
        String catalogId = ClnSupport.id("mcat");
        try {
            jdbc.update("""
                    INSERT INTO fin_med_insurance_catalog (id, tenant_id, region_code, policy_version,
                        catalog_type, insurance_code, item_code, reimburse_grade, self_pay_ratio,
                        limit_amount, effective_from, effective_to, status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                    """, catalogId, tenantId, region, policyVersion, catalogType, insuranceCode,
                    ClnSupport.trimToNull(request.itemCode()), grade, selfPayRatio,
                    request.limitAmount(), Date.valueOf(effectiveFrom),
                    request.effectiveTo() == null ? null
                            : Date.valueOf(ClnSupport.date(request.effectiveTo(),
                            "失效日期", null)), ClnSupport.now());
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL240214", "同一参保地/政策版本下医保编码已存在",
                    HttpStatus.CONFLICT);
        }
        return toCatalogView(mapCatalogById(tenantId, catalogId));
    }

    /**
     * 映射项目，入参依次为项目、请求体。
     *
     * @param itemId 项目
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public InsuranceCatalogView mapItem(String itemId, InsuranceMappingRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeService.ItemRow item = chargeService.requireItem(tenantId, itemId);
        String region = ClnSupport.requireText(request.regionCode(), "参保地");
        String policyVersion = ClnSupport.requireText(request.policyVersion(), "政策版本");
        String insuranceCode = ClnSupport.requireText(request.insuranceCode(), "医保编码");
        String grade = ClnSupport.enumValue(request.grade(), ClnSupport.INSURANCE_GRADES,
                "报销等级", null);
        String catalogType = "DRUG".equals(item.category()) ? "DRUG"
                : "MATERIAL".equals(item.category()) ? "MATERIAL" : "TREATMENT";
        List<String> existing = jdbc.queryForList("""
                SELECT id FROM fin_med_insurance_catalog
                WHERE tenant_id = ? AND region_code = ? AND policy_version = ? AND catalog_type = ?
                  AND insurance_code = ?
                """, String.class, tenantId, region, policyVersion, catalogType, insuranceCode);
        if (!existing.isEmpty()) {
            jdbc.update("""
                    UPDATE fin_med_insurance_catalog SET item_code = ?, reimburse_grade = ?,
                        self_pay_ratio = ?, status = 'ACTIVE'
                    WHERE tenant_id = ? AND id = ?
                    """, item.code(), grade, defaultSelfPayRatio(grade), tenantId, existing.get(0));
            return toCatalogView(mapCatalogById(tenantId, existing.get(0)));
        }
        InsuranceCatalogRequest create = new InsuranceCatalogRequest(region, policyVersion,
                catalogType, insuranceCode, item.code(), grade, defaultSelfPayRatio(grade), null,
                ClnSupport.today().toString(), null, "ACTIVE");
        return createCatalog(create);
    }

    // ---------------------------------------------------------------- 试算

    /**
     * 处理相关数据，入参依次为chargeId 入参、请求体。
     *
     * @param chargeId chargeId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public ChargePreview previewCharge(String chargeId, ChargePreviewRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = chargeService.require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240411");
        String region = ClnSupport.requireText(request == null ? null : request.regionCode(),
                "参保地");
        Calc calc = calculate(tenantId, charge, region,
                request == null ? null : request.policyVersion());
        List<ChargeLineView> lines = calc.lines.stream()
                .map(line -> chargeService.toLineView(line.line)).toList();
        return new ChargePreview(chargeId, calc.total, calc.fund, calc.selfPay,
                BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), BigDecimal.ZERO.setScale(4,
                RoundingMode.HALF_UP), lines);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public SettlementPreviewView previewSettlement(SettlementPreviewRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = requireCharge(tenantId, request == null ? null : request.chargeId(),
                request == null ? null : request.visitId());
        String region = ClnSupport.requireText(request.regionCode(), "参保地");
        Calc calc = calculate(tenantId, charge, region, request.policyVersion());
        List<SettlementLineView> lines = calc.lines.stream().map(line -> new SettlementLineView(
                line.line.id(), line.insuranceCode, line.grade, line.amount, line.fund,
                line.selfPay, line.selfFund, line.rejectReason)).toList();
        return new SettlementPreviewView(true, calc.total, calc.fund, BigDecimal.ZERO.setScale(4),
                calc.selfPay, calc.selfFund, calc.deductible, calc.ratio, "LOCAL_RULE", lines);
    }

    /**
     * 医保预结算测算：按现行政策参数（目录报销等级、自付比例、默认报销比例）输出分段金额、
     * 报销比例、自付与自费；只读测算，不落结算单。
     */
    public SettlementEstimateView estimate(SettlementEstimateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = requireCharge(tenantId, request == null ? null : request.chargeId(),
                request == null ? null : request.visitId());
        ClnSupport.assertCampus(charge.campusId(), "FL240411");
        String region = ClnSupport.requireText(request == null ? null : request.regionCode(), "参保地");
        String policyVersion = ClnSupport.defaultIfBlank(
                ClnSupport.trimToNull(request.policyVersion()), latestPolicyVersion(tenantId, region));
        Calc calc = calculate(tenantId, charge, region, policyVersion);
        if (calc.lines.isEmpty()) {
            throw ClnErrors.catalogNotMatched("收费单无有效计费明细，无法测算");
        }
        Map<String, SegmentAccumulator> byGrade = new LinkedHashMap<>();
        for (CalcLine line : calc.lines) {
            byGrade.computeIfAbsent(line.grade, grade -> new SegmentAccumulator()).add(line);
        }
        List<SettlementSegmentView> segments = new ArrayList<>();
        BigDecimal policyAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        for (Map.Entry<String, SegmentAccumulator> entry : byGrade.entrySet()) {
            SegmentAccumulator accumulator = entry.getValue();
            policyAmount = policyAmount.add(accumulator.policyAmount);
            segments.add(new SettlementSegmentView(entry.getKey(), gradeLabel(entry.getKey()),
                    accumulator.lineCount, accumulator.amount, accumulator.policyAmount,
                    accumulator.fund, accumulator.selfPay, accumulator.selfFund,
                    ratio(accumulator.fund, accumulator.policyAmount)));
        }
        List<SettlementLineView> lines = calc.lines.stream().map(line -> new SettlementLineView(
                line.line.id(), line.insuranceCode, line.grade, line.amount, line.fund,
                line.selfPay, line.selfFund, line.rejectReason)).toList();
        BigDecimal totalRatio = ratio(calc.fund, policyAmount);
        return new SettlementEstimateView(true, charge.id(), charge.visitId(), region,
                policyVersion, calc.total, policyAmount, calc.selfFund, calc.deductible, calc.fund,
                BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), calc.selfPay, calc.selfFund,
                totalRatio, "LOCAL_RULE", segments, lines);
    }

    // ---------------------------------------------------------------- 结算单

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SettlementView createSettlement(SettlementCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String chargeId = ClnSupport.requireText(request == null ? null : request.chargeId(),
                "收费单");
        String region = ClnSupport.requireText(request.regionCode(), "参保地");
        ChargeRow charge = chargeService.require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240411");
        List<String> active = jdbc.queryForList("""
                SELECT id FROM fin_med_settlement
                WHERE tenant_id = ? AND charge_id = ? AND active_token IS NOT NULL
                """, String.class, tenantId, chargeId);
        if (!active.isEmpty()) {
            throw ClnErrors.settlementDuplicate();
        }
        String policyVersion = ClnSupport.defaultIfBlank(
                ClnSupport.trimToNull(request.policyVersion()), latestPolicyVersion(tenantId, region));
        Calc calc = calculate(tenantId, charge, region, policyVersion);
        if (calc.lines.isEmpty()) {
            throw ClnErrors.catalogNotMatched("收费单无有效计费明细，无法结算");
        }
        String settlementId = ClnSupport.id("stl");
        String settlementNo = sequence.next("settlement", "STL");
        Timestamp now = ClnSupport.now();
        String insuranceType = jdbc.queryForObject("""
                SELECT insurance_type FROM cln_patient WHERE tenant_id = ? AND id = ?
                """, String.class, tenantId, charge.patientId());
        jdbc.update("""
                INSERT INTO fin_med_settlement (id, tenant_id, settlement_no, visit_id, charge_id,
                    patient_id, region_code, policy_version, insurance_type, total_amount,
                    fund_amount, account_amount, self_pay_amount, self_fund_amount,
                    deductible_amount, reimburse_ratio, platform_serial, status, active_token,
                    settled_at, void_reason, revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, NULL,
                    'DRAFT', 'Y', NULL, NULL, 0, ?, ?)
                """, settlementId, tenantId, settlementNo, ClnSupport.trimToNull(request.visitId()),
                chargeId, charge.patientId(), region, policyVersion, insuranceType, calc.total,
                calc.fund, calc.selfPay, calc.selfFund, calc.deductible, calc.ratio, now, now);
        for (CalcLine line : calc.lines) {
            jdbc.update("""
                    INSERT INTO fin_med_settlement_line (id, tenant_id, settlement_id,
                        charge_line_id, insurance_code, grade, amount, fund_amount, self_pay_amount,
                        self_fund_amount, reject_reason)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ClnSupport.id("stl"), tenantId, settlementId, line.line.id(),
                    line.insuranceCode, line.grade, line.amount, line.fund, line.selfPay,
                    line.selfFund, line.rejectReason);
        }
        return toView(require(tenantId, settlementId));
    }

    /**
     * 确认相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public SettlementView confirm(String settlementId) {
        String tenantId = ClnSupport.requireTenant();
        SettlementRow settlement = require(tenantId, settlementId);
        if ("CONFIRMED".equals(settlement.status()) || "CLAIMED".equals(settlement.status())) {
            return toView(settlement);
        }
        if (!List.of("DRAFT", "FAILED").contains(settlement.status())) {
            throw ClnErrors.settlementTransition("结算单状态 " + settlement.status() + " 不允许确认");
        }
        Integer catalogs = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_med_insurance_catalog
                WHERE tenant_id = ? AND region_code = ? AND status = 'ACTIVE'
                """, Integer.class, tenantId, settlement.regionCode());
        if (catalogs == null || catalogs == 0) {
            throw ClnErrors.policyMissing();
        }
        Timestamp now = ClnSupport.now();
        String platformSerial = "SIM" + settlement.settlementNo();
        int updated = jdbc.update("""
                UPDATE fin_med_settlement SET status = 'CONFIRMED', settled_at = ?,
                    platform_serial = ?, revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND revision = ?
                """, now, platformSerial, now, tenantId, settlementId, settlement.revision());
        if (updated == 0) {
            throw ClnErrors.settlementVersionConflict();
        }
        jdbc.update("""
                UPDATE fin_med_charge SET insurance_amount = ?, self_pay_amount = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, settlement.fundAmount().add(settlement.accountAmount()),
                settlement.totalAmount().subtract(settlement.fundAmount())
                        .subtract(settlement.accountAmount()),
                now, tenantId, settlement.chargeId());
        Map<String, Object> confirmedPayload = new LinkedHashMap<>();
        confirmedPayload.put("settlementId", settlementId);
        confirmedPayload.put("settlementNo", settlement.settlementNo());
        confirmedPayload.put("chargeId", settlement.chargeId());
        confirmedPayload.put("patientId", settlement.patientId());
        confirmedPayload.put("fundAmount", settlement.fundAmount().toPlainString());
        confirmedPayload.put("accountAmount", settlement.accountAmount().toPlainString());
        confirmedPayload.put("selfPayAmount", settlement.selfPayAmount().toPlainString());
        confirmedPayload.put("totalAmount", settlement.totalAmount().toPlainString());
        confirmedPayload.put("platformSerial", platformSerial);
        confirmedPayload.put("revision", settlement.revision() + 1);
        confirmedPayload.put("effectiveAt", now.toInstant().toString());
        publish(ClnTopics.MED_SETTLEMENT_CONFIRMED, confirmedPayload);
        return toView(require(tenantId, settlementId));
    }

    /** 结算撤销（冲正）：置 VOIDED 并释放唯一占位，允许重新结算；已申报/已对账禁止撤销。 */
    @Transactional
    public SettlementView voidSettlement(String settlementId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        SettlementRow settlement = require(tenantId, settlementId);
        String resolved = ClnSupport.requireText(reason, "撤销原因");
        if ("CLAIMED".equals(settlement.status())) {
            throw ClnErrors.claimedCannotVoid();
        }
        if ("RECONCILED".equals(settlement.status())) {
            throw ClnErrors.settlementTransition("已对账结算不可撤销，请走差异处理");
        }
        if ("VOIDED".equals(settlement.status())) {
            return toView(settlement);
        }
        if (!List.of("DRAFT", "FAILED", "CONFIRMED").contains(settlement.status())) {
            throw ClnErrors.settlementTransition("结算单状态 " + settlement.status() + " 不允许撤销");
        }
        Timestamp now = ClnSupport.now();
        int updated = jdbc.update("""
                UPDATE fin_med_settlement SET status = 'VOIDED', active_token = NULL,
                    void_reason = ?, revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND revision = ?
                """, resolved, now, tenantId, settlementId, settlement.revision());
        if (updated == 0) {
            throw ClnErrors.settlementVersionConflict();
        }
        jdbc.update("""
                UPDATE fin_med_charge SET insurance_amount = 0, self_pay_amount = total_amount,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, settlement.chargeId());
        publish(ClnTopics.MED_SETTLEMENT_VOIDED, Map.of(
                "settlementId", settlementId, "settlementNo", settlement.settlementNo(),
                "chargeId", settlement.chargeId(), "reason", resolved,
                "revision", settlement.revision() + 1, "effectiveAt", now.toInstant().toString()));
        return toView(require(tenantId, settlementId));
    }

    public SettlementPage settlements(String patientId, String visitId, String status, String page,
                                      String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (patientId != null && !patientId.isBlank()) {
            where.append(" AND patient_id = ?");
            args.add(patientId.trim());
        }
        if (visitId != null && !visitId.isBlank()) {
            where.append(" AND visit_id = ?");
            args.add(visitId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_settlement" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<SettlementView> items = jdbc.query("SELECT id, tenant_id, settlement_no, visit_id, charge_id, "
                + "patient_id, region_code, policy_version, insurance_type, total_amount, fund_amount, "
                + "account_amount, self_pay_amount, self_fund_amount, deductible_amount, reimburse_ratio, "
                + "platform_serial, status, active_token, settled_at, void_reason, revision, created_at, "
                + "updated_at FROM fin_med_settlement" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?", ClnRows::settlement,
                pageArgs.toArray()).stream().map(this::toView).toList();
        int totalValue = total == null ? 0 : total;
        return new SettlementPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    public SettlementView settlement(String settlementId) {
        String tenantId = ClnSupport.requireTenant();
        return toView(require(tenantId, settlementId));
    }

    // ---------------------------------------------------------------- 申报

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ClaimView createClaim(ClaimCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        LocalDate periodStart = ClnSupport.date(request == null ? null : request.periodStart(),
                "periodStart", null);
        LocalDate periodEnd = ClnSupport.date(request == null ? null : request.periodEnd(),
                "periodEnd", null);
        String region = ClnSupport.requireText(request == null ? null : request.regionCode(), "参保地");
        if (periodStart == null || periodEnd == null) {
            throw ClnErrors.settlementParamInvalid("申报周期不能为空");
        }
        if (periodEnd.isBefore(periodStart)) {
            throw ClnErrors.settlementParamInvalid("申报周期结束日期不能早于开始日期");
        }
        List<Map<String, Object>> settlements = new ArrayList<>();
        if (request.settlementIds() != null && !request.settlementIds().isEmpty()) {
            for (String settlementId : request.settlementIds()) {
                SettlementRow settlement = require(tenantId, settlementId);
                if (!"CONFIRMED".equals(settlement.status())) {
                    throw ClnErrors.settlementAlreadyClaimed();
                }
                settlements.add(Map.of("id", settlement.id(), "amount", settlement.totalAmount(),
                        "fund", settlement.fundAmount()));
            }
        } else {
            settlements.addAll(jdbc.query("""
                    SELECT id, total_amount, fund_amount FROM fin_med_settlement
                    WHERE tenant_id = ? AND region_code = ? AND status = 'CONFIRMED'
                      AND CAST(settled_at AS DATE) BETWEEN ? AND ?
                    ORDER BY settled_at
                    """, (rs, i) -> Map.<String, Object>of("id", rs.getString("id"),
                    "amount", rs.getBigDecimal("total_amount"),
                    "fund", rs.getBigDecimal("fund_amount")),
                    tenantId, region, Date.valueOf(periodStart),
                    Date.valueOf(periodEnd)));
        }
        if (settlements.isEmpty()) {
            throw ClnErrors.claimAmountMismatch("申报周期内无可申报的已确认结算单");
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal fund = BigDecimal.ZERO;
        for (Map<String, Object> settlement : settlements) {
            total = total.add((BigDecimal) settlement.get("amount"));
            fund = fund.add((BigDecimal) settlement.get("fund"));
        }
        String claimId = ClnSupport.id("clm");
        String claimNo = sequence.next("claim", "CLM");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_claim (id, tenant_id, claim_no, period_start, period_end,
                    region_code, settlement_count, total_amount, fund_amount, status,
                    platform_batch_no, submitted_at, accepted_at, reject_reason, idempotency_key,
                    revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, NULL, NULL, NULL, 0, ?, ?)
                """, claimId, tenantId, claimNo, Date.valueOf(periodStart),
                Date.valueOf(periodEnd), region, settlements.size(), total, fund, now, now);
        for (Map<String, Object> settlement : settlements) {
            jdbc.update("""
                    INSERT INTO fin_med_claim_line (id, tenant_id, claim_id, settlement_id, amount,
                        fund_amount, status)
                    VALUES (?, ?, ?, ?, ?, ?, 'INCLUDED')
                    """, ClnSupport.id("cll"), tenantId, claimId, settlement.get("id"),
                    settlement.get("amount"), settlement.get("fund"));
        }
        return claimView(tenantId, claimId);
    }

    /**
     * 提交相关数据，入参依次为claimId 入参。
     *
     * @param claimId claimId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ClaimView submitClaim(String claimId) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> claim = requireClaim(tenantId, claimId);
        String status = String.valueOf(claim.get("status"));
        if ("SUBMITTED".equals(status) || "RECONCILED".equals(status)) {
            return claimView(tenantId, claimId);
        }
        if (!"DRAFT".equals(status)) {
            throw ClnErrors.claimTransition("批次状态 " + status + " 不允许提交");
        }
        List<String> settlementIds = jdbc.queryForList("""
                SELECT settlement_id FROM fin_med_claim_line WHERE tenant_id = ? AND claim_id = ?
                """, String.class, tenantId, claimId);
        BigDecimal linesSum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(fund_amount),0) FROM fin_med_claim_line
                WHERE tenant_id = ? AND claim_id = ?
                """, BigDecimal.class, tenantId, claimId);
        BigDecimal claimFund = (BigDecimal) claim.get("fund_amount");
        if (linesSum == null || linesSum.compareTo(claimFund) != 0) {
            throw ClnErrors.claimAmountMismatch("申报明细合计与批次金额不一致");
        }
        for (String settlementId : settlementIds) {
            int updated = jdbc.update("""
                    UPDATE fin_med_settlement SET status = 'CLAIMED', revision = revision + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'CONFIRMED'
                    """, ClnSupport.now(), tenantId, settlementId);
            if (updated == 0) {
                throw ClnErrors.settlementAlreadyClaimed();
            }
        }
        Timestamp now = ClnSupport.now();
        String batchNo = "BATCH" + claim.get("claim_no");
        int updated = jdbc.update("""
                UPDATE fin_med_claim SET status = 'SUBMITTED', platform_batch_no = ?,
                    submitted_at = ?, revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, batchNo, now, now, tenantId, claimId);
        if (updated == 0) {
            throw ClnErrors.settlementVersionConflict();
        }
        jdbc.update("""
                UPDATE fin_med_claim_line SET status = 'SUBMITTED'
                WHERE tenant_id = ? AND claim_id = ?
                """, tenantId, claimId);
        Map<String, Object> submittedPayload = new LinkedHashMap<>();
        submittedPayload.put("claimId", claimId);
        submittedPayload.put("claimNo", claim.get("claim_no"));
        submittedPayload.put("settlementCount", settlementIds.size());
        submittedPayload.put("fundAmount", claimFund.toPlainString());
        submittedPayload.put("platformBatchNo", batchNo);
        submittedPayload.put("submittedAt", now.toInstant().toString());
        submittedPayload.put("revision", 1);
        submittedPayload.put("effectiveAt", now.toInstant().toString());
        publish(ClnTopics.MED_CLAIM_SUBMITTED, submittedPayload);
        return claimView(tenantId, claimId);
    }

    /**
     * 处理相关数据，入参依次为claimId 入参。
     *
     * @param claimId claimId 入参
     *
     * @return 相关数据
     */
    public ClaimView claim(String claimId) {
        return claimView(ClnSupport.requireTenant(), claimId);
    }

    /**
     * 处理相关数据，入参依次为状态、页码、每页条数。
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Map<String, Object> claims(String status, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_claim" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<String> ids = jdbc.queryForList("SELECT id FROM fin_med_claim" + where
                + " ORDER BY created_at DESC LIMIT ? OFFSET ?", String.class, pageArgs.toArray());
        List<ClaimView> items = ids.stream().map(id -> claimView(tenantId, id)).toList();
        int totalValue = total == null ? 0 : total;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", totalValue);
        result.put("page", currentPage);
        result.put("size", pageSize);
        result.put("pages", pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
        return result;
    }

    // ---------------------------------------------------------------- 回款与对账

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReceiptView createReceipt(ReceiptCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String claimId = ClnSupport.requireText(request == null ? null : request.claimId(), "申报批次");
        Map<String, Object> claim = requireClaim(tenantId, claimId);
        BigDecimal amount = ClnSupport.nonNegative(request.amount(), "回款金额");
        if (amount.signum() <= 0) {
            throw ClnErrors.settlementParamInvalid("回款金额必须大于 0");
        }
        LocalDate receivedDate = ClnSupport.date(request.receivedDate(), "回款日期", ClnSupport.today());
        BigDecimal claimFund = (BigDecimal) claim.get("fund_amount");
        BigDecimal unallocated = amount.subtract(claimFund).max(BigDecimal.ZERO);
        String receiptId = ClnSupport.id("rcp");
        String receiptNo = sequence.next("receipt", "RCP");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_receipt (id, tenant_id, receipt_no, claim_id, amount,
                    received_date, bank_reference, unallocated_amount, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RECEIVED', ?)
                """, receiptId, tenantId, receiptNo, claimId, amount,
                Date.valueOf(receivedDate), ClnSupport.trimToNull(request.bankReference()),
                unallocated, now);
        boolean fullyPaid = amount.compareTo(claimFund) >= 0;
        if (fullyPaid) {
            jdbc.update("""
                    UPDATE fin_med_claim SET status = 'RECONCILED', accepted_at = ?,
                        revision = revision + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, now, tenantId, claimId);
            jdbc.update("""
                    UPDATE fin_med_settlement SET status = 'RECONCILED', revision = revision + 1,
                        updated_at = ?
                    WHERE tenant_id = ? AND id IN (SELECT settlement_id FROM fin_med_claim_line
                        WHERE tenant_id = ? AND claim_id = ?)
                    """, now, tenantId, tenantId, claimId);
            jdbc.update("""
                    UPDATE fin_med_claim_line SET status = 'RECONCILED'
                    WHERE tenant_id = ? AND claim_id = ?
                    """, tenantId, claimId);
            publish(ClnTopics.MED_CLAIM_RECONCILED, Map.of(
                    "claimId", claimId, "claimNo", claim.get("claim_no"),
                    "receiptId", receiptId, "receivedAmount", amount.toPlainString(),
                    "diffAmount", amount.subtract(claimFund).toPlainString(),
                    "revision", 1));
        } else {
            BigDecimal shortfall = claimFund.subtract(amount);
            jdbc.update("""
                    INSERT INTO fin_med_recon_diff (id, tenant_id, claim_id, settlement_id, diff_type,
                        diff_amount, reason, status, resolved_by, resolved_at, voucher_ref, created_at)
                    VALUES (?, ?, ?, NULL, 'SHORT_PAY', ?, '医保回款少于申报金额', 'OPEN', NULL, NULL,
                        NULL, ?)
                    """, ClnSupport.id("rdf"), tenantId, claimId, shortfall, now);
        }
        return new ReceiptView(receiptId, receiptNo, claimId, amount, receivedDate.toString(),
                unallocated, "RECEIVED");
    }

    /**
     * 处理相关数据，入参依次为claimId 入参、状态、页码、每页条数。
     *
     * @param claimId claimId 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public ReconDiffPage reconDiffs(String claimId, String status, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (claimId != null && !claimId.isBlank()) {
            where.append(" AND claim_id = ?");
            args.add(claimId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_recon_diff" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ReconDiffView> items = jdbc.query("SELECT id, tenant_id, claim_id, settlement_id, diff_type, "
                + "diff_amount, reason, status, resolved_by, resolved_at, voucher_ref, "
                + "created_at FROM fin_med_recon_diff" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?", this::mapDiff,
                pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new ReconDiffPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 解析相关数据，入参依次为diffId 入参、请求体。
     *
     * @param diffId diffId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReconDiffView resolveDiff(String diffId, ReconDiffResolveRequest request) {
        String tenantId = ClnSupport.requireTenant();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, claim_id, settlement_id, diff_type, diff_amount, reason, status, resolved_by,
                       resolved_at, voucher_ref, created_at FROM fin_med_recon_diff WHERE tenant_id = ? AND id = ?
                """, tenantId, diffId);
        if (rows.isEmpty()) {
            throw ClnErrors.settlementNotFound();
        }
        Map<String, Object> row = rows.get(0);
        if (!"OPEN".equals(String.valueOf(row.get("status")))) {
            return mapDiffRow(row);
        }
        String resolution = ClnSupport.enumValue(request == null ? null : request.resolution(),
                Set.of("RESOLVED", "WRITTEN_OFF"), "处理方式", null);
        String reason = ClnSupport.requireText(request == null ? null : request.reason(), "处理说明");
        String voucherRef = ClnSupport.trimToNull(request.voucherRef());
        if ("WRITTEN_OFF".equals(resolution) && voucherRef == null) {
            throw ClnErrors.settlementParamInvalid("核销差异必须登记凭据号");
        }
        jdbc.update("""
                UPDATE fin_med_recon_diff SET status = ?, reason = ?, resolved_by = ?, resolved_at = ?,
                    voucher_ref = ? WHERE tenant_id = ? AND id = ?
                """, resolution, reason, ClnSupport.operatorId(), ClnSupport.now(), voucherRef,
                tenantId, diffId);
        return mapDiffRow(jdbc.queryForList("""
                SELECT id, tenant_id, claim_id, settlement_id, diff_type, diff_amount, reason, status, resolved_by,
                       resolved_at, voucher_ref, created_at FROM fin_med_recon_diff WHERE tenant_id = ? AND id = ?
                """, tenantId, diffId).get(0));
    }

    // ---------------------------------------------------------------- DRG

    /**
     * 处理相关数据，入参依次为visitId 入参、编码。
     *
     * @param visitId visitId 入参
     *
     * @param regionCode 编码
     *
     * @return 相关数据
     */
    public DrgSimulationView drgSimulate(String visitId, String regionCode) {
        String tenantId = ClnSupport.requireTenant();
        BigDecimal feeForService = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount),0) FROM fin_med_charge
                WHERE tenant_id = ? AND visit_id = ? AND status <> 'CANCELLED'
                """, BigDecimal.class, tenantId, visitId);
        BigDecimal total = feeForService == null ? BigDecimal.ZERO : feeForService;
        List<Map<String, Object>> groups = jdbc.queryForList("""
                SELECT drg_code, drg_name, weight, rate FROM fin_med_drg_group
                WHERE tenant_id = ? AND region_code = ?
                  AND (effective_to IS NULL OR effective_to >= ?)
                ORDER BY effective_from DESC
                """, tenantId, ClnSupport.defaultIfBlank(regionCode, "110100"),
                Date.valueOf(ClnSupport.today()));
        if (groups.isEmpty()) {
            return new DrgSimulationView(visitId, false, null, null, null, null, total,
                    null, "NOT_AVAILABLE");
        }
        Map<String, Object> group = groups.get(0);
        BigDecimal weight = (BigDecimal) group.get("weight");
        BigDecimal rate = (BigDecimal) group.get("rate");
        BigDecimal estimated = weight.multiply(rate).setScale(4, RoundingMode.HALF_UP);
        return new DrgSimulationView(visitId, true, String.valueOf(group.get("drg_code")),
                String.valueOf(group.get("drg_name")), weight, estimated, total,
                estimated.subtract(total), "LOCAL_RULE");
    }

    // ---------------------------------------------------------------- 私有

    private Calc calculate(String tenantId, ChargeRow charge, String region, String policyVersion) {
        List<ChargeLineRow> lines = chargeService.lines(tenantId, charge.id());
        String resolvedPolicy = ClnSupport.defaultIfBlank(
                ClnSupport.trimToNull(policyVersion), latestPolicyVersion(tenantId, region));
        Calc calc = new Calc();
        calc.ratio = defaultReimburseRatio.setScale(6, RoundingMode.HALF_UP);
        for (ChargeLineRow line : lines) {
            if ("VOID".equals(line.status()) || "REFUNDED".equals(line.status())) {
                continue;
            }
            Map<String, Object> catalog = findCatalog(tenantId, region, resolvedPolicy,
                    line.itemCode());
            String grade = catalog == null
                    ? ClnSupport.defaultIfBlank(line.insuranceCategory(), "SELF")
                    : String.valueOf(catalog.get("reimburse_grade"));
            BigDecimal selfPayRatio = catalog == null
                    ? defaultSelfPayRatio(grade)
                    : ((BigDecimal) catalog.get("self_pay_ratio")).setScale(6,
                    RoundingMode.HALF_UP);
            BigDecimal amount = line.amount();
            BigDecimal policyAmount;
            BigDecimal fund;
            BigDecimal selfPay;
            BigDecimal selfFund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            String rejectReason = null;
            switch (grade) {
                case "A" -> {
                    policyAmount = amount;
                    fund = policyAmount.multiply(calc.ratio).setScale(4, RoundingMode.HALF_UP);
                    selfPay = amount.subtract(fund);
                }
                case "B", "C" -> {
                    policyAmount = amount.multiply(BigDecimal.ONE.subtract(selfPayRatio))
                            .setScale(4, RoundingMode.HALF_UP);
                    if ("C".equals(grade)) {
                        policyAmount = policyAmount.multiply(new BigDecimal("0.5"))
                                .setScale(4, RoundingMode.HALF_UP);
                    }
                    fund = policyAmount.multiply(calc.ratio).setScale(4, RoundingMode.HALF_UP);
                    selfPay = amount.subtract(fund);
                }
                default -> {
                    policyAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                    fund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                    selfPay = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                    selfFund = amount;
                    rejectReason = catalog == null ? "未匹配医保目录，按自费处理" : null;
                }
            }
            calc.total = calc.total.add(amount);
            calc.fund = calc.fund.add(fund);
            calc.selfPay = calc.selfPay.add(selfPay);
            calc.selfFund = calc.selfFund.add(selfFund);
            calc.lines.add(new CalcLine(line, catalog == null ? null
                    : String.valueOf(catalog.get("insurance_code")), grade, amount, policyAmount,
                    fund, selfPay, selfFund, rejectReason));
        }
        return calc;
    }

    private Map<String, Object> findCatalog(String tenantId, String region, String policyVersion,
                                            String itemCode) {
        if (itemCode == null) {
            return null;
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, region_code, policy_version, catalog_type, insurance_code, item_code,
                       reimburse_grade, self_pay_ratio, limit_amount, effective_from, effective_to, status,
                       created_at FROM fin_med_insurance_catalog
                WHERE tenant_id = ? AND region_code = ? AND item_code = ? AND status = 'ACTIVE'
                  AND (policy_version = ? OR ? IS NULL)
                ORDER BY effective_from DESC
                """, tenantId, region, itemCode, policyVersion, policyVersion);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String latestPolicyVersion(String tenantId, String region) {
        List<String> versions = jdbc.queryForList("""
                SELECT policy_version FROM fin_med_insurance_catalog
                WHERE tenant_id = ? AND region_code = ? AND status = 'ACTIVE'
                ORDER BY effective_from DESC
                """, String.class, tenantId, region);
        return versions.isEmpty() ? null : versions.get(0);
    }

    private BigDecimal defaultSelfPayRatio(String grade) {
        return switch (grade) {
            case "B" -> new BigDecimal("0.100000");
            case "C" -> new BigDecimal("0.500000");
            case "SELF" -> BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
            default -> BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        };
    }

    private SettlementRow require(String tenantId, String settlementId) {
        return jdbc.query("SELECT id, tenant_id, settlement_no, visit_id, charge_id, patient_id, region_code, "
                + "policy_version, insurance_type, total_amount, fund_amount, account_amount, self_pay_amount, "
                + "self_fund_amount, deductible_amount, reimburse_ratio, platform_serial, status, active_token, "
                + "settled_at, void_reason, revision, created_at, "
                + "updated_at FROM fin_med_settlement WHERE tenant_id = ? AND id = ?",
                        ClnRows::settlement, tenantId, settlementId).stream().findFirst()
                .orElseThrow(ClnErrors::settlementNotFound);
    }

    private Map<String, Object> requireClaim(String tenantId, String claimId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, claim_no, period_start, period_end, region_code, settlement_count,
                       total_amount, fund_amount, status, platform_batch_no, submitted_at, accepted_at,
                       reject_reason, idempotency_key, revision, created_at,
                       updated_at FROM fin_med_claim WHERE tenant_id = ? AND id = ?
                """, tenantId, claimId);
        if (rows.isEmpty()) {
            throw ClnErrors.settlementNotFound();
        }
        return rows.get(0);
    }

    private ClaimView claimView(String tenantId, String claimId) {
        Map<String, Object> claim = requireClaim(tenantId, claimId);
        List<ClaimLineView> lines = jdbc.query("""
                SELECT id, tenant_id, claim_id, settlement_id, amount, fund_amount,
                status FROM fin_med_claim_line WHERE tenant_id = ? AND claim_id = ?
                ORDER BY created_at, id
                """.replace("created_at, id", "settlement_id"),
                (rs, i) -> new ClaimLineView(rs.getString("settlement_id"),
                        rs.getBigDecimal("amount"), rs.getBigDecimal("fund_amount"),
                        rs.getString("status")), tenantId, claimId);
        return new ClaimView(claimId, String.valueOf(claim.get("claim_no")),
                String.valueOf(claim.get("period_start")), String.valueOf(claim.get("period_end")),
                String.valueOf(claim.get("region_code")),
                ((Number) claim.get("settlement_count")).intValue(),
                (BigDecimal) claim.get("total_amount"), (BigDecimal) claim.get("fund_amount"),
                String.valueOf(claim.get("status")),
                claim.get("platform_batch_no") == null ? null
                        : String.valueOf(claim.get("platform_batch_no")),
                ClnSupport.iso((Timestamp) claim.get("submitted_at")),
                ClnSupport.iso((Timestamp) claim.get("accepted_at")),
                claim.get("reject_reason") == null ? null
                        : String.valueOf(claim.get("reject_reason")),
                ((Number) claim.get("revision")).intValue(), lines);
    }

    private SettlementView toView(SettlementRow row) {
        String tenantId = ClnSupport.requireTenant();
        List<SettlementLineView> lines = jdbc.query("""
                SELECT id, tenant_id, settlement_id, charge_line_id, insurance_code, grade, amount, fund_amount,
                       self_pay_amount, self_fund_amount,
                       reject_reason FROM fin_med_settlement_line WHERE tenant_id = ? AND settlement_id = ?
                ORDER BY id
                """, (rs, i) -> new SettlementLineView(rs.getString("charge_line_id"),
                rs.getString("insurance_code"), rs.getString("grade"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("fund_amount"),
                rs.getBigDecimal("self_pay_amount"), rs.getBigDecimal("self_fund_amount"),
                rs.getString("reject_reason")), tenantId, row.id());
        return new SettlementView(row.id(), row.settlementNo(), row.visitId(), row.chargeId(),
                row.patientId(), row.regionCode(), row.policyVersion(), row.totalAmount(),
                row.fundAmount(), row.accountAmount(), row.selfPayAmount(), row.selfFundAmount(),
                row.deductibleAmount(), row.reimburseRatio(), row.platformSerial(), row.status(),
                ClnSupport.iso(row.settledAt()), row.voidReason(), row.revision(), lines);
    }

    private InsuranceCatalogView mapCatalog(ResultSet rs, int index)
            throws SQLException {
        return new InsuranceCatalogView(rs.getString("id"), rs.getString("region_code"),
                rs.getString("policy_version"), rs.getString("catalog_type"),
                rs.getString("insurance_code"), rs.getString("item_code"),
                rs.getString("reimburse_grade"), rs.getBigDecimal("self_pay_ratio"),
                rs.getBigDecimal("limit_amount"),
                ClnSupport.isoDate(rs.getDate("effective_from").toLocalDate()),
                rs.getDate("effective_to") == null ? null
                        : ClnSupport.isoDate(rs.getDate("effective_to").toLocalDate()),
                rs.getString("status"));
    }

    private InsuranceCatalogView mapCatalogById(String tenantId, String catalogId) {
        return jdbc.query("SELECT id, tenant_id, region_code, policy_version, catalog_type, insurance_code, "
                + "item_code, reimburse_grade, self_pay_ratio, limit_amount, effective_from, effective_to, status, "
                + "created_at FROM fin_med_insurance_catalog WHERE tenant_id = ? AND id = ?",
                        this::mapCatalog, tenantId, catalogId).stream().findFirst()
                .orElseThrow(ClnErrors::settlementNotFound);
    }

    private InsuranceCatalogView toCatalogView(InsuranceCatalogView view) {
        return view;
    }

    private ReconDiffView mapDiff(ResultSet rs, int index) throws SQLException {
        return new ReconDiffView(rs.getString("id"), rs.getString("claim_id"),
                rs.getString("settlement_id"), rs.getString("diff_type"),
                rs.getBigDecimal("diff_amount"), rs.getString("reason"), rs.getString("status"),
                rs.getString("resolved_by"), ClnSupport.iso(rs.getTimestamp("resolved_at")),
                rs.getString("voucher_ref"));
    }

    private ReconDiffView mapDiffRow(Map<String, Object> row) {
        return new ReconDiffView(String.valueOf(row.get("id")),
                row.get("claim_id") == null ? null : String.valueOf(row.get("claim_id")),
                row.get("settlement_id") == null ? null : String.valueOf(row.get("settlement_id")),
                String.valueOf(row.get("diff_type")), (BigDecimal) row.get("diff_amount"),
                row.get("reason") == null ? null : String.valueOf(row.get("reason")),
                String.valueOf(row.get("status")),
                row.get("resolved_by") == null ? null : String.valueOf(row.get("resolved_by")),
                ClnSupport.iso((Timestamp) row.get("resolved_at")),
                row.get("voucher_ref") == null ? null : String.valueOf(row.get("voucher_ref")));
    }

    private void publish(String topic, Map<String, Object> payload) {
        eventPublisher.publish(topic, topic, payload);
    }

    private static final class Calc {
        private BigDecimal total = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal fund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal selfPay = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal selfFund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal deductible = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal ratio = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        private final List<CalcLine> lines = new ArrayList<>();
    }

    private record CalcLine(ChargeLineRow line, String insuranceCode, String grade,
                            BigDecimal amount, BigDecimal policyAmount, BigDecimal fund,
                            BigDecimal selfPay, BigDecimal selfFund, String rejectReason) {
    }

    private static final class SegmentAccumulator {
        private int lineCount;
        private BigDecimal amount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal policyAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal fund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal selfPay = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal selfFund = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        private void add(CalcLine line) {
            lineCount++;
            amount = amount.add(line.amount);
            policyAmount = policyAmount.add(line.policyAmount);
            fund = fund.add(line.fund);
            selfPay = selfPay.add(line.selfPay);
            selfFund = selfFund.add(line.selfFund);
        }
    }

    private ChargeRow requireCharge(String tenantId, String chargeId, String visitId) {
        String resolved = ClnSupport.trimToNull(chargeId);
        if (resolved == null && ClnSupport.trimToNull(visitId) != null) {
            ChargeRow charge = chargeService.findChargeByVisit(tenantId, visitId.trim());
            resolved = charge == null ? null : charge.id();
        }
        if (resolved == null) {
            throw ClnErrors.settlementNotFound();
        }
        return chargeService.require(tenantId, resolved);
    }

    private static String gradeLabel(String grade) {
        return switch (grade) {
            case "A" -> "甲类";
            case "B" -> "乙类";
            case "C" -> "丙类";
            default -> "自费";
        };
    }

    private static BigDecimal ratio(BigDecimal fund, BigDecimal base) {
        if (base == null || base.signum() <= 0) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }
        return fund.divide(base, 6, RoundingMode.HALF_UP);
    }
}
