package com.fenglin.intelligence.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcProbeGuardTest {

    private final JdbcProbeGuard guard = new JdbcProbeGuard("postgresql", "db.internal,*.example.com,127.0.0.1");

    @Test
    void allowsConfiguredSchemeAndHost() {
        assertThat(guard.validate("jdbc:postgresql://db.internal:5432/bi?sslmode=require"))
                .isEqualTo("jdbc:postgresql://db.internal:5432/bi?sslmode=require");
        assertThat(guard.validate("jdbc:postgresql://127.0.0.1:5432/bi")).isNotNull();
        assertThat(guard.validate("jdbc:postgresql://replica.example.com/bi")).isNotNull();
    }

    @Test
    void rejectsSchemeOutsideWhitelist() {
        assertRejected("jdbc:mysql://db.internal:3306/bi", "JDBC_SCHEME_NOT_ALLOWED");
        assertRejected("jdbc:h2:tcp://db.internal/bi", "JDBC_SCHEME_NOT_ALLOWED");
    }

    @Test
    void rejectsHostOutsideWhitelist() {
        assertRejected("jdbc:postgresql://evil.com:5432/bi", "JDBC_HOST_NOT_ALLOWED");
        assertRejected("jdbc:postgresql://evil-example.com/bi", "JDBC_HOST_NOT_ALLOWED");
    }

    @Test
    void rejectsCredentialsInAuthorityOrQuery() {
        assertRejected("jdbc:postgresql://user:pass@db.internal:5432/bi", "JDBC_CREDENTIALS_FORBIDDEN");
        assertRejected("jdbc:postgresql://db.internal:5432/bi?user=admin&password=secret",
                "JDBC_CREDENTIALS_FORBIDDEN");
        assertRejected("jdbc:postgresql://db.internal:5432/bi?username=admin",
                "JDBC_CREDENTIALS_FORBIDDEN");
    }

    @Test
    void rejectsHostlessAndMalformedUrls() {
        assertRejected("jdbc:postgresql:bi", "JDBC_HOST_REQUIRED");
        assertRejected("jdbc:postgresql:///bi", "JDBC_HOST_REQUIRED");
        assertRejected("jdbc:postgresql://db.internal:abc/bi", "JDBC_URL_INVALID");
        assertRejected("postgresql://db.internal/bi", "JDBC_URL_INVALID");
        assertRejected(null, "JDBC_URL_INVALID");
    }

    @Test
    void emptyHostWhitelistDeniesEverything() {
        JdbcProbeGuard denyAll = new JdbcProbeGuard("postgresql", "");
        assertThatThrownBy(() -> denyAll.validate("jdbc:postgresql://db.internal:5432/bi"))
                .isInstanceOf(JdbcProbeGuard.RejectedException.class)
                .hasMessageContaining("未配置允许的 JDBC host 白名单");
    }

    private void assertRejected(String url, String expectedCode) {
        assertThatThrownBy(() -> guard.validate(url))
                .isInstanceOfSatisfying(JdbcProbeGuard.RejectedException.class,
                        ex -> assertThat(ex.code()).isEqualTo(expectedCode));
    }
}
