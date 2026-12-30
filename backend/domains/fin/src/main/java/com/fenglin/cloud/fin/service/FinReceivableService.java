package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import com.fenglin.cloud.fin.dto.FinArapDtos.ArAllocation;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArCreditSummary;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoicePage;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceipt;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceiptPage;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArReceiptRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningItem;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningRecord;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningReport;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.IssueInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.RecognizeRevenueRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.event.FinTopics;
import com.fenglin.cloud.fin.service.FinVoucherService.SubledgerLine;

/**
 * 应收与收入：销售发票（手工/合同来源）、收入确认、收款单、核销、账龄、信用额度与催收。
 *
 * <p>状态机：发票 DRAFT → ISSUED → PARTIALLY_RECEIVED → SETTLED（可取消 DRAFT）；
 * 收款单 DRAFT → CONFIRMED → PARTIALLY_ALLOCATED → ALLOCATED。
 * 发票开具与收款登记分别生成已记账凭证（借应收/贷收入及税费、借银行/贷应收），
 * 核销只做子账分摊，不重复生成总账凭证。</p>
 */
@Service
public class FinReceivableService {

    static final String SOURCE_INVOICE = "AR_INVOICE";
    static final String SOURCE_RECEIPT = "AR_RECEIPT";
    static final String DIRECTION = "AR";

    private static final Set<String> INVOICE_SOURCES =
            Set.of("MANUAL", "CONTRACT", "CRM_ORDER");
    private static final Set<String> OPEN_STATUSES = Set.of("ISSUED", "PARTIALLY_RECEIVED");
    private static final Set<String> RECEIPT_METHODS = Set.of("BANK", "CASH", "OTHER");
    private static final Set<String> RECEIPT_STATUSES =
            Set.of("DRAFT", "CONFIRMED", "PARTIALLY_ALLOCATED", "ALLOCATED");
    private static final Set<String> DUNNING_LEVELS =
            Set.of("LEVEL_1", "LEVEL_2", "LEVEL_3", "LEVEL_4");
    private static final Set<String> DUNNING_CHANNELS = Set.of("PHONE", "EMAIL", "SMS", "LETTER");

    private static final String INVOICE_COLUMNS = """
            id, tenant_id, invoice_no, invoice_date, due_date, customer_id, customer_code,
            customer_name, source, source_ref, contract_no, currency, amount_net, tax_rate,
            tax_amount, total_amount, received_amount, outstanding_amount, status,
            revenue_status, revenue_recognized_at, revenue_voucher_id, revenue_voucher_no,
            credit_overridden, description, created_by, created_by_name, issued_by,
            issued_by_name, issued_at, created_at, updated_at
            """;

    private static final String RECEIPT_COLUMNS = """
            id, tenant_id, receipt_no, receipt_date, customer_id, customer_code, customer_name,
            currency, amount, allocated_amount, unallocated_amount, method, reference_no,
            status, voucher_id, voucher_no, remark, created_by, created_by_name, registered_by,
            registered_by_name, registered_at, created_at, updated_at
            """;

    private static final String ALLOCATION_COLUMNS = """
            a.id, a.receipt_id, r.receipt_no, a.invoice_id, i.invoice_no, a.amount,
            a.allocated_by, a.allocated_by_name, a.allocated_at
            """;

    private static final RowMapper<InvoiceRow> INVOICE_MAPPER = FinReceivableService::mapInvoice;
    private static final RowMapper<ReceiptRow> RECEIPT_MAPPER = FinReceivableService::mapReceipt;
    private static final RowMapper<AllocationRow> ALLOCATION_MAPPER =
            FinReceivableService::mapAllocation;

    record InvoiceRow(String id, String tenantId, String invoiceNo, LocalDate invoiceDate,
                      LocalDate dueDate, String customerId, String customerCode,
                      String customerName, String source, String sourceRef, String contractNo,
                      String currency, BigDecimal amountNet, BigDecimal taxRate,
                      BigDecimal taxAmount, BigDecimal totalAmount, BigDecimal receivedAmount,
                      BigDecimal outstandingAmount, String status, String revenueStatus,
                      Timestamp revenueRecognizedAt, String revenueVoucherId,
                      String revenueVoucherNo, boolean creditOverridden, String description,
                      String createdBy, String createdByName, String issuedBy,
                      String issuedByName, Timestamp issuedAt, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    record ReceiptRow(String id, String tenantId, String receiptNo, LocalDate receiptDate,
                      String customerId, String customerCode, String customerName, String currency,
                      BigDecimal amount, BigDecimal allocatedAmount, BigDecimal unallocatedAmount,
                      String method, String referenceNo, String status, String voucherId,
                      String voucherNo, String remark, String createdBy, String createdByName,
                      String registeredBy, String registeredByName, Timestamp registeredAt,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    record AllocationRow(String id, String receiptId, String receiptNo, String invoiceId,
                         String invoiceNo, BigDecimal amount, String allocatedBy,
                         String allocatedByName, Timestamp allocatedAt) {
    }

    record AgingInvoiceRow(String partnerId, String partnerCode, String partnerName,
                           LocalDate dueDate, BigDecimal outstandingAmount) {
    }

    record DunningRow(String id, String invoiceNo, String customerId, String customerCode,
                      String customerName, LocalDate dueDate, BigDecimal outstandingAmount,
                      Timestamp lastRemindedAt) {
    }

    private final JdbcTemplate jdbc;
    private final FinPartyService partyService;
    private final FinVoucherService voucherService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinReceivableService(JdbcTemplate jdbc, FinPartyService partyService,
                                FinVoucherService voucherService,
                                DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.partyService = partyService;
        this.voucherService = voucherService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 销售发票

    public ArInvoicePage invoices(String customerId, String status, String source, String keyword,
                                  String from, String to, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (customerId != null && !customerId.isBlank()) {
            where.append(" AND customer_id = ?");
            args.add(customerId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        LocalDate fromDate = from == null || from.isBlank() ? null : FinSupport.date(from, "from");
        LocalDate toDate = to == null || to.isBlank() ? null : FinSupport.date(to, "to");
        if (fromDate != null) {
            where.append(" AND invoice_date >= ?");
            args.add(fromDate);
        }
        if (toDate != null) {
            where.append(" AND invoice_date <= ?");
            args.add(toDate);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(invoice_no) LIKE ? OR LOWER(customer_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_ar_invoice" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ArInvoice> items = jdbc.query("SELECT " + INVOICE_COLUMNS + " FROM fin_ar_invoice"
                        + where + " ORDER BY invoice_date DESC, invoice_no DESC LIMIT ? OFFSET ?",
                INVOICE_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toInvoice(row, false)).toList();
        return new ArInvoicePage(items, total == null ? 0 : total, currentPage, pageSize,
                invoiceStatusCounts(tenantId), creditSummary(tenantId, customerId));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    public ArInvoice invoice(String invoiceId) {
        String tenantId = FinSupport.requireTenant();
        return toInvoice(requireInvoice(tenantId, invoiceId), true);
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public ArInvoice createInvoice(CreateArInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        FinPartyService.PartnerRow customer = partyService.require(tenantId,
                requireText(request.customerId(), "客户"), "CUSTOMER");
        LocalDate invoiceDate = FinSupport.date(request.invoiceDate(), "开票日期");
        LocalDate dueDate = request.dueDate() == null || request.dueDate().isBlank()
                ? invoiceDate.plusDays(customer.creditDays())
                : FinSupport.date(request.dueDate(), "到期日");
        if (dueDate.isBefore(invoiceDate)) {
            throw ApiException.badRequest("到期日不能早于开票日期");
        }
        String source = normalize(request.source(), INVOICE_SOURCES, "MANUAL", "发票来源");
        String sourceRef = text(request.sourceRef());
        if ("CONTRACT".equals(source) && sourceRef == null && text(request.contractNo()) == null) {
            throw ApiException.badRequest("合同来源发票必须提供合同编号");
        }
        Amounts amounts = amounts(request.amountNet(), request.taxRate(), request.taxAmount());
        String currency = currency(request.currency());
        String id = FinSupport.id("ari");
        Timestamp now = Timestamp.from(Instant.now());
        String invoiceNo = nextNumber(tenantId, "fin_ar_invoice", "invoice_no", "AR", invoiceDate);
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_ar_invoice (id, tenant_id, invoice_no, invoice_date,
                            due_date, customer_id, customer_code, customer_name, source, source_ref,
                            contract_no, currency, amount_net, tax_rate, tax_amount, total_amount,
                            received_amount, outstanding_amount, status, revenue_status,
                            revenue_recognized_at, revenue_voucher_id, revenue_voucher_no,
                            credit_overridden, description, created_by, created_by_name, issued_by,
                            issued_by_name, issued_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT',
                            'UNRECOGNIZED', NULL, NULL, NULL, FALSE, ?, ?, ?, NULL, NULL, NULL,
                            ?, ?)
                        """, id, tenantId, invoiceNo, invoiceDate, dueDate, customer.id(),
                        customer.code(), customer.name(), source, sourceRef,
                        FinSupport.clip(text(request.contractNo()), 64), currency,
                        amounts.net(), amounts.rate(), amounts.tax(), amounts.total(),
                        FinSupport.ZERO, amounts.total(), FinSupport.clip(text(request.description()), 500),
                        FinSupport.operatorId(), FinSupport.operatorName(), now, now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5) {
                    throw ApiException.conflict("销售发票号生成冲突，请重试");
                }
                invoiceNo = nextNumber(tenantId, "fin_ar_invoice", "invoice_no", "AR", invoiceDate);
            }
        }
        audit(tenantId, "FIN_AR_INVOICE_CREATE", id, "新建销售发票 " + invoiceNo
                + "，客户=" + customer.name() + "，含税金额=" + amounts.total());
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
    public ArInvoice updateInvoice(String invoiceId, CreateArInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿发票可以修改，当前状态：" + row.status());
        }
        if ("RECOGNIZED".equals(row.revenueStatus())) {
            throw ApiException.conflict("收入已确认的发票不允许修改");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        LocalDate invoiceDate = request.invoiceDate() == null || request.invoiceDate().isBlank()
                ? row.invoiceDate() : FinSupport.date(request.invoiceDate(), "开票日期");
        LocalDate dueDate = request.dueDate() == null || request.dueDate().isBlank()
                ? row.dueDate() : FinSupport.date(request.dueDate(), "到期日");
        if (dueDate.isBefore(invoiceDate)) {
            throw ApiException.badRequest("到期日不能早于开票日期");
        }
        Amounts amounts = request.amountNet() == null
                ? new Amounts(row.amountNet(), row.taxRate(), row.taxAmount(), row.totalAmount())
                : amounts(request.amountNet(), request.taxRate(), request.taxAmount());
        String source = request.source() == null || request.source().isBlank()
                ? row.source() : normalize(request.source(), INVOICE_SOURCES, row.source(), "发票来源");
        String sourceRef = request.sourceRef() == null ? row.sourceRef() : text(request.sourceRef());
        jdbc.update("""
                UPDATE fin_ar_invoice SET invoice_date = ?, due_date = ?, source = ?, source_ref = ?,
                    contract_no = ?, currency = ?, amount_net = ?, tax_rate = ?, tax_amount = ?,
                    total_amount = ?, outstanding_amount = ?, description = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, invoiceDate, dueDate, source, sourceRef,
                FinSupport.clip(request.contractNo() == null ? row.contractNo()
                        : text(request.contractNo()), 64),
                currency(request.currency() == null ? row.currency() : request.currency()),
                amounts.net(), amounts.rate(), amounts.tax(), amounts.total(), amounts.total(),
                FinSupport.clip(request.description() == null ? row.description()
                        : text(request.description()), 500),
                Timestamp.from(Instant.now()), tenantId, invoiceId);
        audit(tenantId, "FIN_AR_INVOICE_UPDATE", invoiceId, "修改销售发票 " + row.invoiceNo());
        return invoice(invoiceId);
    }

    /**
     * 收入确认：按发票含税金额借记应收账款，贷记主营业务收入与应交税费。
     * 合同来源发票可在开具前确认收入；同一发票只生成一张收入确认凭证。
     */
    @Transactional
    public ArInvoice recognizeRevenue(String invoiceId, RecognizeRevenueRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        return toInvoice(recognizeRevenueInternal(tenantId, row, request), true);
    }

    private InvoiceRow recognizeRevenueInternal(String tenantId, InvoiceRow row,
                                                RecognizeRevenueRequest request) {
        if ("CANCELLED".equals(row.status())) {
            throw ApiException.conflict("已取消发票不能确认收入");
        }
        if ("RECOGNIZED".equals(row.revenueStatus())) {
            throw ApiException.conflict("收入已确认，请勿重复确认");
        }
        LocalDate revenueDate = request == null || request.revenueDate() == null
                || request.revenueDate().isBlank()
                ? row.invoiceDate() : FinSupport.date(request.revenueDate(), "收入确认日期");
        String summary = "销售收入确认 " + row.invoiceNo();
        List<SubledgerLine> lines = new ArrayList<>();
        lines.add(new SubledgerLine("1122", summary, row.totalAmount(), FinSupport.ZERO,
                legalEntity(tenantId)));
        lines.add(new SubledgerLine("6001", summary, FinSupport.ZERO, row.amountNet(), null));
        if (row.taxAmount().signum() > 0) {
            lines.add(new SubledgerLine("2221", summary, FinSupport.ZERO, row.taxAmount(), null));
        }
        String memo = "来源销售发票 " + row.invoiceNo()
                + (request == null || request.comment() == null ? "" : "；" + request.comment());
        Voucher voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_INVOICE, row.id(),
                summary, memo, row.currency(), revenueDate, lines);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_ar_invoice SET revenue_status = 'RECOGNIZED', revenue_recognized_at = ?,
                    revenue_voucher_id = ?, revenue_voucher_no = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND revenue_status = 'UNRECOGNIZED'
                """, now, voucher.id(), voucher.voucherNo(), now, tenantId, row.id());
        audit(tenantId, "FIN_AR_REVENUE_RECOGNIZE", row.id(), "确认销售收入 " + row.invoiceNo()
                + "，金额=" + row.totalAmount() + "，凭证=" + voucher.voucherNo());
        return requireInvoice(tenantId, row.id());
    }

    /**
     * 开具销售发票：DRAFT → ISSUED，自动完成收入确认，并按客户信用额度校验敞口。
     * 超过额度时默认拒绝；显式 overrideCreditLimit=true 时放行并留痕。
     */
    @Transactional
    public ArInvoice issue(String invoiceId, IssueInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿发票可以开具，当前状态：" + row.status());
        }
        InvoiceRow recognized = "RECOGNIZED".equals(row.revenueStatus())
                ? row : recognizeRevenueInternal(tenantId, row, null);
        FinPartyService.PartnerRow customer = partyService.requireAny(tenantId,
                recognized.customerId());
        boolean override = request != null && Boolean.TRUE.equals(request.overrideCreditLimit());
        BigDecimal exposure = exposure(tenantId, recognized.customerId(), recognized.id());
        boolean exceeded = false;
        if (customer.creditLimit() != null) {
            BigDecimal projected = FinSupport.sum(exposure, recognized.totalAmount());
            exceeded = projected.compareTo(customer.creditLimit()) > 0;
            if (exceeded && !override) {
                throw ApiException.unprocessable("客户信用额度不足：额度=" + customer.creditLimit()
                        + "，已用敞口=" + exposure + "，本单金额=" + recognized.totalAmount()
                        + "；如确需开具请显式选择超额放行");
            }
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_ar_invoice SET status = 'ISSUED', issued_by = ?, issued_by_name = ?,
                    issued_at = ?, credit_overridden = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now,
                exceeded && override, now, tenantId, invoiceId);
        if (updated == 0) {
            throw ApiException.conflict("发票状态已变化，请刷新后重试");
        }
        InvoiceRow issued = requireInvoice(tenantId, invoiceId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", issued.id());
        payload.put("invoiceNo", issued.invoiceNo());
        payload.put("tenantId", tenantId);
        payload.put("customerId", issued.customerId());
        payload.put("customerCode", issued.customerCode());
        payload.put("customerName", issued.customerName());
        payload.put("invoiceDate", issued.invoiceDate().toString());
        payload.put("dueDate", issued.dueDate().toString());
        payload.put("currency", issued.currency());
        payload.put("amountNet", issued.amountNet());
        payload.put("taxAmount", issued.taxAmount());
        payload.put("totalAmount", issued.totalAmount());
        payload.put("source", issued.source());
        payload.put("sourceRef", issued.sourceRef());
        payload.put("billToName", issued.customerName());
        String externalRef = partyService.externalRef(tenantId, issued.customerId());
        if (externalRef != null) {
            payload.put("externalRef", externalRef);
        }
        payload.put("voucherId", issued.revenueVoucherId());
        payload.put("voucherNo", issued.revenueVoucherNo());
        payload.put("issuedBy", issued.issuedBy());
        payload.put("issuedAt", FinSupport.iso(issued.issuedAt()));
        eventPublisher.publish(FinTopics.AR_INVOICE_ISSUED, FinTopics.AR_INVOICE_ISSUED, payload);
        audit(tenantId, "FIN_AR_INVOICE_ISSUE", invoiceId, "开具销售发票 " + issued.invoiceNo()
                + "，含税金额=" + issued.totalAmount()
                + (issued.creditOverridden() ? "，信用额度超额放行" : ""));
        return toInvoice(issued, true);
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
    public ArInvoice cancelInvoice(String invoiceId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿发票可以取消，当前状态：" + row.status());
        }
        if ("RECOGNIZED".equals(row.revenueStatus())) {
            throw ApiException.conflict("收入已确认的发票不能取消，请先红冲收入凭证");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_ar_invoice SET status = 'CANCELLED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, tenantId, invoiceId);
        audit(tenantId, "FIN_AR_INVOICE_CANCEL", invoiceId, "取消销售发票 " + row.invoiceNo()
                + (request == null || request.comment() == null ? "" : "，原因：" + request.comment()));
        return invoice(invoiceId);
    }

    /**
     * 作废已开具且未收款的发票：CANCELLED 并发布 {@code fl.fin.ar.invoice.voided.v1}，
     * CRM 客户 360 据此把发票快照置为 VOID。
     */
    @Transactional
    public ArInvoice voidInvoice(String invoiceId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if (!"ISSUED".equals(row.status()) && !"PARTIALLY_RECEIVED".equals(row.status())) {
            throw ApiException.conflict("只有已开具发票可以作废，当前状态：" + row.status());
        }
        if (row.receivedAmount().signum() > 0) {
            throw ApiException.conflict("发票已收款，不能直接作废，请先红冲收款");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_ar_invoice SET status = 'CANCELLED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('ISSUED', 'PARTIALLY_RECEIVED')
                """, now, tenantId, invoiceId);
        if (updated == 0) {
            throw ApiException.conflict("发票状态已变化，请刷新后重试");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", row.id());
        payload.put("invoiceNo", row.invoiceNo());
        payload.put("tenantId", tenantId);
        payload.put("customerId", row.customerId());
        payload.put("customerCode", row.customerCode());
        payload.put("totalAmount", row.totalAmount());
        payload.put("reason", request == null ? null : request.comment());
        payload.put("voidedAt", now.toInstant().toString());
        String externalRef = partyService.externalRef(tenantId, row.customerId());
        if (externalRef != null) {
            payload.put("externalRef", externalRef);
        }
        eventPublisher.publish(FinTopics.AR_INVOICE_VOIDED, FinTopics.AR_INVOICE_VOIDED, payload);
        audit(tenantId, "FIN_AR_INVOICE_VOID", invoiceId, "作废销售发票 " + row.invoiceNo()
                + (request == null || request.comment() == null ? "" : "，原因：" + request.comment()));
        return invoice(invoiceId);
    }

    // ---------------------------------------------------------------- 收款与核销

    public ArReceiptPage receipts(String customerId, String status, String keyword, String page,
                                  String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (customerId != null && !customerId.isBlank()) {
            where.append(" AND customer_id = ?");
            args.add(customerId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(receipt_no) LIKE ? OR LOWER(customer_name) LIKE ?"
                    + " OR LOWER(COALESCE(reference_no, '')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_ar_receipt" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ArReceipt> items = jdbc.query("SELECT " + RECEIPT_COLUMNS + " FROM fin_ar_receipt"
                        + where + " ORDER BY receipt_date DESC, receipt_no DESC LIMIT ? OFFSET ?",
                RECEIPT_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toReceipt(row, false)).toList();
        return new ArReceiptPage(items, total == null ? 0 : total, currentPage, pageSize,
                receiptStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为receiptId 入参。
     *
     * @param receiptId receiptId 入参
     *
     * @return 相关数据
     */
    public ArReceipt receipt(String receiptId) {
        return toReceipt(requireReceipt(FinSupport.requireTenant(), receiptId), true);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ArReceipt createReceipt(CreateArReceiptRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        FinPartyService.PartnerRow customer = partyService.require(tenantId,
                requireText(request.customerId(), "客户"), "CUSTOMER");
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("收款金额必须大于 0");
        }
        String method = normalize(request.method(), RECEIPT_METHODS, "BANK", "收款方式");
        LocalDate receiptDate = FinSupport.date(request.receiptDate(), "收款日期");
        String id = FinSupport.id("arr");
        String receiptNo = nextNumber(tenantId, "fin_ar_receipt", "receipt_no", "SK", receiptDate);
        Timestamp now = Timestamp.from(Instant.now());
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_ar_receipt (id, tenant_id, receipt_no, receipt_date,
                            customer_id, customer_code, customer_name, currency, amount,
                            allocated_amount, unallocated_amount, method, reference_no, status,
                            voucher_id, voucher_no, remark, created_by, created_by_name,
                            registered_by, registered_by_name, registered_at, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, 'DRAFT', NULL, NULL, ?,
                            ?, ?, NULL, NULL, NULL, ?, ?)
                        """, id, tenantId, receiptNo, receiptDate, customer.id(), customer.code(),
                        customer.name(), currency(request.currency()), amount, amount, method,
                        FinSupport.clip(text(request.referenceNo()), 64),
                        FinSupport.clip(text(request.remark()), 500), FinSupport.operatorId(),
                        FinSupport.operatorName(), now, now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5) {
                    throw ApiException.conflict("收款单号生成冲突，请重试");
                }
                receiptNo = nextNumber(tenantId, "fin_ar_receipt", "receipt_no", "SK", receiptDate);
            }
        }
        audit(tenantId, "FIN_AR_RECEIPT_CREATE", id, "新建收款单 " + receiptNo
                + "，客户=" + customer.name() + "，金额=" + amount);
        return receipt(id);
    }

    /**
     * 收款登记：DRAFT → CONFIRMED，生成“借银行存款、贷应收账款”凭证并发布事件。
     */
    @Transactional
    public ArReceipt confirmReceipt(String receiptId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        ReceiptRow row = requireReceipt(tenantId, receiptId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿收款单可以登记，当前状态：" + row.status());
        }
        String summary = "销售收款 " + row.receiptNo();
        Voucher voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_RECEIPT,
                row.id(), summary,
                "来源收款单 " + row.receiptNo()
                        + (request == null || request.comment() == null ? "" : "；" + request.comment()),
                row.currency(), row.receiptDate(),
                List.of(new SubledgerLine("1002", summary, row.amount(), FinSupport.ZERO, null),
                        new SubledgerLine("1122", summary, FinSupport.ZERO, row.amount(),
                                legalEntity(tenantId))));
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_ar_receipt SET status = 'CONFIRMED', voucher_id = ?, voucher_no = ?,
                    registered_by = ?, registered_by_name = ?, registered_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, voucher.id(), voucher.voucherNo(), FinSupport.operatorId(),
                FinSupport.operatorName(), now, now, tenantId, receiptId);
        if (updated == 0) {
            throw ApiException.conflict("收款单状态已变化，请刷新后重试");
        }
        ReceiptRow confirmed = requireReceipt(tenantId, receiptId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("receiptId", confirmed.id());
        payload.put("receiptNo", confirmed.receiptNo());
        payload.put("tenantId", tenantId);
        payload.put("customerId", confirmed.customerId());
        payload.put("customerCode", confirmed.customerCode());
        payload.put("customerName", confirmed.customerName());
        payload.put("receiptDate", confirmed.receiptDate().toString());
        payload.put("currency", confirmed.currency());
        payload.put("amount", confirmed.amount());
        payload.put("method", confirmed.method());
        payload.put("voucherId", confirmed.voucherId());
        payload.put("voucherNo", confirmed.voucherNo());
        payload.put("registeredBy", confirmed.registeredBy());
        payload.put("registeredAt", FinSupport.iso(confirmed.registeredAt()));
        eventPublisher.publish(FinTopics.AR_RECEIPT_REGISTERED,
                FinTopics.AR_RECEIPT_REGISTERED, payload);
        audit(tenantId, "FIN_AR_RECEIPT_REGISTER", receiptId, "收款登记 " + confirmed.receiptNo()
                + "，金额=" + confirmed.amount() + "，凭证=" + confirmed.voucherNo());
        return toReceipt(confirmed, true);
    }

    /**
     * 收款核销：按发票分摊收款金额，更新发票已收/未收与收款单已核销/未核销。
     * 核销只影响子账，不重复生成总账凭证。
     */
    @Transactional
    public ArReceipt allocate(String receiptId, AllocationRequest request) {
        String tenantId = FinSupport.requireTenant();
        ReceiptRow receipt = requireReceipt(tenantId, receiptId);
        if (!"CONFIRMED".equals(receipt.status())
                && !"PARTIALLY_ALLOCATED".equals(receipt.status())) {
            throw ApiException.conflict("只有已登记或部分核销的收款单可以核销，当前状态："
                    + receipt.status());
        }
        List<AllocationLineRequest> lines = request == null ? null : request.allocations();
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest("核销明细不能为空");
        }
        BigDecimal available = receipt.unallocatedAmount();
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
                throw ApiException.badRequest("同一收款单不能重复核销同一张发票：" + invoiceId);
            }
            InvoiceRow invoice = requireInvoice(tenantId, invoiceId);
            if (!receipt.customerId().equals(invoice.customerId())) {
                throw ApiException.unprocessable("收款单与发票客户不一致，不能核销");
            }
            if (!OPEN_STATUSES.contains(invoice.status())) {
                throw ApiException.conflict("发票状态不允许核销：" + invoice.invoiceNo()
                        + "，当前状态：" + invoice.status());
            }
            if (amount.compareTo(invoice.outstandingAmount()) > 0) {
                throw ApiException.unprocessable("核销金额超过发票未收金额：" + invoice.invoiceNo()
                        + "，未收=" + invoice.outstandingAmount());
            }
            if (allocationExists(tenantId, receiptId, invoiceId)) {
                throw ApiException.conflict("该收款单已核销过发票 " + invoice.invoiceNo());
            }
            requested = FinSupport.sum(requested, amount);
            byInvoice.put(invoiceId, amount);
            invoices.put(invoiceId, invoice);
        }
        if (byInvoice.isEmpty()) {
            throw ApiException.badRequest("核销明细不能为空");
        }
        if (requested.compareTo(available) > 0) {
            throw ApiException.unprocessable("核销金额超过收款单未核销余额：可用=" + available
                    + "，本次=" + requested);
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (Map.Entry<String, BigDecimal> entry : byInvoice.entrySet()) {
            InvoiceRow invoice = invoices.get(entry.getKey());
            BigDecimal amount = entry.getValue();
            BigDecimal received = FinSupport.sum(invoice.receivedAmount(), amount);
            BigDecimal outstanding = FinSupport.money(invoice.totalAmount().subtract(received));
            String status = outstanding.signum() == 0 ? "SETTLED" : "PARTIALLY_RECEIVED";
            jdbc.update("""
                    INSERT INTO fin_ar_allocation (id, tenant_id, receipt_id, invoice_id, amount,
                        allocated_by, allocated_by_name, allocated_at, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, FinSupport.id("arl"), tenantId, receiptId, invoice.id(), amount,
                    FinSupport.operatorId(), FinSupport.operatorName(), now, now);
            jdbc.update("""
                    UPDATE fin_ar_invoice SET received_amount = ?, outstanding_amount = ?,
                        status = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, received, outstanding, status, now, tenantId, invoice.id());
        }
        BigDecimal allocated = FinSupport.sum(receipt.allocatedAmount(), requested);
        BigDecimal unallocated = FinSupport.money(receipt.amount().subtract(allocated));
        String receiptStatus = unallocated.signum() == 0 ? "ALLOCATED" : "PARTIALLY_ALLOCATED";
        jdbc.update("""
                UPDATE fin_ar_receipt SET allocated_amount = ?, unallocated_amount = ?, status = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, allocated, unallocated, receiptStatus, now, tenantId, receiptId);
        audit(tenantId, "FIN_AR_RECEIPT_ALLOCATE", receiptId, "收款核销 " + receipt.receiptNo()
                + "，核销金额=" + requested + "，剩余未核销=" + unallocated);
        return receipt(receiptId);
    }

    // ---------------------------------------------------------------- 账龄与催收

    /**
     * 处理相关数据，入参依次为客户标识、asOf 入参。
     *
     * @param customerId 客户标识
     *
     * @param asOf asOf 入参
     *
     * @return 相关数据
     */
    public AgingReport aging(String customerId, String asOf) {
        String tenantId = FinSupport.requireTenant();
        LocalDate date = asOf == null || asOf.isBlank() ? LocalDate.now()
                : FinSupport.date(asOf, "asOf");
        List<AgingInvoiceRow> rows = agingRows(tenantId, customerId, date);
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

    /**
     * 处理相关数据，入参依次为asOf 入参、level 入参、minDaysOverdue 入参。
     *
     * @param asOf asOf 入参
     *
     * @param level level 入参
     *
     * @param minDaysOverdue minDaysOverdue 入参
     *
     * @return 相关数据
     */
    public DunningReport dunning(String asOf, String level, Integer minDaysOverdue) {
        String tenantId = FinSupport.requireTenant();
        LocalDate date = asOf == null || asOf.isBlank() ? LocalDate.now()
                : FinSupport.date(asOf, "asOf");
        String levelFilter = level == null || level.isBlank() ? null
                : normalize(level, DUNNING_LEVELS, null, "催收等级");
        int minDays = minDaysOverdue == null ? 1 : Math.max(1, minDaysOverdue);
        List<DunningItem> items = new ArrayList<>();
        BigDecimal total = FinSupport.ZERO;
        List<DunningRow> rows = jdbc.query("""
                SELECT i.id, i.invoice_no, i.customer_id, p.code customer_code, p.name customer_name,
                       i.due_date, i.outstanding_amount,
                       (SELECT MAX(d.reminded_at) FROM fin_ar_dunning d
                         WHERE d.tenant_id = i.tenant_id AND d.invoice_id = i.id) last_reminded_at
                FROM fin_ar_invoice i
                JOIN fin_business_partner p ON p.tenant_id = i.tenant_id AND p.id = i.customer_id
                WHERE i.tenant_id = ? AND i.outstanding_amount > 0
                  AND i.status IN ('ISSUED', 'PARTIALLY_RECEIVED') AND i.due_date < ?
                ORDER BY i.due_date, i.invoice_no
                """, (rs, index) -> new DunningRow(rs.getString("id"),
                rs.getString("invoice_no"), rs.getString("customer_id"),
                rs.getString("customer_code"), rs.getString("customer_name"),
                rs.getDate("due_date").toLocalDate(), rs.getBigDecimal("outstanding_amount"),
                rs.getTimestamp("last_reminded_at")), tenantId, date);
        for (DunningRow row : rows) {
            int days = (int) ChronoUnit.DAYS.between(row.dueDate(), date);
            String resolvedLevel = levelOf(days);
            if (days < minDays) {
                continue;
            }
            if (levelFilter != null && !levelFilter.equals(resolvedLevel)) {
                continue;
            }
            items.add(new DunningItem(row.id(), row.invoiceNo(), row.customerId(),
                    row.customerCode(), row.customerName(), row.dueDate().toString(), days,
                    row.outstandingAmount(), resolvedLevel, FinSupport.iso(row.lastRemindedAt())));
            total = FinSupport.sum(total, row.outstandingAmount());
        }
        return new DunningReport(date.toString(), levelFilter, items.size(), total, items);
    }

    /**
     * 处理相关数据，入参依次为发票、请求体。
     *
     * @param invoiceId 发票
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DunningRecord remind(String invoiceId, DunningRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow invoice = requireInvoice(tenantId, invoiceId);
        if (!OPEN_STATUSES.contains(invoice.status())) {
            throw ApiException.conflict("只有未结清发票可以记录催收，当前状态：" + invoice.status());
        }
        LocalDate today = LocalDate.now();
        int days = (int) ChronoUnit.DAYS.between(invoice.dueDate(), today);
        String level = request == null || request.level() == null || request.level().isBlank()
                ? levelOf(Math.max(days, 1)) : normalize(request.level(), DUNNING_LEVELS,
                "LEVEL_1", "催收等级");
        String channel = request == null || request.channel() == null || request.channel().isBlank()
                ? "PHONE" : normalize(request.channel(), DUNNING_CHANNELS, "PHONE", "催收渠道");
        String id = FinSupport.id("dun");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_ar_dunning (id, tenant_id, invoice_id, level, channel, note,
                    reminded_by, reminded_by_name, reminded_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, invoiceId, level, channel,
                FinSupport.clip(request == null ? null : text(request.note()), 500),
                FinSupport.operatorId(), FinSupport.operatorName(), now, now);
        audit(tenantId, "FIN_AR_DUNNING", invoiceId, "催收提醒 " + invoice.invoiceNo()
                + "，等级=" + level + "，渠道=" + channel);
        return new DunningRecord(id, invoiceId, level, channel,
                request == null ? null : text(request.note()), FinSupport.operatorId(),
                FinSupport.operatorName(), FinSupport.iso(now));
    }

    // ---------------------------------------------------------------- 内部

    InvoiceRow requireInvoice(String tenantId, String invoiceId) {
        return jdbc.query("SELECT " + INVOICE_COLUMNS
                                + " FROM fin_ar_invoice WHERE tenant_id = ? AND id = ?",
                        INVOICE_MAPPER, tenantId, invoiceId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("销售发票不存在：" + invoiceId));
    }

    ReceiptRow requireReceipt(String tenantId, String receiptId) {
        return jdbc.query("SELECT " + RECEIPT_COLUMNS
                                + " FROM fin_ar_receipt WHERE tenant_id = ? AND id = ?",
                        RECEIPT_MAPPER, tenantId, receiptId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("收款单不存在：" + receiptId));
    }

    private boolean allocationExists(String tenantId, String receiptId, String invoiceId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ar_allocation
                WHERE tenant_id = ? AND receipt_id = ? AND invoice_id = ?
                """, Long.class, tenantId, receiptId, invoiceId);
        return count != null && count > 0;
    }

    private BigDecimal exposure(String tenantId, String customerId, String excludeInvoiceId) {
        BigDecimal sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(outstanding_amount), 0.0000) FROM fin_ar_invoice
                WHERE tenant_id = ? AND customer_id = ? AND id <> ?
                  AND status IN ('ISSUED', 'PARTIALLY_RECEIVED')
                """, BigDecimal.class, tenantId, customerId, excludeInvoiceId);
        return FinSupport.money(sum);
    }

    private ArCreditSummary creditSummary(String tenantId, String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return null;
        }
        Optional<FinPartyService.PartnerRow> partner = jdbc.query("""
                        SELECT id, tenant_id, partner_type, code, name, tax_no, credit_limit,
                               credit_days, contact_name, contact_phone, contact_email, status,
                               source_system, external_ref, remark, created_at, updated_at
                        FROM fin_business_partner WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new FinPartyService.PartnerRow(rs.getString("id"),
                        rs.getString("tenant_id"), rs.getString("partner_type"),
                        rs.getString("code"), rs.getString("name"), rs.getString("tax_no"),
                        rs.getBigDecimal("credit_limit"), rs.getInt("credit_days"),
                        rs.getString("contact_name"), rs.getString("contact_phone"),
                        rs.getString("contact_email"), rs.getString("status"),
                        rs.getString("source_system"), rs.getString("external_ref"),
                        rs.getString("remark"), rs.getTimestamp("created_at"),
                        rs.getTimestamp("updated_at")),
                tenantId, customerId.trim()).stream().findFirst();
        if (partner.isEmpty()) {
            return null;
        }
        BigDecimal limit = partner.get().creditLimit();
        BigDecimal used = exposure(tenantId, customerId, "");
        BigDecimal available = limit == null ? null : FinSupport.money(limit.subtract(used));
        return new ArCreditSummary(partner.get().id(), limit, used, available,
                limit != null && used.compareTo(limit) > 0);
    }

    private List<AgingInvoiceRow> agingRows(String tenantId, String customerId, LocalDate asOf) {
        StringBuilder sql = new StringBuilder("""
                SELECT i.customer_id, p.code, p.name, i.due_date, i.outstanding_amount
                FROM fin_ar_invoice i
                JOIN fin_business_partner p ON p.tenant_id = i.tenant_id AND p.id = i.customer_id
                WHERE i.tenant_id = ? AND i.outstanding_amount > 0
                  AND i.status IN ('ISSUED', 'PARTIALLY_RECEIVED')
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (customerId != null && !customerId.isBlank()) {
            sql.append(" AND i.customer_id = ?");
            args.add(customerId.trim());
        }
        sql.append(" ORDER BY i.due_date, i.invoice_no");
        return jdbc.query(sql.toString(), (rs, index) -> new AgingInvoiceRow(
                rs.getString("customer_id"), rs.getString("code"), rs.getString("name"),
                rs.getDate("due_date").toLocalDate(), rs.getBigDecimal("outstanding_amount")),
                args.toArray());
    }

    private Map<String, Integer> invoiceStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "ISSUED", "PARTIALLY_RECEIVED", "SETTLED",
                "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_ar_invoice WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private Map<String, Integer> receiptStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "CONFIRMED", "PARTIALLY_ALLOCATED", "ALLOCATED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_ar_receipt WHERE tenant_id = ?"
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

    private ArInvoice toInvoice(InvoiceRow row, boolean includeAllocations) {
        List<ArAllocation> allocations = includeAllocations
                ? allocationsOfInvoice(row.tenantId(), row.id()) : List.of();
        return new ArInvoice(row.id(), row.invoiceNo(), row.invoiceDate().toString(),
                row.dueDate().toString(), row.customerId(), row.customerCode(), row.customerName(),
                row.source(), row.sourceRef(), row.contractNo(), row.currency(), row.amountNet(),
                row.taxRate(), row.taxAmount(), row.totalAmount(), row.receivedAmount(),
                row.outstandingAmount(), row.status(), row.revenueStatus(),
                FinSupport.iso(row.revenueRecognizedAt()), row.creditOverridden(),
                row.description(), row.revenueVoucherId(), row.revenueVoucherNo(), allocations,
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private ArReceipt toReceipt(ReceiptRow row, boolean includeAllocations) {
        List<ArAllocation> allocations = includeAllocations
                ? allocationsOfReceipt(row.tenantId(), row.id()) : List.of();
        return new ArReceipt(row.id(), row.receiptNo(), row.receiptDate().toString(),
                row.customerId(), row.customerCode(), row.customerName(), row.currency(),
                row.amount(), row.allocatedAmount(), row.unallocatedAmount(), row.method(),
                row.referenceNo(), row.status(), row.voucherId(), row.voucherNo(), row.remark(),
                allocations, FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private List<ArAllocation> allocationsOfReceipt(String tenantId, String receiptId) {
        return jdbc.query("SELECT " + ALLOCATION_COLUMNS + """
                        FROM fin_ar_allocation a
                        JOIN fin_ar_receipt r ON r.tenant_id = a.tenant_id AND r.id = a.receipt_id
                        JOIN fin_ar_invoice i ON i.tenant_id = a.tenant_id AND i.id = a.invoice_id
                        WHERE a.tenant_id = ? AND a.receipt_id = ?
                        ORDER BY a.allocated_at, a.id
                        """, ALLOCATION_MAPPER, tenantId, receiptId).stream().map(this::toAllocation)
                .toList();
    }

    private List<ArAllocation> allocationsOfInvoice(String tenantId, String invoiceId) {
        return jdbc.query("SELECT " + ALLOCATION_COLUMNS + """
                        FROM fin_ar_allocation a
                        JOIN fin_ar_receipt r ON r.tenant_id = a.tenant_id AND r.id = a.receipt_id
                        JOIN fin_ar_invoice i ON i.tenant_id = a.tenant_id AND i.id = a.invoice_id
                        WHERE a.tenant_id = ? AND a.invoice_id = ?
                        ORDER BY a.allocated_at, a.id
                        """, ALLOCATION_MAPPER, tenantId, invoiceId).stream().map(this::toAllocation)
                .toList();
    }

    private ArAllocation toAllocation(AllocationRow row) {
        return new ArAllocation(row.id(), row.receiptId(), row.receiptNo(), row.invoiceId(),
                row.invoiceNo(), row.amount(), row.allocatedBy(), row.allocatedByName(),
                FinSupport.iso(row.allocatedAt()));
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

    private static String levelOf(int daysOverdue) {
        if (daysOverdue <= 30) {
            return "LEVEL_1";
        }
        if (daysOverdue <= 60) {
            return "LEVEL_2";
        }
        if (daysOverdue <= 90) {
            return "LEVEL_3";
        }
        return "LEVEL_4";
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
                "fin_ar_invoice", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static InvoiceRow mapInvoice(ResultSet rs, int index) throws SQLException {
        return new InvoiceRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("invoice_no"), rs.getDate("invoice_date").toLocalDate(),
                rs.getDate("due_date").toLocalDate(), rs.getString("customer_id"),
                rs.getString("customer_code"), rs.getString("customer_name"),
                rs.getString("source"), rs.getString("source_ref"), rs.getString("contract_no"),
                rs.getString("currency"), rs.getBigDecimal("amount_net"),
                rs.getBigDecimal("tax_rate"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("received_amount"),
                rs.getBigDecimal("outstanding_amount"), rs.getString("status"),
                rs.getString("revenue_status"), rs.getTimestamp("revenue_recognized_at"),
                rs.getString("revenue_voucher_id"), rs.getString("revenue_voucher_no"),
                rs.getBoolean("credit_overridden"), rs.getString("description"),
                rs.getString("created_by"), rs.getString("created_by_name"),
                rs.getString("issued_by"), rs.getString("issued_by_name"),
                rs.getTimestamp("issued_at"), rs.getTimestamp("created_at"),
                rs.getTimestamp("updated_at"));
    }

    private static ReceiptRow mapReceipt(ResultSet rs, int index) throws SQLException {
        return new ReceiptRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("receipt_no"), rs.getDate("receipt_date").toLocalDate(),
                rs.getString("customer_id"), rs.getString("customer_code"),
                rs.getString("customer_name"), rs.getString("currency"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("allocated_amount"),
                rs.getBigDecimal("unallocated_amount"), rs.getString("method"),
                rs.getString("reference_no"), rs.getString("status"), rs.getString("voucher_id"),
                rs.getString("voucher_no"), rs.getString("remark"), rs.getString("created_by"),
                rs.getString("created_by_name"), rs.getString("registered_by"),
                rs.getString("registered_by_name"), rs.getTimestamp("registered_at"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static AllocationRow mapAllocation(ResultSet rs, int index) throws SQLException {
        return new AllocationRow(rs.getString("id"), rs.getString("receipt_id"),
                rs.getString("receipt_no"), rs.getString("invoice_id"), rs.getString("invoice_no"),
                rs.getBigDecimal("amount"), rs.getString("allocated_by"),
                rs.getString("allocated_by_name"), rs.getTimestamp("allocated_at"));
    }
}
