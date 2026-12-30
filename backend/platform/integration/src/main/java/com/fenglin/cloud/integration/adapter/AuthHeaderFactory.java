package com.fenglin.cloud.integration.adapter;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.adapter.AdapterException.FailureType;
import com.fenglin.cloud.integration.instance.AuthType;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Json;

/**
 * 认证头构造（设计 02 §4.1，9 种认证方式）。
 *
 * <p>凭据只在内存中使用，不写日志、不回显；OAuth2 Token 缓存到到期前 60 秒。</p>
 */
@Component
public class AuthHeaderFactory {

    private final HttpClient httpClient;
    private final Json json;
    private final Map<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    public AuthHeaderFactory(@Qualifier("integrationHttpClient") HttpClient httpClient, Json json) {
        this.httpClient = httpClient;
        this.json = json;
    }

    public Map<String, String> headers(String instanceId, String authTypeValue,
                                       Map<String, Object> credential, String method,
                                       String path, String body) {
        Map<String, Object> values = credential == null ? Map.of() : credential;
        Map<String, String> headers = new LinkedHashMap<>();
        AuthType authType;
        try {
            authType = AuthType.valueOf(authTypeValue);
        } catch (RuntimeException ex) {
            throw new AdapterException(FailureType.AUTH, "未知认证方式：" + authTypeValue);
        }
        switch (authType) {
            case NONE -> {
                // 无认证
            }
            case BASIC -> headers.put("Authorization", "Basic " + Base64.getEncoder()
                    .encodeToString((text(values, "username") + ":" + text(values, "password"))
                            .getBytes(StandardCharsets.UTF_8)));
            case API_KEY -> headers.put(optionalText(values, "apiKeyName", "X-API-Key"),
                    text(values, "apiKeyValue"));
            case OAUTH2_CLIENT_CREDENTIALS -> headers.put("Authorization",
                    "Bearer " + clientCredentialsToken(instanceId, values));
            case OAUTH2_AUTHORIZATION_CODE -> headers.put("Authorization",
                    "Bearer " + authorizationCodeToken(instanceId, values));
            case JWT_BEARER -> headers.put("Authorization",
                    "Bearer " + jwtBearerToken(instanceId, values));
            case HMAC_SHA256 -> {
                String timestamp = String.valueOf(Instant.now().getEpochSecond());
                String nonce = UUID.randomUUID().toString().replace("-", "");
                String canonical = timestamp + "." + nonce + "." + method + "." + path
                        + "." + Hashing.sha256(body);
                String secret = text(values, "hmacSecret");
                headers.put("X-FL-Timestamp", timestamp);
                headers.put("X-FL-Nonce", nonce);
                headers.put("X-FL-Signature", hmacHex(secret, canonical));
            }
            case MTLS -> {
                // 证书由 SSLContext 提供，无额外请求头
            }
            case DB_ACCOUNT, SSH_KEY -> {
                // 由 JDBC / SFTP 适配器使用，不走 HTTP 头
            }
            default -> throw new AdapterException(FailureType.AUTH, "未支持的认证方式：" + authType);
        }
        return headers;
    }

    /**
     * 处理令牌，入参依次为实例。
     *
     * @param instanceId 实例
     */
    public void invalidateToken(String instanceId) {
        tokenCache.keySet().removeIf(key -> key.startsWith(instanceId + "|"));
    }

    private String clientCredentialsToken(String instanceId, Map<String, Object> values) {
        String cacheKey = instanceId + "|cc|" + text(values, "clientId");
        CachedToken cached = tokenCache.get(cacheKey);
        if (cached != null && cached.valid()) {
            return cached.token();
        }
        String form = "grant_type=client_credentials"
                + "&client_id=" + encode(text(values, "clientId"))
                + "&client_secret=" + encode(text(values, "clientSecret"))
                + scope(values);
        TokenResponse response = requestToken(text(values, "tokenUrl"), form);
        tokenCache.put(cacheKey, new CachedToken(response.accessToken(),
                Instant.now().plusSeconds(Math.max(60, response.expiresIn() - 60))));
        return response.accessToken();
    }

    @SuppressWarnings("unchecked")
    private String authorizationCodeToken(String instanceId, Map<String, Object> values) {
        Map<String, Object> extra = extra(values);
        String accessToken = string(extra.get("accessToken"));
        if (accessToken != null) {
            return accessToken;
        }
        String refreshToken = string(extra.get("refreshToken"));
        if (refreshToken == null) {
            throw new AdapterException(FailureType.AUTH,
                    "OAUTH2_AUTHORIZATION_CODE 缺少 accessToken / refreshToken");
        }
        String cacheKey = instanceId + "|ac|" + text(values, "clientId");
        CachedToken cached = tokenCache.get(cacheKey);
        if (cached != null && cached.valid()) {
            return cached.token();
        }
        String form = "grant_type=refresh_token"
                + "&client_id=" + encode(text(values, "clientId"))
                + "&client_secret=" + encode(text(values, "clientSecret"))
                + "&refresh_token=" + encode(refreshToken);
        TokenResponse response = requestToken(text(values, "tokenUrl"), form);
        tokenCache.put(cacheKey, new CachedToken(response.accessToken(),
                Instant.now().plusSeconds(Math.max(60, response.expiresIn() - 60))));
        return response.accessToken();
    }

    @SuppressWarnings("unchecked")
    private String jwtBearerToken(String instanceId, Map<String, Object> values) {
        Map<String, Object> extra = extra(values);
        String preset = string(extra.get("token"));
        if (preset == null) {
            preset = string(extra.get("accessToken"));
        }
        if (preset != null) {
            return preset;
        }
        String cacheKey = instanceId + "|jwt";
        CachedToken cached = tokenCache.get(cacheKey);
        if (cached != null && cached.valid()) {
            return cached.token();
        }
        String token = signRs256(text(values, "privateKeyPem"),
                optionalText(values, "clientId", "fl-integration"),
                optionalText(values, "username", instanceId));
        tokenCache.put(cacheKey, new CachedToken(token, Instant.now().plusSeconds(240)));
        return token;
    }

    private String signRs256(String privateKeyPem, String issuer, String subject) {
        try {
            String normalized = privateKeyPem.replace("\\n", "\n")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] keyBytes = Base64.getDecoder().decode(normalized);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
            String header = base64Url("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            long now = Instant.now().getEpochSecond();
            String payload = base64Url(("{\"iss\":\"" + issuer + "\",\"sub\":\"" + subject
                    + "\",\"iat\":" + now + ",\"exp\":" + (now + 300) + "}")
                    .getBytes(StandardCharsets.UTF_8));
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update((header + "." + payload).getBytes(StandardCharsets.UTF_8));
            return header + "." + payload + "." + base64Url(signature.sign());
        } catch (InvalidKeyException | InvalidKeySpecException | NoSuchAlgorithmException | SignatureException ex) {
            throw new AdapterException(FailureType.AUTH, "JWT 私钥解析或签名失败");
        }
    }

    private TokenResponse requestToken(String tokenUrl, String form) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(tokenUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new AdapterException(FailureType.AUTH,
                        "OAuth2 取令牌失败：HTTP " + response.statusCode(), response.statusCode(), null);
            }
            var node = json.read(response.body());
            String accessToken = node.path("access_token").asText(null);
            if (accessToken == null || accessToken.isBlank()) {
                throw new AdapterException(FailureType.AUTH, "OAuth2 响应缺少 access_token");
            }
            long expiresIn = node.path("expires_in").asLong(3600);
            return new TokenResponse(accessToken, expiresIn);
        } catch (AdapterException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AdapterException(FailureType.TRANSIENT, "OAuth2 取令牌被中断");
        } catch (IOException ex) {
            throw new AdapterException(FailureType.TRANSIENT, "OAuth2 取令牌网络失败：" + ex.getMessage());
        }
    }

    private static String scope(Map<String, Object> values) {
        Object scopes = values.get("scopes");
        if (!(scopes instanceof List<?> list) || list.isEmpty()) {
            return "";
        }
        return "&scope=" + encode(String.join(" ", list.stream().map(String::valueOf).toList()));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extra(Map<String, Object> values) {
        Object extra = values.get("extra");
        return extra instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String text(Map<String, Object> values, String key) {
        Object value = values.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            throw new AdapterException(FailureType.AUTH, "凭据缺少字段：" + key);
        }
        return String.valueOf(value);
    }

    private static String optionalText(Map<String, Object> values, String key, String fallback) {
        Object value = values.get(key);
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }

    private static String string(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String base64Url(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static String hmacHex(String secret, String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(
                    mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw new AdapterException(FailureType.AUTH, "HMAC 签名失败");
        }
    }

    private record TokenResponse(String accessToken, long expiresIn) {
    }

    private record CachedToken(String token, Instant expiresAt) {
        boolean valid() {
            return Instant.now().isBefore(expiresAt);
        }
    }
}
