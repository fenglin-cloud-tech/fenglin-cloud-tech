package com.fenglin.cloud.grc;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 合同租户表 RLS 迁移契约：全部业务表均按租户隔离。
 */
class GrcRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForContractTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__grc_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"grc_contract_type", "grc_contract_template", "grc_clause",
                "grc_template_clause", "grc_counterparty", "grc_contract", "grc_contract_approval",
                "grc_contract_signature", "grc_contract_change", "grc_contract_renewal",
                "grc_contract_milestone", "grc_contract_reminder"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
