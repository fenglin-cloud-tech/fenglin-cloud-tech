package com.fenglin.cloud.audit;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审计表只追加迁移契约：禁止 UPDATE/DELETE/TRUNCATE，保证审计记录不可被篡改。
 */
class AuditImmutabilityMigrationTest {

    @Test
    void postgresMigrationMakesAuditEventAppendOnly() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V101__audit_immutable.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("BEFORE UPDATE OR DELETE ON audit_event"), sql);
        assertTrue(sql.contains("BEFORE TRUNCATE ON audit_event"), sql);
        assertTrue(sql.contains("RAISE EXCEPTION"), sql);
        assertTrue(sql.contains("REVOKE UPDATE, DELETE, TRUNCATE ON audit_event"), sql);
    }
}
