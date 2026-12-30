package com.fenglin.cloud.billing.service.payment;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.service.BillingErrors;

/**
 * 渠道公共实现：沙箱 HMAC-SHA256 验签（时间窗 + 常量时间比较），
 * 生产模式使用渠道平台公钥 RSA 验签。下单在生产模式未接入真实网关时显式失败，
 * 由上层决定降级线下登记。
 *
 * <p>回调统一 JSON：{@code {callbackId, orderId, transactionId, amount, status, paidAt}}。</p>
 */
public abstract class AbstractSignedPaymentChannel implements PaymentChannel {

    private static final Logger log = LoggerFactory.getLogger(AbstractSignedPaymentChannel.class);

    protected final BillingProperties properties;
    protected final ObjectMapper objectMapper;
    protected final Clock clock;

    protected AbstractSignedPaymentChannel(BillingProperties properties, ObjectMapper objectMapper,
                                           Clock clock) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    protected BillingProperties.Channel config() {
        return properties.getPayment().getChannels().get(code().toLowerCase());
    }

    @Override
    public boolean sandbox() {
        return properties.getPayment().isSandbox();
    }

    @Override
    public boolean configured() {
        BillingProperties.Channel config = config();
        if (config == null || !config.isEnabled()) {
            return false;
        }
        return sandbox() ? notBlank(config.getSignKey()) : notBlank(config.getPublicKey());
    }

    @Override
    public Order create(CreateCommand command) {
        if (!configured()) {
            throw BillingErrors.channelNotConfigured("支付渠道未配置：" + code());
        }
        if (!sandbox()) {
            throw BillingErrors.gatewayUnavailable(code() + " 生产下单接口尚未接入，请走线下登记");
        }
        String payUrl = "sandbox://pay/" + code().toLowerCase() + "/" + command.orderId()
                + "?amount=" + command.amount().toPlainString() + "&currency=" + command.currency();
        return new Order(payUrl, "SBX-" + command.orderId(),
                Instant.now(clock).plus(Duration.ofMinutes(30)));
    }

    @Override
    public Verification verify(Map<String, String> headers, String body) {
        if (!configured()) {
            throw BillingErrors.channelNotConfigured("支付渠道未配置，无法验签：" + code());
        }
        String signature = header(headers, "X-FL-Signature", "sign");
        String timestamp = header(headers, "X-FL-Timestamp", "timestamp");
        if (signature == null || timestamp == null) {
            throw BillingErrors.forbidden("缺少回调签名或时间戳");
        }
        long epoch;
        try {
            epoch = Long.parseLong(timestamp);
        } catch (NumberFormatException ex) {
            throw BillingErrors.forbidden("回调时间戳格式非法");
        }
        long window = Math.max(30, properties.getPayment().getCallbackWindowSeconds());
        Instant signedAt = Instant.ofEpochSecond(epoch);
        if (Duration.between(signedAt, Instant.now(clock)).abs().getSeconds() > window) {
            throw BillingErrors.forbidden("回调时间戳超出允许窗口");
        }
        boolean valid = sandbox() ? verifyHmac(timestamp, body, signature)
                : verifyRsa(body, signature);
        if (!valid) {
            throw BillingErrors.forbidden("回调验签失败：" + code());
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(body == null ? "{}" : body);
        } catch (JsonProcessingException ex) {
            throw BillingErrors.invalid("回调报文格式非法");
        }
        String callbackId = node.path("callbackId").asText("");
        String orderId = node.path("orderId").asText("");
        if (callbackId.isBlank() || orderId.isBlank()) {
            throw BillingErrors.invalid("回调缺少 callbackId 或 orderId");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(node.path("amount").asText("0"));
        } catch (NumberFormatException ex) {
            throw BillingErrors.invalid("回调金额格式非法");
        }
        Instant paidAt = node.hasNonNull("paidAt") ? Instant.parse(node.path("paidAt").asText())
                : Instant.now(clock);
        return new Verification(true, callbackId, orderId, node.path("transactionId").asText(""),
                amount, node.path("status").asText("SUCCESS"), paidAt, "OK");
    }

    /** 沙箱回调签名工具：供管理端联调/自动化测试生成合法回调。 */
    public String sign(String timestamp, String body) {
        BillingProperties.Channel config = config();
        if (config == null || !notBlank(config.getSignKey())) {
            throw BillingErrors.channelNotConfigured("支付渠道未配置签名密钥：" + code());
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(config.getSignKey().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(
                    (timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw BillingErrors.gatewayUnavailable("回调签名计算失败");
        }
    }

    private boolean verifyHmac(String timestamp, String body, String signature) {
        String expected = sign(timestamp, body);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    private boolean verifyRsa(String body, String signature) {
        BillingProperties.Channel config = config();
        try {
            String pem = config.getPublicKey()
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            PublicKey key = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(
                            Base64.getDecoder().decode(pem)));
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update(body.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (InvalidKeyException | InvalidKeySpecException | NoSuchAlgorithmException | SignatureException ex) {
            log.warn("{} 渠道生产证书验签失败：{}", code(), ex.getMessage());
            return false;
        }
    }

    protected static String header(Map<String, String> headers, String... names) {
        if (headers == null) {
            return null;
        }
        for (String name : names) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
