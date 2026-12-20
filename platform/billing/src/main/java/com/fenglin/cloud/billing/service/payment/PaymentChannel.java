package com.fenglin.cloud.billing.service.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * 支付渠道适配契约：支付宝 / 微信 / 银联各自实现下单、回调验签与对账文件解析。
 *
 * <p>未完成配置（enabled=false 或缺少密钥）时 {@link #configured()} 返回 false，
 * 计费侧降级为线下登记，不产生虚假支付成功。</p>
 */
public interface PaymentChannel {

    String code();

    boolean configured();

    /** 是否沙箱渠道（沙箱使用 HMAC 签名，不连接真实渠道）。 */
    boolean sandbox();

    Order create(CreateCommand command);

    Verification verify(Map<String, String> headers, String body);

    record CreateCommand(String orderId, String tenantId, String billId, BigDecimal amount,
                         String currency, String subject) {
    }

    record Order(String payUrl, String prepayRef, Instant expireAt) {
    }

    record Verification(boolean verified, String callbackId, String orderId,
                        String transactionId, BigDecimal amount, String status, Instant paidAt,
                        String message) {
    }
}
