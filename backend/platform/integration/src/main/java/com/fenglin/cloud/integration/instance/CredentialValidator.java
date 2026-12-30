package com.fenglin.cloud.integration.instance;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fenglin.cloud.integration.support.IntegrationErrors;

/**
 * 认证凭据校验（设计 02 §4.1，contracts Credential 字段白名单）。
 * 只校验结构，不发起网络请求；连通性由 test-connection 探测。
 */
public final class CredentialValidator {

    private static final Set<String> ALLOWED_KEYS = Set.of(
            "username", "password", "clientId", "clientSecret", "tokenUrl", "scopes",
            "apiKeyName", "apiKeyValue", "hmacSecret", "certificatePem", "privateKeyPem", "extra");

    private CredentialValidator() {
    }

    /**
     * 校验相关数据，入参依次为认证、凭据。
     *
     * @param authType 认证
     *
     * @param credential 凭据
     */
    public static void validate(AuthType authType, Map<String, Object> credential) {
        Map<String, Object> values = credential == null ? Map.of() : credential;
        values.keySet().stream()
                .filter(key -> !ALLOWED_KEYS.contains(key))
                .findFirst()
                .ifPresent(key -> {
                    throw IntegrationErrors.invalidInstance("凭据包含非法字段：" + key);
                });
        switch (authType) {
            case NONE -> {
                // 无凭据
            }
            case BASIC, DB_ACCOUNT -> {
                requireText(values, "username");
                requireText(values, "password");
            }
            case API_KEY -> {
                requireText(values, "apiKeyValue");
                optionalText(values, "apiKeyName");
            }
            case OAUTH2_CLIENT_CREDENTIALS -> {
                requireText(values, "clientId");
                requireText(values, "clientSecret");
                requireText(values, "tokenUrl");
                optionalScopes(values);
            }
            case OAUTH2_AUTHORIZATION_CODE -> {
                requireText(values, "clientId");
                requireText(values, "clientSecret");
                requireText(values, "tokenUrl");
                Map<String, Object> extra = extra(values);
                if (!hasText(extra.get("refreshToken")) && !hasText(extra.get("accessToken"))) {
                    throw IntegrationErrors.invalidInstance(
                            "OAUTH2_AUTHORIZATION_CODE 需要 extra.refreshToken 或 extra.accessToken");
                }
            }
            case JWT_BEARER -> {
                Map<String, Object> extra = extra(values);
                if (!hasText(values.get("privateKeyPem"))
                        && !hasText(extra.get("token")) && !hasText(extra.get("accessToken"))) {
                    throw IntegrationErrors.invalidInstance(
                            "JWT_BEARER 需要 privateKeyPem 或 extra.token");
                }
            }
            case HMAC_SHA256 -> requireText(values, "hmacSecret");
            case MTLS -> {
                requireText(values, "certificatePem");
                requireText(values, "privateKeyPem");
            }
            case SSH_KEY -> {
                requireText(values, "username");
                requireText(values, "privateKeyPem");
            }
            default -> throw IntegrationErrors.invalidInstance("未支持的认证方式：" + authType);
        }
    }

    private static void requireText(Map<String, Object> values, String key) {
        if (!hasText(values.get(key))) {
            throw IntegrationErrors.invalidInstance("认证方式缺少必填凭据字段：" + key);
        }
    }

    private static void optionalText(Map<String, Object> values, String key) {
        Object value = values.get(key);
        if (value != null && !hasText(value)) {
            throw IntegrationErrors.invalidInstance("凭据字段不能为空：" + key);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extra(Map<String, Object> values) {
        Object value = values.get("extra");
        if (value == null) {
            return Map.of();
        }
        if (!(value instanceof Map<?, ?> map)) {
            throw IntegrationErrors.invalidInstance("凭据字段 extra 必须为对象");
        }
        return (Map<String, Object>) map;
    }

    private static void optionalScopes(Map<String, Object> values) {
        Object scopes = values.get("scopes");
        if (scopes != null && !(scopes instanceof List<?>)) {
            throw IntegrationErrors.invalidInstance("凭据字段 scopes 必须为字符串数组");
        }
    }

    private static boolean hasText(Object value) {
        return value != null && !String.valueOf(value).isBlank();
    }
}
