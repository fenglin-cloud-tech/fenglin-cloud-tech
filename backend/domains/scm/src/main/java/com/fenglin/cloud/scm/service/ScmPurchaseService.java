package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmRepository;
import com.fenglin.cloud.scm.dao.ScmRepository.OrderLineRow;
import com.fenglin.cloud.scm.dao.ScmRepository.OrderRow;
import com.fenglin.cloud.scm.dao.ScmRepository.PriceRow;
import com.fenglin.cloud.scm.dao.ScmRepository.QuoteLineRow;
import com.fenglin.cloud.scm.dao.ScmRepository.QuoteRow;
import com.fenglin.cloud.scm.dao.ScmRepository.ReceiptLineRow;
import com.fenglin.cloud.scm.dao.ScmRepository.ReceiptRow;
import com.fenglin.cloud.scm.dao.ScmRepository.RequisitionLineRow;
import com.fenglin.cloud.scm.dao.ScmRepository.RequisitionRow;
import com.fenglin.cloud.scm.dao.ScmRepository.RfqRow;
import com.fenglin.cloud.scm.dao.ScmRepository.SupplierRow;
import com.fenglin.cloud.scm.dto.ScmDtos.AwardRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.GoodsReceipt;
import com.fenglin.cloud.scm.dto.ScmDtos.OrderLineInput;
import com.fenglin.cloud.scm.dto.ScmDtos.PriceRecord;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrder;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrderLine;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrderPage;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrderRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Quote;
import com.fenglin.cloud.scm.dto.ScmDtos.QuoteLine;
import com.fenglin.cloud.scm.dto.ScmDtos.QuoteLineInput;
import com.fenglin.cloud.scm.dto.ScmDtos.QuoteRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptLine;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptLineInput;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptPage;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Requisition;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionLine;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionLineInput;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionPage;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Rfq;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqDetail;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqPage;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * 采购管理：请购单 → 询价比价 → 采购订单 → 收货/退货，含审批流与状态机；
 * 价格库与历史价；可选关联 GRC 合同（仅保存 contractId，不跨域写）。
 *
 * <p>状态机：请购 DRAFT→PENDING→APPROVED；询价 DRAFT→QUOTING→EVALUATED；
 * 订单 DRAFT→PENDING→APPROVED→PARTIALLY_RECEIVED→RECEIVED；取消仅限未收货订单。
 * 收货确认同库同事务更新库存与移动加权平均成本，并发布
 * {@code fl.scm.goods.receipt.v1}；重复确认返回 409，不重复投递事件。</p>
 */
@Service
public class ScmPurchaseService {

    private static final BigDecimal VAT_RATE = new BigDecimal("0.13");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ScmSupplierService supplierService;
    private final ScmInventoryService inventoryService;
    private final ScmIntegrationClient integration;
    private final boolean budgetCheckEnabled;
    private final String budgetAccountCode;

    public ScmPurchaseService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                              AuditClient auditClient, ScmSupplierService supplierService,
                              ScmInventoryService inventoryService,
                              ScmIntegrationClient integration,
                              @Value(
                                      "${fl.scm.budget-check-enabled:false}")
                              boolean budgetCheckEnabled,
                              @Value(
                                      "${fl.scm.budget-account-code:1401}")
                              String budgetAccountCode) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.supplierService = supplierService;
        this.inventoryService = inventoryService;
        this.integration = integration;
        this.budgetCheckEnabled = budgetCheckEnabled;
        this.budgetAccountCode = budgetAccountCode;
    }

    // ---------------------------------------------------------------- 请购单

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
    public RequisitionPage requisitions(String keyword, String status, String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(requisition_no) LIKE ? OR LOWER(title) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_purchase_requisition" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Requisition> items = jdbc.query("SELECT id, tenant_id, requisition_no, title, department_id, "
                + "department_name, applicant, required_date, status, currency, total_amount, remark, submitted_by, "
                + "submitted_at, approved_by, approved_at, reject_reason, created_at, "
                + "updated_at FROM scm_purchase_requisition" + where
                        + " ORDER BY requisition_no DESC LIMIT ? OFFSET ?",
                ScmRepository.REQUISITION_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toRequisition(row, false)).toList();
        return new RequisitionPage(items, total == null ? 0 : total, currentPage, pageSize,
                requisitionStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为requisitionId 入参。
     *
     * @param requisitionId requisitionId 入参
     *
     * @return 相关数据
     */
    public Requisition requisition(String requisitionId) {
        String tenantId = ScmSupport.requireTenant();
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition createRequisition(RequisitionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String title = ScmSupport.requireText(request.title(), "请购标题");
        List<RequisitionLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("请购单至少需要一行明细");
        }
        String id = ScmSupport.id("req");
        String no = nextNo(tenantId, "scm_purchase_requisition", "requisition_no", "PR");
        Timestamp now = Timestamp.from(Instant.now());
        List<BigDecimal[]> computed = new ArrayList<>();
        BigDecimal total = ScmSupport.ZERO_AMOUNT;
        for (RequisitionLineInput input : inputs) {
            BigDecimal quantity = validateQuantity(input.quantity(), "请购数量");
            BigDecimal price = ScmSupport.price(input.estimatedUnitPrice());
            if (price.signum() < 0) {
                throw ApiException.badRequest("预估单价不能为负");
            }
            BigDecimal amount = ScmSupport.amount(quantity, price);
            total = total.add(amount);
            computed.add(new BigDecimal[]{quantity, price, amount});
        }
        jdbc.update("""
                INSERT INTO scm_purchase_requisition (id, tenant_id, requisition_no, title,
                    department_id, department_name, applicant, required_date, status, currency,
                    total_amount, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                """, id, tenantId, no, title, ScmSupport.trimToNull(request.departmentId()),
                ScmSupport.trimToNull(request.departmentName()), ScmSupport.trimToNull(request.applicant()),
                ScmSupport.date(request.requiredDate(), "需求日期", null),
                ScmSupport.trimToNull(request.currency()) == null ? ScmSupport.CURRENCY
                        : request.currency().trim().toUpperCase(),
                ScmSupport.amount(total), ScmSupport.trimToNull(request.remark()), now, now);
        insertRequisitionLines(tenantId, id, inputs, computed, now);
        audit(tenantId, "SCM_REQUISITION_CREATE", id, "新建请购单 " + no + "，合计=" + total);
        return toRequisition(requireRequisition(tenantId, id), true);
    }

    /**
     * 更新相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition updateRequisition(String requisitionId, RequisitionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow row = requireRequisition(tenantId, requisitionId);
        if (!"DRAFT".equals(row.status())) {
            throw ScmSupport.conflict("只有草稿请购单可以修改，当前状态："
                    + ScmSupport.requisitionStatusLabel(row.status()));
        }
        List<RequisitionLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("请购单至少需要一行明细");
        }
        List<BigDecimal[]> computed = new ArrayList<>();
        BigDecimal total = ScmSupport.ZERO_AMOUNT;
        for (RequisitionLineInput input : inputs) {
            BigDecimal quantity = validateQuantity(input.quantity(), "请购数量");
            BigDecimal price = ScmSupport.price(input.estimatedUnitPrice());
            if (price.signum() < 0) {
                throw ApiException.badRequest("预估单价不能为负");
            }
            BigDecimal amount = ScmSupport.amount(quantity, price);
            total = total.add(amount);
            computed.add(new BigDecimal[]{quantity, price, amount});
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_purchase_requisition SET title = ?, department_id = ?, department_name = ?,
                    applicant = ?, required_date = ?, total_amount = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, request.title() == null || request.title().isBlank() ? row.title()
                        : request.title().trim(),
                request.departmentId() == null ? row.departmentId()
                        : ScmSupport.trimToNull(request.departmentId()),
                request.departmentName() == null ? row.departmentName()
                        : ScmSupport.trimToNull(request.departmentName()),
                request.applicant() == null ? row.applicant()
                        : ScmSupport.trimToNull(request.applicant()),
                ScmSupport.date(request.requiredDate(), "需求日期", row.requiredDate()),
                ScmSupport.amount(total),
                request.remark() == null ? row.remark() : ScmSupport.trimToNull(request.remark()),
                now, tenantId, requisitionId);
        jdbc.update("DELETE FROM scm_purchase_requisition_line WHERE tenant_id = ? AND requisition_id = ?",
                tenantId, requisitionId);
        insertRequisitionLines(tenantId, requisitionId, inputs, computed, now);
        audit(tenantId, "SCM_REQUISITION_UPDATE", requisitionId, "修改请购单 " + row.requisitionNo());
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    /**
     * 提交相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition submitRequisition(String requisitionId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow row = requireRequisition(tenantId, requisitionId);
        if (!"DRAFT".equals(row.status()) && !"REJECTED".equals(row.status())) {
            throw ScmSupport.conflict("只有草稿或已驳回请购单可以提交，当前状态："
                    + ScmSupport.requisitionStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_requisition SET status = 'PENDING', submitted_by = ?,
                    submitted_at = ?, reject_reason = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'REJECTED')
                """, ScmSupport.operatorId(), now, now, tenantId, requisitionId);
        if (updated == 0) {
            throw ScmSupport.conflict("请购单状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_REQUISITION_SUBMIT", requisitionId,
                "提交请购单 " + row.requisitionNo());
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    /**
     * 审批通过相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition approveRequisition(String requisitionId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow row = requireRequisition(tenantId, requisitionId);
        if (!"PENDING".equals(row.status())) {
            throw ScmSupport.conflict("只有待审批请购单可以审批通过，当前状态："
                    + ScmSupport.requisitionStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_requisition SET status = 'APPROVED', approved_by = ?,
                    approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, ScmSupport.operatorId(), now, now, tenantId, requisitionId);
        if (updated == 0) {
            throw ScmSupport.conflict("请购单状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_REQUISITION_APPROVE", requisitionId,
                "审批通过请购单 " + row.requisitionNo());
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    /**
     * 驳回相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition rejectRequisition(String requisitionId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow row = requireRequisition(tenantId, requisitionId);
        if (!"PENDING".equals(row.status())) {
            throw ScmSupport.conflict("只有待审批请购单可以驳回，当前状态："
                    + ScmSupport.requisitionStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_requisition SET status = 'REJECTED', reject_reason = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, request == null || ScmSupport.trimToNull(request.reason()) == null
                        ? "请购信息不完整" : request.reason().trim(), now, tenantId, requisitionId);
        if (updated == 0) {
            throw ScmSupport.conflict("请购单状态已变化，请刷新后重试");
        }
        audit(tenantId, "SCM_REQUISITION_REJECT", requisitionId,
                "驳回请购单 " + row.requisitionNo());
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    /**
     * 关闭相关数据，入参依次为requisitionId 入参、请求体。
     *
     * @param requisitionId requisitionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Requisition closeRequisition(String requisitionId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow row = requireRequisition(tenantId, requisitionId);
        if (!"APPROVED".equals(row.status())) {
            throw ScmSupport.conflict("只有已审批请购单可以关闭，当前状态："
                    + ScmSupport.requisitionStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE scm_purchase_requisition SET status = 'CLOSED', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, requisitionId);
        audit(tenantId, "SCM_REQUISITION_CLOSE", requisitionId,
                "关闭请购单 " + row.requisitionNo());
        return toRequisition(requireRequisition(tenantId, requisitionId), true);
    }

    // ---------------------------------------------------------------- 询价比价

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
    public RfqPage rfqs(String keyword, String status, String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(r.rfq_no) LIKE ? OR LOWER(r.title) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_purchase_rfq r" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Rfq> items = jdbc.query("SELECT r.*,"
                        + " (SELECT COUNT(*) FROM scm_purchase_quote q WHERE q.tenant_id = r.tenant_id"
                        + "   AND q.rfq_id = r.id) AS quote_count FROM scm_purchase_rfq r" + where
                        + " ORDER BY r.rfq_no DESC LIMIT ? OFFSET ?",
                (rs, i) -> new Rfq(rs.getString("id"), rs.getString("rfq_no"),
                        rs.getString("requisition_id"), requisitionNo(tenantId,
                        rs.getString("requisition_id")), rs.getString("title"),
                        rs.getString("status"), ScmSupport.rfqStatusLabel(rs.getString("status")),
                        ScmSupport.dateText(rs.getDate("deadline") == null ? null
                                : rs.getDate("deadline").toLocalDate()),
                        rs.getString("buyer"), rs.getString("awarded_supplier_id"),
                        rs.getString("awarded_supplier_name"), rs.getString("awarded_quote_id"),
                        rs.getString("remark"), rs.getInt("quote_count"),
                        ScmSupport.iso(rs.getTimestamp("created_at")),
                        ScmSupport.iso(rs.getTimestamp("updated_at"))),
                pageArgs.toArray()).stream().toList();
        return new RfqPage(items, total == null ? 0 : total, currentPage, pageSize,
                rfqStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为rfqId 入参。
     *
     * @param rfqId rfqId 入参
     *
     * @return 相关数据
     */
    public RfqDetail rfq(String rfqId) {
        String tenantId = ScmSupport.requireTenant();
        RfqRow row = requireRfq(tenantId, rfqId);
        List<Quote> quotes = jdbc.query("SELECT id, tenant_id, rfq_id, supplier_id, supplier_name, quote_no, "
                + "lead_days, valid_until, total_amount, selected, status, remark, "
                + "created_at FROM scm_purchase_quote WHERE tenant_id = ?"
                        + " AND rfq_id = ? ORDER BY total_amount", ScmRepository.QUOTE_MAPPER, tenantId,
                rfqId).stream().map(quote -> toQuote(quote, true)).toList();
        return new RfqDetail(toRfq(row, quotes.size()), quotes);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Rfq createRfq(RfqRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RequisitionRow requisition = requireRequisition(tenantId,
                ScmSupport.requireText(request.requisitionId(), "请购单"));
        if (!"APPROVED".equals(requisition.status())) {
            throw ApiException.unprocessable("只有已审批请购单可以发起询价，当前状态："
                    + ScmSupport.requisitionStatusLabel(requisition.status()));
        }
        String id = ScmSupport.id("rfq");
        String no = nextNo(tenantId, "scm_purchase_rfq", "rfq_no", "RFQ");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_purchase_rfq (id, tenant_id, rfq_no, requisition_id, title, status,
                    deadline, buyer, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                """, id, tenantId, no, requisition.id(),
                request.title() == null || request.title().isBlank()
                        ? requisition.title() : request.title().trim(),
                ScmSupport.date(request.deadline(), "报价截止日期", null),
                ScmSupport.trimToNull(request.buyer()), ScmSupport.trimToNull(request.remark()),
                now, now);
        audit(tenantId, "SCM_RFQ_CREATE", id, "新建询价单 " + no);
        return toRfq(requireRfq(tenantId, id), 0);
    }

    /**
     * 新增报价，入参依次为rfqId 入参、请求体。
     *
     * @param rfqId rfqId 入参
     *
     * @param request 请求体
     *
     * @return 报价
     */
    @Transactional
    public Quote addQuote(String rfqId, QuoteRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RfqRow rfq = requireRfq(tenantId, rfqId);
        if (!"DRAFT".equals(rfq.status()) && !"QUOTING".equals(rfq.status())) {
            throw ScmSupport.conflict("只有草稿或报价中的询价单可以录入报价，当前状态："
                    + ScmSupport.rfqStatusLabel(rfq.status()));
        }
        SupplierRow supplier = supplierService.requireUsableSupplier(tenantId,
                ScmSupport.requireText(request.supplierId(), "供应商"));
        List<QuoteLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("报价至少需要一行明细");
        }
        List<BigDecimal[]> computed = new ArrayList<>();
        BigDecimal total = ScmSupport.ZERO_AMOUNT;
        for (QuoteLineInput input : inputs) {
            BigDecimal quantity = validateQuantity(input.quantity(), "报价数量");
            BigDecimal price = ScmSupport.price(input.unitPrice());
            if (price.signum() <= 0) {
                throw ApiException.badRequest("报价单价必须大于 0");
            }
            BigDecimal amount = ScmSupport.amount(quantity, price);
            total = total.add(amount);
            computed.add(new BigDecimal[]{quantity, price, amount});
        }
        String quoteId = ScmSupport.id("quote");
        String quoteNo = ScmSupport.trimToNull(request.quoteNo()) == null
                ? nextNo(tenantId, "scm_purchase_quote", "quote_no", "QT") : request.quoteNo().trim();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_purchase_quote (id, tenant_id, rfq_id, supplier_id, supplier_name,
                    quote_no, lead_days, valid_until, total_amount, selected, status, remark,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, 'SUBMITTED', ?, ?)
                """, quoteId, tenantId, rfqId, supplier.id(), supplier.name(), quoteNo,
                ScmSupport.intValue(request.leadDays(), 7, "交期天数", 0, 365),
                ScmSupport.date(request.validUntil(), "报价有效期", null), ScmSupport.amount(total),
                ScmSupport.trimToNull(request.remark()), now);
        int lineNo = 1;
        for (int index = 0; index < inputs.size(); index++) {
            QuoteLineInput input = inputs.get(index);
            BigDecimal[] values = computed.get(index);
            jdbc.update("""
                    INSERT INTO scm_purchase_quote_line (id, tenant_id, quote_id, material_id,
                        material_code, material_name, unit, quantity, unit_price, amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("quotel"), tenantId, quoteId,
                    ScmSupport.trimToNull(input.materialId()),
                    ScmSupport.requireText(input.materialCode(), "物料编码"),
                    ScmSupport.requireText(input.materialName(), "物料名称"),
                    ScmSupport.trimToNull(input.unit()) == null ? "个" : input.unit().trim(),
                    values[0], values[1], values[2]);
            recordPrice(tenantId, input.materialId(), input.materialCode().trim(),
                    input.materialName().trim(), supplier.id(), supplier.name(), values[1],
                    LocalDate.now(), ScmSupport.date(request.validUntil(), "报价有效期", null),
                    "RFQ", quoteId, now);
            lineNo++;
        }
        if ("DRAFT".equals(rfq.status())) {
            jdbc.update("UPDATE scm_purchase_rfq SET status = 'QUOTING', updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", now, tenantId, rfqId);
        }
        audit(tenantId, "SCM_RFQ_QUOTE", quoteId,
                "询价单 " + rfq.rfqNo() + " 录入报价 " + quoteNo + "，合计=" + total);
        return toQuote(jdbc.query("SELECT id, tenant_id, rfq_id, supplier_id, supplier_name, quote_no, lead_days, "
                + "valid_until, total_amount, selected, status, remark, "
                + "created_at FROM scm_purchase_quote WHERE tenant_id = ? AND id = ?",
                ScmRepository.QUOTE_MAPPER, tenantId, quoteId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("报价不存在：" + quoteId)), true);
    }

    /**
     * 比价定标：选定报价后询价单进入 EVALUATED，并生成草稿采购订单（价格取选定报价）。
     */
    @Transactional
    public PurchaseOrder award(String rfqId, AwardRequest request) {
        String tenantId = ScmSupport.requireTenant();
        RfqRow rfq = requireRfq(tenantId, rfqId);
        if (!"QUOTING".equals(rfq.status()) && !"DRAFT".equals(rfq.status())) {
            throw ScmSupport.conflict("只有草稿或报价中的询价单可以定标，当前状态："
                    + ScmSupport.rfqStatusLabel(rfq.status()));
        }
        String quoteId = ScmSupport.requireText(request == null ? null : request.quoteId(), "报价");
        QuoteRow quote = jdbc.query("SELECT id, tenant_id, rfq_id, supplier_id, supplier_name, quote_no, lead_days, "
                + "valid_until, total_amount, selected, status, remark, created_at FROM scm_purchase_quote"
                        + " WHERE tenant_id = ? AND rfq_id = ? AND id = ?", ScmRepository.QUOTE_MAPPER,
                tenantId, rfqId, quoteId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("报价不存在或不属于该询价单：" + quoteId));
        List<QuoteLineRow> quoteLines = quoteLines(tenantId, quoteId);
        if (quoteLines.isEmpty()) {
            throw ApiException.unprocessable("选定报价没有明细，无法生成订单");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE scm_purchase_quote SET selected = FALSE, status = 'NOT_SELECTED'"
                + " WHERE tenant_id = ? AND rfq_id = ? AND id <> ?", tenantId, rfqId, quoteId);
        jdbc.update("UPDATE scm_purchase_quote SET selected = TRUE, status = 'SELECTED'"
                + " WHERE tenant_id = ? AND id = ?", tenantId, quoteId);
        jdbc.update("""
                UPDATE scm_purchase_rfq SET status = 'EVALUATED', awarded_supplier_id = ?,
                    awarded_supplier_name = ?, awarded_quote_id = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, quote.supplierId(), quote.supplierName(), quoteId,
                request == null || request.remark() == null ? rfq.remark() : request.remark().trim(),
                now, tenantId, rfqId);
        RequisitionRow requisition = requireRequisition(tenantId, rfq.requisitionId());
        String orderId = ScmSupport.id("po");
        String orderNo = nextNo(tenantId, "scm_purchase_order", "order_no", "PO");
        BigDecimal net = quote.totalAmount();
        BigDecimal tax = ScmSupport.amount(net.multiply(VAT_RATE));
        jdbc.update("""
                INSERT INTO scm_purchase_order (id, tenant_id, order_no, requisition_id, rfq_id,
                    supplier_id, supplier_code, supplier_name, contract_id, order_date,
                    expected_date, status, currency, amount_net, tax_amount, total_amount,
                    payment_terms, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, 'DRAFT', ?, ?, ?, ?, NULL, ?, ?, ?)
                """, orderId, tenantId, orderNo, requisition.id(), rfqId, quote.supplierId(),
                supplierCode(tenantId, quote.supplierId()), quote.supplierName(), LocalDate.now(),
                LocalDate.now().plusDays(quote.leadDays()), requisition.currency(),
                ScmSupport.amount(net), tax, ScmSupport.amount(net.add(tax)),
                "由询价单 " + rfq.rfqNo() + " 定标生成", now, now);
        int lineNo = 1;
        for (QuoteLineRow line : quoteLines) {
            jdbc.update("""
                    INSERT INTO scm_purchase_order_line (id, tenant_id, order_id, line_no,
                        material_id, material_code, material_name, unit, quantity, received_quantity,
                        unit_price, amount, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?)
                    """, ScmSupport.id("pol"), tenantId, orderId, lineNo++, line.materialId(),
                    line.materialCode(), line.materialName(), line.unit(), line.quantity(),
                    line.unitPrice(), line.amount(), now, now);
        }
        audit(tenantId, "SCM_RFQ_AWARD", rfqId,
                "询价单 " + rfq.rfqNo() + " 定标供应商 " + quote.supplierName()
                        + "，生成订单 " + orderNo);
        return toOrder(requireOrder(tenantId, orderId), true);
    }

    // ---------------------------------------------------------------- 采购订单

    public PurchaseOrderPage orders(String keyword, String status, String supplierId, String page,
                                    String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(order_no) LIKE ? OR LOWER(supplier_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (supplierId != null && !supplierId.isBlank()) {
            where.append(" AND supplier_id = ?");
            args.add(supplierId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_purchase_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PurchaseOrder> items = jdbc.query("SELECT id, tenant_id, order_no, requisition_id, rfq_id, supplier_id, "
                + "supplier_code, supplier_name, contract_id, order_date, expected_date, status, currency, "
                + "amount_net, tax_amount, total_amount, payment_terms, remark, submitted_by, submitted_at, "
                + "approved_by, approved_at, cancel_reason, created_at, updated_at FROM scm_purchase_order" + where
                        + " ORDER BY order_no DESC LIMIT ? OFFSET ?", ScmRepository.ORDER_MAPPER,
                pageArgs.toArray()).stream().map(row -> toOrder(row, false)).toList();
        return new PurchaseOrderPage(items, total == null ? 0 : total, currentPage, pageSize,
                orderStatusCounts(tenantId));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public PurchaseOrder order(String orderId) {
        String tenantId = ScmSupport.requireTenant();
        return toOrder(requireOrder(tenantId, orderId), true);
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public PurchaseOrder createOrder(PurchaseOrderRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SupplierRow supplier = supplierService.requireUsableSupplier(tenantId,
                ScmSupport.requireText(request.supplierId(), "供应商"));
        List<OrderLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("采购订单至少需要一行明细");
        }
        List<BigDecimal[]> computed = new ArrayList<>();
        BigDecimal net = ScmSupport.ZERO_AMOUNT;
        for (OrderLineInput input : inputs) {
            BigDecimal quantity = validateQuantity(input.quantity(), "采购数量");
            BigDecimal price = ScmSupport.price(input.unitPrice());
            if (price.signum() <= 0) {
                throw ApiException.badRequest("采购单价必须大于 0");
            }
            BigDecimal amount = ScmSupport.amount(quantity, price);
            net = net.add(amount);
            computed.add(new BigDecimal[]{quantity, price, amount});
        }
        BigDecimal tax = ScmSupport.amount(net.multiply(VAT_RATE));
        String id = ScmSupport.id("po");
        String no = nextNo(tenantId, "scm_purchase_order", "order_no", "PO");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_purchase_order (id, tenant_id, order_no, supplier_id, supplier_code,
                    supplier_name, contract_id, order_date, expected_date, status, currency,
                    amount_net, tax_amount, total_amount, payment_terms, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, no, supplier.id(), supplier.code(), supplier.name(),
                ScmSupport.trimToNull(request.contractId()),
                ScmSupport.date(request.orderDate(), "下单日期", LocalDate.now()),
                ScmSupport.date(request.expectedDate(), "期望到货日期", null),
                request.currency() == null || request.currency().isBlank() ? ScmSupport.CURRENCY
                        : request.currency().trim().toUpperCase(),
                ScmSupport.amount(net), tax, ScmSupport.amount(net.add(tax)),
                ScmSupport.trimToNull(request.paymentTerms()) == null ? supplier.paymentTerms()
                        : request.paymentTerms().trim(),
                ScmSupport.trimToNull(request.remark()), now, now);
        insertOrderLines(tenantId, id, inputs, computed, now);
        audit(tenantId, "SCM_ORDER_CREATE", id, "新建采购订单 " + no + "，含税="
                + ScmSupport.amount(net.add(tax)));
        return toOrder(requireOrder(tenantId, id), true);
    }

    /**
     * 提交订单，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public PurchaseOrder submitOrder(String orderId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"DRAFT".equals(row.status())) {
            throw ScmSupport.conflict("只有草稿采购订单可以提交，当前状态："
                    + ScmSupport.orderStatusLabel(row.status()));
        }
        if (orderLines(tenantId, orderId).isEmpty()) {
            throw ApiException.unprocessable("采购订单没有明细，不能提交");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_order SET status = 'PENDING', submitted_by = ?, submitted_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, ScmSupport.operatorId(), now, now, tenantId, orderId);
        if (updated == 0) {
            throw ScmSupport.conflict("采购订单状态已变化，请刷新后重试");
        }
        commitBudget(tenantId, row);
        audit(tenantId, "SCM_ORDER_SUBMIT", orderId, "提交采购订单 " + row.orderNo());
        return toOrder(requireOrder(tenantId, orderId), true);
    }

    /**
     * 订单审批通过：PENDING → APPROVED，发布 {@code fl.scm.purchase.order.approved.v1}，
     * 并将订单价格写入价格库（来源 ORDER，按订单幂等）。
     */
    @Transactional
    public PurchaseOrder approveOrder(String orderId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"PENDING".equals(row.status())) {
            throw ScmSupport.conflict("只有待审批采购订单可以审批通过，当前状态："
                    + ScmSupport.orderStatusLabel(row.status()));
        }
        supplierService.requireUsableSupplier(tenantId, row.supplierId());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_order SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, ScmSupport.operatorId(), now, now, tenantId, orderId);
        if (updated == 0) {
            throw ScmSupport.conflict("采购订单状态已变化，请刷新后重试");
        }
        OrderRow approved = requireOrder(tenantId, orderId);
        List<OrderLineRow> lines = orderLines(tenantId, orderId);
        for (OrderLineRow line : lines) {
            recordPrice(tenantId, line.materialId(), line.materialCode(), line.materialName(),
                    approved.supplierId(), approved.supplierName(), line.unitPrice(),
                    approved.orderDate(), null, "ORDER", orderId, now);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", approved.id());
        payload.put("orderNo", approved.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("supplierId", approved.supplierId());
        payload.put("supplierCode", approved.supplierCode());
        payload.put("supplierName", approved.supplierName());
        payload.put("contractId", approved.contractId());
        payload.put("orderDate", ScmSupport.dateText(approved.orderDate()));
        payload.put("expectedDate", ScmSupport.dateText(approved.expectedDate()));
        payload.put("currency", approved.currency());
        payload.put("amountNet", approved.amountNet());
        payload.put("taxAmount", approved.taxAmount());
        payload.put("totalAmount", approved.totalAmount());
        payload.put("approvedBy", approved.approvedBy());
        payload.put("approvedAt", ScmSupport.iso(approved.approvedAt()));
        payload.put("lines", lines.stream().map(line -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("materialId", line.materialId());
            item.put("materialCode", line.materialCode());
            item.put("materialName", line.materialName());
            item.put("unit", line.unit());
            item.put("quantity", line.quantity());
            item.put("unitPrice", line.unitPrice());
            item.put("amount", line.amount());
            return item;
        }).toList());
        eventPublisher.publish(ScmTopics.PURCHASE_ORDER_APPROVED,
                ScmTopics.PURCHASE_ORDER_APPROVED, payload);
        audit(tenantId, "SCM_ORDER_APPROVE", orderId, "审批通过采购订单 " + approved.orderNo());
        return toOrder(approved, true);
    }

    /**
     * 取消订单，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public PurchaseOrder cancelOrder(String orderId, ScmActionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"DRAFT".equals(row.status()) && !"PENDING".equals(row.status())
                && !"APPROVED".equals(row.status())) {
            throw ScmSupport.conflict("只有未收货订单可以取消，当前状态："
                    + ScmSupport.orderStatusLabel(row.status()));
        }
        String reason = request == null ? null : ScmSupport.trimToNull(request.reason());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE scm_purchase_order SET status = 'CANCELLED', cancel_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'PENDING', 'APPROVED')
                """, reason == null ? "采购计划调整取消" : reason, now, tenantId, orderId);
        if (updated == 0) {
            throw ScmSupport.conflict("采购订单状态已变化，请刷新后重试");
        }
        if (budgetCheckEnabled) {
            integration.releaseBudget(tenantId, orderId, "采购订单取消释放预算");
        }
        audit(tenantId, "SCM_ORDER_CANCEL", orderId, "取消采购订单 " + row.orderNo()
                + (reason == null ? "" : "，原因：" + reason));
        return toOrder(requireOrder(tenantId, orderId), true);
    }

    /** 采购订单提交占用预算：businessType + orderId 幂等，未配置预算时 FIN 直接放行。 */
    private void commitBudget(String tenantId, OrderRow row) {
        if (!budgetCheckEnabled) {
            return;
        }
        if (!integration.configured()) {
            throw ApiException.serviceUnavailable("采购预算强控已启用但未配置 FIN 地址");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("businessType", "SCM_PURCHASE_ORDER");
        body.put("businessId", row.id());
        body.put("businessNo", row.orderNo());
        body.put("accountCode", budgetAccountCode);
        body.put("periodNo", YearMonth.now().toString());
        body.put("amount", row.totalAmount());
        body.put("description", "采购订单提交占用预算 " + row.orderNo());
        integration.commitBudget(tenantId, body);
    }

    // ---------------------------------------------------------------- 收货与退货

    /**
     * 处理相关数据，入参依次为订单标识、类型、页码、每页条数。
     *
     * @param orderId 订单标识
     *
     * @param type 类型
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public ReceiptPage receipts(String orderId, String type, String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            where.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (type != null && !type.isBlank()) {
            where.append(" AND type = ?");
            args.add(type.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_goods_receipt" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<GoodsReceipt> items = jdbc.query("SELECT id, tenant_id, receipt_no, type, status, order_id, order_no, "
                + "supplier_id, supplier_name, warehouse_id, receipt_date, total_amount, operator, remark, "
                + "created_at, confirmed_at, ap_invoice_id, ap_invoice_no, "
                + "ap_sync_status FROM scm_goods_receipt" + where
                        + " ORDER BY receipt_no DESC LIMIT ? OFFSET ?", ScmRepository.RECEIPT_MAPPER,
                pageArgs.toArray()).stream().map(row -> toReceipt(row, false)).toList();
        return new ReceiptPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为receiptId 入参。
     *
     * @param receiptId receiptId 入参
     *
     * @return 相关数据
     */
    public GoodsReceipt receipt(String receiptId) {
        String tenantId = ScmSupport.requireTenant();
        return toReceipt(requireReceipt(tenantId, receiptId), true);
    }

    /**
     * 创建相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public GoodsReceipt createReceipt(String orderId, ReceiptRequest request) {
        String tenantId = ScmSupport.requireTenant();
        OrderRow order = requireOrder(tenantId, orderId);
        if (!"APPROVED".equals(order.status()) && !"PARTIALLY_RECEIVED".equals(order.status())
                && !"RECEIVED".equals(order.status())) {
            throw ScmSupport.conflict("只有已审批、部分收货或已收货订单可以收货/退货，当前状态："
                    + ScmSupport.orderStatusLabel(order.status()));
        }
        String type = ScmSupport.enumValue(request.type(), ScmSupport.RECEIPT_TYPES, "单据类型",
                "RECEIPT");
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "收货仓库");
        inventoryService.requireWarehouse(tenantId, warehouseId);
        List<ReceiptLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("收货/退货单至少需要一行明细");
        }
        List<OrderLineRow> orderLines = orderLines(tenantId, orderId);
        String receiptId = ScmSupport.id("gr");
        String receiptNo = nextNo(tenantId, "scm_goods_receipt", "receipt_no",
                "RETURN".equals(type) ? "RT" : "GR");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal total = ScmSupport.ZERO_AMOUNT;
        List<Object[]> lineRows = new ArrayList<>();
        for (ReceiptLineInput input : inputs) {
            OrderLineRow orderLine = orderLines.stream()
                    .filter(line -> line.id().equals(input.orderLineId())).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("订单明细不存在：" + input.orderLineId()));
            BigDecimal quantity = validateQuantity(input.quantity(), "收货数量");
            BigDecimal pending = pendingReceiptQuantity(tenantId, orderLine.id(), type);
            if ("RECEIPT".equals(type)) {
                BigDecimal remaining = orderLine.quantity().subtract(orderLine.receivedQuantity())
                        .subtract(pending);
                if (quantity.compareTo(remaining) > 0) {
                    throw ApiException.unprocessable("物料 " + orderLine.materialCode()
                            + " 收货数量超过未收数量 " + remaining.toPlainString());
                }
            } else {
                BigDecimal returnable = orderLine.receivedQuantity().subtract(pending);
                if (quantity.compareTo(returnable) > 0) {
                    throw ApiException.unprocessable("物料 " + orderLine.materialCode()
                            + " 退货数量超过可退数量 " + returnable.toPlainString());
                }
            }
            String locationId = ScmSupport.trimToNull(input.locationId());
            if (locationId != null) {
                inventoryService.requireLocation(tenantId, warehouseId, locationId);
            }
            BigDecimal amount = ScmSupport.amount(quantity, orderLine.unitPrice());
            total = total.add(amount);
            lineRows.add(new Object[]{ScmSupport.id("grl"), receiptId, orderLine.id(),
                    orderLine.materialId(), orderLine.materialCode(), orderLine.materialName(),
                    orderLine.unit(), quantity, orderLine.unitPrice(), amount,
                    batchOf(input.batchNo(), orderLine.materialCode()), locationId,
                    ScmSupport.trimToNull(input.remark())});
        }
        jdbc.update("""
                INSERT INTO scm_goods_receipt (id, tenant_id, receipt_no, type, status, order_id,
                    order_no, supplier_id, supplier_name, warehouse_id, receipt_date, total_amount,
                    operator, remark, created_at)
                VALUES (?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, receiptId, tenantId, receiptNo, type, order.id(), order.orderNo(),
                order.supplierId(), order.supplierName(), warehouseId,
                ScmSupport.date(request.receiptDate(), "收货日期", LocalDate.now()),
                ScmSupport.amount(total), ScmSupport.operatorName(),
                ScmSupport.trimToNull(request.remark()), now);
        for (Object[] row : lineRows) {
            jdbc.update("""
                    INSERT INTO scm_goods_receipt_line (id, tenant_id, receipt_id, order_line_id,
                        material_id, material_code, material_name, unit, quantity, unit_price, amount,
                        batch_no, location_id, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row[0], tenantId, row[1], row[2], row[3], row[4], row[5], row[6], row[7],
                    row[8], row[9], row[10], row[11], row[12], now);
        }
        audit(tenantId, "SCM_RECEIPT_CREATE", receiptId,
                "新建" + ScmSupport.receiptTypeLabel(type) + "单 " + receiptNo + "，金额=" + total);
        return toReceipt(requireReceipt(tenantId, receiptId), true);
    }

    /**
     * 确认收货/退货：同库同事务更新订单已收数量、库存余额与移动加权平均成本，
     * 写入库存流水并发布 {@code fl.scm.goods.receipt.v1}。重复确认返回 409。
     */
    @Transactional
    public GoodsReceipt confirmReceipt(String receiptId) {
        String tenantId = ScmSupport.requireTenant();
        ReceiptRow receipt = requireReceipt(tenantId, receiptId);
        if (!"DRAFT".equals(receipt.status())) {
            throw ScmSupport.conflict("只有草稿收货/退货单可以确认，当前状态：" + receipt.status());
        }
        OrderRow order = requireOrder(tenantId, receipt.orderId());
        Timestamp now = Timestamp.from(Instant.now());
        List<ReceiptLineRow> lines = receiptLines(tenantId, receiptId);
        if (lines.isEmpty()) {
            throw ApiException.unprocessable("收货/退货单没有明细");
        }
        for (ReceiptLineRow line : lines) {
            int sign = "RETURN".equals(receipt.type()) ? -1 : 1;
            BigDecimal delta = line.quantity().multiply(new BigDecimal(sign));
            jdbc.update("""
                    UPDATE scm_purchase_order_line
                    SET received_quantity = received_quantity + ?, updated_at = ?
                    WHERE tenant_id = ? AND order_id = ? AND id = ?
                    """, delta, now, tenantId, order.id(), line.orderLineId());
            if ("RETURN".equals(receipt.type())) {
                inventoryService.stockOut(tenantId, receipt.warehouseId(), line.locationId(),
                        line.materialId(), line.materialCode(), line.batchNo(), line.quantity(),
                        null, "RETURN", "GR", receiptId,
                        "采购退货 " + receipt.receiptNo());
            } else {
                inventoryService.stockIn(tenantId, receipt.warehouseId(), line.locationId(),
                        line.materialId(), line.materialCode(), line.materialName(), line.unit(),
                        line.batchNo(), line.quantity(), line.unitPrice(), "RECEIPT", "GR",
                        receiptId, "采购收货 " + receipt.receiptNo());
            }
        }
        String nextStatus = nextOrderStatus(tenantId, order.id());
        jdbc.update("UPDATE scm_purchase_order SET status = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", nextStatus, now, tenantId, order.id());
        int updated = jdbc.update("""
                UPDATE scm_goods_receipt SET status = 'CONFIRMED', confirmed_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, tenantId, receiptId);
        if (updated == 0) {
            throw ScmSupport.conflict("收货单状态已变化，请刷新后重试");
        }
        ReceiptRow confirmed = requireReceipt(tenantId, receiptId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("receiptId", confirmed.id());
        payload.put("receiptNo", confirmed.receiptNo());
        payload.put("type", confirmed.type());
        payload.put("tenantId", tenantId);
        payload.put("orderId", confirmed.orderId());
        payload.put("orderNo", confirmed.orderNo());
        payload.put("supplierId", confirmed.supplierId());
        payload.put("supplierCode", order.supplierCode());
        payload.put("supplierName", confirmed.supplierName());
        payload.put("warehouseId", confirmed.warehouseId());
        payload.put("receiptDate", ScmSupport.dateText(confirmed.receiptDate()));
        payload.put("totalAmount", confirmed.totalAmount());
        BigDecimal net = order.amountNet() == null
                ? confirmed.totalAmount().divide(new BigDecimal("1.13"), 4,
                        RoundingMode.HALF_UP)
                : order.amountNet();
        payload.put("amountNet", net);
        payload.put("taxRate", new BigDecimal("0.13"));
        payload.put("taxAmount", confirmed.totalAmount().subtract(net));
        payload.put("operator", confirmed.operator());
        payload.put("confirmedAt", ScmSupport.iso(confirmed.confirmedAt()));
        payload.put("lines", lines.stream().map(line -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("materialId", line.materialId());
            item.put("materialCode", line.materialCode());
            item.put("materialName", line.materialName());
            item.put("unit", line.unit());
            item.put("quantity", line.quantity());
            item.put("unitPrice", line.unitPrice());
            item.put("amount", line.amount());
            item.put("batchNo", line.batchNo());
            item.put("locationId", line.locationId());
            return item;
        }).toList());
        eventPublisher.publish(ScmTopics.GOODS_RECEIPT, ScmTopics.GOODS_RECEIPT, payload);
        audit(tenantId, "SCM_RECEIPT_CONFIRM", receiptId,
                "确认" + ScmSupport.receiptTypeLabel(confirmed.type()) + "单 "
                        + confirmed.receiptNo());
        return toReceipt(confirmed, true);
    }

    // ---------------------------------------------------------------- 价格库

    /**
     * 处理相关数据，入参依次为materialId 入参、编码。
     *
     * @param materialId materialId 入参
     *
     * @param materialCode 编码
     *
     * @return 相关数据
     */
    public List<PriceRecord> prices(String materialId, String materialCode) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (materialId != null && !materialId.isBlank()) {
            where.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        if (materialCode != null && !materialCode.isBlank()) {
            where.append(" AND material_code = ?");
            args.add(materialCode.trim());
        }
        return jdbc.query("SELECT id, tenant_id, material_id, material_code, material_name, supplier_id, "
                + "supplier_name, price, currency, effective_from, effective_to, source, source_ref, "
                + "created_at FROM scm_price_library" + where
                        + " ORDER BY created_at DESC LIMIT 100", ScmRepository.PRICE_MAPPER,
                args.toArray()).stream().map(this::toPrice).toList();
    }

    // ---------------------------------------------------------------- 内部方法

    private RequisitionRow requireRequisition(String tenantId, String requisitionId) {
        return jdbc.query("SELECT id, tenant_id, requisition_no, title, department_id, department_name, applicant, "
                + "required_date, status, currency, total_amount, remark, submitted_by, submitted_at, approved_by, "
                + "approved_at, reject_reason, created_at, "
                + "updated_at FROM scm_purchase_requisition WHERE tenant_id = ? AND id = ?",
                        ScmRepository.REQUISITION_MAPPER, tenantId, requisitionId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("请购单不存在：" + requisitionId));
    }

    private RfqRow requireRfq(String tenantId, String rfqId) {
        return jdbc.query("SELECT id, tenant_id, rfq_no, requisition_id, title, status, deadline, buyer, "
                + "awarded_supplier_id, awarded_supplier_name, awarded_quote_id, remark, created_at, "
                + "updated_at FROM scm_purchase_rfq WHERE tenant_id = ? AND id = ?",
                        ScmRepository.RFQ_MAPPER, tenantId, rfqId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("询价单不存在：" + rfqId));
    }

    private OrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_no, requisition_id, rfq_id, supplier_id, supplier_code, "
                + "supplier_name, contract_id, order_date, expected_date, status, currency, amount_net, tax_amount, "
                + "total_amount, payment_terms, remark, submitted_by, submitted_at, approved_by, approved_at, "
                + "cancel_reason, created_at, updated_at FROM scm_purchase_order WHERE tenant_id = ? AND id = ?",
                        ScmRepository.ORDER_MAPPER, tenantId, orderId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("采购订单不存在：" + orderId));
    }

    private ReceiptRow requireReceipt(String tenantId, String receiptId) {
        return jdbc.query("SELECT id, tenant_id, receipt_no, type, status, order_id, order_no, supplier_id, "
                + "supplier_name, warehouse_id, receipt_date, total_amount, operator, remark, created_at, "
                + "confirmed_at, ap_invoice_id, ap_invoice_no, "
                + "ap_sync_status FROM scm_goods_receipt WHERE tenant_id = ? AND id = ?",
                        ScmRepository.RECEIPT_MAPPER, tenantId, receiptId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("收货单不存在：" + receiptId));
    }

    private List<RequisitionLineRow> requisitionLines(String tenantId, String requisitionId) {
        return jdbc.query("SELECT id, tenant_id, requisition_id, line_no, material_id, material_code, material_name, "
                + "spec, unit, quantity, estimated_unit_price, amount, remark, created_at, "
                + "updated_at FROM scm_purchase_requisition_line WHERE tenant_id = ?"
                        + " AND requisition_id = ? ORDER BY line_no", ScmRepository.REQUISITION_LINE_MAPPER,
                tenantId, requisitionId);
    }

    private List<QuoteLineRow> quoteLines(String tenantId, String quoteId) {
        return jdbc.query("SELECT id, tenant_id, quote_id, material_id, material_code, material_name, unit, "
                + "quantity, unit_price, amount FROM scm_purchase_quote_line WHERE tenant_id = ? AND quote_id = ?"
                        + " ORDER BY material_code", ScmRepository.QUOTE_LINE_MAPPER, tenantId, quoteId);
    }

    private List<OrderLineRow> orderLines(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_id, line_no, material_id, material_code, material_name, spec, "
                + "unit, quantity, received_quantity, unit_price, amount, created_at, "
                + "updated_at FROM scm_purchase_order_line WHERE tenant_id = ? AND order_id = ?"
                        + " ORDER BY line_no", ScmRepository.ORDER_LINE_MAPPER, tenantId, orderId);
    }

    private List<ReceiptLineRow> receiptLines(String tenantId, String receiptId) {
        return jdbc.query("SELECT id, tenant_id, receipt_id, order_line_id, material_id, material_code, "
                + "material_name, unit, quantity, unit_price, amount, batch_no, location_id, remark, "
                + "created_at FROM scm_goods_receipt_line WHERE tenant_id = ? AND receipt_id = ?"
                        + " ORDER BY material_code", ScmRepository.RECEIPT_LINE_MAPPER, tenantId,
                receiptId);
    }

    private void insertRequisitionLines(String tenantId, String requisitionId,
                                        List<RequisitionLineInput> inputs,
                                        List<BigDecimal[]> computed, Timestamp now) {
        int lineNo = 1;
        for (int index = 0; index < inputs.size(); index++) {
            RequisitionLineInput input = inputs.get(index);
            BigDecimal[] values = computed.get(index);
            jdbc.update("""
                    INSERT INTO scm_purchase_requisition_line (id, tenant_id, requisition_id, line_no,
                        material_id, material_code, material_name, spec, unit, quantity,
                        estimated_unit_price, amount, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("reql"), tenantId, requisitionId, lineNo++,
                    ScmSupport.trimToNull(input.materialId()),
                    ScmSupport.requireText(input.materialCode(), "物料编码"),
                    ScmSupport.requireText(input.materialName(), "物料名称"),
                    ScmSupport.trimToNull(input.spec()),
                    ScmSupport.trimToNull(input.unit()) == null ? "个" : input.unit().trim(),
                    values[0], values[1], values[2], ScmSupport.trimToNull(input.remark()), now, now);
        }
    }

    private void insertOrderLines(String tenantId, String orderId, List<OrderLineInput> inputs,
                                  List<BigDecimal[]> computed, Timestamp now) {
        int lineNo = 1;
        for (int index = 0; index < inputs.size(); index++) {
            OrderLineInput input = inputs.get(index);
            BigDecimal[] values = computed.get(index);
            jdbc.update("""
                    INSERT INTO scm_purchase_order_line (id, tenant_id, order_id, line_no,
                        material_id, material_code, material_name, spec, unit, quantity,
                        received_quantity, unit_price, amount, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?)
                    """, ScmSupport.id("pol"), tenantId, orderId, lineNo++,
                    ScmSupport.trimToNull(input.materialId()),
                    ScmSupport.requireText(input.materialCode(), "物料编码"),
                    ScmSupport.requireText(input.materialName(), "物料名称"),
                    ScmSupport.trimToNull(input.spec()),
                    ScmSupport.trimToNull(input.unit()) == null ? "个" : input.unit().trim(),
                    values[0], values[1], values[2], now, now);
        }
    }

    private void recordPrice(String tenantId, String materialId, String materialCode,
                             String materialName, String supplierId, String supplierName,
                             BigDecimal price, LocalDate effectiveFrom, LocalDate effectiveTo,
                             String source, String sourceRef, Timestamp now) {
        String code = materialCode == null ? "" : materialCode.trim();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_price_library"
                        + " WHERE tenant_id = ? AND source = ? AND source_ref = ? AND material_code = ?",
                Integer.class, tenantId, source, sourceRef, code);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO scm_price_library (id, tenant_id, material_id, material_code,
                    material_name, supplier_id, supplier_name, price, currency, effective_from,
                    effective_to, source, source_ref, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ScmSupport.id("price"), tenantId, ScmSupport.trimToNull(materialId), code,
                materialName, ScmSupport.trimToNull(supplierId), supplierName,
                ScmSupport.price(price), ScmSupport.CURRENCY, effectiveFrom, effectiveTo, source,
                sourceRef, now);
    }

    /** 同一订单行已存在但未确认的收货/退货单数量，避免重复草稿导致超收。 */
    private BigDecimal pendingReceiptQuantity(String tenantId, String orderLineId, String type) {
        BigDecimal value = jdbc.queryForObject("""
                        SELECT COALESCE(SUM(l.quantity), 0) FROM scm_goods_receipt_line l
                        JOIN scm_goods_receipt r
                          ON r.tenant_id = l.tenant_id AND r.id = l.receipt_id
                        WHERE l.tenant_id = ? AND l.order_line_id = ? AND r.status = 'DRAFT'
                          AND r.type = ?
                        """, BigDecimal.class, tenantId, orderLineId, type);
        return value == null ? BigDecimal.ZERO : value;
    }

    private String nextOrderStatus(String tenantId, String orderId) {
        List<OrderLineRow> lines = orderLines(tenantId, orderId);
        boolean allReceived = true;
        boolean anyReceived = false;
        for (OrderLineRow line : lines) {
            if (line.receivedQuantity().compareTo(line.quantity()) < 0) {
                allReceived = false;
            }
            if (line.receivedQuantity().signum() > 0) {
                anyReceived = true;
            }
        }
        if (allReceived) {
            return "RECEIVED";
        }
        return anyReceived ? "PARTIALLY_RECEIVED" : "APPROVED";
    }

    private String requisitionNo(String tenantId, String requisitionId) {
        if (requisitionId == null) {
            return null;
        }
        return jdbc.query("SELECT requisition_no FROM scm_purchase_requisition"
                        + " WHERE tenant_id = ? AND id = ?", (rs, i) -> rs.getString(1), tenantId,
                requisitionId).stream().findFirst().orElse(null);
    }

    private String supplierCode(String tenantId, String supplierId) {
        return jdbc.query("SELECT code FROM scm_supplier WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, supplierId).stream().findFirst()
                .orElse("");
    }

    private String batchOf(String batchNo, String materialCode) {
        String trimmed = ScmSupport.trimToNull(batchNo);
        if (trimmed != null) {
            return trimmed;
        }
        return "";
    }

    private BigDecimal validateQuantity(BigDecimal quantity, String field) {
        BigDecimal value = ScmSupport.qty(quantity);
        if (value.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return value;
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String period = YearMonth.now().toString().replace("-", "");
        String candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private Map<String, Integer> requisitionStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "APPROVED", "REJECTED", "CLOSED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_purchase_requisition WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Map<String, Integer> rfqStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "QUOTING", "EVALUATED", "CLOSED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_purchase_rfq WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Map<String, Integer> orderStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "APPROVED", "PARTIALLY_RECEIVED",
                "RECEIVED", "CLOSED", "CANCELLED", "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_purchase_order WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Requisition toRequisition(RequisitionRow row, boolean withLines) {
        List<RequisitionLine> lines = withLines ? requisitionLines(ScmSupport.requireTenant(), row.id())
                .stream().map(line -> new RequisitionLine(line.id(), line.lineNo(), line.materialId(),
                        line.materialCode(), line.materialName(), line.spec(), line.unit(),
                        ScmSupport.qty(line.quantity()), ScmSupport.price(line.estimatedUnitPrice()),
                        ScmSupport.amount(line.amount()), line.remark())).toList() : null;
        return new Requisition(row.id(), row.requisitionNo(), row.title(), row.departmentId(),
                row.departmentName(), row.applicant(),
                ScmSupport.dateText(row.requiredDate()), row.status(),
                ScmSupport.requisitionStatusLabel(row.status()), row.currency(),
                ScmSupport.amount(row.totalAmount()), row.remark(), row.submittedBy(),
                ScmSupport.iso(row.submittedAt()), row.approvedBy(), ScmSupport.iso(row.approvedAt()),
                row.rejectReason(), lines, ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private Rfq toRfq(RfqRow row, int quoteCount) {
        String tenantId = ScmSupport.requireTenant();
        return new Rfq(row.id(), row.rfqNo(), row.requisitionId(),
                requisitionNo(tenantId, row.requisitionId()), row.title(), row.status(),
                ScmSupport.rfqStatusLabel(row.status()), ScmSupport.dateText(row.deadline()),
                row.buyer(), row.awardedSupplierId(), row.awardedSupplierName(),
                row.awardedQuoteId(), row.remark(), quoteCount, ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private Quote toQuote(QuoteRow row, boolean withLines) {
        List<QuoteLine> lines = withLines
                ? quoteLines(ScmSupport.requireTenant(), row.id()).stream()
                .map(line -> new QuoteLine(line.id(), line.materialId(), line.materialCode(),
                        line.materialName(), line.unit(), ScmSupport.qty(line.quantity()),
                        ScmSupport.price(line.unitPrice()), ScmSupport.amount(line.amount())))
                .toList() : null;
        return new Quote(row.id(), row.rfqId(), row.supplierId(), row.supplierName(), row.quoteNo(),
                row.leadDays(), ScmSupport.dateText(row.validUntil()),
                ScmSupport.amount(row.totalAmount()), row.selected(), row.status(), row.remark(),
                lines, ScmSupport.iso(row.createdAt()));
    }

    private PurchaseOrder toOrder(OrderRow row, boolean withLines) {
        List<PurchaseOrderLine> lines = withLines
                ? orderLines(ScmSupport.requireTenant(), row.id()).stream()
                .map(line -> new PurchaseOrderLine(line.id(), line.lineNo(), line.materialId(),
                        line.materialCode(), line.materialName(), line.spec(), line.unit(),
                        ScmSupport.qty(line.quantity()), ScmSupport.qty(line.receivedQuantity()),
                        ScmSupport.price(line.unitPrice()), ScmSupport.amount(line.amount())))
                .toList() : null;
        return new PurchaseOrder(row.id(), row.orderNo(), row.requisitionId(), row.rfqId(),
                row.supplierId(), row.supplierCode(), row.supplierName(), row.contractId(),
                ScmSupport.dateText(row.orderDate()), ScmSupport.dateText(row.expectedDate()),
                row.status(), ScmSupport.orderStatusLabel(row.status()), row.currency(),
                ScmSupport.amount(row.amountNet()), ScmSupport.amount(row.taxAmount()),
                ScmSupport.amount(row.totalAmount()), row.paymentTerms(), row.remark(),
                row.submittedBy(), ScmSupport.iso(row.submittedAt()), row.approvedBy(),
                ScmSupport.iso(row.approvedAt()), row.cancelReason(), lines,
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private GoodsReceipt toReceipt(ReceiptRow row, boolean withLines) {
        String tenantId = ScmSupport.requireTenant();
        List<ReceiptLine> lines = withLines
                ? receiptLines(tenantId, row.id()).stream()
                .map(line -> new ReceiptLine(line.id(), line.orderLineId(), line.materialId(),
                        line.materialCode(), line.materialName(), line.unit(),
                        ScmSupport.qty(line.quantity()), ScmSupport.price(line.unitPrice()),
                        ScmSupport.amount(line.amount()), line.batchNo(), line.locationId(),
                        line.locationId() == null ? null : locationName(tenantId, line.locationId()),
                        line.remark()))
                .toList() : null;
        return new GoodsReceipt(row.id(), row.receiptNo(), row.type(),
                ScmSupport.receiptTypeLabel(row.type()), row.status(), row.orderId(), row.orderNo(),
                row.supplierId(), row.supplierName(), row.warehouseId(),
                warehouseName(tenantId, row.warehouseId()), ScmSupport.dateText(row.receiptDate()),
                ScmSupport.amount(row.totalAmount()), row.operator(), row.remark(), lines,
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.confirmedAt()));
    }

    private PriceRecord toPrice(PriceRow row) {
        return new PriceRecord(row.id(), row.materialId(), row.materialCode(), row.materialName(),
                row.supplierId(), row.supplierName(), ScmSupport.price(row.price()), row.currency(),
                ScmSupport.dateText(row.effectiveFrom()), ScmSupport.dateText(row.effectiveTo()),
                row.source(), row.sourceRef(), ScmSupport.iso(row.createdAt()));
    }

    private String warehouseName(String tenantId, String warehouseId) {
        return jdbc.query("SELECT name FROM scm_warehouse WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, warehouseId).stream().findFirst()
                .orElse(null);
    }

    private String locationName(String tenantId, String locationId) {
        return jdbc.query("SELECT name FROM scm_location WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, locationId).stream().findFirst()
                .orElse(null);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "scm_purchase", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
