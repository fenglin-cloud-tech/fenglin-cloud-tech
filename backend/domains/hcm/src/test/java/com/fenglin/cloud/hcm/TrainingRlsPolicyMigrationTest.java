package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 培训与学习租户表 RLS 迁移契约：全部新增业务表均按租户隔离。
 */
class TrainingRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForTrainingTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V103__training_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"trn_course", "trn_course_material", "trn_instructor",
                "trn_plan", "trn_session", "trn_enrollment", "trn_attendance", "trn_question",
                "trn_exam", "trn_exam_question", "trn_exam_attempt", "trn_certificate",
                "trn_record", "trn_compliance_requirement"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
