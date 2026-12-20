package com.fenglin.cloud.cln;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 临床域与医疗收费/医保扩展表 RLS 迁移契约：全部租户表启用并强制行级安全。
 */
class ClnRlsPolicyMigrationTest {

    private static final String[] TABLES = {
            // EMPI
            "cln_patient", "cln_patient_identifier", "cln_patient_merge_log",
            "cln_patient_split_log",
            // 号源与挂号
            "cln_schedule_slot", "cln_registration", "cln_registration_log",
            // 就诊与队列
            "cln_visit", "cln_queue_ticket", "cln_triage_record", "cln_visit_transfer",
            // 医嘱、病历、处方与连接器索引
            "cln_order", "cln_order_execution", "cln_emr_document", "cln_emr_document_version",
            "cln_emr_template", "cln_prescription", "cln_prescription_item", "cln_lis_request",
            "cln_lis_result", "cln_pacs_study", "cln_pacs_report",
            // 医疗收费
            "fin_med_item", "fin_med_item_price", "fin_med_charge", "fin_med_charge_line",
            "fin_med_payment", "fin_med_refund", "fin_med_day_close",
            // 医保结算
            "fin_med_insurance_catalog", "fin_med_settlement", "fin_med_settlement_line",
            "fin_med_claim", "fin_med_claim_line", "fin_med_receipt", "fin_med_recon_diff",
            "fin_med_drg_group"};

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllClinicalTables() throws Exception {
        String sql = read("/db/postgresql/V100__cln_rls.sql");
        for (String table : TABLES) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void everyBusinessTableCarriesTenantId() throws Exception {
        String ddl = read("/db/migration/V1__cln_patient.sql")
                + read("/db/migration/V3__cln_registration.sql")
                + read("/db/migration/V4__cln_visit.sql")
                + read("/db/migration/V5__cln_order_emr.sql")
                + read("/db/migration/V6__fin_medical_charge.sql")
                + read("/db/migration/V7__fin_medical_insurance.sql");
        for (String table : TABLES) {
            int start = ddl.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, table);
            int end = ddl.indexOf(");", start);
            String block = ddl.substring(start, end);
            assertTrue(block.contains("tenant_id"), table + " 缺少 tenant_id");
        }
    }

    private String read(String resource) throws Exception {
        try (var stream = getClass().getResourceAsStream(resource)) {
            assertTrue(stream != null, "缺少迁移文件：" + resource);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
