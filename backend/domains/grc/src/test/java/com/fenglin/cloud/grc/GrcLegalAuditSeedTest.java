package com.fenglin.cloud.grc;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.grc.service.GrcLegalAuditSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 法务与审计种子覆盖：案件全阶段、律师与费用、审计计划与项目、问题与整改、匿名举报与调查。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_legal_audit_seed;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class GrcLegalAuditSeedTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void legalSeedCoversEveryCaseStageAndFee() {
        assertEquals(5, count("SELECT COUNT(*) FROM grc_legal_case"));
        assertEquals(5, count("SELECT COUNT(DISTINCT stage) FROM grc_legal_case"));
        for (String stage : GrcLegalAuditSupport.CASE_STAGES) {
            assertEquals(1, count("SELECT COUNT(*) FROM grc_legal_case WHERE stage = ?", stage),
                    "阶段样例缺失：" + stage);
        }
        assertEquals(2, count("SELECT COUNT(*) FROM grc_legal_law_firm"));
        assertEquals(3, count("SELECT COUNT(*) FROM grc_legal_lawyer"));
        assertTrue(count("SELECT COUNT(*) FROM grc_legal_fee") >= 8);
        assertEquals(2, count("SELECT COUNT(*) FROM grc_legal_recovery"));
        assertEquals(3, count("SELECT COUNT(*) FROM grc_legal_consultation"));
        assertEquals(4, count("SELECT COUNT(*) FROM grc_legal_ip_asset"));
        assertEquals(1, count("SELECT COUNT(*) FROM grc_legal_ip_asset WHERE status = 'EXPIRING'"));
        assertEquals(3, count("SELECT COUNT(*) FROM grc_legal_risk"));
        assertEquals(1, count("SELECT COUNT(*) FROM grc_legal_risk WHERE level = 'HIGH'"));
        assertEquals(15, count("SELECT COUNT(*) FROM grc_legal_case_stage"));
    }

    @Test
    void auditSeedCoversPlanProjectFindingAndRectification() {
        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_plan"));
        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_project"));
        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_process"));
        assertEquals(5, count("SELECT COUNT(*) FROM grc_audit_control_point"));
        assertEquals(3, count("SELECT COUNT(*) FROM grc_audit_workpaper"));
        assertEquals(3, count("SELECT COUNT(*) FROM grc_audit_finding"));

        List<String> statuses = jdbc.queryForList(
                "SELECT DISTINCT status FROM grc_audit_finding ORDER BY status", String.class);
        assertTrue(statuses.containsAll(List.of("CLOSED", "OPEN", "RECTIFYING")), statuses.toString());

        List<String> rectificationStatuses = jdbc.queryForList(
                "SELECT DISTINCT status FROM grc_audit_rectification ORDER BY status", String.class);
        assertTrue(rectificationStatuses.containsAll(List.of("PENDING", "SUBMITTED", "VERIFIED")),
                rectificationStatuses.toString());

        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_report"));
        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_report WHERE anonymous = TRUE"));
        assertEquals(2, count("SELECT COUNT(*) FROM grc_audit_report"
                + " WHERE reporter_code LIKE 'ANON-%'"));
        assertEquals(1, count("SELECT COUNT(*) FROM grc_audit_investigation"));
        assertEquals(1, count("SELECT COUNT(*) FROM grc_audit_investigation WHERE status = 'CLOSED'"));
        assertEquals(4, count("SELECT COUNT(*) FROM grc_audit_risk"));
        assertEquals(1, count("SELECT COUNT(*) FROM grc_audit_risk WHERE level = 'CRITICAL'"));
    }

    @Test
    void secondTenantHasNoSeedData() {
        assertEquals(0, count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = 'tnt_second'"));
        assertEquals(0, count("SELECT COUNT(*) FROM grc_audit_plan WHERE tenant_id = 'tnt_second'"));
        assertEquals(0, count("SELECT COUNT(*) FROM grc_audit_report WHERE tenant_id = 'tnt_second'"));
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
