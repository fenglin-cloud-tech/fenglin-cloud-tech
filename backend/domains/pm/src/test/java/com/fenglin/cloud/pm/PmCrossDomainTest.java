package com.fenglin.cloud.pm;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static com.fenglin.cloud.pm.PmTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C6/C7/C8 项目域集成测试：合同生效投影、报销审批归集项目成本、凭证号回写。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmCrossDomainTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_cross";
    private static final String[] PERMS = ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void contractEffectiveUpdatesProjectAndProjection() throws Exception {
        String event = envelope("evt_pm_contract_001", "fl.grc.contract.effective.v1", """
                {"contractId":"grc_ctr_pm_001","contractNo":"GRC-PM-2026-001",
                 "amount":1200000,"currency":"CNY","taxRate":0.13,"paymentTerms":"MILESTONE",
                 "projectId":"pm_demo_001","counterpartyName":"华东智造集团有限公司",
                 "effectiveAt":"2026-12-20"}
                """);
        sendEvent(event, "fl.grc.contract.effective.v1").andExpect(status().isOk());
        sendEvent(event, "fl.grc.contract.effective.v1").andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_project_contract WHERE tenant_id = ? AND contract_id = ?
                """, Integer.class, TENANT, "grc_ctr_pm_001"));
        assertEquals("grc_ctr_pm_001", jdbc.queryForObject("""
                SELECT contract_id FROM pm_project WHERE tenant_id = ? AND id = 'pm_demo_001'
                """, String.class, TENANT));
    }

    @Test
    void approvedExpenseBecomesProjectCostAndVoucherWritesBack() throws Exception {
        String event = envelope("evt_pm_expense_001", "fl.expense.report.approved", """
                {"reportId":"exp_cross_pm_001","reportNo":"EXP-CROSS-PM-001",
                 "projectId":"pm_demo_001","projectNo":"PRJ-2026-0001","amount":800,
                 "category":"TRAVEL","employeeName":"张三","costCenterId":"cc_rd",
                 "approvedAt":"2026-12-20T10:00:00Z"}
                """);
        sendEvent(event, "fl.expense.report.approved").andExpect(status().isOk());
        sendEvent(event, "fl.expense.report.approved").andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_cost_entry WHERE tenant_id = ? AND source_type = 'EXPENSE'
                  AND source_id = 'exp_cross_pm_001'
                """, Integer.class, TENANT));
        String costId = jdbc.queryForObject("""
                SELECT id FROM pm_cost_entry WHERE tenant_id = ? AND source_id = 'exp_cross_pm_001'
                """, String.class, TENANT);
        assertEquals(0, new BigDecimal("800.00").compareTo(jdbc.queryForObject("""
                SELECT amount FROM pm_cost_entry WHERE tenant_id = ? AND id = ?
                """, BigDecimal.class, TENANT, costId)));

        sendEvent(envelope("evt_pm_voucher_001", "fl.fin.voucher.posted.v1", """
                {"voucherId":"vch_pm_001","voucherNo":"记-202612-9001","source":"PM_COST",
                 "sourceRef":"%s"}
                """.formatted(costId)), "fl.fin.voucher.posted.v1").andExpect(status().isOk());
        assertEquals("记-202612-9001", jdbc.queryForObject("""
                SELECT voucher_no FROM pm_cost_entry WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, costId));
    }

    private ResultActions sendEvent(String body, String topic)
            throws Exception {
        return mockMvc.perform(as(post("/internal/events"), TENANT, USER, "PM_MANAGER", PERMS)
                .header("X-FL-Event-Topic", topic)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String envelope(String eventId, String eventType, String payload) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"integration-test",
                 "tenantId":"tnt_demo","occurredAt":"2026-12-20T10:00:00Z","payload":%s}
                """.formatted(eventId, eventType, payload.trim());
    }
}
