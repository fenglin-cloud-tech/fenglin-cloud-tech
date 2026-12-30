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

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRetailRepository;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.AllocationRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.DaycloseRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PosLineRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PosOrderRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PosPaymentRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PosRefundLineRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PosRefundRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.RegisterRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.ShiftRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.StoreRow;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Dayclose;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.DaycloseRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosAllocation;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrder;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrderLine;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrderPage;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrderRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosPayment;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosPaymentInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosRefund;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosRefundLine;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosRefundLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosRefundRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceAllocation;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceLineResult;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Register;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.RegisterRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Shift;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ShiftCloseRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ShiftRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Store;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.StoreRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;

/**
 * POS 收银与门店日结：门店/收银台、开班交班、POS 订单、聚合支付、退款冲正与日结。
 *
 * <p>关键约束：</p>
 * <ul>
 *   <li>离线补传以 {@code client_order_no} 为幂等键，重复补传返回原单，不重复扣库存/写支付/发事件；</li>
 *   <li>支付单号与渠道流水号均为租户内幂等键，重复提交返回原单，冲突流水返回 409；</li>
 *   <li>收银扣库存使用条件 UPDATE，库存不足返回 409，整个事务回滚，防止超卖；</li>
 *   <li>退款按行净额（含优惠分摊）计算，累计不得超过已支付金额与行可退数量，并原子恢复库存。</li>
 * </ul>
 */
@Service
public class CrmRetailPosService {

    private final JdbcTemplate jdbc;
    private final CrmRetailPromotionService promotionService;
    private final CrmRetailInventoryService inventoryService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmRetailPosService(JdbcTemplate jdbc, CrmRetailPromotionService promotionService,
                               CrmRetailInventoryService inventoryService,
                               DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.promotionService = promotionService;
        this.inventoryService = inventoryService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 门店与收银台

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Store> stores(String keyword, String status) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, store_no, name, region, address, contact_name, "
                + "contact_phone, status, remark, created_by, created_at, "
                + "updated_at FROM crm_retail_store WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(store_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(CrmSupport.enumValue(status, CrmRetailSupport.STORE_STATUSES, "门店状态", null));
        }
        sql.append(" ORDER BY store_no");
        return jdbc.query(sql.toString(), CrmRetailRepository.STORE_MAPPER, args.toArray()).stream()
                .map(row -> toStore(tenantId, row)).toList();
    }

    /**
     * 处理存储，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 存储
     */
    public Store store(String storeId) {
        String tenantId = CrmSupport.requireTenant();
        return toStore(tenantId, requireStore(tenantId, storeId));
    }

    /**
     * 创建存储，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 存储
     */
    @Transactional
    public Store createStore(StoreRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("门店请求不能为空");
        }
        String name = CrmSupport.requireText(request.name(), "门店名称");
        String storeNo = CrmSupport.trimToNull(request.storeNo());
        if (storeNo == null) {
            storeNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_retail_store", "store_no", "ST");
        }
        Integer duplicate = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_retail_store WHERE tenant_id = ? AND store_no = ?
                """, Integer.class, tenantId, storeNo);
        if (duplicate != null && duplicate > 0) {
            throw CrmSupport.conflict("门店编号已存在：" + storeNo);
        }
        String status = CrmSupport.enumValue(request.status(),
                CrmRetailSupport.STORE_STATUSES, "门店状态", "ACTIVE");
        Timestamp now = Timestamp.from(Instant.now());
        String storeId = CrmSupport.id("store");
        jdbc.update("""
                INSERT INTO crm_retail_store (id, tenant_id, store_no, name, region, address,
                    contact_name, contact_phone, status, remark, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, storeId, tenantId, storeNo, name, CrmSupport.trimToNull(request.region()),
                CrmSupport.trimToNull(request.address()), CrmSupport.trimToNull(request.contactName()),
                CrmSupport.trimToNull(request.contactPhone()), status,
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        audit(tenantId, "CRM_RETAIL_STORE_CREATE", storeId, "新建门店 " + storeNo + " " + name);
        return store(storeId);
    }

    /**
     * 处理相关数据，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 相关数据
     */
    public List<Register> registers(String storeId) {
        String tenantId = CrmSupport.requireTenant();
        requireStore(tenantId, storeId);
        return jdbc.query("""
                SELECT id, tenant_id, store_id, register_no, name, status, remark, created_by, created_at,
                       updated_at FROM crm_retail_register WHERE tenant_id = ? AND store_id = ?
                ORDER BY register_no
                """, CrmRetailRepository.REGISTER_MAPPER, tenantId, storeId).stream()
                .map(this::toRegister).toList();
    }

    /**
     * 创建相关数据，入参依次为存储、请求体。
     *
     * @param storeId 存储
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Register createRegister(String storeId, RegisterRequest request) {
        String tenantId = CrmSupport.requireTenant();
        StoreRow store = requireStore(tenantId, storeId);
        if (!"ACTIVE".equals(store.status())) {
            throw CrmSupport.conflict("门店已停业，不能新增收银台");
        }
        if (request == null) {
            throw ApiException.badRequest("收银台请求不能为空");
        }
        String registerNo = CrmSupport.requireText(request.registerNo(), "收银台编号");
        String name = CrmSupport.requireText(request.name(), "收银台名称");
        Integer duplicate = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_retail_register WHERE tenant_id = ? AND store_id = ?
                    AND register_no = ?
                """, Integer.class, tenantId, storeId, registerNo);
        if (duplicate != null && duplicate > 0) {
            throw CrmSupport.conflict("收银台编号已存在：" + registerNo);
        }
        String status = CrmSupport.enumValue(request.status(),
                CrmRetailSupport.REGISTER_STATUSES, "收银台状态", "ACTIVE");
        Timestamp now = Timestamp.from(Instant.now());
        String registerId = CrmSupport.id("pos");
        jdbc.update("""
                INSERT INTO crm_retail_register (id, tenant_id, store_id, register_no, name, status,
                    remark, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, registerId, tenantId, storeId, registerNo, name, status,
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        audit(tenantId, "CRM_POS_REGISTER_CREATE", registerId,
                "门店 " + storeId + " 新增收银台 " + registerNo);
        return registers(storeId).stream().filter(row -> row.id().equals(registerId)).findFirst()
                .orElseThrow();
    }

    // ---------------------------------------------------------------- 班次与交班

    /**
     * 处理相关数据，入参依次为存储、状态。
     *
     * @param storeId 存储
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Shift> shifts(String storeId, String status) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, shift_no, store_id, store_name, register_id, "
                + "register_no, cashier_id, cashier_name, status, opening_cash, cash_sales, cash_refunds, "
                + "expected_cash, counted_cash, difference_amount, order_count, opened_at, closed_at, closed_by, "
                + "remark, created_by, created_at, updated_at FROM crm_pos_shift WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (storeId != null && !storeId.isBlank()) {
            sql.append(" AND store_id = ?");
            args.add(storeId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(CrmSupport.enumValue(status, CrmRetailSupport.SHIFT_STATUSES, "班次状态", null));
        }
        sql.append(" ORDER BY opened_at DESC");
        return jdbc.query(sql.toString(), CrmRetailRepository.SHIFT_MAPPER, args.toArray()).stream()
                .map(this::toShift).toList();
    }

    /**
     * 开启相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Shift openShift(ShiftRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("开班请求不能为空");
        }
        StoreRow store = requireStore(tenantId, CrmSupport.requireText(request.storeId(), "门店"));
        if (!"ACTIVE".equals(store.status())) {
            throw CrmSupport.conflict("门店已停业，不能开班");
        }
        RegisterRow register = requireRegister(tenantId, store.id(),
                CrmSupport.requireText(request.registerId(), "收银台"));
        if (!"ACTIVE".equals(register.status())) {
            throw CrmSupport.conflict("收银台已停用，不能开班");
        }
        Integer open = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_shift WHERE tenant_id = ? AND register_id = ?
                    AND status = 'OPEN'
                """, Integer.class, tenantId, register.id());
        if (open != null && open > 0) {
            throw CrmSupport.conflict("收银台已有进行中的班次，请先交班");
        }
        BigDecimal openingCash = CrmRetailSupport.nonNegativeAmount(request.openingCash(), "备用金");
        Timestamp now = Timestamp.from(Instant.now());
        String shiftId = CrmSupport.id("shift");
        String shiftNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_pos_shift", "shift_no", "SH");
        jdbc.update("""
                INSERT INTO crm_pos_shift (id, tenant_id, shift_no, store_id, store_name,
                    register_id, register_no, cashier_id, cashier_name, status, opening_cash,
                    cash_sales, cash_refunds, expected_cash, counted_cash, difference_amount,
                    order_count, opened_at, closed_at, closed_by, remark, created_by, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, 0, 0, ?, NULL, NULL, 0, ?, NULL,
                    NULL, ?, ?, ?, ?)
                """, shiftId, tenantId, shiftNo, store.id(), store.name(), register.id(),
                register.registerNo(), CrmSupport.operatorId(), CrmSupport.operatorName(),
                openingCash, openingCash, now, CrmSupport.trimToNull(request.remark()),
                CrmSupport.operatorId(), now, now);
        audit(tenantId, "CRM_POS_SHIFT_OPEN", shiftId, "开班 " + shiftNo);
        return toShift(requireShift(tenantId, shiftId));
    }

    /**
     * 关闭相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Shift closeShift(ShiftCloseRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("交班请求不能为空");
        }
        ShiftRow shift = requireShift(tenantId, CrmSupport.requireText(request.shiftId(), "班次"));
        if (!"OPEN".equals(shift.status())) {
            throw CrmSupport.conflict("班次已交班，不能重复交班");
        }
        BigDecimal countedCash = CrmRetailSupport.nonNegativeAmount(request.countedCash(), "实点现金");
        CashSummary summary = cashSummary(tenantId, shift.id());
        BigDecimal expected = CrmSupport.amount(shift.openingCash()).add(summary.sales())
                .subtract(summary.refunds());
        BigDecimal difference = CrmSupport.amount(countedCash.subtract(expected));
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_pos_shift SET status = 'CLOSED', cash_sales = ?, cash_refunds = ?,
                    expected_cash = ?, counted_cash = ?, difference_amount = ?, order_count = ?,
                    closed_at = ?, closed_by = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'OPEN'
                """, summary.sales(), summary.refunds(), expected, countedCash, difference,
                summary.orderCount(), now, CrmSupport.operatorId(),
                CrmSupport.trimToNull(request.remark()), now, tenantId, shift.id());
        if (updated == 0) {
            throw CrmSupport.conflict("班次状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_POS_SHIFT_CLOSE", shift.id(),
                "交班 " + shift.shiftNo() + " 现金差异 " + difference);
        return toShift(requireShift(tenantId, shift.id()));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dayclose dayclose(DaycloseRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("日结请求不能为空");
        }
        StoreRow store = requireStore(tenantId, CrmSupport.requireText(request.storeId(), "门店"));
        LocalDate businessDate = CrmSupport.date(request.businessDate(), "营业日期", LocalDate.now());
        Integer duplicate = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_dayclose WHERE tenant_id = ? AND store_id = ?
                    AND business_date = ?
                """, Integer.class, tenantId, store.id(), businessDate);
        if (duplicate != null && duplicate > 0) {
            throw CrmSupport.conflict("该门店营业日已完成日结：" + businessDate);
        }
        BigDecimal countedCash = CrmRetailSupport.nonNegativeAmount(request.countedCash(), "实点现金");
        BigDecimal gross = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM crm_pos_order WHERE tenant_id = ?
                    AND store_id = ? AND status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')
                    AND CAST(paid_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal discount = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(discount_amount + promotion_discount_amount), 0)
                FROM crm_pos_order WHERE tenant_id = ? AND store_id = ?
                    AND status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')
                    AND CAST(paid_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        Integer orderCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_order WHERE tenant_id = ? AND store_id = ?
                    AND status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')
                    AND CAST(paid_at AS DATE) = ?
                """, Integer.class, tenantId, store.id(), businessDate);
        BigDecimal refundAmount = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(r.amount), 0) FROM crm_pos_refund r
                JOIN crm_pos_order o ON o.tenant_id = r.tenant_id AND o.id = r.order_id
                WHERE r.tenant_id = ? AND o.store_id = ? AND CAST(r.refunded_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal cashAmount = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(p.amount), 0) FROM crm_pos_payment p
                JOIN crm_pos_order o ON o.tenant_id = p.tenant_id AND o.id = p.order_id
                WHERE p.tenant_id = ? AND o.store_id = ? AND p.method = 'CASH'
                    AND CAST(p.paid_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal cashRefunds = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(r.amount), 0) FROM crm_pos_refund r
                JOIN crm_pos_order o ON o.tenant_id = r.tenant_id AND o.id = r.order_id
                JOIN crm_pos_payment p ON p.tenant_id = r.tenant_id AND p.id = r.payment_id
                WHERE r.tenant_id = ? AND o.store_id = ? AND p.method = 'CASH'
                    AND CAST(r.refunded_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal nonCashAmount = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(p.amount), 0) FROM crm_pos_payment p
                JOIN crm_pos_order o ON o.tenant_id = p.tenant_id AND o.id = p.order_id
                WHERE p.tenant_id = ? AND o.store_id = ? AND p.method <> 'CASH'
                    AND CAST(p.paid_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal openingCash = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(opening_cash), 0) FROM crm_pos_shift WHERE tenant_id = ?
                    AND store_id = ? AND CAST(opened_at AS DATE) = ?
                """, BigDecimal.class, tenantId, store.id(), businessDate));
        BigDecimal expected = CrmSupport.amount(openingCash.add(cashAmount).subtract(cashRefunds));
        BigDecimal difference = CrmSupport.amount(countedCash.subtract(expected));
        BigDecimal net = CrmSupport.amount(gross.subtract(refundAmount));
        Timestamp now = Timestamp.from(Instant.now());
        String daycloseId = CrmSupport.id("dc");
        String daycloseNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_pos_dayclose",
                "dayclose_no", "DC");
        jdbc.update("""
                INSERT INTO crm_pos_dayclose (id, tenant_id, dayclose_no, store_id, store_name,
                    business_date, order_count, gross_amount, discount_amount, refund_amount,
                    net_amount, cash_amount, non_cash_amount, opening_cash, expected_cash,
                    counted_cash, difference_amount, status, closed_by, closed_at, remark,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CLOSED', ?, ?, ?, ?)
                """, daycloseId, tenantId, daycloseNo, store.id(), store.name(), businessDate,
                orderCount == null ? 0 : orderCount, gross, discount, refundAmount, net,
                cashAmount, nonCashAmount, openingCash, expected, countedCash, difference,
                CrmSupport.operatorId(), now, CrmSupport.trimToNull(request.remark()), now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("daycloseId", daycloseId);
        payload.put("daycloseNo", daycloseNo);
        payload.put("tenantId", tenantId);
        payload.put("storeId", store.id());
        payload.put("businessDate", businessDate.toString());
        payload.put("orderCount", orderCount == null ? 0 : orderCount);
        payload.put("grossAmount", gross);
        payload.put("refundAmount", refundAmount);
        payload.put("netAmount", net);
        payload.put("differenceAmount", difference);
        eventPublisher.publish(CrmTopics.POS_DAYCLOSE_COMPLETED,
                CrmTopics.POS_DAYCLOSE_COMPLETED, payload);
        audit(tenantId, "CRM_POS_DAYCLOSE", daycloseId,
                "门店 " + store.id() + " 日结 " + businessDate);
        return toDayclose(requireDayclose(tenantId, daycloseId));
    }

    // ---------------------------------------------------------------- POS 订单

    public PosOrderPage orders(String keyword, String status, String storeId, String page,
                               String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(order_no) LIKE ? OR LOWER(client_order_no) LIKE ?"
                    + " OR LOWER(member_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(CrmSupport.enumValue(status, CrmRetailSupport.POS_STATUSES, "订单状态", null));
        }
        if (storeId != null && !storeId.isBlank()) {
            where.append(" AND store_id = ?");
            args.add(storeId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_pos_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PosOrder> items = jdbc.query("SELECT id, tenant_id, order_no, client_order_no, store_id, store_name, "
                + "register_id, shift_id, member_id, member_name, status, sales_channel, offline_flag, "
                + "subtotal_amount, discount_amount, promotion_discount_amount, total_amount, paid_amount, "
                + "refunded_amount, currency, occurred_at, paid_at, synced_at, cancel_reason, remark, created_by, "
                + "created_at, updated_at FROM crm_pos_order" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                CrmRetailRepository.POS_ORDER_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toPosOrder(tenantId, row, null, null, null)).toList();
        return new PosOrderPage(items, total == null ? 0 : total, currentPage, pageSize,
                CrmRetailSupport.statusCounts(jdbc, "crm_pos_order",
                        List.of("PENDING_PAYMENT", "PAID", "PARTIALLY_REFUNDED", "REFUNDED",
                                "CANCELLED"), tenantId));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public PosOrder order(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        return detail(tenantId, requireOrder(tenantId, orderId));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public PosOrder createOrder(PosOrderRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("POS 订单请求不能为空");
        }
        String clientOrderNo = CrmSupport.trimToNull(request.clientOrderNo());
        boolean offline = Boolean.TRUE.equals(request.offline());
        if (offline && clientOrderNo == null) {
            throw ApiException.badRequest("离线订单必须提供客户端单号 clientOrderNo");
        }
        if (clientOrderNo != null) {
            // 离线补传幂等：命中客户端单号直接返回原单，不重复扣库存、不重复写支付。
            List<PosOrderRow> existing = jdbc.query("""
                    SELECT id, tenant_id, order_no, client_order_no, store_id, store_name, register_id, shift_id,
                           member_id, member_name, status, sales_channel, offline_flag, subtotal_amount,
                           discount_amount, promotion_discount_amount, total_amount, paid_amount, refunded_amount,
                           currency, occurred_at, paid_at, synced_at, cancel_reason, remark, created_by, created_at,
                           updated_at FROM crm_pos_order WHERE tenant_id = ? AND client_order_no = ?
                    """, CrmRetailRepository.POS_ORDER_MAPPER, tenantId, clientOrderNo);
            if (!existing.isEmpty()) {
                return detail(tenantId, existing.get(0));
            }
        }
        StoreRow store = requireStore(tenantId, CrmSupport.requireText(request.storeId(), "门店"));
        if (!"ACTIVE".equals(store.status())) {
            throw CrmSupport.conflict("门店已停业，不能收银");
        }
        ShiftRow shift = resolveShift(tenantId, store, request);
        RegisterRow register = requireRegister(tenantId, store.id(), shift.registerId());
        if (!"ACTIVE".equals(register.status())) {
            throw CrmSupport.conflict("收银台已停用，不能收银");
        }
        String salesChannel = CrmSupport.enumValue(request.salesChannel(),
                CrmRetailSupport.SALES_CHANNELS, "销售渠道", "STORE");
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("POS 订单至少包含一行明细");
        }
        List<PriceLineInput> priceInputs = request.lines().stream()
                .map(line -> new PriceLineInput(line.skuCode(), line.skuName(), line.quantity(),
                        line.unitPrice(), line.listPrice()))
                .toList();
        boolean autoPricing = request.autoPricing() == null || request.autoPricing();
        Instant occurredAt = request.occurredAt() == null || request.occurredAt().isBlank()
                ? Instant.now() : CrmSupport.instant(request.occurredAt(), "交易时间", Instant.now());
        CrmRetailPromotionService.PricePlan plan = autoPricing
                ? promotionService.price(tenantId, store.id(), CrmSupport.trimToNull(
                        request.memberId()), occurredAt, priceInputs, request.promotionIds())
                : noPromotionPlan(priceInputs);
        BigDecimal subtotal = plan.subtotal();
        BigDecimal promotionDiscount = plan.discount();
        BigDecimal manualDiscount = CrmRetailSupport.nonNegativeAmount(request.discountAmount(),
                "手工优惠");
        if (manualDiscount.compareTo(subtotal.subtract(promotionDiscount)) > 0) {
            throw ApiException.badRequest("手工优惠金额超过订单可优惠金额");
        }
        List<BigDecimal> manualWeights = plan.lines().stream().map(PriceLineResult::netAmount)
                .toList();
        List<BigDecimal> manualShares = CrmRetailSupport.allocate(manualDiscount, manualWeights);
        BigDecimal total = CrmSupport.amount(subtotal.subtract(promotionDiscount)
                .subtract(manualDiscount));
        Timestamp now = Timestamp.from(Instant.now());
        String orderId = CrmSupport.id("poso");
        String orderNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_pos_order", "order_no", "POS");
        jdbc.update("""
                INSERT INTO crm_pos_order (id, tenant_id, order_no, client_order_no, store_id,
                    store_name, register_id, shift_id, member_id, member_name, status,
                    sales_channel, offline_flag, subtotal_amount, discount_amount,
                    promotion_discount_amount, total_amount, paid_amount, refunded_amount,
                    currency, occurred_at, paid_at, synced_at, cancel_reason, remark, created_by,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_PAYMENT', ?, ?, ?, ?, ?, ?, 0, 0,
                    ?, ?, NULL, ?, NULL, ?, ?, ?, ?)
                """, orderId, tenantId, orderNo, clientOrderNo, store.id(), store.name(),
                register.id(), shift.id(), CrmSupport.trimToNull(request.memberId()),
                CrmSupport.trimToNull(request.memberName()), salesChannel, offline, subtotal,
                manualDiscount, promotionDiscount, total, CrmSupport.CURRENCY, Timestamp.from(occurredAt),
                offline ? now : null, CrmSupport.trimToNull(request.remark()),
                CrmSupport.operatorId(), now, now);
        for (int i = 0; i < request.lines().size(); i++) {
            PosLineInput input = request.lines().get(i);
            PriceLineResult priced = plan.lines().get(i);
            BigDecimal lineDiscount = manualShares.get(i);
            BigDecimal net = CrmSupport.amount(priced.netAmount().subtract(lineDiscount));
            String lineId = CrmSupport.id("posl");
            jdbc.update("""
                    INSERT INTO crm_pos_order_line (id, tenant_id, order_id, line_no, sku_code,
                        sku_name, unit, quantity, list_price, unit_price, line_amount,
                        discount_amount, promotion_discount_amount, net_amount,
                        refunded_quantity, refunded_amount, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)
                    """, lineId, tenantId, orderId, i + 1, CrmSupport.requireText(input.skuCode(),
                            "SKU"), CrmSupport.trimToNull(input.skuName()) == null
                            ? input.skuCode().trim() : input.skuName().trim(),
                    CrmSupport.trimToNull(input.unit()), priced.quantity(),
                    input.listPrice() == null ? priced.unitPrice()
                            : CrmSupport.unitPrice(input.listPrice(), "原价"),
                    priced.unitPrice(), CrmSupport.amount(priced.lineAmount()), lineDiscount,
                    CrmSupport.amount(priced.discountAmount()), net,
                    CrmSupport.trimToNull(input.remark()), now);
            for (PriceAllocation allocation : priced.allocations()) {
                jdbc.update("""
                        INSERT INTO crm_promo_allocation (id, tenant_id, order_id, order_line_id,
                            campaign_id, campaign_name, rule_id, discount_amount, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, CrmSupport.id("alloc"), tenantId, orderId, lineId,
                        allocation.campaignId(), allocation.campaignName(), allocation.ruleId(),
                        CrmSupport.amount(allocation.discountAmount()), now);
            }
        }
        PosOrderRow created = requireOrder(tenantId, orderId);
        if (request.payments() != null && !request.payments().isEmpty()) {
            applyPayments(tenantId, created, request.payments());
        }
        audit(tenantId, "CRM_POS_ORDER_CREATE", orderId,
                "POS 订单 " + orderNo + " 金额 " + total + (offline ? "（离线补传）" : ""));
        PosOrderRow finalRow = requireOrder(tenantId, orderId);
        indexPosOrder(finalRow);
        return detail(tenantId, finalRow);
    }

    /**
     * 处理相关数据，入参依次为订单标识、payments 入参。
     *
     * @param orderId 订单标识
     *
     * @param payments payments 入参
     *
     * @return 相关数据
     */
    @Transactional
    public PosOrder checkout(String orderId, List<PosPaymentInput> payments) {
        String tenantId = CrmSupport.requireTenant();
        PosOrderRow order = requireOrder(tenantId, orderId);
        applyPayments(tenantId, order, payments == null ? List.of() : payments);
        return detail(tenantId, requireOrder(tenantId, orderId));
    }

    private void applyPayments(String tenantId, PosOrderRow order, List<PosPaymentInput> payments) {
        if (List.of("PAID", "PARTIALLY_REFUNDED", "REFUNDED").contains(order.status())) {
            // 重复支付：仅当提交的支付单全部已存在且金额一致时按幂等返回，否则 409。
            List<PosPaymentRow> existing = payments(tenantId, order.id());
            boolean replay = !payments.isEmpty() && payments.stream().allMatch(input -> {
                String paymentNo = CrmSupport.trimToNull(input.paymentNo());
                return paymentNo != null && existing.stream().anyMatch(row ->
                        row.paymentNo().equals(paymentNo)
                                && CrmSupport.amount(row.amount())
                                .compareTo(CrmSupport.amount(input.amount())) == 0);
            });
            if (replay) {
                return;
            }
            throw CrmSupport.conflict("订单已支付，不能重复支付");
        }
        if (!"PENDING_PAYMENT".equals(order.status())) {
            throw CrmSupport.conflict("当前订单状态不允许支付："
                    + CrmRetailSupport.posStatusLabel(order.status()));
        }
        BigDecimal total = CrmSupport.amount(order.totalAmount());
        BigDecimal paid = BigDecimal.ZERO;
        List<String> paymentNos = new ArrayList<>();
        Timestamp latestPaidAt = null;
        List<PreparedPayment> prepared = new ArrayList<>();
        List<String> seenPaymentNos = new ArrayList<>();
        List<String> seenTransactions = new ArrayList<>();
        for (PosPaymentInput input : payments) {
            if (input == null) {
                continue;
            }
            BigDecimal amount = CrmRetailSupport.nonNegativeAmount(input.amount(), "支付金额");
            String method = CrmSupport.enumValue(input.method(), CrmRetailSupport.POS_PAYMENT_METHODS,
                    "支付方式", "CASH");
            String paymentNo = CrmSupport.trimToNull(input.paymentNo());
            if (paymentNo == null) {
                paymentNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_pos_payment",
                        "payment_no", "PAY", seenPaymentNos);
            }
            String transactionNo = CrmSupport.trimToNull(input.transactionNo());
            if (seenPaymentNos.contains(paymentNo)) {
                throw CrmSupport.conflict("同一请求内支付单号重复：" + paymentNo);
            }
            if (transactionNo != null && seenTransactions.contains(method + ":" + transactionNo)) {
                throw CrmSupport.conflict("同一请求内渠道支付流水重复：" + transactionNo);
            }
            seenPaymentNos.add(paymentNo);
            if (transactionNo != null) {
                seenTransactions.add(method + ":" + transactionNo);
            }
            Timestamp paidAt = input.paidAt() == null || input.paidAt().isBlank()
                    ? Timestamp.from(Instant.now())
                    : Timestamp.from(CrmSupport.instant(input.paidAt(), "支付时间", Instant.now()));
            List<PosPaymentRow> byNo = jdbc.query("""
                    SELECT id, tenant_id, order_id, payment_no, method, amount, status, transaction_no, paid_at,
                           refunded_amount, remark, created_by, created_at,
                           updated_at FROM crm_pos_payment WHERE tenant_id = ? AND payment_no = ?
                    """, CrmRetailRepository.POS_PAYMENT_MAPPER, tenantId, paymentNo);
            if (!byNo.isEmpty()) {
                PosPaymentRow row = byNo.get(0);
                if (row.orderId().equals(order.id())
                        && CrmSupport.amount(row.amount()).compareTo(amount) == 0
                        && row.method().equals(method)) {
                    paid = paid.add(CrmSupport.amount(row.amount()));
                    paymentNos.add(row.paymentNo());
                    latestPaidAt = later(latestPaidAt, row.paidAt());
                    continue;
                }
                throw CrmSupport.conflict("支付单号已存在：" + paymentNo);
            }
            if (transactionNo != null) {
                Integer duplicateTxn = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM crm_pos_payment WHERE tenant_id = ? AND method = ?
                            AND transaction_no = ?
                        """, Integer.class, tenantId, method, transactionNo);
                if (duplicateTxn != null && duplicateTxn > 0) {
                    throw CrmSupport.conflict("渠道支付流水已入账：" + transactionNo);
                }
            }
            prepared.add(new PreparedPayment(paymentNo, method, amount, transactionNo, paidAt,
                    CrmSupport.trimToNull(input.remark())));
            paid = paid.add(amount);
            paymentNos.add(paymentNo);
            latestPaidAt = later(latestPaidAt, paidAt);
        }
        if (paid.compareTo(total) != 0) {
            throw ApiException.badRequest("支付金额与订单应收不一致，应收 " + total + "，实收 " + paid);
        }
        // 先原子扣减库存；任一行不足则抛 409 并回滚整单。
        for (PosLineRow line : lines(tenantId, order.id())) {
            inventoryService.deductForSale(tenantId, order.storeId(), line.skuCode(),
                    line.quantity(), line.skuName());
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (PreparedPayment payment : prepared) {
            jdbc.update("""
                    INSERT INTO crm_pos_payment (id, tenant_id, order_id, payment_no, method,
                        amount, status, transaction_no, paid_at, refunded_amount, remark,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'SUCCESS', ?, ?, 0, ?, ?, ?, ?)
                    """, CrmSupport.id("posp"), tenantId, order.id(), payment.paymentNo(),
                    payment.method(), payment.amount(), payment.transactionNo(), payment.paidAt(),
                    payment.remark(), CrmSupport.operatorId(), now, now);
        }
        Timestamp paidAt = latestPaidAt == null ? now : latestPaidAt;
        int updated = jdbc.update("""
                UPDATE crm_pos_order SET status = 'PAID', paid_amount = ?, paid_at = ?,
                    synced_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                        AND status = 'PENDING_PAYMENT'
                """, total, paidAt, order.offline() ? now : order.syncedAt(),
                now, tenantId, order.id());
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        PosOrderRow paidOrder = requireOrder(tenantId, order.id());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", paidOrder.id());
        payload.put("orderNo", paidOrder.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("storeId", paidOrder.storeId());
        payload.put("registerId", paidOrder.registerId());
        payload.put("shiftId", paidOrder.shiftId());
        payload.put("memberId", paidOrder.memberId());
        payload.put("amount", total);
        payload.put("currency", paidOrder.currency());
        payload.put("paymentNos", paymentNos);
        payload.put("offline", paidOrder.offline());
        payload.put("paidAt", paidAt.toInstant().toString());
        eventPublisher.publish(CrmTopics.POS_ORDER_PAID, CrmTopics.POS_ORDER_PAID, payload);
        audit(tenantId, "CRM_POS_ORDER_PAID", paidOrder.id(),
                "POS 订单 " + paidOrder.orderNo() + " 支付完成，金额 " + total);
    }

    // ---------------------------------------------------------------- 退款冲正

    /**
     * 处理相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PosOrder refund(String orderId, PosRefundRequest request) {
        String tenantId = CrmSupport.requireTenant();
        PosOrderRow order = requireOrder(tenantId, orderId);
        if (!List.of("PAID", "PARTIALLY_REFUNDED").contains(order.status())) {
            throw CrmSupport.conflict("当前订单状态不允许退款："
                    + CrmRetailSupport.posStatusLabel(order.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("退款请求不能为空");
        }
        String reason = CrmSupport.requireText(request.reason(), "退款原因");
        String refundNo = CrmSupport.trimToNull(request.refundNo());
        if (refundNo == null) {
            refundNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_pos_refund", "refund_no",
                    "RF");
        }
        List<PosRefundRow> existing = jdbc.query("""
                SELECT id, tenant_id, refund_no, order_id, payment_id, amount, reason, status, operator_id,
                       operator_name, refunded_at, created_at FROM crm_pos_refund WHERE tenant_id = ? AND refund_no = ?
                """, CrmRetailRepository.POS_REFUND_MAPPER, tenantId, refundNo);
        if (!existing.isEmpty()) {
            return detail(tenantId, order);
        }
        List<PosLineRow> orderLines = lines(tenantId, order.id());
        List<PosRefundLineInput> inputs = request.lines();
        if (inputs == null || inputs.isEmpty()) {
            inputs = orderLines.stream().map(line -> new PosRefundLineInput(line.id(),
                    CrmSupport.qty(line.quantity()).subtract(CrmSupport.qty(
                            line.refundedQuantity())))).toList();
        }
        List<PreparedRefundLine> prepared = new ArrayList<>();
        BigDecimal totalRefund = BigDecimal.ZERO;
        for (PosRefundLineInput input : inputs) {
            PosLineRow line = orderLines.stream()
                    .filter(row -> row.id().equals(input.orderLineId())).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("退款明细不存在："
                            + input.orderLineId()));
            BigDecimal quantity = CrmRetailSupport.positiveQty(input.quantity(), "退款数量");
            BigDecimal remainingQty = CrmSupport.qty(line.quantity())
                    .subtract(CrmSupport.qty(line.refundedQuantity()));
            if (quantity.compareTo(remainingQty) > 0) {
                throw ApiException.badRequest("退款数量超过可退数量：" + line.skuName());
            }
            BigDecimal remainingAmount = CrmSupport.amount(line.netAmount())
                    .subtract(CrmSupport.amount(line.refundedAmount()));
            BigDecimal amount;
            if (quantity.compareTo(remainingQty) == 0) {
                amount = remainingAmount;
            } else {
                amount = CrmSupport.amount(line.netAmount().multiply(quantity)
                        .divide(CrmSupport.qty(line.quantity()), 2, RoundingMode.HALF_UP));
                amount = amount.min(remainingAmount);
            }
            prepared.add(new PreparedRefundLine(line, quantity, amount));
            totalRefund = totalRefund.add(amount);
        }
        totalRefund = CrmSupport.amount(totalRefund);
        if (totalRefund.signum() <= 0) {
            throw ApiException.badRequest("退款金额必须大于 0");
        }
        BigDecimal refundable = CrmSupport.amount(order.paidAmount())
                .subtract(CrmSupport.amount(order.refundedAmount()));
        if (totalRefund.compareTo(refundable) > 0) {
            throw ApiException.badRequest("退款金额超过订单可退金额：" + refundable);
        }
        List<PaymentRefund> paymentRefunds = allocateRefunds(tenantId, order,
                CrmSupport.trimToNull(request.paymentId()), totalRefund);
        Timestamp now = Timestamp.from(Instant.now());
        String refundId = CrmSupport.id("posrf");
        String paymentId = paymentRefunds.size() == 1 ? paymentRefunds.get(0).paymentId() : null;
        jdbc.update("""
                INSERT INTO crm_pos_refund (id, tenant_id, refund_no, order_id, payment_id, amount,
                    reason, status, operator_id, operator_name, refunded_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?)
                """, refundId, tenantId, refundNo, order.id(), paymentId, totalRefund, reason,
                CrmSupport.operatorId(), CrmSupport.operatorName(), now, now);
        for (PreparedRefundLine line : prepared) {
            jdbc.update("""
                    INSERT INTO crm_pos_refund_line (id, tenant_id, refund_id, order_line_id,
                        quantity, amount, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("posrfl"), tenantId, refundId, line.line().id(),
                    line.quantity(), line.amount(), now);
            jdbc.update("""
                    UPDATE crm_pos_order_line SET refunded_quantity = refunded_quantity + ?,
                        refunded_amount = refunded_amount + ?
                    WHERE tenant_id = ? AND id = ?
                    """, line.quantity(), line.amount(), tenantId, line.line().id());
            inventoryService.restoreForRefund(tenantId, order.storeId(), line.line().skuCode(),
                    line.quantity(), line.line().skuName());
        }
        for (PaymentRefund paymentRefund : paymentRefunds) {
            jdbc.update("""
                    UPDATE crm_pos_payment SET refunded_amount = refunded_amount + ?,
                        status = CASE WHEN refunded_amount + ? >= amount THEN 'REFUNDED'
                            ELSE 'PARTIALLY_REFUNDED' END,
                        updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, paymentRefund.amount(), paymentRefund.amount(), now, tenantId,
                    paymentRefund.paymentId());
        }
        BigDecimal refunded = CrmSupport.amount(order.refundedAmount()).add(totalRefund);
        String status = refunded.compareTo(CrmSupport.amount(order.paidAmount())) >= 0
                ? "REFUNDED" : "PARTIALLY_REFUNDED";
        jdbc.update("""
                UPDATE crm_pos_order SET refunded_amount = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, refunded, status, now, tenantId, order.id());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", order.id());
        payload.put("orderNo", order.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("refundId", refundId);
        payload.put("refundNo", refundNo);
        payload.put("storeId", order.storeId());
        payload.put("amount", totalRefund);
        payload.put("currency", order.currency());
        payload.put("reason", reason);
        payload.put("lines", prepared.stream().map(line -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("orderLineId", line.line().id());
            item.put("skuCode", line.line().skuCode());
            item.put("quantity", line.quantity());
            item.put("amount", line.amount());
            return item;
        }).toList());
        payload.put("refundedAt", now.toInstant().toString());
        eventPublisher.publish(CrmTopics.POS_ORDER_REFUNDED, CrmTopics.POS_ORDER_REFUNDED, payload);
        audit(tenantId, "CRM_POS_ORDER_REFUND", order.id(),
                "POS 订单 " + order.orderNo() + " 退款 " + refundNo + "，金额 " + totalRefund);
        return detail(tenantId, requireOrder(tenantId, order.id()));
    }

    private List<PaymentRefund> allocateRefunds(String tenantId, PosOrderRow order,
                                                String paymentId, BigDecimal totalRefund) {
        List<PosPaymentRow> payments = payments(tenantId, order.id());
        if (payments.isEmpty()) {
            throw CrmSupport.conflict("订单没有可退款的支付记录");
        }
        if (paymentId != null) {
            PosPaymentRow payment = payments.stream().filter(row -> row.id().equals(paymentId))
                    .findFirst().orElseThrow(() -> ApiException.badRequest("支付记录不存在"));
            BigDecimal available = CrmSupport.amount(payment.amount())
                    .subtract(CrmSupport.amount(payment.refundedAmount()));
            if (totalRefund.compareTo(available) > 0) {
                throw ApiException.badRequest("退款金额超过该笔支付可退金额：" + available);
            }
            return List.of(new PaymentRefund(payment.id(), totalRefund));
        }
        BigDecimal remaining = totalRefund;
        List<PaymentRefund> result = new ArrayList<>();
        for (PosPaymentRow payment : payments) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal available = CrmSupport.amount(payment.amount())
                    .subtract(CrmSupport.amount(payment.refundedAmount()));
            if (available.signum() <= 0) {
                continue;
            }
            BigDecimal share = remaining.min(available);
            result.add(new PaymentRefund(payment.id(), CrmSupport.amount(share)));
            remaining = remaining.subtract(share);
        }
        if (remaining.signum() > 0) {
            throw ApiException.badRequest("退款金额超过支付记录可退金额");
        }
        return result;
    }

    // ---------------------------------------------------------------- 内部查询与映射

    private ShiftRow resolveShift(String tenantId, StoreRow store, PosOrderRequest request) {
        String shiftId = CrmSupport.trimToNull(request.shiftId());
        if (shiftId != null) {
            ShiftRow shift = requireShift(tenantId, shiftId);
            if (!shift.storeId().equals(store.id())) {
                throw ApiException.badRequest("班次不属于该门店");
            }
            String registerId = CrmSupport.trimToNull(request.registerId());
            if (registerId != null && !registerId.equals(shift.registerId())) {
                throw ApiException.badRequest("班次不属于该收银台");
            }
            if (!"OPEN".equals(shift.status())) {
                throw CrmSupport.conflict("班次已交班，不能继续收银");
            }
            return shift;
        }
        String registerId = CrmSupport.requireText(request.registerId(), "收银台");
        List<ShiftRow> open = jdbc.query("""
                SELECT id, tenant_id, shift_no, store_id, store_name, register_id, register_no, cashier_id,
                       cashier_name, status, opening_cash, cash_sales, cash_refunds, expected_cash, counted_cash,
                       difference_amount, order_count, opened_at, closed_at, closed_by, remark, created_by,
                       created_at, updated_at FROM crm_pos_shift WHERE tenant_id = ? AND store_id = ?
                    AND register_id = ? AND status = 'OPEN'
                """, CrmRetailRepository.SHIFT_MAPPER, tenantId, store.id(), registerId);
        if (open.isEmpty()) {
            throw CrmSupport.conflict("收银台尚未开班，请先开班");
        }
        return open.get(0);
    }

    private CrmRetailPromotionService.PricePlan noPromotionPlan(List<PriceLineInput> inputs) {
        List<PriceLineResult> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (PriceLineInput input : inputs) {
            String skuCode = CrmSupport.requireText(input.skuCode(), "SKU");
            BigDecimal quantity = CrmRetailSupport.positiveQty(input.quantity(), "数量");
            BigDecimal unitPrice = CrmSupport.unitPrice(input.unitPrice(), "单价");
            BigDecimal amount = CrmSupport.money(quantity, unitPrice);
            subtotal = subtotal.add(amount);
            lines.add(new PriceLineResult(skuCode,
                    CrmSupport.trimToNull(input.skuName()) == null ? skuCode : input.skuName().trim(),
                    quantity, unitPrice, amount, CrmSupport.ZERO_AMOUNT, amount, List.of()));
        }
        return new CrmRetailPromotionService.PricePlan(CrmSupport.amount(subtotal),
                CrmSupport.ZERO_AMOUNT, CrmSupport.amount(subtotal), lines, List.of());
    }

    private PosOrder detail(String tenantId, PosOrderRow row) {
        return toPosOrder(tenantId, row, lines(tenantId, row.id()), payments(tenantId, row.id()),
                refunds(tenantId, row.id()));
    }

    private PosOrder toPosOrder(String tenantId, PosOrderRow row, List<PosLineRow> lineRows,
                                List<PosPaymentRow> paymentRows, List<PosRefundRow> refundRows) {
        List<PosOrderLine> lines = lineRows == null ? List.of() : lineRows.stream()
                .map(line -> new PosOrderLine(line.id(), line.lineNo(), line.skuCode(),
                        line.skuName(), line.unit(), CrmSupport.qty(line.quantity()),
                        CrmSupport.qty(line.listPrice()), CrmSupport.qty(line.unitPrice()),
                        CrmSupport.amount(line.lineAmount()),
                        CrmSupport.amount(line.discountAmount()),
                        CrmSupport.amount(line.promotionDiscountAmount()),
                        CrmSupport.amount(line.netAmount()),
                        CrmSupport.qty(line.refundedQuantity()),
                        CrmSupport.amount(line.refundedAmount()), line.remark(),
                        allocations(tenantId, line.id()).stream()
                                .map(allocation -> new PosAllocation(allocation.campaignId(),
                                        allocation.campaignName(), allocation.ruleId(),
                                        CrmSupport.amount(allocation.discountAmount())))
                                .toList()))
                .toList();
        List<PosPayment> payments = paymentRows == null ? List.of() : paymentRows.stream()
                .map(payment -> new PosPayment(payment.id(), payment.paymentNo(), payment.method(),
                        CrmRetailSupport.paymentMethodLabel(payment.method()),
                        CrmSupport.amount(payment.amount()), payment.status(),
                        CrmRetailSupport.paymentStatusLabel(payment.status()),
                        payment.transactionNo(), CrmSupport.iso(payment.paidAt()),
                        CrmSupport.amount(payment.refundedAmount()), payment.remark()))
                .toList();
        List<PosRefund> refunds = refundRows == null ? List.of() : refundRows.stream()
                .map(refund -> new PosRefund(refund.id(), refund.refundNo(), refund.orderId(),
                        refund.paymentId(), CrmSupport.amount(refund.amount()), refund.reason(),
                        refund.status(), refund.operatorId(), refund.operatorName(),
                        CrmSupport.iso(refund.refundedAt()),
                        refundLines(tenantId, refund.id()).stream()
                                .map(line -> new PosRefundLine(line.id(), line.orderLineId(),
                                        skuCode(tenantId, line.orderLineId()),
                                        skuName(tenantId, line.orderLineId()),
                                        CrmSupport.qty(line.quantity()),
                                        CrmSupport.amount(line.amount())))
                                .toList()))
                .toList();
        return new PosOrder(row.id(), row.orderNo(), row.clientOrderNo(), row.storeId(),
                row.storeName(), row.registerId(), row.shiftId(), row.memberId(), row.memberName(),
                row.status(), CrmRetailSupport.posStatusLabel(row.status()), row.salesChannel(),
                CrmRetailSupport.salesChannelLabel(row.salesChannel()), row.offline(),
                CrmSupport.amount(row.subtotalAmount()), CrmSupport.amount(row.discountAmount()),
                CrmSupport.amount(row.promotionDiscountAmount()),
                CrmSupport.amount(row.totalAmount()), CrmSupport.amount(row.paidAmount()),
                CrmSupport.amount(row.refundedAmount()), row.currency(),
                CrmSupport.iso(row.occurredAt()), CrmSupport.iso(row.paidAt()),
                CrmSupport.iso(row.syncedAt()), row.remark(), lines, payments, refunds,
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private List<PosLineRow> lines(String tenantId, String orderId) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, line_no, sku_code, sku_name, unit, quantity, list_price, unit_price,
                       line_amount, discount_amount, promotion_discount_amount, net_amount, refunded_quantity,
                       refunded_amount, remark, created_at FROM crm_pos_order_line WHERE tenant_id = ? AND order_id = ?
                ORDER BY line_no
                """, CrmRetailRepository.POS_LINE_MAPPER, tenantId, orderId);
    }

    private List<PosPaymentRow> payments(String tenantId, String orderId) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, payment_no, method, amount, status, transaction_no, paid_at,
                       refunded_amount, remark, created_by, created_at,
                       updated_at FROM crm_pos_payment WHERE tenant_id = ? AND order_id = ?
                ORDER BY paid_at, payment_no
                """, CrmRetailRepository.POS_PAYMENT_MAPPER, tenantId, orderId);
    }

    private List<PosRefundRow> refunds(String tenantId, String orderId) {
        return jdbc.query("""
                SELECT id, tenant_id, refund_no, order_id, payment_id, amount, reason, status, operator_id,
                       operator_name, refunded_at, created_at FROM crm_pos_refund WHERE tenant_id = ? AND order_id = ?
                ORDER BY refunded_at, refund_no
                """, CrmRetailRepository.POS_REFUND_MAPPER, tenantId, orderId);
    }

    private List<PosRefundLineRow> refundLines(String tenantId, String refundId) {
        return jdbc.query("""
                SELECT id, tenant_id, refund_id, order_line_id, quantity, amount,
                created_at FROM crm_pos_refund_line WHERE tenant_id = ? AND refund_id = ?
                ORDER BY id
                """, CrmRetailRepository.POS_REFUND_LINE_MAPPER, tenantId, refundId);
    }

    private List<AllocationRow> allocations(String tenantId, String orderLineId) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, order_line_id, campaign_id, campaign_name, rule_id, discount_amount,
                       created_at FROM crm_promo_allocation WHERE tenant_id = ? AND order_line_id = ?
                ORDER BY created_at, id
                """, CrmRetailRepository.ALLOCATION_MAPPER, tenantId, orderLineId);
    }

    private String skuCode(String tenantId, String lineId) {
        return jdbc.query("SELECT sku_code FROM crm_pos_order_line WHERE tenant_id = ? AND id = ?",
                (rs, i) -> rs.getString("sku_code"), tenantId, lineId).stream().findFirst()
                .orElse(null);
    }

    private String skuName(String tenantId, String lineId) {
        return jdbc.query("SELECT sku_name FROM crm_pos_order_line WHERE tenant_id = ? AND id = ?",
                (rs, i) -> rs.getString("sku_name"), tenantId, lineId).stream().findFirst()
                .orElse(null);
    }

    private PosOrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_no, client_order_no, store_id, store_name, register_id, "
                + "shift_id, member_id, member_name, status, sales_channel, offline_flag, subtotal_amount, "
                + "discount_amount, promotion_discount_amount, total_amount, paid_amount, refunded_amount, currency, "
                + "occurred_at, paid_at, synced_at, cancel_reason, remark, created_by, created_at, "
                + "updated_at FROM crm_pos_order WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.POS_ORDER_MAPPER, tenantId, orderId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("POS 订单不存在"));
    }

    private StoreRow requireStore(String tenantId, String storeId) {
        return jdbc.query("SELECT id, tenant_id, store_no, name, region, address, contact_name, contact_phone, "
                + "status, remark, created_by, created_at, "
                + "updated_at FROM crm_retail_store WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.STORE_MAPPER, tenantId, storeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("门店不存在：" + storeId));
    }

    private RegisterRow requireRegister(String tenantId, String storeId, String registerId) {
        return jdbc.query("""
                SELECT id, tenant_id, store_id, register_no, name, status, remark, created_by, created_at,
                       updated_at FROM crm_retail_register WHERE tenant_id = ? AND store_id = ? AND id = ?
                """, CrmRetailRepository.REGISTER_MAPPER, tenantId, storeId, registerId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("收银台不存在：" + registerId));
    }

    private ShiftRow requireShift(String tenantId, String shiftId) {
        return jdbc.query("SELECT id, tenant_id, shift_no, store_id, store_name, register_id, register_no, "
                + "cashier_id, cashier_name, status, opening_cash, cash_sales, cash_refunds, expected_cash, "
                + "counted_cash, difference_amount, order_count, opened_at, closed_at, closed_by, remark, "
                + "created_by, created_at, updated_at FROM crm_pos_shift WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.SHIFT_MAPPER, tenantId, shiftId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("班次不存在"));
    }

    private DaycloseRow requireDayclose(String tenantId, String daycloseId) {
        return jdbc.query("SELECT id, tenant_id, dayclose_no, store_id, store_name, business_date, order_count, "
                + "gross_amount, discount_amount, refund_amount, net_amount, cash_amount, non_cash_amount, "
                + "opening_cash, expected_cash, counted_cash, difference_amount, status, closed_by, closed_at, "
                + "remark, created_at FROM crm_pos_dayclose WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.DAYCLOSE_MAPPER, tenantId, daycloseId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("日结单不存在"));
    }

    private CashSummary cashSummary(String tenantId, String shiftId) {
        BigDecimal sales = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(p.amount), 0) FROM crm_pos_payment p
                JOIN crm_pos_order o ON o.tenant_id = p.tenant_id AND o.id = p.order_id
                WHERE p.tenant_id = ? AND o.shift_id = ? AND p.method = 'CASH'
                """, BigDecimal.class, tenantId, shiftId));
        BigDecimal refunds = amount(jdbc.queryForObject("""
                SELECT COALESCE(SUM(p.refunded_amount), 0) FROM crm_pos_payment p
                JOIN crm_pos_order o ON o.tenant_id = p.tenant_id AND o.id = p.order_id
                WHERE p.tenant_id = ? AND o.shift_id = ? AND p.method = 'CASH'
                """, BigDecimal.class, tenantId, shiftId));
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_order WHERE tenant_id = ? AND shift_id = ?
                    AND status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')
                """, Integer.class, tenantId, shiftId);
        return new CashSummary(sales, refunds, count == null ? 0 : count);
    }

    private Store toStore(String tenantId, StoreRow row) {
        Integer registerCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_retail_register WHERE tenant_id = ? AND store_id = ?
                """, Integer.class, tenantId, row.id());
        return new Store(row.id(), row.storeNo(), row.name(), row.region(), row.address(),
                row.contactName(), row.contactPhone(), row.status(),
                CrmRetailSupport.storeStatusLabel(row.status()), row.remark(),
                registerCount == null ? 0 : registerCount, CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private Register toRegister(RegisterRow row) {
        return new Register(row.id(), row.storeId(), row.registerNo(), row.name(), row.status(),
                CrmRetailSupport.registerStatusLabel(row.status()), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private Shift toShift(ShiftRow row) {
        return new Shift(row.id(), row.shiftNo(), row.storeId(), row.storeName(), row.registerId(),
                row.registerNo(), row.cashierId(), row.cashierName(), row.status(),
                CrmRetailSupport.shiftStatusLabel(row.status()),
                CrmSupport.amount(row.openingCash()), CrmSupport.amount(row.cashSales()),
                CrmSupport.amount(row.cashRefunds()), CrmSupport.amount(row.expectedCash()),
                row.countedCash() == null ? null : CrmSupport.amount(row.countedCash()),
                row.differenceAmount() == null ? null : CrmSupport.amount(row.differenceAmount()),
                row.orderCount(), CrmSupport.iso(row.openedAt()), CrmSupport.iso(row.closedAt()),
                row.closedBy(), row.remark());
    }

    private Dayclose toDayclose(DaycloseRow row) {
        return new Dayclose(row.id(), row.daycloseNo(), row.storeId(), row.storeName(),
                CrmSupport.dateText(row.businessDate()), row.orderCount(),
                CrmSupport.amount(row.grossAmount()), CrmSupport.amount(row.discountAmount()),
                CrmSupport.amount(row.refundAmount()), CrmSupport.amount(row.netAmount()),
                CrmSupport.amount(row.cashAmount()), CrmSupport.amount(row.nonCashAmount()),
                CrmSupport.amount(row.openingCash()), CrmSupport.amount(row.expectedCash()),
                CrmSupport.amount(row.countedCash()), CrmSupport.amount(row.differenceAmount()),
                row.status(), row.closedBy(), CrmSupport.iso(row.closedAt()), row.remark());
    }

    private static BigDecimal amount(BigDecimal value) {
        return CrmSupport.amount(value);
    }

    private static Timestamp later(Timestamp current, Timestamp candidate) {
        if (candidate == null) {
            return current;
        }
        return current == null || candidate.after(current) ? candidate : current;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_pos_order",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    /**
     * 统一搜索索引投影（crm POS 订单）：订单号/门店/会员可检索，权限点 crm:pos:read，
     * 单元 CRM-V01；金额取订单总额，支持金额区间过滤。POS 订单无 version 列，
     * 以创建时间秒级时间戳作为外部版本，保证同一 docId 幂等收敛。
     */
    private void indexPosOrder(PosOrderRow order) {
        String summary = order.storeName() + " · " + CrmSupport.amount(order.totalAmount())
                + " " + order.currency();
        Map<String, Object> doc = SearchIndexEvents.document("crm.pos_order", order.id(),
                order.orderNo(), summary, "CRM-V01", "crm:pos:read");
        SearchIndexEvents.with(doc, "body", "渠道 " + order.salesChannel()
                + " 会员 " + (order.memberName() == null ? "-" : order.memberName())
                + " 收银台 " + order.registerId());
        SearchIndexEvents.with(doc, "ownerId", TenantContext.userId());
        SearchIndexEvents.with(doc, "orgId", order.storeId());
        SearchIndexEvents.with(doc, "orgPath", order.storeId() == null ? null : "/" + order.storeId());
        SearchIndexEvents.with(doc, "status", order.status());
        SearchIndexEvents.with(doc, "amount", CrmSupport.amount(order.totalAmount()));
        SearchIndexEvents.with(doc, "currency", order.currency());
        SearchIndexEvents.with(doc, "keywords", SearchIndexEvents.keywords(order.orderNo(),
                order.storeName(), order.memberName()));
        SearchIndexEvents.with(doc, "url", "/apps/pos?tab=orders&id=" + order.id());
        doc.put("version", Math.max(1, order.createdAt() == null ? 1
                : order.createdAt().getTime() / 1000));
        doc.put("updatedAt", (order.updatedAt() == null ? Instant.now() : order.updatedAt().toInstant())
                .toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }

    private record PreparedPayment(String paymentNo, String method, BigDecimal amount,
                                   String transactionNo, Timestamp paidAt, String remark) {
    }

    private record PreparedRefundLine(PosLineRow line, BigDecimal quantity, BigDecimal amount) {
    }

    private record PaymentRefund(String paymentId, BigDecimal amount) {
    }

    private record CashSummary(BigDecimal sales, BigDecimal refunds, int orderCount) {
    }
}
