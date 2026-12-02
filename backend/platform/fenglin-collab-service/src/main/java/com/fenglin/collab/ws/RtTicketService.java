package com.fenglin.collab.ws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;

/**
 * COL-07 二期实时协同票据：与一次性 ws-ticket 不同，票据 5 分钟内可重复使用（支持断线重连），
 * 并携带 EDITOR / VIEWER 角色。签名密钥独立配置，collab-rt（Node）只做验签，不接触数据加密密钥。
 *
 * <p>票据格式：base64url(v2:tenant:user:role:docId:exp:limit:jti).HMAC-SHA256；
 * limit 为签发时的最大协同编辑人数，由 collab-rt 在建立 EDITOR 连接时强制。</p>
 */
@Component
public class RtTicketService {

    public static final String ROLE_EDITOR = "EDITOR";
    public static final String ROLE_VIEWER = "VIEWER";
    private static final Set<String> ROLES = Set.of(ROLE_EDITOR, ROLE_VIEWER);
    private static final long TTL_SECONDS = 300;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] signingKey;

    public RtTicketService(@Value("${fenglin.collab.rt-ticket-secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "未配置 fenglin.collab.rt-ticket-secret；请通过环境变量 FENGLIN_RT_TICKET_SECRET "
                            + "注入与 collab-rt 一致的密钥（本地开发请激活 dev profile）");
        }
        this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String issue(long tenantId, long userId, String role, String docId, int limit) {
        String safeRole = ROLES.contains(role) ? role : ROLE_VIEWER;
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        long expiresAt = Instant.now().getEpochSecond() + TTL_SECONDS;
        String payload = "v2:" + tenantId + ":" + userId + ":" + safeRole + ":" + docId + ":"
                + expiresAt + ":" + safeLimit + ":" + UUID.randomUUID();
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + sign(body);
    }

    /** 校验签名、有效期与角色；不消费 jti，同一票据可重连复用。 */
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
            String[] parts = payload.split(":", -1);
            if (parts.length != 8 || !"v2".equals(parts[0])) {
                return null;
            }
            long tenantId = Long.parseLong(parts[1]);
            long userId = Long.parseLong(parts[2]);
            String role = parts[3];
            String docId = parts[4];
            long expiresAt = Long.parseLong(parts[5]);
            int limit = Integer.parseInt(parts[6]);
            if (!ROLES.contains(role) || docId.isBlank() || limit < 1
                    || expiresAt < Instant.now().getEpochSecond()) {
                return null;
            }
            return new Identity(tenantId, userId, role, docId, limit);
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
            throw new IllegalStateException("云协实时协同票据签名失败", ex);
        }
    }

    public record Identity(long tenantId, long userId, String role, String docId, int limit) {
    }
}
