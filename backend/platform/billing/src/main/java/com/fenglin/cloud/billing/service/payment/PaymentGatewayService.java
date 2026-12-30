package com.fenglin.cloud.billing.service.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.BillRow;
import com.fenglin.cloud.billing.repository.BillingDocumentRepository.PaymentRow;
import com.fenglin.cloud.billing.repository.PaymentChannelRepository;
import com.fenglin.cloud.billing.repository.PaymentChannelRepository.CallbackRow;
import com.fenglin.cloud.billing.repository.PaymentChannelRepository.OrderRow;
import com.fenglin.cloud.billing.repository.PaymentChannelRepository.ReconciliationRow;
import com.fenglin.cloud.billing.service.BillingErrors;
import com.fenglin.cloud.billing.service.BillingEventPublisher;
import com.fenglin.cloud.billing.service.BillingJson;
import com.fenglin.cloud.billing.service.PaymentService;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 在线支付编排：下单 → 渠道回调验签 → 登记收款 → 对账。
 *
 * <p>渠道未配置（enabled=false 或缺少密钥）时生成 OFFLINE_PENDING 支付单并返回线下登记指引，
 * 由 {@link PaymentService#register} 完成财务登记，不伪造支付成功。回调按
 * 「渠道 + 渠道回调号」唯一，重复回调返回 DUPLICATE；金额不一致一律拒绝。</p>
 */
@Service
public class PaymentGatewayService {

    private static final Set<String> CHANNELS = Set.of("ALIPAY", "WECHAT", "UNIONPAY");
    private static final Set<String> PAYABLE = Set.of("ISSUED", "PARTIALLY_PAID", "OVERDUE");

    private final BillingDocumentRepository documents;
    private final PaymentChannelRepository orders;
    private final PaymentService payments;
    private final BillingEventPublisher events;
    private final BillingProperties properties;
    private final ChannelStatementProvider statementProvider;
    private final BillingJson json;
    private final Map<String, PaymentChannel> channels = new LinkedHashMap<>();
    private final Clock clock;

    public PaymentGatewayService(BillingDocumentRepository documents,
                                 PaymentChannelRepository orders, PaymentService payments,
                                 BillingEventPublisher events, BillingProperties properties,
                                 ChannelStatementProvider statementProvider, BillingJson json,
                                 List<PaymentChannel> channelList, Clock clock) {
        this.documents = documents;
        this.orders = orders;
        this.payments = payments;
        this.events = events;
        this.properties = properties;
        this.statementProvider = statementProvider;
        this.json = json;
        this.clock = clock;
        channelList.forEach(channel -> this.channels.put(channel.code(), channel));
    }

    @Transactional
    public BillingDtos.PaymentOrderView createOrder(String billId,
                                                    BillingDtos.PaymentOrderRequest request,
                                                    String idempotencyKey) {
        BillRow bill = documents.findBill(billId)
                .orElseThrow(() -> BillingErrors.notFound("账单不存在：" + billId));
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw BillingErrors.idempotency("创建支付单必须提供 Idempotency-Key");
        }
        Optional<OrderRow> existing = orders.findByIdem(billId, idempotencyKey.trim());
        if (existing.isPresent()) {
            return view(existing.get());
        }
        if (!PAYABLE.contains(bill.status())) {
            throw BillingErrors.subscriptionState("账单状态不允许在线支付：" + bill.status());
        }
        String channelCode = request == null || request.channel() == null
                ? "ALIPAY" : request.channel().trim().toUpperCase();
        if (!CHANNELS.contains(channelCode)) {
            throw BillingErrors.invalid("支付渠道必须为 " + CHANNELS);
        }
        BigDecimal remaining = bill.totalAmount().subtract(bill.paidAmount());
        BigDecimal amount = request == null || request.amount() == null || request.amount().isBlank()
                ? remaining : parse(request.amount());
        if (amount.signum() <= 0) {
            throw BillingErrors.invalid("支付金额必须大于 0");
        }
        if (amount.compareTo(remaining) > 0) {
            throw BillingErrors.invalid("支付金额超过账单未收金额：" + BillingDtos.money(remaining));
        }
        Instant now = Instant.now(clock);
        String orderId = "po_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        PaymentChannel channel = channels.get(channelCode);
        OrderRow row;
        if (channel == null || !channel.configured()) {
            row = new OrderRow(orderId, bill.tenantId(), billId, channelCode, "OFFLINE", amount,
                    bill.currency(), "OFFLINE_PENDING", null, null,
                    properties.getPayment().getOfflineInstruction(), idempotencyKey.trim(),
                    null, currentActor(), now, now);
        } else {
            PaymentChannel.Order created = channel.create(new PaymentChannel.CreateCommand(
                    orderId, bill.tenantId(), billId, amount, bill.currency(),
                    request == null || request.subject() == null || request.subject().isBlank()
                            ? "订阅账单 " + bill.billNo() : request.subject()));
            Instant expireAt = request != null && request.expireAt() != null
                    && !request.expireAt().isBlank() ? Instant.parse(request.expireAt())
                    : created.expireAt();
            row = new OrderRow(orderId, bill.tenantId(), billId, channelCode,
                    channel.sandbox() ? "SANDBOX" : "ONLINE", amount, bill.currency(), "CREATED",
                    created.payUrl(), created.prepayRef(), null, idempotencyKey.trim(), expireAt,
                    currentActor(), now, now);
        }
        orders.insert(row);
        publish(row, "ORDER_CREATED");
        return view(row);
    }

    @Transactional
    public BillingDtos.PaymentCallbackResult handleCallback(String channelCode,
                                                            Map<String, String> headers,
                                                            String body) {
        String code = channelCode == null ? "" : channelCode.trim().toUpperCase();
        PaymentChannel channel = channels.get(code);
        if (channel == null) {
            throw BillingErrors.notFound("未知支付渠道：" + channelCode);
        }
        PaymentChannel.Verification verification = channel.verify(headers, body);
        Optional<CallbackRow> previous = orders.findCallback(code,
                verification.callbackId());
        if (previous.isPresent()) {
            return new BillingDtos.PaymentCallbackResult(previous.get().callbackId(),
                    previous.get().orderId(), duplicateStatus(previous.get().result()),
                    "重复回调已忽略");
        }
        OrderRow order = orders.find(verification.orderId())
                .orElseThrow(() -> BillingErrors.notFound(
                        "支付单不存在：" + verification.orderId()));
        boolean claimed = orders.insertCallback(new CallbackRow(
                "pcb_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20), code,
                verification.callbackId(), order.orderId(), order.tenantId(), true, false,
                verification.amount(), verification.transactionId(), "RECEIVED",
                truncate(body), Instant.now(clock)));
        if (!claimed) {
            CallbackRow existing = orders.findCallback(code, verification.callbackId()).orElseThrow();
            return new BillingDtos.PaymentCallbackResult(existing.callbackId(),
                    existing.orderId(), existing.result(), "重复回调已忽略");
        }
        if (verification.amount().compareTo(order.amount()) != 0) {
            orders.finishCallback(code, verification.callbackId(), false, "AMOUNT_MISMATCH");
            throw BillingErrors.invalid("回调金额与支付单不一致");
        }
        if ("PAID".equals(order.status())) {
            orders.finishCallback(code, verification.callbackId(), true, "DUPLICATE");
            return new BillingDtos.PaymentCallbackResult(verification.callbackId(),
                    order.orderId(), "DUPLICATE", "支付单已支付");
        }
        if (!"SUCCESS".equalsIgnoreCase(verification.status())) {
            orders.updateStatus(order.orderId(), "FAILED", verification.transactionId(),
                    Instant.now(clock));
            orders.finishCallback(code, verification.callbackId(), true, "FAILED");
            publish(orders.find(order.orderId()).orElse(order), "ORDER_FAILED");
            return new BillingDtos.PaymentCallbackResult(verification.callbackId(),
                    order.orderId(), "FAILED", "渠道返回支付失败");
        }
        String reference = verification.transactionId() == null
                || verification.transactionId().isBlank()
                ? verification.callbackId() : verification.transactionId();
        payments.register(order.billId(), new BillingDtos.PaymentRequest(
                verification.amount().toPlainString(), order.currency(), code, reference,
                verification.paidAt().toString(), "在线支付回调 " + code, null),
                "cb:" + code + ":" + verification.callbackId());
        orders.updateStatus(order.orderId(), "PAID", reference, Instant.now(clock));
        orders.finishCallback(code, verification.callbackId(), true, "PROCESSED");
        publish(orders.find(order.orderId()).orElse(order), "ORDER_PAID");
        return new BillingDtos.PaymentCallbackResult(verification.callbackId(), order.orderId(),
                "PROCESSED", "支付成功，收款已登记");
    }

    /**
     * 沙箱模拟支付：仅 sandbox 模式开放，内部生成合法回调走同一验签与登记链路。
     */
    @Transactional
    public BillingDtos.PaymentCallbackResult sandboxPay(String orderId) {
        if (!properties.getPayment().isSandbox()) {
            throw BillingErrors.forbidden("生产模式禁止模拟支付");
        }
        OrderRow order = orders.find(orderId)
                .orElseThrow(() -> BillingErrors.notFound("支付单不存在：" + orderId));
        if ("OFFLINE_PENDING".equals(order.status())) {
            throw BillingErrors.channelNotConfigured("线下支付请通过账单收款登记接口入账");
        }
        PaymentChannel channel = channels.get(order.channel());
        if (!(channel instanceof AbstractSignedPaymentChannel signed)) {
            throw BillingErrors.gatewayUnavailable("渠道不支持沙箱模拟支付：" + order.channel());
        }
        String timestamp = Long.toString(Instant.now(clock).getEpochSecond());
        Map<String, Object> callback = new LinkedHashMap<>();
        callback.put("callbackId", "sbx-" + order.orderId());
        callback.put("orderId", order.orderId());
        callback.put("transactionId", "SBX" + order.orderId());
        callback.put("amount", order.amount().toPlainString());
        callback.put("status", "SUCCESS");
        callback.put("paidAt", Instant.now(clock).toString());
        String body = json.write(callback);
        Map<String, String> headers = Map.of("X-FL-Timestamp", timestamp,
                "X-FL-Signature", signed.sign(timestamp, body));
        return handleCallback(order.channel(), headers, body);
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
    public List<BillingDtos.PaymentOrderView> list(String tenantId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        return orders.list(tenantId, (safePage - 1) * safeSize, safeSize).stream()
                .map(this::view).toList();
    }

    /**
     * 获取相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public BillingDtos.PaymentOrderView get(String orderId) {
        return view(orders.find(orderId)
                .orElseThrow(() -> BillingErrors.notFound("支付单不存在：" + orderId)));
    }

    /**
     * 处理相关数据，入参依次为渠道编码、billDate 入参。
     *
     * @param channelCode 渠道编码
     *
     * @param billDate billDate 入参
     *
     * @return 相关数据
     */
    @Transactional
    public BillingDtos.ReconciliationView reconcile(String channelCode, LocalDate billDate) {
        String code = channelCode == null ? "" : channelCode.trim().toUpperCase();
        if (!CHANNELS.contains(code)) {
            throw BillingErrors.invalid("支付渠道必须为 " + CHANNELS);
        }
        LocalDate date = billDate == null ? LocalDate.now(clock) : billDate;
        String day = date.toString();
        Optional<ReconciliationRow> existing = orders.findReconciliation(code, day);
        if (existing.isPresent()) {
            return view(existing.get());
        }
        Instant from = date.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<PaymentRow> local = documents.paymentsByMethod(code, from, to);
        List<ChannelStatementProvider.Line> statement = statementProvider.fetch(code, date);
        Map<String, BigDecimal> localByRef = new LinkedHashMap<>();
        local.forEach(payment -> localByRef.put(payment.referenceNo(), payment.amount()));
        Map<String, BigDecimal> channelByRef = new LinkedHashMap<>();
        statement.forEach(line -> channelByRef.put(line.transactionId(), line.amount()));
        List<String> onlyLocal = new ArrayList<>();
        List<String> onlyChannel = new ArrayList<>();
        List<String> mismatched = new ArrayList<>();
        int matched = 0;
        for (Map.Entry<String, BigDecimal> entry : localByRef.entrySet()) {
            BigDecimal channelAmount = channelByRef.get(entry.getKey());
            if (channelAmount == null) {
                onlyLocal.add(entry.getKey());
            } else if (channelAmount.compareTo(entry.getValue()) != 0) {
                mismatched.add(entry.getKey());
            } else {
                matched++;
            }
        }
        channelByRef.keySet().stream().filter(ref -> !localByRef.containsKey(ref))
                .forEach(onlyChannel::add);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("onlyLocal", onlyLocal);
        detail.put("onlyChannel", onlyChannel);
        detail.put("mismatched", mismatched);
        boolean balanced = onlyLocal.isEmpty() && onlyChannel.isEmpty() && mismatched.isEmpty();
        Instant now = Instant.now(clock);
        ReconciliationRow row = new ReconciliationRow(
                "rec_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20), code, day,
                statement.size(), matched, onlyLocal.size(), onlyChannel.size(), mismatched.size(),
                balanced ? "BALANCED" : "DIFF", truncate(json.write(detail)), now);
        try {
            orders.insertReconciliation(row);
        } catch (DuplicateKeyException ignored) {
            return view(orders.findReconciliation(code, day).orElseThrow());
        }
        return view(row);
    }

    /**
     * 处理相关数据，入参依次为渠道编码、billDate 入参。
     *
     * @param channelCode 渠道编码
     *
     * @param billDate billDate 入参
     *
     * @return 相关数据
     */
    public BillingDtos.ReconciliationView reconciliation(String channelCode, LocalDate billDate) {
        return orders.findReconciliation(channelCode.trim().toUpperCase(),
                        (billDate == null ? LocalDate.now(clock) : billDate).toString())
                .map(this::view)
                .orElseThrow(() -> BillingErrors.notFound("对账记录不存在"));
    }

    private static String duplicateStatus(String previousResult) {
        return "PROCESSED".equals(previousResult) || "DUPLICATE".equals(previousResult)
                ? "DUPLICATE" : previousResult;
    }

    private BillingDtos.PaymentOrderView view(OrderRow row) {
        return new BillingDtos.PaymentOrderView(row.orderId(), row.tenantId(), row.billId(),
                row.channel(), row.mode(), BillingDtos.money(row.amount()), row.currency(),
                row.status(), row.payUrl(), row.instruction(), BillingDtos.iso(row.expireAt()),
                BillingDtos.iso(row.createdAt()));
    }

    private BillingDtos.ReconciliationView view(ReconciliationRow row) {
        return new BillingDtos.ReconciliationView(row.reconciliationId(), row.channel(),
                row.billDate(), row.statementCount(), row.matchedCount(), row.onlyLocalCount(),
                row.onlyChannelCount(), row.mismatchCount(), row.status(), row.detailJson());
    }

    private void publish(OrderRow row, String changeType) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", row.orderId());
        payload.put("billId", row.billId());
        payload.put("channel", row.channel());
        payload.put("mode", row.mode());
        payload.put("status", row.status());
        payload.put("amount", BillingDtos.money(row.amount()));
        payload.put("changeType", changeType);
        events.publish(BillingEventPublisher.TOPIC_PAYMENT_ORDER_UPDATED, row.tenantId(), payload);
    }

    private static BigDecimal parse(String value) {
        try {
            return new BigDecimal(value.trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (RuntimeException ex) {
            throw BillingErrors.invalid("支付金额格式非法");
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }

    private static String currentActor() {
        return TenantContext.userId();
    }
}
