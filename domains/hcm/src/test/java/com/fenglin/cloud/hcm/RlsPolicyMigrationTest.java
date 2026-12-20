package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 组织人事租户表 RLS 迁移契约：法人、部门、岗位、员工、异动、合同与编制均按租户隔离。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllHcmTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"hcm_legal_entity", "hcm_department", "hcm_position",
                "hcm_employee", "hcm_employment_event", "hcm_contract", "hcm_headcount"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
