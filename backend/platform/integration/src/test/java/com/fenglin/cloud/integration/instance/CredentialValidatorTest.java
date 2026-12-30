package com.fenglin.cloud.integration.instance;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.api.ApiException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 9 种认证方式的凭据结构校验（AC-02-02 基础项）。
 */
class CredentialValidatorTest {

    @Test
    void acceptsAllNineAuthTypes() {
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.BASIC,
                Map.of("username", "u", "password", "p")));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.API_KEY,
                Map.of("apiKeyName", "X-API-Key", "apiKeyValue", "k")));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.OAUTH2_CLIENT_CREDENTIALS,
                Map.of("clientId", "id", "clientSecret", "secret",
                        "tokenUrl", "https://idp/token", "scopes", List.of("read"))));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.OAUTH2_AUTHORIZATION_CODE,
                Map.of("clientId", "id", "clientSecret", "secret",
                        "tokenUrl", "https://idp/token", "extra", Map.of("refreshToken", "r"))));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.JWT_BEARER,
                Map.of("extra", Map.of("token", "jwt"))));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.HMAC_SHA256,
                Map.of("hmacSecret", "s")));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.MTLS,
                Map.of("certificatePem", "cert", "privateKeyPem", "key")));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.DB_ACCOUNT,
                Map.of("username", "u", "password", "p")));
        assertDoesNotThrow(() -> CredentialValidator.validate(AuthType.SSH_KEY,
                Map.of("username", "u", "privateKeyPem", "key")));
    }

    @Test
    void rejectsMissingOrUnknownFields() {
        ApiException missing = assertThrows(ApiException.class,
                () -> CredentialValidator.validate(AuthType.BASIC, Map.of("username", "u")));
        assertEquals("FL140101", missing.getCode());

        ApiException unknown = assertThrows(ApiException.class,
                () -> CredentialValidator.validate(AuthType.HMAC_SHA256,
                        Map.of("hmacSecret", "s", "plainPassword", "should-not-exist")));
        assertEquals("FL140101", unknown.getCode());

        ApiException oauth = assertThrows(ApiException.class,
                () -> CredentialValidator.validate(AuthType.OAUTH2_AUTHORIZATION_CODE,
                        Map.of("clientId", "id", "clientSecret", "secret",
                                "tokenUrl", "https://idp/token")));
        assertEquals("FL140101", oauth.getCode());
    }
}
