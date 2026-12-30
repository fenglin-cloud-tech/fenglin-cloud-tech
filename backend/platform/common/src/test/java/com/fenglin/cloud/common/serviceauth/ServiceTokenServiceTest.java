package com.fenglin.cloud.common.serviceauth;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 服务令牌：签名、有效期、调用方白名单与防重放。
 */
class ServiceTokenServiceTest {

    private static final String SECRET = "fl-test-service-auth-secret-3f8c1d7a9b5e2f4c";

    @Test
    void issueAndVerify() {
        ServiceTokenService service = service(SECRET, "*", 60);
        String token = service.issue();
        assertEquals("fl-biz-hcm", service.verify(token));
    }

    @Test
    void rejectsTamperedAndExpiredTokens() {
        ServiceTokenService service = service(SECRET, "*", 60);
        String token = service.issue();
        String tampered = token.substring(0, token.length() - 2) + "aa";
        assertThrows(ServiceTokenService.ServiceAuthException.class,
                () -> service.verify(tampered));
        assertThrows(ServiceTokenService.ServiceAuthException.class, () -> service.verify(null));

        String expired = service.issue("fl-biz-hcm", -600);
        assertThrows(ServiceTokenService.ServiceAuthException.class,
                () -> service.verify(expired));
    }

    @Test
    void rejectsCallerOutsideAllowlist() {
        ServiceTokenService service = service(SECRET, "fl-biz-fin", 60);
        assertThrows(ServiceTokenService.ServiceAuthException.class,
                () -> service.verify(service.issue("fl-biz-hcm", 60)));
    }

    @Test
    void rejectsReplayedToken() {
        ServiceTokenService service = service(SECRET, "*", 60);
        String token = service.issue();
        service.verify(token);
        assertThrows(ServiceTokenService.ServiceAuthException.class, () -> service.verify(token));
    }

    @Test
    void disabledServiceIssuesNoToken() {
        ServiceAuthProperties properties = new ServiceAuthProperties();
        properties.setEnabled(false);
        ServiceTokenService service = new ServiceTokenService(properties);
        assertNull(service.tokenOrNull());
        assertEquals("disabled", service.verify(null));
    }

    @Test
    void enabledWithoutSecretFailsFast() {
        ServiceAuthProperties properties = new ServiceAuthProperties();
        properties.setEnabled(true);
        properties.setSecret("");
        assertThrows(IllegalArgumentException.class, () -> new ServiceTokenService(properties));
    }

    private static ServiceTokenService service(String secret, String allowed, long ttl) {
        ServiceAuthProperties properties = new ServiceAuthProperties();
        properties.setEnabled(true);
        properties.setSecret(secret);
        properties.setServiceId("fl-biz-hcm");
        properties.setAllowedCallers(allowed);
        properties.setTokenTtlSeconds(ttl);
        properties.setClockSkewSeconds(5);
        return new ServiceTokenService(properties);
    }
}
