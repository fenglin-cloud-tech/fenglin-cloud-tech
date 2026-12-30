package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.repository.AdjustmentRepository;
import com.fenglin.cloud.billing.repository.AdjustmentRepository.AdjustmentRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.RefundRepository;
import com.fenglin.cloud.billing.repository.RefundRepository.RefundRow;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 退款单状态机：REQUESTED → APPROVED → PAID；REQUESTED/APPROVED → REJECTED/CANCELLED。
 *
 * <p>来源：比例折算产生的贷记自动开单；或财务针对已收款账单手工发起。
 * 退款金额不得超过可退余额；已付退款联动结算调整单。在线原路退回由支付渠道适配实现，
 * 未配置时仅允许登记线下退款流水号。</p>
 */
@Service
public class RefundService {

    private static final Set<String> CHANNELS = Set.of("BANK_TRANSFER", "ALIPAY", "WECHAT",
            "UNIONPAY", "OFFLINE");

    private final RefundRepository refunds;
    private final AdjustmentRepository adjustments;
    private final BillingDocumentRepository documents;
    private final SubscriptionRepository subscriptions;
    private final BillingEventPublisher events;
    private final Clock clock;

    public RefundService(RefundRepository refunds, AdjustmentRepository adjustments,
                         BillingDocumentRepository documents, SubscriptionRepository subscriptions,
                         BillingEventPublisher events, Clock clock) {
        this.refunds = refunds;
        this.adjustments = adjustments;
        this.documents = documents;
        this.subscriptions = subscriptions;
        this.events = events;
        this.clock = clock;
    }

    /** 比例折算贷记自动开退款单；同一调整单只保留一张有效退款单。 */
    @Transactional
    public BillingDtos.RefundView createForAdjustment(AdjustmentRow adjustment, BigDecimal amount,
                                                      String reason) {
        Optional<RefundRow> existing = refunds.findByAdjustment(adjustment.adjustmentId());
        if (existing.isPresent()) {
            return view(existing.get());
        }
        RefundRow row = newRow(adjustment.tenantId(), adjustment.subscriptionId(),
                adjustment.adjustmentId(), adjustment.billId(), amount, adjustment.currency(),
                "OFFLINE", reason, "system", "auto:" + adjustment.adjustmentId());
        refunds.insert(row);
        publish(row, "REQUESTED");
        return view(row);
    }

    @Transactional
    public BillingDtos.RefundView request(String subscriptionId, String billId,
                                          BillingDtos.RefundRequest request) {
        if (request == null) {
            throw BillingErrors.invalid("退款请求不能为空");
        }
        BigDecimal amount = parse(request.amount(), "退款金额");
        if (amount.signum() <= 0) {
            throw BillingErrors.invalid("退款金额必须大于 0");
        }
        String channel = request.channel() == null ? "OFFLINE" : request.channel();
        if (!CHANNELS.contains(channel)) {
            throw BillingErrors.invalid("退款渠道必须为 " + CHANNELS);
        }
        String resolvedSubscription = subscriptionId != null && !subscriptionId.isBlank()
                ? subscriptionId : null;
        String tenantId = null;
        if (billId != null && !billId.isBlank()) {
            BillRow bill = documents.findBill(billId)
                    .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
            if (resolvedSubscription == null) {
                resolvedSubscription = bill.subscriptionId();
            }
            tenantId = bill.tenantId();
            BigDecimal refundable = bill.paidAmount().subtract(refunds.refundedAmountByBill(billId));
            if (amount.compareTo(refundable) > 0) {
                throw BillingErrors.invoiceInvalid("退款金额超过可退余额：" + BillingDtos.money(refundable));
            }
        }
        if (resolvedSubscription == null) {
            throw BillingErrors.invalid("subscriptionId 必填");
        }
        final String subscription = resolvedSubscription;
        if (tenantId == null) {
            var sub = subscriptions.findById(subscription)
                    .orElseThrow(() -> BillingErrors.notFound("订阅不存在：" + subscription));
            tenantId = sub.tenantId();
        }
        String key = request.idempotencyKey();
        if (key != null && !key.isBlank()) {
            Optional<RefundRow> existing = refunds.findByIdem(subscription, key.trim());
            if (existing.isPresent()) {
                return view(existing.get());
            }
        }
        String currency = billId == null ? "CNY"
                : documents.findBill(billId).map(BillRow::currency).orElse("CNY");
        RefundRow row = newRow(tenantId, subscription, null, billId, amount, currency, channel,
                request.reason(), currentActor(), key == null ? null : key.trim());
        refunds.insert(row);
        publish(row, "REQUESTED");
        return view(row);
    }

    /**
     * 审批通过相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.RefundView approve(String refundId) {
        RefundRow refund = require(refundId);
        if ("APPROVED".equals(refund.status()) || "PAID".equals(refund.status())) {
            return view(refund);
        }
        if (!"REQUESTED".equals(refund.status())) {
            throw BillingErrors.subscriptionState("当前退款状态不允许审批：" + refund.status());
        }
        refunds.approve(refundId, Instant.now(clock));
        RefundRow updated = require(refundId);
        publish(updated, "APPROVED");
        return view(updated);
    }

    /**
     * 驳回相关数据，入参依次为refundId 入参、变更原因。
     *
     * @param refundId refundId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.RefundView reject(String refundId, String reason) {
        RefundRow refund = require(refundId);
        if ("REJECTED".equals(refund.status())) {
            return view(refund);
        }
        if (!refundsAllowed(refund.status())) {
            throw BillingErrors.subscriptionState("当前退款状态不允许驳回：" + refund.status());
        }
        refunds.reject(refundId, reason, Instant.now(clock));
        RefundRow updated = require(refundId);
        publish(updated, "REJECTED");
        return view(updated);
    }

    /**
     * 处理薪酬，入参依次为refundId 入参、请求体。
     *
     * @param refundId refundId 入参
     *
     * @param request 请求体
     *
     * @return 薪酬
     */
    @Transactional
    public BillingDtos.RefundView pay(String refundId, BillingDtos.RefundSettleRequest request) {
        RefundRow refund = require(refundId);
        if ("PAID".equals(refund.status())) {
            return view(refund);
        }
        if (request == null || request.referenceNo() == null || request.referenceNo().isBlank()) {
            throw BillingErrors.invalid("退款流水号必填（线下退款或渠道退款单号）");
        }
        if (!refundsAllowed(refund.status())) {
            throw BillingErrors.subscriptionState("当前退款状态不允许付款：" + refund.status());
        }
        Instant now = Instant.now(clock);
        refunds.pay(refundId, request.referenceNo().trim(), now);
        if (refund.adjustmentId() != null) {
            adjustments.find(refund.adjustmentId()).ifPresent(adjustment ->
                    adjustments.updateStatus(adjustment.adjustmentId(), "SETTLED",
                            adjustment.billId(), now));
        }
        RefundRow updated = require(refundId);
        publish(updated, "PAID");
        return view(updated);
    }

    /**
     * 取消相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.RefundView cancel(String refundId) {
        RefundRow refund = require(refundId);
        if ("CANCELLED".equals(refund.status())) {
            return view(refund);
        }
        if (!refundsAllowed(refund.status())) {
            throw BillingErrors.subscriptionState("当前退款状态不允许取消：" + refund.status());
        }
        refunds.cancel(refundId, Instant.now(clock));
        RefundRow updated = require(refundId);
        publish(updated, "CANCELLED");
        return view(updated);
    }

    /**
     * 获取相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    public BillingDtos.RefundView get(String refundId) {
        return view(require(refundId));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public List<BillingDtos.RefundView> byBill(String billId) {
        documents.findBill(billId).orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        return refunds.byBill(billId).stream().map(RefundService::view).toList();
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
    public BillingDtos.PageResult<BillingDtos.RefundView> list(String tenantId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        List<BillingDtos.RefundView> items = refunds
                .list(tenantId, (safePage - 1) * safeSize, safeSize).stream()
                .map(RefundService::view).toList();
        long total = refunds.count(tenantId);
        return new BillingDtos.PageResult<>(items, total, safePage, safeSize,
                (int) Math.ceil(total / (double) safeSize));
    }

    private RefundRow newRow(String tenantId, String subscriptionId, String adjustmentId,
                             String billId, BigDecimal amount, String currency, String channel,
                             String reason, String requestedBy, String idempotencyKey) {
        Instant now = Instant.now(clock);
        long seq = documents.nextSequence("refund_no");
        String refundNo = "RF" + DateTimeFormatter.ofPattern("yyyyMMdd")
                .withZone(ZoneOffset.UTC).format(now) + String.format("%06d", seq % 1000000);
        return new RefundRow("rfd_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                tenantId, subscriptionId, adjustmentId, billId, refundNo, channel,
                amount.setScale(4, RoundingMode.HALF_UP), currency, "REQUESTED", reason,
                null, requestedBy, idempotencyKey, now, null, null, now);
    }

    private static boolean refundsAllowed(String status) {
        return "REQUESTED".equals(status) || "APPROVED".equals(status);
    }

    private RefundRow require(String refundId) {
        return refunds.find(refundId)
                .orElseThrow(() -> BillingErrors.notFound("退款单不存在：" + refundId));
    }

    private void publish(RefundRow row, String changeType) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("refundId", row.refundId());
        payload.put("refundNo", row.refundNo());
        payload.put("tenantId", row.tenantId());
        payload.put("billId", row.billId());
        payload.put("adjustmentId", row.adjustmentId());
        payload.put("amount", BillingDtos.money(row.amount()));
        payload.put("currency", row.currency());
        payload.put("status", row.status());
        payload.put("changeType", changeType);
        events.publish(BillingEventPublisher.TOPIC_REFUND_UPDATED, row.tenantId(), payload);
    }

    static BillingDtos.RefundView view(RefundRow row) {
        return new BillingDtos.RefundView(row.refundId(), row.tenantId(), row.subscriptionId(),
                row.adjustmentId(), row.billId(), row.refundNo(), row.channel(),
                BillingDtos.money(row.amount()), row.currency(), row.status(), row.reason(),
                row.referenceNo(), BillingDtos.iso(row.requestedAt()),
                BillingDtos.iso(row.approvedAt()), BillingDtos.iso(row.paidAt()));
    }

    private static BigDecimal parse(String value, String field) {
        if (value == null || value.isBlank()) {
            throw BillingErrors.invalid(field + "必填");
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            throw BillingErrors.invalid(field + "格式非法");
        }
    }

    private static String currentActor() {
        return TenantContext.userId();
    }
}
