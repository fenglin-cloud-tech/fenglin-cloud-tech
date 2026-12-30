package com.fenglin.cloud.billing;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 计费库 RLS 契约：租户事实表全部启用并强制行级安全。
 */
class BillingRlsPolicyMigrationTest {

    @Test
    void postgresMigrationCoversAllTenantTables() throws Exception {
        String sql = read("/db/postgresql/V100__rls.sql");
        for (String table : new String[]{"subscription", "subscription_item", "subscription_event",
                "subscription_change", "billing_account", "usage_meter", "usage_rollup", "bill",
                "bill_line", "payment_record", "billing_invoice"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    private String read(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
