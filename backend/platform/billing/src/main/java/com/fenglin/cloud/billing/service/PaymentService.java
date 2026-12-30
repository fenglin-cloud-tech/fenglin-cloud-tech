package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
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
import com.fenglin.cloud.billing.repository.AdjustmentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.PaymentRow;

/**
 * 线下收款登记：真实的状态与金额联动；在线支付渠道本期留桩，method 枚举预留。
 */
@Service
public class PaymentService {

    private static final Set<String> METHODS = Set.of("BANK_TRANSFER", "ALIPAY", "WECHAT",
            "UNIONPAY", "OFFLINE", "OTHER");
    private static final Set<String> PAYABLE_STATUSES = Set.of("ISSUED", "PARTIALLY_PAID", "OVERDUE");

    private final BillingDocumentRepository documents;
    private final AdjustmentRepository adjustments;
    private final BillingEventPublisher events;
    private final Clock clock;

    public PaymentService(BillingDocumentRepository documents,
                          AdjustmentRepository adjustments,
                          BillingEventPublisher events, Clock clock) {
        this.documents = documents;
        this.adjustments = adjustments;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public BillingDtos.PaymentView register(String billId, BillingDtos.PaymentRequest request,
                                            String idempotencyKey) {
        BillRow bill = documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        if (request == null || request.referenceNo() == null || request.referenceNo().isBlank()) {
            throw BillingErrors.invalid("referenceNo 必填");
        }
        if (request.method() == null || !METHODS.contains(request.method())) {
            throw BillingErrors.invalid("收款方式必须为 " + METHODS);
        }
        BigDecimal amount = parseAmount(request.amount());
        if (amount.signum() <= 0) {
            throw BillingErrors.invalid("收款金额必须大于 0");
        }
        PaymentRow existing = documents.findPaymentByReference(bill.tenantId(), request.referenceNo())
                .orElse(null);
        if (existing != null) {
            boolean same = existing.billId().equals(billId)
                    && existing.amount().compareTo(amount) == 0
                    && existing.method().equals(request.method());
            if (same) {
                return view(existing);
            }
            throw BillingErrors.idempotency("收款流水号重复：" + request.referenceNo());
        }
        if (!PAYABLE_STATUSES.contains(bill.status())) {
            throw BillingErrors.subscriptionState("账单状态不允许登记收款：" + bill.status());
        }
        Instant now = Instant.now(clock);
        Instant paidAt = request.paidAt() == null || request.paidAt().isBlank()
                ? now : Instant.parse(request.paidAt());
        String currency = request.currency() == null ? bill.currency() : request.currency();
        PaymentRow payment = new PaymentRow("pay_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20), billId, bill.tenantId(), amount, currency, request.method(),
                request.referenceNo(), paidAt, "CONFIRMED", idempotencyKey,
                request.attachmentRef(), request.remark(), now);
        documents.insertPayment(payment);
        BigDecimal paid = bill.paidAmount().add(amount);
        String status = paid.compareTo(bill.totalAmount()) >= 0
                ? "PAID" : "PARTIALLY_PAID";
        Instant paidMoment = "PAID".equals(status) ? now : null;
        documents.updateBillStatus(billId, status, bill.dueDate(), bill.issuedAt(), paidMoment, paid, now);
        if ("PAID".equals(status)) {
            adjustments.settleByBill(billId, now);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentId", payment.paymentId());
        payload.put("billId", billId);
        payload.put("billNo", bill.billNo());
        payload.put("amount", BillingDtos.money(amount));
        payload.put("currency", currency);
        payload.put("method", request.method());
        payload.put("billStatus", status);
        payload.put("paidAmount", BillingDtos.money(paid));
        events.publish(BillingEventPublisher.TOPIC_PAYMENT_RECEIVED, bill.tenantId(), payload);
        return view(payment);
    }

    /**
     * 查询列表相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public List<BillingDtos.PaymentView> list(String billId) {
        documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        return documents.payments(billId).stream().map(PaymentService::view).toList();
    }

    static BillingDtos.PaymentView view(PaymentRow row) {
        return new BillingDtos.PaymentView(row.paymentId(), row.billId(), row.tenantId(),
                BillingDtos.money(row.amount()), row.currency(), row.method(), row.referenceNo(),
                BillingDtos.iso(row.paidAt()), row.status(), row.remark());
    }

    private static BigDecimal parseAmount(String value) {
        if (value == null || value.isBlank()) {
            throw BillingErrors.invalid("收款金额必填");
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            throw BillingErrors.invalid("收款金额格式非法");
        }
    }
}
