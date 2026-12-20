package com.fenglin.cloud.integration.instance;

import com.fenglin.cloud.integration.support.IntegrationErrors;

import java.util.Arrays;
import java.util.Locale;

/**
 * 9 种认证方式 + NONE（契约 AuthType，设计 02 §4.1）。
 */
public enum AuthType {
    NONE,
    BASIC,
    API_KEY,
    OAUTH2_CLIENT_CREDENTIALS,
    OAUTH2_AUTHORIZATION_CODE,
    JWT_BEARER,
    HMAC_SHA256,
    MTLS,
    DB_ACCOUNT,
    SSH_KEY;

    public static AuthType parse(String value) {
        if (value == null || value.isBlank()) {
            throw IntegrationErrors.invalidInstance("缺少认证方式 authType");
        }
        return Arrays.stream(values())
                .filter(type -> type.name().equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> IntegrationErrors.invalidInstance(
                        "不支持的认证方式：" + value.toUpperCase(Locale.ROOT)));
    }
}
