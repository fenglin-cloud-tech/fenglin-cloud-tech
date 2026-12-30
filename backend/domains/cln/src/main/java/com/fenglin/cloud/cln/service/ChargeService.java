package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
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
import com.fenglin.cloud.cln.dto.FinDtos.ChargeCancelRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeLineRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeLineView;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePage;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePayRequest;
import com.fenglin.cloud.cln.dto.FinDtos.ChargePayResult;
import com.fenglin.cloud.cln.dto.FinDtos.ChargeView;
import com.fenglin.cloud.cln.dto.FinDtos.DayCloseRequest;
import com.fenglin.cloud.cln.dto.FinDtos.DayCloseView;
import com.fenglin.cloud.cln.dto.FinDtos.InvoiceReference;
import com.fenglin.cloud.cln.dto.FinDtos.InvoiceRequest;
import com.fenglin.cloud.cln.dto.FinDtos.InvoiceResult;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPage;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPriceRequest;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemPriceView;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemRequest;
import com.fenglin.cloud.cln.dto.FinDtos.MedicalItemView;
import com.fenglin.cloud.cln.dto.FinDtos.PaymentLine;
import com.fenglin.cloud.cln.dto.FinDtos.RefundApproveRequest;
import com.fenglin.cloud.cln.dto.FinDtos.RefundCreateRequest;
import com.fenglin.cloud.cln.dto.FinDtos.RefundPage;
import com.fenglin.cloud.cln.dto.FinDtos.RefundView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 医疗收费（FIN-V01a）：收费项目与价表、待收费明细汇总、试算数据、混合支付、退费与日结。
 *
 * <p>金额全链路 BigDecimal 且统一 4 位小数；收款用带状态的原子 UPDATE 防并发重复扣款，
 * 支付流水号唯一；退费不超过可退余额，已日结收费单禁止退费；单据只做状态流转，不物理删除。</p>
 */
@Service
public class ChargeService {

    private final JdbcTemplate jdbc;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final BigDecimal refundApprovalThreshold;

    ChargeService(JdbcTemplate jdbc, ClnSequence sequence, DomainEventPublisher eventPublisher,
                  @Value("${fl.fin.medical.refund-approval-threshold:500}") BigDecimal threshold) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.refundApprovalThreshold = threshold;
    }

    // ---------------------------------------------------------------- 收费项目与价表

    public MedicalItemPage listItems(String keyword, String category, String status, String page,
                                     String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(item_code) LIKE ? OR LOWER(item_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ?");
            args.add(category.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_item" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<MedicalItemView> items = jdbc.query("SELECT id, tenant_id, item_code, item_name, category, spec, unit, "
                + "current_price, insurance_category, tax_rate, status, ext, version, created_at, "
                + "updated_at FROM fin_med_item" + where
                        + " ORDER BY item_code LIMIT ? OFFSET ?", this::mapItem, pageArgs.toArray())
                .stream().map(this::toItemView).toList();
        int totalValue = total == null ? 0 : total;
        return new MedicalItemPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 创建项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public MedicalItemView createItem(MedicalItemRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String code = ClnSupport.requireText(request.itemCode(), "项目编码");
        String name = ClnSupport.requireText(request.itemName(), "项目名称");
        String category = ClnSupport.enumValue(request.category(), ClnSupport.ITEM_CATEGORIES,
                "项目分类", null);
        String insuranceCategory = ClnSupport.enumValue(request.insuranceCategory(),
                ClnSupport.INSURANCE_GRADES, "医保类别", null);
        BigDecimal price = ClnSupport.nonNegative(request.currentPrice(), "价格");
        BigDecimal taxRate = request.taxRate() == null ? BigDecimal.ZERO
                : request.taxRate().setScale(6, RoundingMode.HALF_UP);
        if (taxRate.signum() < 0 || taxRate.compareTo(BigDecimal.ONE) > 0) {
            throw ClnErrors.chargeParamInvalid("税率取值范围为 0-1");
        }
        String itemId = ClnSupport.id("mci");
        Timestamp now = ClnSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO fin_med_item (id, tenant_id, item_code, item_name, category, spec,
                        unit, current_price, insurance_category, tax_rate, status, ext, version,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', NULL, 0, ?, ?)
                    """, itemId, tenantId, code, name, category,
                    ClnSupport.trimToNull(request.spec()), ClnSupport.trimToNull(request.unit()),
                    price, insuranceCategory, taxRate, now, now);
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL240204", "收费项目编码已存在：" + code, HttpStatus.CONFLICT);
        }
        jdbc.update("""
                INSERT INTO fin_med_item_price (id, tenant_id, item_id, price, effective_from,
                    effective_to, approved_by, approved_at, version, created_at)
                VALUES (?, ?, ?, ?, ?, NULL, ?, ?, 1, ?)
                """, ClnSupport.id("mcip"), tenantId, itemId, price,
                Date.valueOf(ClnSupport.today()), ClnSupport.operatorId(), now, now);
        return toItemView(mapItemById(tenantId, itemId));
    }

    /**
     * 更新项目，入参依次为项目、请求体。
     *
     * @param itemId 项目
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public MedicalItemView updateItem(String itemId, MedicalItemRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ItemRow row = requireItem(tenantId, itemId);
        int version = request.version() == null ? row.version() : request.version();
        if (version != row.version()) {
            throw ClnErrors.chargeVersionConflict();
        }
        String name = request.itemName() == null ? row.name() : request.itemName().trim();
        String category = request.category() == null ? row.category()
                : ClnSupport.enumValue(request.category(), ClnSupport.ITEM_CATEGORIES, "项目分类", null);
        String insuranceCategory = request.insuranceCategory() == null ? row.insuranceCategory()
                : ClnSupport.enumValue(request.insuranceCategory(), ClnSupport.INSURANCE_GRADES,
                "医保类别", null);
        String status = request.status() == null ? row.status()
                : ClnSupport.enumValue(request.status(), Set.of("ACTIVE", "INACTIVE"),
                "状态", null);
        BigDecimal price = request.currentPrice() == null ? row.price()
                : ClnSupport.nonNegative(request.currentPrice(), "价格");
        jdbc.update("""
                UPDATE fin_med_item SET item_name = ?, category = ?, insurance_category = ?,
                    current_price = ?, status = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, name, category, insuranceCategory, price, status, ClnSupport.now(), tenantId,
                itemId, version);
        return toItemView(mapItemById(tenantId, itemId));
    }

    /**
     * 新增相关数据，入参依次为项目、请求体。
     *
     * @param itemId 项目
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MedicalItemPriceView addPrice(String itemId, MedicalItemPriceRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ItemRow item = requireItem(tenantId, itemId);
        BigDecimal price = ClnSupport.nonNegative(request.price(), "价格");
        LocalDate effectiveFrom = ClnSupport.date(request.effectiveFrom(), "effectiveFrom", null);
        if (effectiveFrom == null) {
            throw ClnErrors.chargeParamInvalid("生效日期不能为空");
        }
        Integer maxVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version), 0) FROM fin_med_item_price
                WHERE tenant_id = ? AND item_id = ?
                """, Integer.class, tenantId, itemId);
        jdbc.update("""
                UPDATE fin_med_item_price SET effective_to = ?
                WHERE tenant_id = ? AND item_id = ? AND effective_to IS NULL
                """, Date.valueOf(effectiveFrom.minusDays(1)), tenantId, itemId);
        String priceId = ClnSupport.id("mcip");
        int version = (maxVersion == null ? 0 : maxVersion) + 1;
        jdbc.update("""
                INSERT INTO fin_med_item_price (id, tenant_id, item_id, price, effective_from,
                    effective_to, approved_by, approved_at, version, created_at)
                VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?)
                """, priceId, tenantId, itemId, price, Date.valueOf(effectiveFrom),
                ClnSupport.operatorId(), ClnSupport.now(), version, ClnSupport.now());
        jdbc.update("""
                UPDATE fin_med_item SET current_price = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, price, ClnSupport.now(), tenantId, itemId);
        eventPublisher.publish(ClnTopics.MED_ITEM_PRICE_CHANGED,
                ClnTopics.MED_ITEM_PRICE_CHANGED, Map.of(
                        "itemId", itemId, "itemCode", item.code(), "price", price.toPlainString(),
                        "effectiveFrom", effectiveFrom.toString(), "revision", version));
        return new MedicalItemPriceView(priceId, itemId, price, effectiveFrom.toString(), null,
                version);
    }

    // ---------------------------------------------------------------- 收费单

    /** 挂号费收费单：窗口现金即时收款，线上渠道先建待支付单。 */
    @Transactional
    public String createRegistrationCharge(String registrationId, String patientId, String campusId,
                                           BigDecimal fee, boolean payNow) {
        String tenantId = ClnSupport.requireTenant();
        String chargeId = ClnSupport.id("chg");
        String chargeNo = sequence.next("charge", "CHG");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_charge (id, tenant_id, charge_no, visit_id, registration_id,
                    patient_id, campus_id, source, total_amount, discount_amount, insurance_amount,
                    self_pay_amount, paid_amount, refunded_amount, status, payment_method, paid_at,
                    cashier_id, invoice_status, invoice_no, day_close_id, version, created_at,
                    updated_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?, 'REGISTRATION', ?, 0, 0, ?, ?, 0, ?, ?, ?, ?, 'NONE',
                    NULL, NULL, 0, ?, ?)
                """, chargeId, tenantId, chargeNo, registrationId, patientId, campusId, fee, fee,
                payNow ? fee : BigDecimal.ZERO, payNow ? "PAID" : "PENDING_PAYMENT",
                payNow ? "CASH" : null, payNow ? now : null,
                payNow ? ClnSupport.operatorId() : null, now, now);
        ItemRow item = findRegistrationItem(tenantId);
        insertLine(tenantId, chargeId, null, item, BigDecimal.ONE, fee,
                payNow ? "BILLED" : "PENDING", "挂号费");
        if (payNow) {
            jdbc.update("""
                    INSERT INTO fin_med_payment (id, tenant_id, charge_id, method, amount,
                        transaction_no, status, paid_at, channel_response, created_at)
                    VALUES (?, ?, ?, 'CASH', ?, ?, 'SUCCESS', ?, NULL, ?)
                    """, ClnSupport.id("mpp"), tenantId, chargeId, fee, chargeNo, now, now);
            publishPaid(chargeId, chargeNo, null, patientId, fee, BigDecimal.ZERO, BigDecimal.ZERO,
                    List.of(Map.of("method", "CASH", "amount", fee.toPlainString())));
        }
        return chargeId;
    }

    /** 退号退费：挂号费整单退回（原路或现金），返回实际退款金额。 */
    @Transactional
    public BigDecimal refundRegistration(String chargeId, BigDecimal amount, String reason) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = require(tenantId, chargeId);
        if (!List.of("PAID", "PARTIALLY_REFUNDED").contains(charge.status())) {
            return BigDecimal.ZERO;
        }
        BigDecimal refundable = charge.paidAmount().subtract(charge.refundedAmount());
        BigDecimal refundAmount = amount.min(refundable).max(BigDecimal.ZERO);
        if (refundAmount.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        String refundId = ClnSupport.id("rfd");
        String refundNo = sequence.next("refund", "RFD");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_refund (id, tenant_id, refund_no, charge_id, payment_id, amount,
                    reason, status, requested_by, approved_by, approved_at, refunded_at, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, NULL, ?, ?, 'REFUNDED', ?, ?, ?, ?, ?, ?)
                """, refundId, tenantId, refundNo, chargeId, refundAmount, reason,
                ClnSupport.operatorId(), ClnSupport.operatorId(), now, now, now, now);
        applyRefund(tenantId, charge, refundId, refundAmount, reason);
        return refundAmount;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ChargeView createCharge(ChargeCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String patientId = ClnSupport.requireText(request.patientId(), "患者");
        String source = ClnSupport.enumValue(request.source(), Set.of("OUTPATIENT",
                "REGISTRATION"), "收费来源", "OUTPATIENT");
        String campusId = ClnSupport.trimToNull(request.campusId());
        ClnSupport.assertCampus(campusId, "FL240401");
        String chargeId = ClnSupport.id("chg");
        String chargeNo = sequence.next("charge", "CHG");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_charge (id, tenant_id, charge_no, visit_id, registration_id,
                    patient_id, campus_id, source, total_amount, discount_amount, insurance_amount,
                    self_pay_amount, paid_amount, refunded_amount, status, invoice_status,
                    day_close_id, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, 0, 0, 'DRAFT', 'NONE', NULL, 0, ?, ?)
                """, chargeId, tenantId, chargeNo, ClnSupport.trimToNull(request.visitId()),
                ClnSupport.trimToNull(request.registrationId()), patientId, campusId, source,
                now, now);
        BigDecimal total = BigDecimal.ZERO;
        List<ChargeLineRequest> lines = request.lines() == null ? List.of() : request.lines();
        for (ChargeLineRequest line : lines) {
            ItemRow item = requireItem(tenantId, line.itemId());
            if (!"ACTIVE".equals(item.status())) {
                throw ClnErrors.itemInactive();
            }
            BigDecimal quantity = ClnSupport.quantity(line.quantity(), "数量");
            BigDecimal amount = item.price().multiply(quantity).setScale(4, RoundingMode.HALF_UP);
            insertLine(tenantId, chargeId, null, item, quantity, amount, "PENDING", item.name());
            total = total.add(amount);
        }
        jdbc.update("""
                UPDATE fin_med_charge SET total_amount = ?, self_pay_amount = ?,
                    status = CASE WHEN ? > 0 THEN 'PENDING_PAYMENT' ELSE 'DRAFT' END, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, total, total, total, ClnSupport.now(), tenantId, chargeId);
        return toView(require(tenantId, chargeId));
    }

    /** 医嘱提交生成待收费明细：同一 source_order_id 只计费一次。 */
    @Transactional
    public ChargeView addDraftLines(String visitId, List<String> orderIds, String campusId) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = findChargeByVisit(tenantId, visitId);
        if (charge == null) {
            charge = createVisitCharge(tenantId, visitId, campusId);
        }
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        for (String orderId : orderIds == null ? List.<String>of() : orderIds) {
            Integer existing = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM fin_med_charge_line
                    WHERE tenant_id = ? AND source_order_id = ?
                    """, Integer.class, tenantId, orderId);
            if (existing != null && existing > 0) {
                continue;
            }
            ClnRows.OrderRow order = jdbc.query("SELECT id, tenant_id, order_no, visit_id, patient_id, doctor_id, "
                    + "order_type, priority, charge_item_id, item_name, spec, unit, quantity, dosage, dosage_unit, "
                    + "frequency, route, days, amount, status, clinical_note, executed_at, executed_by, stop_reason, "
                    + "cancel_reason, revision, created_at, updated_at FROM cln_order WHERE tenant_id = ? AND id = ?",
                    ClnRows::order, tenantId, orderId).stream().findFirst().orElse(null);
            if (order == null) {
                continue;
            }
            ItemRow item = itemByIdOrCode(tenantId, order.chargeItemId(), order.itemName());
            BigDecimal quantity = order.quantity() == null ? BigDecimal.ONE : order.quantity();
            BigDecimal unitPrice = order.amount().divide(quantity, 4, RoundingMode.HALF_UP);
            insertLine(tenantId, charge.id(), orderId, item, quantity, order.amount(), "PENDING",
                    order.itemName());
        }
        recalculate(tenantId, charge.id());
        return toView(require(tenantId, charge.id()));
    }

    /** 就诊结束费用汇总：把已提交医嘱写入收费单（可重复调用，幂等）。 */
    @Transactional
    public ChargeRow aggregateVisit(String visitId, String patientId, String campusId) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = findChargeByVisit(tenantId, visitId);
        if (charge == null) {
            charge = createVisitCharge(tenantId, visitId, campusId);
        }
        List<String> orderIds = jdbc.queryForList("""
                SELECT id FROM cln_order WHERE tenant_id = ? AND visit_id = ?
                  AND status IN ('SUBMITTED','EXECUTING','EXECUTED')
                """, String.class, tenantId, visitId);
        for (String orderId : orderIds) {
            Integer existing = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM fin_med_charge_line
                    WHERE tenant_id = ? AND source_order_id = ?
                    """, Integer.class, tenantId, orderId);
            if (existing != null && existing > 0) {
                continue;
            }
            ClnRows.OrderRow order = jdbc.query("SELECT id, tenant_id, order_no, visit_id, patient_id, doctor_id, "
                    + "order_type, priority, charge_item_id, item_name, spec, unit, quantity, dosage, dosage_unit, "
                    + "frequency, route, days, amount, status, clinical_note, executed_at, executed_by, stop_reason, "
                    + "cancel_reason, revision, created_at, updated_at FROM cln_order WHERE tenant_id = ? AND id = ?",
                    ClnRows::order, tenantId, orderId).stream().findFirst().orElse(null);
            if (order == null) {
                continue;
            }
            ItemRow item = itemByIdOrCode(tenantId, order.chargeItemId(), order.itemName());
            BigDecimal quantity = order.quantity() == null ? BigDecimal.ONE : order.quantity();
            BigDecimal unitPrice = order.amount().divide(quantity, 4, RoundingMode.HALF_UP);
            insertLine(tenantId, charge.id(), orderId, item, quantity, order.amount(), "PENDING",
                    order.itemName());
        }
        recalculate(tenantId, charge.id());
        return require(tenantId, charge.id());
    }

    public ChargePage list(String visitId, String patientId, String status, String page,
                           String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (visitId != null && !visitId.isBlank()) {
            where.append(" AND visit_id = ?");
            args.add(visitId.trim());
        }
        if (patientId != null && !patientId.isBlank()) {
            where.append(" AND patient_id = ?");
            args.add(patientId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_charge" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ChargeView> items = jdbc.query("SELECT id, tenant_id, charge_no, visit_id, registration_id, patient_id, "
                + "campus_id, source, total_amount, discount_amount, insurance_amount, self_pay_amount, paid_amount, "
                + "refunded_amount, status, payment_method, paid_at, cashier_id, invoice_status, invoice_no, "
                + "day_close_id, version, created_at, updated_at FROM fin_med_charge" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?", ClnRows::charge,
                pageArgs.toArray()).stream().map(row -> toView(row)).toList();
        int totalValue = total == null ? 0 : total;
        return new ChargePage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理明细，入参依次为chargeId 入参。
     *
     * @param chargeId chargeId 入参
     *
     * @return 明细
     */
    public ChargeView detail(String chargeId) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow row = require(tenantId, chargeId);
        ClnSupport.assertCampus(row.campusId(), "FL240401");
        return toView(row);
    }

    // ---------------------------------------------------------------- 收款

    /**
     * 处理薪酬，入参依次为chargeId 入参、请求体。
     *
     * @param chargeId chargeId 入参
     *
     * @param request 请求体
     *
     * @return 薪酬
     */
    @Transactional
    public ChargePayResult pay(String chargeId, ChargePayRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        if (List.of("PAID", "PARTIALLY_REFUNDED", "REFUNDED").contains(charge.status())) {
            return payResult(charge);
        }
        if ("CANCELLED".equals(charge.status())) {
            throw ClnErrors.chargeTransition("收费单已作废，不可收款");
        }
        if (request == null || request.payments() == null || request.payments().isEmpty()) {
            throw ClnErrors.chargeParamInvalid("支付方式不能为空");
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (PaymentLine line : request.payments()) {
            ClnSupport.enumValue(line.method(), ClnSupport.PAYMENT_METHODS, "支付方式", null);
            BigDecimal amount = ClnSupport.nonNegative(line.amount(), "支付金额");
            if (amount.signum() <= 0) {
                throw ClnErrors.chargeParamInvalid("支付金额必须大于 0");
            }
            sum = sum.add(amount);
        }
        if (sum.compareTo(charge.totalAmount()) != 0) {
            throw ClnErrors.amountMismatch("实收金额 " + sum.toPlainString()
                    + " 与应收 " + charge.totalAmount().toPlainString() + " 不一致");
        }
        Timestamp now = ClnSupport.now();
        int updated = jdbc.update("""
                UPDATE fin_med_charge SET status = 'PAID', paid_amount = ?, paid_at = ?,
                    cashier_id = ?, payment_method = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                  AND status IN ('DRAFT','PENDING_PAYMENT','PAYING')
                """, sum, now, ClnSupport.operatorId(), request.payments().size() > 1 ? "MIXED"
                        : request.payments().get(0).method(), now, tenantId, chargeId);
        if (updated == 0) {
            throw ClnErrors.chargeVersionConflict();
        }
        List<Map<String, Object>> paymentEvents = new ArrayList<>();
        for (PaymentLine line : request.payments()) {
            String transactionNo = ClnSupport.trimToNull(line.transactionNo());
            try {
                jdbc.update("""
                        INSERT INTO fin_med_payment (id, tenant_id, charge_id, method, amount,
                            transaction_no, status, paid_at, channel_response, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'SUCCESS', ?, NULL, ?)
                        """, ClnSupport.id("mpp"), tenantId, chargeId, line.method(),
                        line.amount(), transactionNo == null
                                ? charge.chargeNo() + "-" + line.method() : transactionNo,
                        now, now);
            } catch (DuplicateKeyException ex) {
                throw ClnErrors.chargeParamInvalid("支付流水号重复：" + transactionNo);
            }
            paymentEvents.add(Map.of("method", line.method(),
                    "amount", line.amount().toPlainString(), "transactionNo",
                    transactionNo == null ? "" : transactionNo));
        }
        jdbc.update("""
                UPDATE fin_med_charge_line SET status = 'BILLED'
                WHERE tenant_id = ? AND charge_id = ? AND status = 'PENDING'
                """, tenantId, chargeId);
        String invoiceStatus = "NONE";
        String invoiceNo = null;
        if (Boolean.TRUE.equals(request.invoiceRequested())) {
            invoiceStatus = "ISSUED";
            invoiceNo = "INV" + charge.chargeNo();
            jdbc.update("""
                    UPDATE fin_med_charge SET invoice_status = 'ISSUED', invoice_no = ?
                    WHERE tenant_id = ? AND id = ?
                    """, invoiceNo, tenantId, chargeId);
        }
        if (charge.registrationId() != null) {
            // 挂号费收款成功后回写挂号单，APP 预约挂号据此放行签到
            jdbc.update("""
                    UPDATE cln_registration
                    SET payment_status = 'PAID',
                        status = CASE WHEN status = 'PENDING_PAYMENT' THEN 'REGISTERED' ELSE status END,
                        hold_expires_at = NULL, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, charge.registrationId());
        }
        publishPaid(chargeId, charge.chargeNo(), charge.visitId(), charge.patientId(),
                charge.totalAmount(), BigDecimal.ZERO, charge.totalAmount(), paymentEvents);
        ChargeRow updatedRow = require(tenantId, chargeId);
        return new ChargePayResult(updatedRow.id(), updatedRow.chargeNo(), updatedRow.status(),
                updatedRow.totalAmount(), updatedRow.paidAmount(), updatedRow.insuranceAmount(),
                updatedRow.selfPayAmount(), new InvoiceReference(invoiceStatus, invoiceNo),
                ClnSupport.iso(updatedRow.paidAt()));
    }

    /**
     * 取消相关数据，入参依次为chargeId 入参、请求体。
     *
     * @param chargeId chargeId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ChargeView cancel(String chargeId, ChargeCancelRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        String reason = ClnSupport.requireText(request == null ? null : request.reason(), "作废原因");
        if (!List.of("DRAFT", "PENDING_PAYMENT").contains(charge.status())) {
            throw ClnErrors.chargeStatusInvalid("仅未收款收费单可作废，已收款请走退费");
        }
        jdbc.update("""
                UPDATE fin_med_charge SET status = 'CANCELLED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ClnSupport.now(), tenantId, chargeId);
        jdbc.update("""
                UPDATE fin_med_charge_line SET status = 'VOID'
                WHERE tenant_id = ? AND charge_id = ? AND status = 'PENDING'
                """, tenantId, chargeId);
        eventPublisher.publish(ClnTopics.MED_CHARGE_VOIDED, ClnTopics.MED_CHARGE_VOIDED, Map.of(
                "chargeId", chargeId, "reason", reason, "revision", charge.version() + 1));
        return toView(require(tenantId, chargeId));
    }

    // ---------------------------------------------------------------- 退费

    /**
     * 创建相关数据，入参依次为chargeId 入参、请求体。
     *
     * @param chargeId chargeId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RefundView createRefund(String chargeId, RefundCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        if (!List.of("PAID", "PARTIALLY_REFUNDED").contains(charge.status())) {
            throw ClnErrors.chargeStatusInvalid("收费单未收款，无法退费");
        }
        if (charge.dayCloseId() != null) {
            throw ClnErrors.dayClosed();
        }
        BigDecimal amount = ClnSupport.nonNegative(request.amount(), "退费金额");
        if (amount.signum() <= 0) {
            throw ClnErrors.chargeParamInvalid("退费金额必须大于 0");
        }
        BigDecimal refundable = charge.paidAmount().subtract(charge.refundedAmount());
        if (amount.compareTo(refundable) > 0) {
            throw ClnErrors.refundExceeds("退费金额超过可退余额 " + refundable.toPlainString());
        }
        String reason = ClnSupport.requireText(request.reason(), "退费原因");
        String refundId = ClnSupport.id("rfd");
        String refundNo = sequence.next("refund", "RFD");
        boolean autoApprove = amount.compareTo(refundApprovalThreshold) <= 0;
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_refund (id, tenant_id, refund_no, charge_id, payment_id, amount,
                    reason, status, requested_by, approved_by, approved_at, refunded_at, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, refundId, tenantId, refundNo, chargeId, amount, reason,
                autoApprove ? "REFUNDED" : "PENDING_APPROVAL", ClnSupport.operatorId(),
                autoApprove ? ClnSupport.operatorId() : null, autoApprove ? now : null,
                autoApprove ? now : null, now, now);
        if (autoApprove) {
            applyRefund(tenantId, charge, refundId, amount, reason);
        }
        return new RefundView(refundId, refundNo, chargeId, charge.visitId(), charge.patientId(),
                amount, reason, autoApprove ? "REFUNDED" : "PENDING_APPROVAL",
                ClnSupport.operatorId(), autoApprove ? ClnSupport.operatorId() : null,
                autoApprove ? ClnSupport.iso(now) : null, ClnSupport.iso(now));
    }

    /**
     * 审批通过相关数据，入参依次为refundId 入参、请求体。
     *
     * @param refundId refundId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RefundView approveRefund(String refundId, RefundApproveRequest request) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> refund = jdbc.queryForMap("""
                SELECT id, refund_no, charge_id, amount, reason, status FROM fin_med_refund
                WHERE tenant_id = ? AND id = ?
                """, tenantId, refundId);
        String status = String.valueOf(refund.get("status"));
        if ("REFUNDED".equals(status)) {
            return refundView(tenantId, refundId);
        }
        if (!"PENDING_APPROVAL".equals(status)) {
            throw ClnErrors.refundTransition("退费单状态 " + status + " 不允许审批");
        }
        if (request == null || request.approved() == null) {
            throw ClnErrors.chargeParamInvalid("审批结论 approved 不能为空");
        }
        if (!request.approved()) {
            jdbc.update("""
                    UPDATE fin_med_refund SET status = 'REJECTED', approved_by = ?, approved_at = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, ClnSupport.operatorId(), ClnSupport.now(), ClnSupport.now(), tenantId,
                    refundId);
            return refundView(tenantId, refundId);
        }
        if (refund.get("charge_id") == null) {
            throw ClnErrors.chargeNotFound();
        }
        ChargeRow charge = require(tenantId, String.valueOf(refund.get("charge_id")));
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                UPDATE fin_med_refund SET status = 'REFUNDED', approved_by = ?, approved_at = ?,
                    refunded_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, ClnSupport.operatorId(), now, now, now, tenantId, refundId);
        applyRefund(tenantId, charge, refundId, (BigDecimal) refund.get("amount"),
                String.valueOf(refund.get("reason")));
        return refundView(tenantId, refundId);
    }

    // ---------------------------------------------------------------- 退费单查询

    /** 退费单列表：状态/时间/收费单/就诊筛选，院区数据范围按所属收费单收敛。 */
    public RefundPage refunds(String status, String chargeId, String visitId, String patientId,
                              String from, String to, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        String resolvedStatus = ClnSupport.optionalEnumValue(status, ClnSupport.REFUND_STATUSES,
                "退费单状态");
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (resolvedStatus != null) {
            where.append(" AND r.status = ?");
            args.add(resolvedStatus);
        }
        if (ClnSupport.trimToNull(chargeId) != null) {
            where.append(" AND r.charge_id = ?");
            args.add(chargeId.trim());
        }
        if (ClnSupport.trimToNull(visitId) != null) {
            where.append(" AND c.visit_id = ?");
            args.add(visitId.trim());
        }
        if (ClnSupport.trimToNull(patientId) != null) {
            where.append(" AND c.patient_id = ?");
            args.add(patientId.trim());
        }
        Timestamp fromAt = ClnSupport.ts(ClnSupport.instant(from, "from", null));
        if (fromAt != null) {
            where.append(" AND r.created_at >= ?");
            args.add(fromAt);
        }
        Timestamp toAt = ClnSupport.ts(ClnSupport.instant(to, "to", null));
        if (toAt != null) {
            where.append(" AND r.created_at <= ?");
            args.add(toAt);
        }
        where.append(ClnSupport.campusScope("c.campus_id", args, "FL240401"));
        String fromWhere = " FROM fin_med_refund r JOIN fin_med_charge c"
                + " ON c.id = r.charge_id AND c.tenant_id = r.tenant_id" + where;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + fromWhere, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<RefundView> items = jdbc.queryForList("SELECT r.id" + fromWhere
                        + " ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?", String.class,
                pageArgs.toArray()).stream().map(id -> refundView(tenantId, id)).toList();
        int totalValue = total == null ? 0 : total;
        return new RefundPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    public RefundView refund(String refundId) {
        String tenantId = ClnSupport.requireTenant();
        RefundView view = refundView(tenantId, refundId);
        ClnSupport.assertCampus(refundCampus(tenantId, view.chargeId()), "FL240401");
        return view;
    }

    private RefundView refundView(String tenantId, String refundId) {
        List<RefundView> rows = jdbc.query("""
                SELECT r.*, c.visit_id, c.patient_id
                FROM fin_med_refund r
                JOIN fin_med_charge c ON c.id = r.charge_id AND c.tenant_id = r.tenant_id
                WHERE r.tenant_id = ? AND r.id = ?
                """, (rs, index) -> new RefundView(rs.getString("id"), rs.getString("refund_no"),
                rs.getString("charge_id"), rs.getString("visit_id"), rs.getString("patient_id"),
                rs.getBigDecimal("amount"), rs.getString("reason"), rs.getString("status"),
                rs.getString("requested_by"), rs.getString("approved_by"),
                ClnSupport.iso(rs.getTimestamp("refunded_at")),
                ClnSupport.iso(rs.getTimestamp("created_at"))), tenantId, refundId);
        if (rows.isEmpty()) {
            throw ClnErrors.chargeNotFound();
        }
        return rows.get(0);
    }

    private String refundCampus(String tenantId, String chargeId) {
        List<String> campuses = jdbc.queryForList("""
                SELECT campus_id FROM fin_med_charge WHERE tenant_id = ? AND id = ?
                """, String.class, tenantId, chargeId);
        return campuses.isEmpty() ? null : campuses.get(0);
    }

    // ---------------------------------------------------------------- 票据与日结

    /**
     * 处理发票，入参依次为chargeId 入参、请求体。
     *
     * @param chargeId chargeId 入参
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public InvoiceResult issueInvoice(String chargeId, InvoiceRequest request) {
        String tenantId = ClnSupport.requireTenant();
        ChargeRow charge = require(tenantId, chargeId);
        ClnSupport.assertCampus(charge.campusId(), "FL240401");
        if (!List.of("PAID", "PARTIALLY_REFUNDED").contains(charge.status())) {
            throw ClnErrors.chargeStatusInvalid("未收款收费单不可开票");
        }
        String invoiceNo = "INV" + charge.chargeNo();
        jdbc.update("""
                UPDATE fin_med_charge SET invoice_status = 'ISSUED', invoice_no = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, invoiceNo, ClnSupport.now(), tenantId, chargeId);
        return new InvoiceResult(chargeId, "ISSUED", invoiceNo);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DayCloseView createDayClose(DayCloseRequest request) {
        String tenantId = ClnSupport.requireTenant();
        LocalDate closeDate = ClnSupport.date(request == null ? null : request.closeDate(),
                "closeDate", null);
        String cashierId = ClnSupport.requireText(request == null ? null : request.cashierId(),
                "收费员");
        if (closeDate == null) {
            throw ClnErrors.chargeParamInvalid("日结日期不能为空");
        }
        Map<String, Object> aggregate = jdbc.queryForMap("""
                SELECT COUNT(*) AS charge_count, COALESCE(SUM(total_amount),0) AS total_amount,
                       COALESCE(SUM(refunded_amount),0) AS refund_amount
                FROM fin_med_charge
                WHERE tenant_id = ? AND cashier_id = ? AND CAST(paid_at AS DATE) = ?
                  AND day_close_id IS NULL AND status IN ('PAID','PARTIALLY_REFUNDED','REFUNDED')
                """, tenantId, cashierId, Date.valueOf(closeDate));
        int chargeCount = ((Number) aggregate.get("charge_count")).intValue();
        BigDecimal total = (BigDecimal) aggregate.get("total_amount");
        BigDecimal refund = (BigDecimal) aggregate.get("refund_amount");
        BigDecimal cash = jdbc.queryForObject("""
                SELECT COALESCE(SUM(p.amount),0) FROM fin_med_payment p
                JOIN fin_med_charge c ON c.id = p.charge_id AND c.tenant_id = p.tenant_id
                WHERE p.tenant_id = ? AND c.cashier_id = ? AND CAST(c.paid_at AS DATE) = ?
                  AND p.method = 'CASH' AND p.status = 'SUCCESS'
                """, BigDecimal.class, tenantId, cashierId, Date.valueOf(closeDate));
        BigDecimal electronic = total.subtract(cash == null ? BigDecimal.ZERO : cash);
        BigDecimal difference = ClnSupport.nonNegative(request.differenceAmount(), "差异金额");
        if (difference.signum() != 0 && ClnSupport.trimToNull(request.differenceReason()) == null) {
            throw ClnErrors.amountMismatch("长短款必须登记原因");
        }
        String id = ClnSupport.id("dyc");
        String closeNo = sequence.next("dayclose", "DYC");
        Timestamp now = ClnSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO fin_med_day_close (id, tenant_id, close_no, campus_id, cashier_id,
                        close_date, charge_count, total_amount, cash_amount, electronic_amount,
                        refund_amount, difference_amount, difference_reason, status, confirmed_by,
                        confirmed_at, created_at, updated_at)
                    VALUES (?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, ?, ?, ?)
                    """, id, tenantId, closeNo, cashierId, Date.valueOf(closeDate),
                    chargeCount, total, cash == null ? BigDecimal.ZERO : cash, electronic, refund,
                    difference, ClnSupport.trimToNull(request.differenceReason()),
                    ClnSupport.operatorId(), now, now, now);
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL240205", "该收费员当日已日结", HttpStatus.CONFLICT);
        }
        jdbc.update("""
                UPDATE fin_med_charge SET day_close_id = ?, updated_at = ?
                WHERE tenant_id = ? AND cashier_id = ? AND CAST(paid_at AS DATE) = ?
                  AND day_close_id IS NULL
                """, id, now, tenantId, cashierId, Date.valueOf(closeDate));
        eventPublisher.publish(ClnTopics.MED_DAYCLOSE_COMPLETED, ClnTopics.MED_DAYCLOSE_COMPLETED,
                Map.of("dayCloseId", id, "closeDate", closeDate.toString(), "cashierId", cashierId,
                        "totalAmount", total.toPlainString(), "differenceAmount",
                        difference.toPlainString(), "revision", 1));
        return dayCloseView(id);
    }

    /**
     * 处理相关数据，入参依次为dayCloseId 入参。
     *
     * @param dayCloseId dayCloseId 入参
     *
     * @return 相关数据
     */
    public DayCloseView dayClose(String dayCloseId) {
        return dayCloseView(dayCloseId);
    }

    public Map<String, Object> listDayCloses(String closeDate, String cashierId, String page,
                                             String size) {
        String tenantId = ClnSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (closeDate != null && !closeDate.isBlank()) {
            where.append(" AND close_date = ?");
            args.add(Date.valueOf(ClnSupport.date(closeDate, "closeDate", null)));
        }
        if (cashierId != null && !cashierId.isBlank()) {
            where.append(" AND cashier_id = ?");
            args.add(cashierId.trim());
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_med_day_close" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<DayCloseView> items = jdbc.query("SELECT id, tenant_id, close_no, campus_id, cashier_id, close_date, "
                + "charge_count, total_amount, cash_amount, electronic_amount, refund_amount, difference_amount, "
                + "difference_reason, status, confirmed_by, confirmed_at, created_at, "
                + "updated_at FROM fin_med_day_close" + where
                        + " ORDER BY close_date DESC LIMIT ? OFFSET ?", this::mapDayClose,
                pageArgs.toArray()).stream().map(this::toDayCloseView).toList();
        int totalValue = total == null ? 0 : total;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", totalValue);
        result.put("page", currentPage);
        result.put("size", pageSize);
        result.put("pages", pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
        return result;
    }

    // ---------------------------------------------------------------- 公共

    ChargeRow require(String tenantId, String chargeId) {
        return jdbc.query("SELECT id, tenant_id, charge_no, visit_id, registration_id, patient_id, campus_id, "
                + "source, total_amount, discount_amount, insurance_amount, self_pay_amount, paid_amount, "
                + "refunded_amount, status, payment_method, paid_at, cashier_id, invoice_status, invoice_no, "
                + "day_close_id, version, created_at, updated_at FROM fin_med_charge WHERE tenant_id = ? AND id = ?",
                        ClnRows::charge, tenantId, chargeId).stream().findFirst()
                .orElseThrow(ClnErrors::chargeNotFound);
    }

    List<ChargeLineRow> lines(String tenantId, String chargeId) {
        return jdbc.query("SELECT id, tenant_id, charge_id, source_order_id, item_id, item_code, item_name, "
                + "quantity, unit_price, amount, insurance_category, self_pay_ratio, status, "
                + "created_at FROM fin_med_charge_line WHERE tenant_id = ? AND charge_id = ?"
                + " ORDER BY created_at, id", ClnRows::chargeLine, tenantId, chargeId);
    }

    ChargeRow findChargeByVisit(String tenantId, String visitId) {
        return jdbc.query("""
                SELECT id, tenant_id, charge_no, visit_id, registration_id, patient_id, campus_id, source,
                       total_amount, discount_amount, insurance_amount, self_pay_amount, paid_amount,
                       refunded_amount, status, payment_method, paid_at, cashier_id, invoice_status, invoice_no,
                       day_close_id, version, created_at,
                       updated_at FROM fin_med_charge WHERE tenant_id = ? AND visit_id = ?
                  AND status <> 'CANCELLED' ORDER BY created_at DESC
                """, ClnRows::charge, tenantId, visitId).stream().findFirst().orElse(null);
    }

    ChargeView toView(ChargeRow row) {
        String tenantId = ClnSupport.requireTenant();
        List<ChargeLineView> lines = lines(tenantId, row.id()).stream()
                .map(this::toLineView).toList();
        return new ChargeView(row.id(), row.chargeNo(), row.visitId(), row.registrationId(),
                row.patientId(), row.campusId(), row.source(), row.totalAmount(),
                row.discountAmount(), row.insuranceAmount(), row.selfPayAmount(), row.paidAmount(),
                row.refundedAmount(), row.status(), row.paymentMethod(), row.invoiceStatus(),
                row.invoiceNo(), ClnSupport.iso(row.paidAt()), row.version(), lines);
    }

    ChargeLineView toLineView(ChargeLineRow line) {
        return new ChargeLineView(line.id(), line.sourceOrderId(), line.itemId(), line.itemCode(),
                line.itemName(), line.quantity(), line.unitPrice(), line.amount(),
                line.insuranceCategory(), line.selfPayRatio(), line.status());
    }

    // ---------------------------------------------------------------- 私有

    private ChargeRow createVisitCharge(String tenantId, String visitId, String campusId) {
        ClnRows.VisitRow visit = jdbc.query("SELECT id, tenant_id, visit_no, patient_id, registration_id, campus_id, "
                + "department_id, doctor_id, parent_visit_id, visit_type, status, triage_level, started_at, "
                + "finished_at, chief_complaint, diagnosis_summary, follow_up_days, version, created_at, "
                + "updated_at FROM cln_visit WHERE tenant_id = ? AND id = ?",
                ClnRows::visit, tenantId, visitId).stream().findFirst()
                .orElseThrow(ClnErrors::visitNotFound);
        ClnSupport.assertCampus(visit.campusId(), "FL240401");
        String chargeId = ClnSupport.id("chg");
        String chargeNo = sequence.next("charge", "CHG");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO fin_med_charge (id, tenant_id, charge_no, visit_id, registration_id,
                    patient_id, campus_id, source, total_amount, discount_amount, insurance_amount,
                    self_pay_amount, paid_amount, refunded_amount, status, invoice_status,
                    day_close_id, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'OUTPATIENT', 0, 0, 0, 0, 0, 0, 'DRAFT', 'NONE',
                    NULL, 0, ?, ?)
                """, chargeId, tenantId, chargeNo, visitId, visit.registrationId(),
                visit.patientId(), ClnSupport.defaultIfBlank(campusId, visit.campusId()), now, now);
        return require(tenantId, chargeId);
    }

    private void insertLine(String tenantId, String chargeId, String sourceOrderId, ItemRow item,
                            BigDecimal quantity, BigDecimal amount, String status, String itemName) {
        jdbc.update("""
                INSERT INTO fin_med_charge_line (id, tenant_id, charge_id, source_order_id, item_id,
                    item_code, item_name, quantity, unit_price, amount, insurance_category,
                    self_pay_ratio, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ClnSupport.id("chl"), tenantId, chargeId, sourceOrderId,
                item == null ? null : item.id(), item == null ? null : item.code(),
                item == null ? itemName : item.name(), quantity,
                quantity.signum() == 0 ? amount : amount.divide(quantity, 4, RoundingMode.HALF_UP),
                amount, item == null ? "SELF" : item.insuranceCategory(),
                selfPayRatio(item == null ? null : item.insuranceCategory()), status,
                ClnSupport.now());
    }

    private BigDecimal selfPayRatio(String grade) {
        if (grade == null) {
            return BigDecimal.ONE;
        }
        return switch (grade) {
            case "B" -> new BigDecimal("0.100000");
            case "C" -> new BigDecimal("0.500000");
            case "SELF" -> BigDecimal.ONE;
            default -> BigDecimal.ZERO;
        };
    }

    private void recalculate(String tenantId, String chargeId) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount),0) FROM fin_med_charge_line
                WHERE tenant_id = ? AND charge_id = ? AND status <> 'VOID'
                """, BigDecimal.class, tenantId, chargeId);
        BigDecimal resolved = total == null ? BigDecimal.ZERO : total.setScale(4, RoundingMode.HALF_UP);
        jdbc.update("""
                UPDATE fin_med_charge SET total_amount = ?, self_pay_amount = ?,
                    status = CASE WHEN status IN ('DRAFT','PENDING_PAYMENT') AND ? > 0
                        THEN 'PENDING_PAYMENT' ELSE status END,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, resolved, resolved, resolved, ClnSupport.now(), tenantId, chargeId);
    }

    private void applyRefund(String tenantId, ChargeRow charge, String refundId, BigDecimal amount,
                             String reason) {
        BigDecimal refunded = charge.refundedAmount().add(amount);
        String status = refunded.compareTo(charge.paidAmount()) >= 0 ? "REFUNDED"
                : "PARTIALLY_REFUNDED";
        jdbc.update("""
                UPDATE fin_med_charge SET refunded_amount = ?, status = ?, version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, refunded, status, ClnSupport.now(), tenantId, charge.id());
        jdbc.update("""
                UPDATE fin_med_charge_line SET status = 'REFUNDED'
                WHERE tenant_id = ? AND charge_id = ? AND status = 'BILLED'
                """, tenantId, charge.id());
        eventPublisher.publish(ClnTopics.MED_CHARGE_REFUNDED, ClnTopics.MED_CHARGE_REFUNDED,
                Map.of("chargeId", charge.id(), "refundId", refundId,
                        "amount", amount.toPlainString(), "reason", reason,
                        "revision", charge.version() + 1));
    }

    private void publishPaid(String chargeId, String chargeNo, String visitId, String patientId,
                             BigDecimal total, BigDecimal insurance, BigDecimal selfPay,
                             List<Map<String, Object>> payments) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("chargeId", chargeId);
        payload.put("chargeNo", chargeNo);
        payload.put("visitId", visitId == null ? "" : visitId);
        payload.put("patientId", patientId);
        payload.put("totalAmount", total.toPlainString());
        payload.put("insuranceAmount", insurance.toPlainString());
        payload.put("selfPayAmount", selfPay.toPlainString());
        payload.put("payments", payments);
        payload.put("revision", 1);
        payload.put("effectiveAt", Instant.now().toString());
        eventPublisher.publish(ClnTopics.MED_CHARGE_PAID, ClnTopics.MED_CHARGE_PAID, payload);
    }

    private ChargePayResult payResult(ChargeRow charge) {
        return new ChargePayResult(charge.id(), charge.chargeNo(), charge.status(),
                charge.totalAmount(), charge.paidAmount(), charge.insuranceAmount(),
                charge.selfPayAmount(), new InvoiceReference(charge.invoiceStatus(),
                charge.invoiceNo()), ClnSupport.iso(charge.paidAt()));
    }

    private ItemRow findRegistrationItem(String tenantId) {
        List<ItemRow> items = jdbc.query("""
                SELECT id, tenant_id, item_code, item_name, category, spec, unit, current_price, insurance_category,
                       tax_rate, status, ext, version, created_at,
                       updated_at FROM fin_med_item WHERE tenant_id = ? AND category = 'REGISTRATION'
                  AND status = 'ACTIVE' ORDER BY item_code LIMIT 1
                """, this::mapItem, tenantId);
        return items.isEmpty() ? null : items.get(0);
    }

    private ItemRow itemByIdOrCode(String tenantId, String itemId, String fallbackName) {
        if (itemId != null) {
            List<ItemRow> items = jdbc.query("SELECT id, tenant_id, item_code, item_name, category, spec, unit, "
                    + "current_price, insurance_category, tax_rate, status, ext, version, created_at, "
                    + "updated_at FROM fin_med_item WHERE tenant_id = ? AND id = ?",
                    this::mapItem, tenantId, itemId);
            if (!items.isEmpty()) {
                return items.get(0);
            }
        }
        return null;
    }

    ItemRow requireItem(String tenantId, String itemId) {
        return jdbc.query("SELECT id, tenant_id, item_code, item_name, category, spec, unit, current_price, "
                + "insurance_category, tax_rate, status, ext, version, created_at, "
                + "updated_at FROM fin_med_item WHERE tenant_id = ? AND id = ?",
                        this::mapItem, tenantId, itemId).stream().findFirst()
                .orElseThrow(ClnErrors::chargeNotFound);
    }

    private ItemRow mapItemById(String tenantId, String itemId) {
        return requireItem(tenantId, itemId);
    }

    private ItemRow mapItem(ResultSet rs, int index) throws SQLException {
        return new ItemRow(rs.getString("id"), rs.getString("item_code"),
                rs.getString("item_name"), rs.getString("category"), rs.getString("spec"),
                rs.getString("unit"), rs.getBigDecimal("current_price"),
                rs.getString("insurance_category"), rs.getString("status"), rs.getInt("version"));
    }

    private MedicalItemView toItemView(ItemRow item) {
        return new MedicalItemView(item.id(), item.code(), item.name(), item.category(),
                item.spec(), item.unit(), item.price(), item.insuranceCategory(), null,
                item.status(), item.version());
    }

    private DayCloseView mapDayClose(ResultSet rs, int index) throws SQLException {
        return new DayCloseView(rs.getString("id"), rs.getString("close_no"),
                rs.getString("campus_id"), rs.getString("cashier_id"),
                ClnSupport.isoDate(rs.getDate("close_date").toLocalDate()),
                rs.getInt("charge_count"), rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("cash_amount"), rs.getBigDecimal("electronic_amount"),
                rs.getBigDecimal("refund_amount"), rs.getBigDecimal("difference_amount"),
                rs.getString("difference_reason"), rs.getString("status"),
                ClnSupport.iso(rs.getTimestamp("confirmed_at")));
    }

    private DayCloseView toDayCloseView(DayCloseView view) {
        return view;
    }

    private DayCloseView dayCloseView(String dayCloseId) {
        String tenantId = ClnSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, close_no, campus_id, cashier_id, close_date, charge_count, "
                + "total_amount, cash_amount, electronic_amount, refund_amount, difference_amount, "
                + "difference_reason, status, confirmed_by, confirmed_at, created_at, "
                + "updated_at FROM fin_med_day_close WHERE tenant_id = ? AND id = ?",
                        this::mapDayClose, tenantId, dayCloseId).stream().findFirst()
                .orElseThrow(ClnErrors::chargeNotFound);
    }

    record ItemRow(String id, String code, String name, String category, String spec, String unit,
                   BigDecimal price, String insuranceCategory, String status, int version) {
    }
}
