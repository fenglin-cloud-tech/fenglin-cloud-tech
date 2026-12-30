package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinArapDtos.AgingBucket;
import com.fenglin.cloud.fin.dto.FinArapDtos.AgingPartnerRow;
import com.fenglin.cloud.fin.dto.FinArapDtos.AgingReport;
import com.fenglin.cloud.fin.dto.FinArapDtos.AllocationLineRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.AllocationRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApAllocation;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApInvoicePage;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApPayment;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApPaymentPage;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateApInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateApPaymentRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.event.FinTopics;
import com.fenglin.cloud.fin.service.FinVoucherService.SubledgerLine;

/**
 * 应付与结算：采购发票（手工/合同/费用来源）、付款单、核销、账龄与预付款。
 *
 * <p>状态机：采购发票 DRAFT → REGISTERED → PARTIALLY_PAID → SETTLED（可取消 DRAFT）；
 * 付款单 DRAFT → CONFIRMED → PARTIALLY_ALLOCATED → ALLOCATED。
 * 发票登记生成“借费用/存货及进项税、贷应付账款”凭证，付款生成“借应付账款、贷银行存款”
 * 或预付款“借预付账款、贷银行存款”凭证；预付款核销时补记“借应付账款、贷预付账款”结转凭证。</p>
 */
@Service
public class FinPayableService {

    static final String SOURCE_INVOICE = "AP_INVOICE";
    static final String SOURCE_PAYMENT = "AP_PAYMENT";
    static final String SOURCE_PREPAY_APPLY = "AP_PREPAY_APPLY";
    static final String DIRECTION = "AP";

    private static final Set<String> INVOICE_SOURCES =
            Set.of("MANUAL", "CONTRACT", "EXPENSE", "SCM_RECEIPT", "PM_SUBCONTRACT");
    private static final Set<String> OPEN_STATUSES = Set.of("REGISTERED", "PARTIALLY_PAID");
    private static final Set<String> PAYMENT_TYPES = Set.of("NORMAL", "PREPAYMENT");
    private static final Set<String> PAYMENT_METHODS = Set.of("BANK", "CASH", "OTHER");

    private static final String INVOICE_COLUMNS = """
            id, tenant_id, invoice_no, invoice_date, due_date, supplier_id, supplier_code,
            supplier_name, source, source_ref, currency, amount_net, tax_rate, tax_amount,
            total_amount, paid_amount, outstanding_amount, expense_account_code, status,
            voucher_id, voucher_no, description, created_by, created_by_name, registered_by,
            registered_by_name, registered_at, created_at, updated_at
            """;

    private static final String PAYMENT_COLUMNS = """
            id, tenant_id, payment_no, payment_date, supplier_id, supplier_code, supplier_name,
            currency, amount, allocated_amount, unallocated_amount, payment_type, method,
            reference_no, status, voucher_id, voucher_no, remark, created_by, created_by_name,
            paid_by, paid_by_name, paid_at, created_at, updated_at
            """;

    private static final String ALLOCATION_COLUMNS = """
            a.id, a.payment_id, pay.payment_no, a.invoice_id, i.invoice_no, a.amount,
            a.offset_voucher_id, a.offset_voucher_no, a.allocated_by, a.allocated_by_name,
            a.allocated_at
            """;

    private static final RowMapper<InvoiceRow> INVOICE_MAPPER = FinPayableService::mapInvoice;
    private static final RowMapper<PaymentRow> PAYMENT_MAPPER = FinPayableService::mapPayment;
    private static final RowMapper<AllocationRow> ALLOCATION_MAPPER =
            FinPayableService::mapAllocation;

    record InvoiceRow(String id, String tenantId, String invoiceNo, LocalDate invoiceDate,
                      LocalDate dueDate, String supplierId, String supplierCode,
                      String supplierName, String source, String sourceRef, String currency,
                      BigDecimal amountNet, BigDecimal taxRate, BigDecimal taxAmount,
                      BigDecimal totalAmount, BigDecimal paidAmount, BigDecimal outstandingAmount,
                      String expenseAccountCode, String status, String voucherId,
                      String voucherNo, String description, String createdBy,
                      String createdByName, String registeredBy, String registeredByName,
                      Timestamp registeredAt, Timestamp createdAt, Timestamp updatedAt) {
    }

    record PaymentRow(String id, String tenantId, String paymentNo, LocalDate paymentDate,
                      String supplierId, String supplierCode, String supplierName,
                      String currency, BigDecimal amount, BigDecimal allocatedAmount,
                      BigDecimal unallocatedAmount, String paymentType, String method,
                      String referenceNo, String status, String voucherId, String voucherNo,
                      String remark, String createdBy, String createdByName, String paidBy,
                      String paidByName, Timestamp paidAt, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    record AllocationRow(String id, String paymentId, String paymentNo, String invoiceId,
                         String invoiceNo, BigDecimal amount, String offsetVoucherId,
                         String offsetVoucherNo, String allocatedBy, String allocatedByName,
                         Timestamp allocatedAt) {
    }

    record AgingInvoiceRow(String partnerId, String partnerCode, String partnerName,
                           LocalDate dueDate, BigDecimal outstandingAmount) {
    }

    private final JdbcTemplate jdbc;
    private final FinPartyService partyService;
    private final FinVoucherService voucherService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinPayableService(JdbcTemplate jdbc, FinPartyService partyService,
                             FinVoucherService voucherService,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.partyService = partyService;
        this.voucherService = voucherService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 采购发票

    public ApInvoicePage invoices(String supplierId, String status, String source, String keyword,
                                  String from, String to, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (supplierId != null && !supplierId.isBlank()) {
            where.append(" AND supplier_id = ?");
            args.add(supplierId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        if (from != null && !from.isBlank()) {
            where.append(" AND invoice_date >= ?");
            args.add(FinSupport.date(from, "from"));
        }
        if (to != null && !to.isBlank()) {
            where.append(" AND invoice_date <= ?");
            args.add(FinSupport.date(to, "to"));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(invoice_no) LIKE ? OR LOWER(supplier_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_ap_invoice" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ApInvoice> items = jdbc.query("SELECT " + INVOICE_COLUMNS + " FROM fin_ap_invoice"
                        + where + " ORDER BY invoice_date DESC, invoice_no DESC LIMIT ? OFFSET ?",
                INVOICE_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toInvoice(row, false)).toList();
        return new ApInvoicePage(items, total == null ? 0 : total, currentPage, pageSize,
                invoiceStatusCounts(tenantId));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    public ApInvoice invoice(String invoiceId) {
        return toInvoice(requireInvoice(FinSupport.requireTenant(), invoiceId), true);
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public ApInvoice createInvoice(CreateApInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        FinPartyService.PartnerRow supplier = partyService.require(tenantId,
                requireText(request.supplierId(), "供应商"), "SUPPLIER");
        LocalDate invoiceDate = FinSupport.date(request.invoiceDate(), "发票日期");
        LocalDate dueDate = request.dueDate() == null || request.dueDate().isBlank()
                ? invoiceDate.plusDays(supplier.creditDays())
                : FinSupport.date(request.dueDate(), "到期日");
        if (dueDate.isBefore(invoiceDate)) {
            throw ApiException.badRequest("到期日不能早于发票日期");
        }
        String source = normalize(request.source(), INVOICE_SOURCES, "MANUAL", "发票来源");
        String sourceRef = text(request.sourceRef());
        if (!"MANUAL".equals(source) && sourceRef == null) {
            throw ApiException.badRequest("非手工来源发票必须提供来源单号");
        }
        Amounts amounts = amounts(request.amountNet(), request.taxRate(), request.taxAmount());
        String expenseAccount = request.expenseAccountCode() == null
                || request.expenseAccountCode().isBlank()
                ? defaultExpenseAccount(source) : request.expenseAccountCode().trim();
        String id = FinSupport.id("api");
        String invoiceNo = nextNumber(tenantId, "fin_ap_invoice", "invoice_no", "AP", invoiceDate);
        Timestamp now = Timestamp.from(Instant.now());
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_ap_invoice (id, tenant_id, invoice_no, invoice_date,
                            due_date, supplier_id, supplier_code, supplier_name, source, source_ref,
                            currency, amount_net, tax_rate, tax_amount, total_amount, paid_amount,
                            outstanding_amount, expense_account_code, status, voucher_id,
                            voucher_no, description, created_by, created_by_name, registered_by,
                            registered_by_name, registered_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, 'DRAFT',
                            NULL, NULL, ?, ?, ?, NULL, NULL, NULL, ?, ?)
                        """, id, tenantId, invoiceNo, invoiceDate, dueDate, supplier.id(),
                        supplier.code(), supplier.name(), source, sourceRef,
                        currency(request.currency()), amounts.net(), amounts.rate(),
                        amounts.tax(), amounts.total(), amounts.total(), expenseAccount,
                        FinSupport.clip(text(request.description()), 500),
                        FinSupport.operatorId(), FinSupport.operatorName(), now, now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5) {
                    throw ApiException.conflict("采购发票号生成冲突，请重试");
                }
                invoiceNo = nextNumber(tenantId, "fin_ap_invoice", "invoice_no", "AP",
                        invoiceDate);
            }
        }
        audit(tenantId, "FIN_AP_INVOICE_CREATE", id, "新建采购发票 " + invoiceNo
                + "，供应商=" + supplier.name() + "，含税金额=" + amounts.total());
        return invoice(id);
    }

    /**
     * 更新发票，入参依次为发票、请求体。
     *
     * @param invoiceId 发票
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public ApInvoice updateInvoice(String invoiceId, CreateApInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿采购发票可以修改，当前状态：" + row.status());
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        LocalDate invoiceDate = request.invoiceDate() == null || request.invoiceDate().isBlank()
                ? row.invoiceDate() : FinSupport.date(request.invoiceDate(), "发票日期");
        LocalDate dueDate = request.dueDate() == null || request.dueDate().isBlank()
                ? row.dueDate() : FinSupport.date(request.dueDate(), "到期日");
        if (dueDate.isBefore(invoiceDate)) {
            throw ApiException.badRequest("到期日不能早于发票日期");
        }
        Amounts amounts = request.amountNet() == null
                ? new Amounts(row.amountNet(), row.taxRate(), row.taxAmount(), row.totalAmount())
                : amounts(request.amountNet(), request.taxRate(), request.taxAmount());
        String source = request.source() == null || request.source().isBlank()
                ? row.source() : normalize(request.source(), INVOICE_SOURCES, row.source(),
                "发票来源");
        jdbc.update("""
                UPDATE fin_ap_invoice SET invoice_date = ?, due_date = ?, source = ?, source_ref = ?,
                    currency = ?, amount_net = ?, tax_rate = ?, tax_amount = ?, total_amount = ?,
                    outstanding_amount = ?, expense_account_code = ?, description = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, invoiceDate, dueDate, source,
                request.sourceRef() == null ? row.sourceRef() : text(request.sourceRef()),
                currency(request.currency() == null ? row.currency() : request.currency()),
                amounts.net(), amounts.rate(), amounts.tax(), amounts.total(), amounts.total(),
                request.expenseAccountCode() == null || request.expenseAccountCode().isBlank()
                        ? row.expenseAccountCode() : request.expenseAccountCode().trim(),
                FinSupport.clip(request.description() == null ? row.description()
                        : text(request.description()), 500),
                Timestamp.from(Instant.now()), tenantId, invoiceId);
        audit(tenantId, "FIN_AP_INVOICE_UPDATE", invoiceId, "修改采购发票 " + row.invoiceNo());
        return invoice(invoiceId);
    }

    /**
     * 采购发票登记：DRAFT → REGISTERED，生成“借费用/存货及进项税、贷应付账款”凭证并发布事件。
     */
    @Transactional
    public ApInvoice register(String invoiceId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿采购发票可以登记，当前状态：" + row.status());
        }
        String summary = "采购发票登记 " + row.invoiceNo();
        List<SubledgerLine> lines = new ArrayList<>();
        lines.add(new SubledgerLine(row.expenseAccountCode(), summary, row.amountNet(),
                FinSupport.ZERO, null));
        if (row.taxAmount().signum() > 0) {
            lines.add(new SubledgerLine("2221", summary, row.taxAmount(), FinSupport.ZERO, null));
        }
        lines.add(new SubledgerLine("2202", summary, FinSupport.ZERO, row.totalAmount(),
                legalEntity(tenantId)));
        String memo = "来源采购发票 " + row.invoiceNo() + "，来源=" + row.source()
                + (row.sourceRef() == null ? "" : "，来源单号=" + row.sourceRef())
                + (request == null || request.comment() == null ? "" : "；" + request.comment());
        Voucher voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_INVOICE, row.id(),
                summary, memo, row.currency(), row.invoiceDate(), lines);
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_ap_invoice SET status = 'REGISTERED', voucher_id = ?, voucher_no = ?,
                    registered_by = ?, registered_by_name = ?, registered_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, voucher.id(), voucher.voucherNo(), FinSupport.operatorId(),
                FinSupport.operatorName(), now, now, tenantId, invoiceId);
        if (updated == 0) {
            throw ApiException.conflict("采购发票状态已变化，请刷新后重试");
        }
        InvoiceRow registered = requireInvoice(tenantId, invoiceId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", registered.id());
        payload.put("invoiceNo", registered.invoiceNo());
        payload.put("tenantId", tenantId);
        payload.put("supplierId", registered.supplierId());
        payload.put("supplierCode", registered.supplierCode());
        payload.put("supplierName", registered.supplierName());
        payload.put("invoiceDate", registered.invoiceDate().toString());
        payload.put("dueDate", registered.dueDate().toString());
        payload.put("currency", registered.currency());
        payload.put("amountNet", registered.amountNet());
        payload.put("taxAmount", registered.taxAmount());
        payload.put("totalAmount", registered.totalAmount());
        payload.put("source", registered.source());
        payload.put("sourceRef", registered.sourceRef());
        payload.put("voucherId", registered.voucherId());
        payload.put("voucherNo", registered.voucherNo());
        payload.put("registeredBy", registered.registeredBy());
        payload.put("registeredAt", FinSupport.iso(registered.registeredAt()));
        eventPublisher.publish(FinTopics.AP_INVOICE_REGISTERED,
                FinTopics.AP_INVOICE_REGISTERED, payload);
        audit(tenantId, "FIN_AP_INVOICE_REGISTER", invoiceId, "登记采购发票 "
                + registered.invoiceNo() + "，含税金额=" + registered.totalAmount()
                + "，凭证=" + registered.voucherNo());
        return toInvoice(registered, true);
    }

    /**
     * 取消发票，入参依次为发票、请求体。
     *
     * @param invoiceId 发票
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public ApInvoice cancelInvoice(String invoiceId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿采购发票可以取消，当前状态：" + row.status());
        }
        jdbc.update("""
                UPDATE fin_ap_invoice SET status = 'CANCELLED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), tenantId, invoiceId);
        audit(tenantId, "FIN_AP_INVOICE_CANCEL", invoiceId, "取消采购发票 " + row.invoiceNo()
                + (request == null || request.comment() == null ? "" : "，原因：" + request.comment()));
        return invoice(invoiceId);
    }

    // ---------------------------------------------------------------- 付款与核销

    public ApPaymentPage payments(String supplierId, String status, String keyword, String page,
                                  String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (supplierId != null && !supplierId.isBlank()) {
            where.append(" AND supplier_id = ?");
            args.add(supplierId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(payment_no) LIKE ? OR LOWER(supplier_name) LIKE ?"
                    + " OR LOWER(COALESCE(reference_no, '')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_ap_payment" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ApPayment> items = jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM fin_ap_payment"
                        + where + " ORDER BY payment_date DESC, payment_no DESC LIMIT ? OFFSET ?",
                PAYMENT_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toPayment(row, false)).toList();
        return new ApPaymentPage(items, total == null ? 0 : total, currentPage, pageSize,
                paymentStatusCounts(tenantId));
    }

    /**
     * 处理支付，入参依次为支付。
     *
     * @param paymentId 支付
     *
     * @return 支付
     */
    public ApPayment payment(String paymentId) {
        return toPayment(requirePayment(FinSupport.requireTenant(), paymentId), true);
    }

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public ApPayment createPayment(CreateApPaymentRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        FinPartyService.PartnerRow supplier = partyService.require(tenantId,
                requireText(request.supplierId(), "供应商"), "SUPPLIER");
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("付款金额必须大于 0");
        }
        String paymentType = normalize(request.paymentType(), PAYMENT_TYPES, "NORMAL", "付款类型");
        String method = normalize(request.method(), PAYMENT_METHODS, "BANK", "付款方式");
        LocalDate paymentDate = FinSupport.date(request.paymentDate(), "付款日期");
        String id = FinSupport.id("app");
        String paymentNo = nextNumber(tenantId, "fin_ap_payment", "payment_no", "FK", paymentDate);
        Timestamp now = Timestamp.from(Instant.now());
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_ap_payment (id, tenant_id, payment_no, payment_date,
                            supplier_id, supplier_code, supplier_name, currency, amount,
                            allocated_amount, unallocated_amount, payment_type, method,
                            reference_no, status, voucher_id, voucher_no, remark, created_by,
                            created_by_name, paid_by, paid_by_name, paid_at, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, 'DRAFT', NULL, NULL, ?,
                            ?, ?, NULL, NULL, NULL, ?, ?)
                        """, id, tenantId, paymentNo, paymentDate, supplier.id(), supplier.code(),
                        supplier.name(), currency(request.currency()), amount, amount,
                        paymentType, method,
                        FinSupport.clip(text(request.referenceNo()), 64),
                        FinSupport.clip(text(request.remark()), 500), FinSupport.operatorId(),
                        FinSupport.operatorName(), now, now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5) {
                    throw ApiException.conflict("付款单号生成冲突，请重试");
                }
                paymentNo = nextNumber(tenantId, "fin_ap_payment", "payment_no", "FK",
                        paymentDate);
            }
        }
        audit(tenantId, "FIN_AP_PAYMENT_CREATE", id, "新建付款单 " + paymentNo
                + "，供应商=" + supplier.name() + "，金额=" + amount + "，类型=" + paymentType);
        return payment(id);
    }

    /**
     * 付款完成：DRAFT → CONFIRMED。
     * 普通付款借记应付账款；预付款借记预付账款，均贷记银行存款，并发布事件。
     */
    @Transactional
    public ApPayment confirmPayment(String paymentId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        PaymentRow row = requirePayment(tenantId, paymentId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿付款单可以确认，当前状态：" + row.status());
        }
        String summary = ("PREPAYMENT".equals(row.paymentType()) ? "供应商预付 " : "采购付款 ")
                + row.paymentNo();
        String debitAccount = "PREPAYMENT".equals(row.paymentType()) ? "1123" : "2202";
        String debitLegalEntity = "1123".equals(debitAccount) ? null : legalEntity(tenantId);
        Voucher voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_PAYMENT, row.id(),
                summary,
                "来源付款单 " + row.paymentNo() + "，类型=" + row.paymentType()
                        + (request == null || request.comment() == null
                        ? "" : "；" + request.comment()),
                row.currency(), row.paymentDate(),
                List.of(new SubledgerLine(debitAccount, summary, row.amount(), FinSupport.ZERO,
                                debitLegalEntity),
                        new SubledgerLine("1002", summary, FinSupport.ZERO, row.amount(), null)));
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_ap_payment SET status = 'CONFIRMED', voucher_id = ?, voucher_no = ?,
                    paid_by = ?, paid_by_name = ?, paid_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, voucher.id(), voucher.voucherNo(), FinSupport.operatorId(),
                FinSupport.operatorName(), now, now, tenantId, paymentId);
        if (updated == 0) {
            throw ApiException.conflict("付款单状态已变化，请刷新后重试");
        }
        PaymentRow confirmed = requirePayment(tenantId, paymentId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentId", confirmed.id());
        payload.put("paymentNo", confirmed.paymentNo());
        payload.put("tenantId", tenantId);
        payload.put("supplierId", confirmed.supplierId());
        payload.put("supplierCode", confirmed.supplierCode());
        payload.put("supplierName", confirmed.supplierName());
        payload.put("paymentDate", confirmed.paymentDate().toString());
        payload.put("currency", confirmed.currency());
        payload.put("amount", confirmed.amount());
        payload.put("paymentType", confirmed.paymentType());
        payload.put("method", confirmed.method());
        payload.put("voucherId", confirmed.voucherId());
        payload.put("voucherNo", confirmed.voucherNo());
        payload.put("paidBy", confirmed.paidBy());
        payload.put("paidAt", FinSupport.iso(confirmed.paidAt()));
        eventPublisher.publish(FinTopics.AP_PAYMENT_COMPLETED,
                FinTopics.AP_PAYMENT_COMPLETED, payload);
        audit(tenantId, "FIN_AP_PAYMENT_CONFIRM", paymentId, "付款确认 " + confirmed.paymentNo()
                + "，金额=" + confirmed.amount() + "，凭证=" + confirmed.voucherNo());
        return toPayment(confirmed, true);
    }

    /**
     * 付款核销：按采购发票分摊付款金额。预付款核销同时生成“借应付账款、贷预付账款”
     * 结转凭证（按核销明细幂等），普通付款只做子账分摊。
     */
    @Transactional
    public ApPayment allocate(String paymentId, AllocationRequest request) {
        String tenantId = FinSupport.requireTenant();
        PaymentRow payment = requirePayment(tenantId, paymentId);
        if (!"CONFIRMED".equals(payment.status())
                && !"PARTIALLY_ALLOCATED".equals(payment.status())) {
            throw ApiException.conflict("只有已确认或部分核销的付款单可以核销，当前状态："
                    + payment.status());
        }
        List<AllocationLineRequest> lines = request == null ? null : request.allocations();
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest("核销明细不能为空");
        }
        BigDecimal requested = FinSupport.ZERO;
        Map<String, BigDecimal> byInvoice = new LinkedHashMap<>();
        Map<String, InvoiceRow> invoices = new LinkedHashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        for (AllocationLineRequest line : lines) {
            if (line == null) {
                continue;
            }
            String invoiceId = requireText(line.invoiceId(), "发票");
            BigDecimal amount = FinSupport.money(line.amount());
            if (amount.signum() <= 0) {
                throw ApiException.badRequest("核销金额必须大于 0");
            }
            if (!seen.add(invoiceId)) {
                throw ApiException.badRequest("同一付款单不能重复核销同一张发票：" + invoiceId);
            }
            InvoiceRow invoice = requireInvoice(tenantId, invoiceId);
            if (!payment.supplierId().equals(invoice.supplierId())) {
                throw ApiException.unprocessable("付款单与发票供应商不一致，不能核销");
            }
            if (!OPEN_STATUSES.contains(invoice.status())) {
                throw ApiException.conflict("发票状态不允许核销：" + invoice.invoiceNo()
                        + "，当前状态：" + invoice.status());
            }
            if (amount.compareTo(invoice.outstandingAmount()) > 0) {
                throw ApiException.unprocessable("核销金额超过发票未付金额：" + invoice.invoiceNo()
                        + "，未付=" + invoice.outstandingAmount());
            }
            if (allocationExists(tenantId, paymentId, invoiceId)) {
                throw ApiException.conflict("该付款单已核销过发票 " + invoice.invoiceNo());
            }
            requested = FinSupport.sum(requested, amount);
            byInvoice.put(invoiceId, amount);
            invoices.put(invoiceId, invoice);
        }
        if (byInvoice.isEmpty()) {
            throw ApiException.badRequest("核销明细不能为空");
        }
        if (requested.compareTo(payment.unallocatedAmount()) > 0) {
            throw ApiException.unprocessable("核销金额超过付款单未核销余额：可用="
                    + payment.unallocatedAmount() + "，本次=" + requested);
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (Map.Entry<String, BigDecimal> entry : byInvoice.entrySet()) {
            InvoiceRow invoice = invoices.get(entry.getKey());
            BigDecimal amount = entry.getValue();
            BigDecimal paid = FinSupport.sum(invoice.paidAmount(), amount);
            BigDecimal outstanding = FinSupport.money(invoice.totalAmount().subtract(paid));
            String status = outstanding.signum() == 0 ? "SETTLED" : "PARTIALLY_PAID";
            String allocationId = FinSupport.id("apl");
            String offsetVoucherId = null;
            String offsetVoucherNo = null;
            if ("PREPAYMENT".equals(payment.paymentType())) {
                String summary = "预付款结转 " + payment.paymentNo();
                Voucher offset = voucherService.createSubledgerVoucher(tenantId,
                        SOURCE_PREPAY_APPLY, allocationId, summary,
                        "预付款核销采购发票 " + invoice.invoiceNo(), payment.currency(),
                        now.toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
                        List.of(new SubledgerLine("2202", summary, amount, FinSupport.ZERO,
                                        legalEntity(tenantId)),
                                new SubledgerLine("1123", summary, FinSupport.ZERO, amount,
                                        null)));
                offsetVoucherId = offset.id();
                offsetVoucherNo = offset.voucherNo();
            }
            jdbc.update("""
                    INSERT INTO fin_ap_allocation (id, tenant_id, payment_id, invoice_id, amount,
                        offset_voucher_id, offset_voucher_no, allocated_by, allocated_by_name,
                        allocated_at, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, allocationId, tenantId, paymentId, invoice.id(), amount, offsetVoucherId,
                    offsetVoucherNo, FinSupport.operatorId(), FinSupport.operatorName(), now, now);
            jdbc.update("""
                    UPDATE fin_ap_invoice SET paid_amount = ?, outstanding_amount = ?, status = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, paid, outstanding, status, now, tenantId, invoice.id());
        }
        BigDecimal allocated = FinSupport.sum(payment.allocatedAmount(), requested);
        BigDecimal unallocated = FinSupport.money(payment.amount().subtract(allocated));
        String paymentStatus = unallocated.signum() == 0 ? "ALLOCATED" : "PARTIALLY_ALLOCATED";
        jdbc.update("""
                UPDATE fin_ap_payment SET allocated_amount = ?, unallocated_amount = ?, status = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, allocated, unallocated, paymentStatus, now, tenantId, paymentId);
        audit(tenantId, "FIN_AP_PAYMENT_ALLOCATE", paymentId, "付款核销 " + payment.paymentNo()
                + "，核销金额=" + requested + "，剩余未核销=" + unallocated);
        return payment(paymentId);
    }

    // ---------------------------------------------------------------- 账龄

    /**
     * 处理相关数据，入参依次为供应商标识、asOf 入参。
     *
     * @param supplierId 供应商标识
     *
     * @param asOf asOf 入参
     *
     * @return 相关数据
     */
    public AgingReport aging(String supplierId, String asOf) {
        String tenantId = FinSupport.requireTenant();
        LocalDate date = asOf == null || asOf.isBlank() ? LocalDate.now()
                : FinSupport.date(asOf, "asOf");
        List<AgingInvoiceRow> rows = agingRows(tenantId, supplierId);
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String code : new String[]{"NOT_DUE", "D1_30", "D31_60", "D61_90", "D90_PLUS"}) {
            amounts.put(code, FinSupport.ZERO);
            counts.put(code, 0);
        }
        Map<String, AgingPartnerRow> partners = new LinkedHashMap<>();
        BigDecimal total = FinSupport.ZERO;
        for (AgingInvoiceRow row : rows) {
            String bucket = bucketOf(row.dueDate(), date);
            amounts.put(bucket, FinSupport.sum(amounts.get(bucket), row.outstandingAmount()));
            counts.put(bucket, counts.get(bucket) + 1);
            total = FinSupport.sum(total, row.outstandingAmount());
            AgingPartnerRow existing = partners.get(row.partnerId());
            BigDecimal notDue = existing == null ? FinSupport.ZERO : existing.notDue();
            BigDecimal d1 = existing == null ? FinSupport.ZERO : existing.days1To30();
            BigDecimal d31 = existing == null ? FinSupport.ZERO : existing.days31To60();
            BigDecimal d61 = existing == null ? FinSupport.ZERO : existing.days61To90();
            BigDecimal d90 = existing == null ? FinSupport.ZERO : existing.above90();
            switch (bucket) {
                case "NOT_DUE" -> notDue = FinSupport.sum(notDue, row.outstandingAmount());
                case "D1_30" -> d1 = FinSupport.sum(d1, row.outstandingAmount());
                case "D31_60" -> d31 = FinSupport.sum(d31, row.outstandingAmount());
                case "D61_90" -> d61 = FinSupport.sum(d61, row.outstandingAmount());
                default -> d90 = FinSupport.sum(d90, row.outstandingAmount());
            }
            partners.put(row.partnerId(), new AgingPartnerRow(row.partnerId(), row.partnerCode(),
                    row.partnerName(), notDue, d1, d31, d61, d90,
                    FinSupport.sum(notDue, FinSupport.sum(d1, FinSupport.sum(d31,
                            FinSupport.sum(d61, d90))))));
        }
        List<AgingBucket> buckets = List.of(
                new AgingBucket("NOT_DUE", "未到期", amounts.get("NOT_DUE"),
                        counts.get("NOT_DUE")),
                new AgingBucket("D1_30", "1-30 天", amounts.get("D1_30"), counts.get("D1_30")),
                new AgingBucket("D31_60", "31-60 天", amounts.get("D31_60"), counts.get("D31_60")),
                new AgingBucket("D61_90", "61-90 天", amounts.get("D61_90"), counts.get("D61_90")),
                new AgingBucket("D90_PLUS", "90 天以上", amounts.get("D90_PLUS"),
                        counts.get("D90_PLUS")));
        return new AgingReport(DIRECTION, date.toString(), rows.size(), total, buckets,
                new ArrayList<>(partners.values()));
    }

    // ---------------------------------------------------------------- 内部

    InvoiceRow requireInvoice(String tenantId, String invoiceId) {
        return jdbc.query("SELECT " + INVOICE_COLUMNS
                                + " FROM fin_ap_invoice WHERE tenant_id = ? AND id = ?",
                        INVOICE_MAPPER, tenantId, invoiceId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("采购发票不存在：" + invoiceId));
    }

    PaymentRow requirePayment(String tenantId, String paymentId) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS
                                + " FROM fin_ap_payment WHERE tenant_id = ? AND id = ?",
                        PAYMENT_MAPPER, tenantId, paymentId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("付款单不存在：" + paymentId));
    }

    private boolean allocationExists(String tenantId, String paymentId, String invoiceId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ap_allocation
                WHERE tenant_id = ? AND payment_id = ? AND invoice_id = ?
                """, Long.class, tenantId, paymentId, invoiceId);
        return count != null && count > 0;
    }

    private List<AgingInvoiceRow> agingRows(String tenantId, String supplierId) {
        StringBuilder sql = new StringBuilder("""
                SELECT i.supplier_id, p.code, p.name, i.due_date, i.outstanding_amount
                FROM fin_ap_invoice i
                JOIN fin_business_partner p ON p.tenant_id = i.tenant_id AND p.id = i.supplier_id
                WHERE i.tenant_id = ? AND i.outstanding_amount > 0
                  AND i.status IN ('REGISTERED', 'PARTIALLY_PAID')
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (supplierId != null && !supplierId.isBlank()) {
            sql.append(" AND i.supplier_id = ?");
            args.add(supplierId.trim());
        }
        sql.append(" ORDER BY i.due_date, i.invoice_no");
        return jdbc.query(sql.toString(), (rs, index) -> new AgingInvoiceRow(
                rs.getString("supplier_id"), rs.getString("code"), rs.getString("name"),
                rs.getDate("due_date").toLocalDate(), rs.getBigDecimal("outstanding_amount")),
                args.toArray());
    }

    private Map<String, Integer> invoiceStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "REGISTERED", "PARTIALLY_PAID", "SETTLED",
                "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_ap_invoice WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private Map<String, Integer> paymentStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "CONFIRMED", "PARTIALLY_ALLOCATED", "ALLOCATED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_ap_payment WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private String legalEntity(String tenantId) {
        List<String> values = jdbc.queryForList("""
                SELECT code FROM fin_dimension WHERE tenant_id = ? AND dim_type = 'LEGAL_ENTITY'
                ORDER BY code LIMIT 1
                """, String.class, tenantId);
        return values.isEmpty() ? null : values.get(0);
    }

    private ApInvoice toInvoice(InvoiceRow row, boolean includeAllocations) {
        List<ApAllocation> allocations = includeAllocations
                ? allocationsOfInvoice(row.tenantId(), row.id()) : List.of();
        return new ApInvoice(row.id(), row.invoiceNo(), row.invoiceDate().toString(),
                row.dueDate().toString(), row.supplierId(), row.supplierCode(), row.supplierName(),
                row.source(), row.sourceRef(), row.currency(), row.amountNet(), row.taxRate(),
                row.taxAmount(), row.totalAmount(), row.paidAmount(), row.outstandingAmount(),
                row.expenseAccountCode(), row.status(), row.description(), row.voucherId(),
                row.voucherNo(), allocations, FinSupport.iso(row.createdAt()),
                FinSupport.iso(row.updatedAt()));
    }

    private ApPayment toPayment(PaymentRow row, boolean includeAllocations) {
        List<ApAllocation> allocations = includeAllocations
                ? allocationsOfPayment(row.tenantId(), row.id()) : List.of();
        return new ApPayment(row.id(), row.paymentNo(), row.paymentDate().toString(),
                row.supplierId(), row.supplierCode(), row.supplierName(), row.currency(),
                row.amount(), row.allocatedAmount(), row.unallocatedAmount(), row.paymentType(),
                row.method(), row.referenceNo(), row.status(), row.voucherId(), row.voucherNo(),
                row.remark(), allocations, FinSupport.iso(row.createdAt()),
                FinSupport.iso(row.updatedAt()));
    }

    private List<ApAllocation> allocationsOfPayment(String tenantId, String paymentId) {
        return jdbc.query("SELECT " + ALLOCATION_COLUMNS + """
                        FROM fin_ap_allocation a
                        JOIN fin_ap_payment pay ON pay.tenant_id = a.tenant_id
                            AND pay.id = a.payment_id
                        JOIN fin_ap_invoice i ON i.tenant_id = a.tenant_id AND i.id = a.invoice_id
                        WHERE a.tenant_id = ? AND a.payment_id = ?
                        ORDER BY a.allocated_at, a.id
                        """, ALLOCATION_MAPPER, tenantId, paymentId).stream()
                .map(this::toAllocation).toList();
    }

    private List<ApAllocation> allocationsOfInvoice(String tenantId, String invoiceId) {
        return jdbc.query("SELECT " + ALLOCATION_COLUMNS + """
                        FROM fin_ap_allocation a
                        JOIN fin_ap_payment pay ON pay.tenant_id = a.tenant_id
                            AND pay.id = a.payment_id
                        JOIN fin_ap_invoice i ON i.tenant_id = a.tenant_id AND i.id = a.invoice_id
                        WHERE a.tenant_id = ? AND a.invoice_id = ?
                        ORDER BY a.allocated_at, a.id
                        """, ALLOCATION_MAPPER, tenantId, invoiceId).stream()
                .map(this::toAllocation).toList();
    }

    private ApAllocation toAllocation(AllocationRow row) {
        return new ApAllocation(row.id(), row.paymentId(), row.paymentNo(), row.invoiceId(),
                row.invoiceNo(), row.amount(), row.offsetVoucherId(), row.offsetVoucherNo(),
                row.allocatedBy(), row.allocatedByName(), FinSupport.iso(row.allocatedAt()));
    }

    private String nextNumber(String tenantId, String table, String column, String prefix,
                              LocalDate date) {
        String period = DateTimeFormatter.ofPattern("yyyyMM").format(date);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                        + " WHERE tenant_id = ? AND " + column + " LIKE ?", Integer.class,
                tenantId, prefix + "-" + period + "-%");
        int sequence = (count == null ? 0 : count) + 1;
        return prefix + "-" + period + "-" + String.format("%04d", sequence);
    }

    private record Amounts(BigDecimal net, BigDecimal rate, BigDecimal tax, BigDecimal total) {
    }

    private static Amounts amounts(BigDecimal netValue, BigDecimal rateValue,
                                   BigDecimal taxValue) {
        BigDecimal net = FinSupport.money(netValue);
        if (net.signum() <= 0) {
            throw ApiException.badRequest("不含税金额必须大于 0");
        }
        BigDecimal rate = rateValue == null ? BigDecimal.ZERO
                : rateValue.setScale(6, RoundingMode.HALF_UP);
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest("税率取值范围为 0-1");
        }
        BigDecimal tax = taxValue == null ? FinSupport.money(net.multiply(rate))
                : FinSupport.money(taxValue);
        if (tax.signum() < 0) {
            throw ApiException.badRequest("税额不能为负数");
        }
        return new Amounts(net, rate, tax, FinSupport.money(net.add(tax)));
    }

    private static String bucketOf(LocalDate dueDate, LocalDate asOf) {
        long days = ChronoUnit.DAYS.between(dueDate, asOf);
        if (days <= 0) {
            return "NOT_DUE";
        }
        if (days <= 30) {
            return "D1_30";
        }
        if (days <= 60) {
            return "D31_60";
        }
        if (days <= 90) {
            return "D61_90";
        }
        return "D90_PLUS";
    }

    private static String defaultExpenseAccount(String source) {
        return switch (source) {
            case "CONTRACT" -> "1403";
            default -> "660204";
        };
    }

    private static String normalize(String value, Set<String> allowed, String fallback,
                                    String field) {
        if (value == null || value.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            throw ApiException.badRequest(field + "不能为空");
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw ApiException.badRequest(field + "取值非法：" + value);
        }
        return normalized;
    }

    private static String currency(String value) {
        if (value == null || value.isBlank()) {
            return FinSupport.DEFAULT_CURRENCY;
        }
        String code = value.trim().toUpperCase();
        if (!code.matches("[A-Z]{3}")) {
            throw ApiException.badRequest("币种必须为 3 位字母代码：" + value);
        }
        return code;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action,
                "fin_ap_invoice", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static InvoiceRow mapInvoice(ResultSet rs, int index) throws SQLException {
        return new InvoiceRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("invoice_no"), rs.getDate("invoice_date").toLocalDate(),
                rs.getDate("due_date").toLocalDate(), rs.getString("supplier_id"),
                rs.getString("supplier_code"), rs.getString("supplier_name"),
                rs.getString("source"), rs.getString("source_ref"), rs.getString("currency"),
                rs.getBigDecimal("amount_net"), rs.getBigDecimal("tax_rate"),
                rs.getBigDecimal("tax_amount"), rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("paid_amount"), rs.getBigDecimal("outstanding_amount"),
                rs.getString("expense_account_code"), rs.getString("status"),
                rs.getString("voucher_id"), rs.getString("voucher_no"),
                rs.getString("description"), rs.getString("created_by"),
                rs.getString("created_by_name"), rs.getString("registered_by"),
                rs.getString("registered_by_name"), rs.getTimestamp("registered_at"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static PaymentRow mapPayment(ResultSet rs, int index) throws SQLException {
        return new PaymentRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("payment_no"), rs.getDate("payment_date").toLocalDate(),
                rs.getString("supplier_id"), rs.getString("supplier_code"),
                rs.getString("supplier_name"), rs.getString("currency"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("allocated_amount"),
                rs.getBigDecimal("unallocated_amount"), rs.getString("payment_type"),
                rs.getString("method"), rs.getString("reference_no"), rs.getString("status"),
                rs.getString("voucher_id"), rs.getString("voucher_no"), rs.getString("remark"),
                rs.getString("created_by"), rs.getString("created_by_name"),
                rs.getString("paid_by"), rs.getString("paid_by_name"),
                rs.getTimestamp("paid_at"), rs.getTimestamp("created_at"),
                rs.getTimestamp("updated_at"));
    }

    private static AllocationRow mapAllocation(ResultSet rs, int index) throws SQLException {
        return new AllocationRow(rs.getString("id"), rs.getString("payment_id"),
                rs.getString("payment_no"), rs.getString("invoice_id"), rs.getString("invoice_no"),
                rs.getBigDecimal("amount"), rs.getString("offset_voucher_id"),
                rs.getString("offset_voucher_no"), rs.getString("allocated_by"),
                rs.getString("allocated_by_name"), rs.getTimestamp("allocated_at"));
    }
}
