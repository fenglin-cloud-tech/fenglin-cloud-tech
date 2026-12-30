package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.InvoiceRow;
import com.fenglin.cloud.billing.service.tax.TaxInvoiceGateway;

/**
 * 订阅发票（平台向租户开具的订阅费发票，与 FIN 域应收发票无关）：
 * 申请 → 税控开具（票号/代码回填）→ 红冲；税控适配可替换，未配置时降级人工录入票号。
 *
 * <p>状态机：APPLIED → SUBMITTING → ISSUED → SENT；ISSUED/SENT → RED_FLUSHED（原蓝票），
 * 红冲同时生成金额为负的红字发票，与蓝票合计抵消。失败置 FAILED 可重试。</p>
 */
@Service
public class InvoiceService {

    private static final Set<String> TYPES = Set.of("VAT_SPECIAL", "VAT_NORMAL", "ELECTRONIC");
    private static final Set<String> ISSUABLE_BILL = Set.of("ISSUED", "PARTIALLY_PAID", "PAID", "OVERDUE");
    private static final Set<String> SUBMITTABLE = Set.of("APPLIED", "FAILED");

    private final BillingDocumentRepository documents;
    private final BillingEventPublisher events;
    private final TaxInvoiceGateway taxGateway;
    private final Clock clock;

    public InvoiceService(BillingDocumentRepository documents, BillingEventPublisher events,
                          TaxInvoiceGateway taxGateway, Clock clock) {
        this.documents = documents;
        this.events = events;
        this.taxGateway = taxGateway;
        this.clock = clock;
    }

    /**
     * 提交相关数据，入参依次为billId 入参、请求体。
     *
     * @param billId billId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.InvoiceView apply(String billId, BillingDtos.InvoiceApplyRequest request) {
        BillRow bill = documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        if (!ISSUABLE_BILL.contains(bill.status())) {
            throw BillingErrors.invoiceInvalid("账单状态不允许开票：" + bill.status());
        }
        if (request == null || request.invoiceType() == null || !TYPES.contains(request.invoiceType())) {
            throw BillingErrors.invalid("发票类型必须为 " + TYPES);
        }
        if (request.title() == null || request.title().isBlank()) {
            throw BillingErrors.invalid("发票抬头必填");
        }
        BigDecimal amount = parse(request.amount(), "开票金额");
        BigDecimal taxAmount = request.taxAmount() == null || request.taxAmount().isBlank()
                ? BigDecimal.ZERO : parse(request.taxAmount(), "税额");
        if (amount.signum() <= 0 || taxAmount.signum() < 0) {
            throw BillingErrors.invoiceInvalid("开票金额必须大于 0，税额不能为负");
        }
        BigDecimal total = amount.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
        BigDecimal invoiced = documents.invoicedAmount(billId);
        if (invoiced.add(total).compareTo(bill.totalAmount()) > 0) {
            throw BillingErrors.invoiceInvalid("开票金额超过账单未开票金额：已开 "
                    + BillingDtos.money(invoiced) + "，账单 " + BillingDtos.money(bill.totalAmount()));
        }
        InvoiceRow invoice = new InvoiceRow("inv_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20), bill.tenantId(), billId, null, null, request.invoiceType(),
                request.title(), request.taxNo(), amount, taxAmount, total, "APPLIED",
                Instant.now(clock), null, null, null, request.remark(), null, "MANUAL", null, null);
        documents.insertInvoice(invoice);
        return view(invoice);
    }

    /**
     * 人工录入票号（税控未配置或线下开票）：保留财务手工回填通道。
     */
    @Transactional
    public BillingDtos.InvoiceView issue(String invoiceId, BillingDtos.InvoiceIssueRequest request) {
        InvoiceRow invoice = documents.findInvoice(invoiceId)
                .orElseThrow(() -> BillingErrors.notFound("发票不存在：" + invoiceId));
        if (!"APPLIED".equals(invoice.status())) {
            throw BillingErrors.invoiceInvalid("发票状态不允许开具：" + invoice.status());
        }
        if (request == null || request.invoiceNo() == null || request.invoiceNo().isBlank()) {
            throw BillingErrors.invalid("发票号必填（由财务录入）");
        }
        documents.findInvoiceByNo(invoice.tenantId(), request.invoiceNo()).ifPresent(existing -> {
            throw BillingErrors.invoiceInvalid("发票号已存在：" + request.invoiceNo());
        });
        Instant issuedAt = request.issuedAt() == null || request.issuedAt().isBlank()
                ? Instant.now(clock) : Instant.parse(request.issuedAt());
        documents.issueInvoice(invoiceId, request.invoiceNo(), issuedAt, request.fileRef());
        InvoiceRow updated = documents.findInvoice(invoiceId).orElseThrow();
        publishIssued(updated, "MANUAL");
        return view(updated);
    }

    /**
     * 税控开具：调用可替换税控网关并回填票号/发票代码/版式文件；重复提交已开具发票直接回放。
     */
    @Transactional
    public BillingDtos.InvoiceView submit(String invoiceId, BillingDtos.InvoiceSubmitRequest request) {
        InvoiceRow invoice = documents.findInvoice(invoiceId)
                .orElseThrow(() -> BillingErrors.notFound("发票不存在：" + invoiceId));
        if ("ISSUED".equals(invoice.status()) || "SENT".equals(invoice.status())) {
            return view(invoice);
        }
        if ("RED_FLUSHED".equals(invoice.status()) || "VOID".equals(invoice.status())) {
            throw BillingErrors.invoiceInvalid("发票已红冲或作废，不能开具：" + invoice.status());
        }
        if (!SUBMITTABLE.contains(invoice.status())) {
            throw BillingErrors.invoiceInvalid("发票正在开具中，请稍后查询：" + invoice.status());
        }
        String source = taxGateway.provider();
        documents.markInvoiceSubmitting(invoiceId, Instant.now(clock));
        try {
            TaxInvoiceGateway.Result result = taxGateway.issue(new TaxInvoiceGateway.Request(
                    invoice.invoiceId(), invoice.tenantId(), invoice.invoiceType(), invoice.title(),
                    invoice.taxNo(), invoice.amount(), invoice.taxAmount(), invoice.totalAmount(),
                    request == null ? invoice.remark() : request.remark(), null, null));
            documents.completeInvoice(invoiceId, result.invoiceNo(), result.invoiceCode(),
                    result.taxControlNo(), result.fileRef(), source, result.issuedAt());
            InvoiceRow updated = documents.findInvoice(invoiceId).orElseThrow();
            publishIssued(updated, source);
            return view(updated);
        } catch (RuntimeException ex) {
            documents.markInvoiceFailed(invoiceId, ex.getMessage());
            throw ex;
        }
    }

    /**
     * 红冲：仅已开具蓝票可红冲；生成负金额红字发票并回填红票号，原蓝票置 RED_FLUSHED。
     */
    @Transactional
    public BillingDtos.InvoiceView redFlush(String invoiceId, BillingDtos.RedFlushRequest request) {
        InvoiceRow invoice = documents.findInvoice(invoiceId)
                .orElseThrow(() -> BillingErrors.notFound("发票不存在：" + invoiceId));
        if ("RED_FLUSHED".equals(invoice.status())) {
            throw BillingErrors.invoiceInvalid("发票已红冲：" + invoice.invoiceNo());
        }
        if (invoice.redFlushOf() != null) {
            throw BillingErrors.invoiceInvalid("红字发票不能再次红冲：" + invoice.invoiceNo());
        }
        if (!Set.of("ISSUED", "SENT").contains(invoice.status())) {
            throw BillingErrors.invoiceInvalid("仅已开具发票可红冲，当前状态：" + invoice.status());
        }
        if (invoice.invoiceNo() == null || invoice.invoiceNo().isBlank()) {
            throw BillingErrors.invoiceInvalid("原发票缺少票号，无法红冲");
        }
        String reason = request == null || request.reason() == null || request.reason().isBlank()
                ? "红冲" : request.reason().trim();
        String source = taxGateway.provider();
        TaxInvoiceGateway.Result result = taxGateway.redFlush(new TaxInvoiceGateway.Request(
                invoice.invoiceId(), invoice.tenantId(), invoice.invoiceType(), invoice.title(),
                invoice.taxNo(), invoice.amount(), invoice.taxAmount(), invoice.totalAmount(),
                reason, invoice.invoiceNo(), invoice.invoiceCode()));
        BigDecimal negativeAmount = invoice.amount().negate();
        BigDecimal negativeTax = invoice.taxAmount().negate();
        BigDecimal negativeTotal = invoice.totalAmount().negate();
        InvoiceRow red = new InvoiceRow("inv_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20), invoice.tenantId(), invoice.billId(), result.invoiceNo(),
                result.invoiceCode(), invoice.invoiceType(), invoice.title(), invoice.taxNo(),
                negativeAmount, negativeTax, negativeTotal, "ISSUED", Instant.now(clock),
                result.issuedAt(), null, result.fileRef(), reason, invoice.invoiceId(), source,
                null, Instant.now(clock));
        documents.insertInvoice(red);
        documents.markRedFlushed(invoice.invoiceId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", red.invoiceId());
        payload.put("billId", red.billId());
        payload.put("invoiceNo", red.invoiceNo());
        payload.put("redFlushOf", invoice.invoiceId());
        payload.put("totalAmount", BillingDtos.money(red.totalAmount()));
        events.publish(BillingEventPublisher.TOPIC_INVOICE_ISSUED, red.tenantId(), payload);
        return view(red);
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @Transactional
    public BillingDtos.InvoiceView voidInvoice(String invoiceId) {
        InvoiceRow invoice = documents.findInvoice(invoiceId)
                .orElseThrow(() -> BillingErrors.notFound("发票不存在：" + invoiceId));
        if ("VOID".equals(invoice.status())) {
            return view(invoice);
        }
        if (Set.of("ISSUED", "SENT").contains(invoice.status())) {
            throw BillingErrors.invoiceInvalid("已开具发票不能作废，请走红冲流程");
        }
        documents.voidInvoice(invoiceId);
        return view(documents.findInvoice(invoiceId).orElseThrow());
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public List<BillingDtos.InvoiceView> byBill(String billId) {
        documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        return documents.invoicesByBill(billId).stream().map(InvoiceService::view).toList();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、页码、每页条数。
     *
     * @param tenantId 租户标识
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public BillingDtos.PageResult<BillingDtos.InvoiceView> list(String tenantId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        List<BillingDtos.InvoiceView> items = documents
                .listInvoices(tenantId, (safePage - 1) * safeSize, safeSize).stream()
                .map(InvoiceService::view).toList();
        long total = documents.countInvoices(tenantId);
        return new BillingDtos.PageResult<>(items, total, safePage, safeSize,
                (int) Math.ceil(total / (double) safeSize));
    }

    static BillingDtos.InvoiceView view(InvoiceRow row) {
        return new BillingDtos.InvoiceView(row.invoiceId(), row.tenantId(), row.billId(),
                row.invoiceNo(), row.invoiceCode(), row.invoiceType(), row.title(), row.taxNo(),
                BillingDtos.money(row.amount()), BillingDtos.money(row.taxAmount()),
                BillingDtos.money(row.totalAmount()), row.status(), BillingDtos.iso(row.appliedAt()),
                BillingDtos.iso(row.issuedAt()), BillingDtos.iso(row.sentAt()), row.fileRef(),
                row.remark(), row.redFlushOf(), row.source(), row.failureReason());
    }

    private void publishIssued(InvoiceRow invoice, String source) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", invoice.invoiceId());
        payload.put("billId", invoice.billId());
        payload.put("invoiceNo", invoice.invoiceNo());
        payload.put("invoiceCode", invoice.invoiceCode());
        payload.put("source", source);
        payload.put("totalAmount", BillingDtos.money(invoice.totalAmount()));
        events.publish(BillingEventPublisher.TOPIC_INVOICE_ISSUED, invoice.tenantId(), payload);
    }

    private static BigDecimal parse(String value, String field) {
        try {
            return new BigDecimal(value.trim());
        } catch (RuntimeException ex) {
            throw BillingErrors.invalid(field + "格式非法");
        }
    }
}
