package com.fenglin.cloud.common;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.security.JwtClaims;
import com.fenglin.cloud.common.security.JwtService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "fenglin-cloud-hub-test-secret-0123456789";

    @Test
    void issueAndParseRoundTrip() {
        JwtService service = new JwtService(SECRET, 300);
        String token = service.issue(new JwtClaims("u_1", "张三", "tnt_demo", "fl-work",
                List.of("EMPLOYEE"), List.of("workbench.access", "expense.report.read")));

        JwtClaims claims = service.parse(token);

        assertEquals("u_1", claims.userId());
        assertEquals("张三", claims.userName());
        assertEquals("tnt_demo", claims.tenantId());
        assertEquals("fl-work", claims.clientId());
        assertEquals(List.of("EMPLOYEE"), claims.roles());
        assertEquals(List.of("workbench.access", "expense.report.read"), claims.permissions());
    }

    @Test
    void rejectsShortSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("short", 300));
    }

    @Test
    void rejectsTamperedToken() {
        JwtService service = new JwtService(SECRET, 300);
        String token = service.issue(new JwtClaims("u_1", "张三", null, "fl-work",
                List.of(), List.of()));
        assertThrows(Exception.class, () -> service.parse(token + "x"));
    }

    @Test
    void rejectsMissingOrKnownDefaultSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("", 300));
        assertThrows(IllegalArgumentException.class, () -> new JwtService(
                "fenglin-cloud-hub-p0-dev-secret-change-me-0123456789", 300));
    }

    @Test
    void rotationAcceptsOldTokenViaPreviousSecret() {
        String oldSecret = "fl-test-rotation-old-key-8f3a2c9e1b7d4a60";
        String newSecret = "fl-test-rotation-new-key-2c7e9b5d1a3f8046";
        JwtService oldService = new JwtService(oldSecret, 300);
        String token = oldService.issue(new JwtClaims("u_1", "张三", "tnt_demo", "fl-work",
                List.of("EMPLOYEE"), List.of()));

        JwtService rotated = new JwtService(newSecret, 300, List.of(oldSecret));
        assertEquals("u_1", rotated.parse(token).userId());
        assertNotEquals(oldService.activeKid(), rotated.activeKid());

        // 旧令牌全部过期后移除历史密钥，旧令牌立即失效
        JwtService afterRotation = new JwtService(newSecret, 300, List.of());
        assertThrows(IllegalArgumentException.class, () -> afterRotation.parse(token));
    }
}
