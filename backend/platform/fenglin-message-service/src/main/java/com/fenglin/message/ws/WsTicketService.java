package com.fenglin.message.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * WebSocket 握手票据：浏览器 WebSocket API 不能设置 Authorization 头，
 * 改为先调用已鉴权的 HTTP 接口领取一次性短时票据，再把它放到握手 query。
 * 票据只含租户/用户/过期时间，并用 HMAC-SHA256 签名，不裸传身份。
 */
@Component
public class WsTicketService {

    private static final Logger log = LoggerFactory.getLogger(WsTicketService.class);
    private static final long TTL_SECONDS = 60;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] signingKey;

    public WsTicketService(@Value("${fenglin.message.ws-ticket-secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            this.signingKey = random;
            log.warn("未配置 fenglin.message.ws-ticket-secret，已生成本实例随机密钥；"
                    + "多实例部署时必须通过环境变量配置统一密钥，否则跨实例票据无法校验");
        } else {
            this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
        }
    }

    public String issue(long tenantId, long userId) {
        long expiresAt = Instant.now().getEpochSecond() + TTL_SECONDS;
        String payload = tenantId + ":" + userId + ":" + expiresAt;
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + sign(body);
    }

    /** 校验签名与有效期；任何一项不通过都返回 null，不抛异常。 */
    public Identity verify(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        int dot = ticket.indexOf('.');
        if (dot <= 0 || dot == ticket.length() - 1) {
            return null;
        }
        String body = ticket.substring(0, dot);
        String signature = ticket.substring(dot + 1);
        byte[] expected = sign(body).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
            String[] parts = payload.split(":");
            if (parts.length != 3) {
                return null;
            }
            long tenantId = Long.parseLong(parts[0]);
            long userId = Long.parseLong(parts[1]);
            long expiresAt = Long.parseLong(parts[2]);
            if (expiresAt < Instant.now().getEpochSecond()) {
                return null;
            }
            return new Identity(tenantId, userId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public long ttlSeconds() {
        return TTL_SECONDS;
    }

    private String sign(String body) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingKey, HMAC_ALGORITHM));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("WebSocket 票据签名失败", ex);
        }
    }

    public record Identity(long tenantId, long userId) {
    }
}
