package com.fenglin.cloud.billing.service;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.InvoiceRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 订阅发票（平台向租户开具的订阅费发票，与 FIN 域应收发票无关）：
 * 手工录入票号 + 状态机；金额校验、作废重开、附件引用；金税对接本期留桩。
 */
@Service
public class InvoiceService {

    private static final Set<String> TYPES = Set.of("VAT_SPECIAL", "VAT_NORMAL", "ELECTRONIC");
    private static final Set<String> ISSUABLE_BILL = Set.of("ISSUED", "PARTIALLY_PAID", "PAID", "OVERDUE");

    private final BillingDocumentRepository documents;
    private final BillingEventPublisher events;
    private final Clock clock;

    public InvoiceService(BillingDocumentRepository documents, BillingEventPublisher events,
                          Clock clock) {
        this.documents = documents;
        this.events = events;
        this.clock = clock;
    }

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
                .substring(0, 20), bill.tenantId(), billId, null, request.invoiceType(),
                request.title(), request.taxNo(), amount, taxAmount, total, "APPLIED",
                Instant.now(clock), null, null, null, request.remark());
        documents.insertInvoice(invoice);
        return view(invoice);
    }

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
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("invoiceId", updated.invoiceId());
        payload.put("billId", updated.billId());
        payload.put("invoiceNo", updated.invoiceNo());
        payload.put("totalAmount", BillingDtos.money(updated.totalAmount()));
        events.publish(BillingEventPublisher.TOPIC_INVOICE_ISSUED, updated.tenantId(), payload);
        return view(updated);
    }

    @Transactional
    public BillingDtos.InvoiceView voidInvoice(String invoiceId) {
        InvoiceRow invoice = documents.findInvoice(invoiceId)
                .orElseThrow(() -> BillingErrors.notFound("发票不存在：" + invoiceId));
        if ("VOID".equals(invoice.status())) {
            return view(invoice);
        }
        documents.voidInvoice(invoiceId);
        return view(documents.findInvoice(invoiceId).orElseThrow());
    }

    public List<BillingDtos.InvoiceView> byBill(String billId) {
        documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        return documents.invoicesByBill(billId).stream().map(InvoiceService::view).toList();
    }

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
                row.invoiceNo(), row.invoiceType(), row.title(), row.taxNo(),
                BillingDtos.money(row.amount()), BillingDtos.money(row.taxAmount()),
                BillingDtos.money(row.totalAmount()), row.status(), BillingDtos.iso(row.appliedAt()),
                BillingDtos.iso(row.issuedAt()), BillingDtos.iso(row.sentAt()), row.fileRef(),
                row.remark());
    }

    private static BigDecimal parse(String value, String field) {
        try {
            return new BigDecimal(value.trim());
        } catch (RuntimeException ex) {
            throw BillingErrors.invalid(field + "格式非法");
        }
    }
}
