package com.fenglin.cloud.iam.mfa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotpServiceTest {

    /** RFC 6238 附录 B 的标准测试密钥 "12345678901234567890"（Base32）。 */
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private final TotpService service = new TotpService(1);

    @Test
    void matchesRfc6238VectorsWithSixDigits() {
        assertEquals("287082", service.code(RFC_SECRET, 59L));
        assertEquals("081804", service.code(RFC_SECRET, 1_111_111_109L));
        assertEquals("050471", service.code(RFC_SECRET, 1_111_111_111L));
        assertEquals("005924", service.code(RFC_SECRET, 1_234_567_890L));
        assertEquals("279037", service.code(RFC_SECRET, 2_000_000_000L));
        assertEquals("353130", service.code(RFC_SECRET, 20_000_000_000L));
    }

    @Test
    void acceptsAdjacentWindowOnly() {
        long now = 1_700_000_000L;
        String previousStep = service.code(RFC_SECRET, now - 30);
        String twoStepsAgo = service.code(RFC_SECRET, now - 60);

        assertTrue(service.verify(RFC_SECRET, previousStep, now));
        assertFalse(service.verify(RFC_SECRET, twoStepsAgo, now));
        assertTrue(service.verify(RFC_SECRET, service.code(RFC_SECRET, now), now));
    }

    @Test
    void generatedSecretRoundTrips() {
        String secret = service.generateSecret();
        long now = 1_700_000_000L;

        assertEquals(32, secret.length(), "20 字节应为 32 个 Base32 字符");
        assertTrue(service.verify(secret, service.code(secret, now), now));
        assertNotEquals(secret, service.generateSecret());
    }

    @Test
    void rejectsBlankOrWrongCode() {
        assertFalse(service.verify(RFC_SECRET, null, 59L));
        assertFalse(service.verify(RFC_SECRET, "", 59L));
        assertFalse(service.verify(RFC_SECRET, "000000", 59L));
    }

    @Test
    void otpauthUriCarriesIssuerAndSecret() {
        String uri = service.otpauthUri("丰麟云枢", "platformadmin", RFC_SECRET);

        assertTrue(uri.startsWith("otpauth://totp/"));
        assertTrue(uri.contains("secret=" + RFC_SECRET));
        assertTrue(uri.contains("issuer="));
    }
}
