package com.fenglin.cloud.expense;

import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.expense.service.ExpenseIntegrationClient;
import com.fenglin.cloud.expense.service.TenantApproverClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C8 + 预算强控集成测试：报销提交关联 PM 项目、占用 FIN 预算，
 * 审批事件携带项目字段，驳回释放预算。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_cross_domain;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.expense.hcm-base-url=",
        "fl.expense.project-linkage-enabled=true",
        "fl.expense.budget-check-enabled=true"
})
@AutoConfigureMockMvc
class ExpenseCrossDomainTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_zhangsan";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private TenantApproverClient approverClient;

    @MockBean
    private ExpenseIntegrationClient integrationClient;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM expense_employee_projection");
        jdbc.update("""
                INSERT INTO expense_employee_projection (tenant_id, employee_id, employee_no, name,
                    iam_user_id, department_id, department_name, cost_center, manager_id,
                    manager_name, status, source_event_id, updated_at)
                VALUES (?, 'emp_demo_001', 'EMP-2024-001', '张三', 'u_zhangsan', 'dept_demo_rd',
                    '研发中心', 'CC-RD-001', 'emp_demo_004', '李雷', 'ACTIVE', NULL,
                    CURRENT_TIMESTAMP)
                """, TENANT);
        when(approverClient.findFallback(anyString(), any()))
                .thenReturn(Optional.of(new TenantApproverClient.Approver("u_tadmin", "租户管理员",
                        "TENANT_ADMIN")));
        when(integrationClient.requireProject(TENANT, "pm_demo_001")).thenReturn("PRJ-2026-0001");
        when(integrationClient.commitBudget(eq(TENANT), any()))
                .thenReturn(MAPPER.valueToTree(Map.of("budgetId", "bud_demo_2026")));
    }

    @Test
    void submitLinksProjectCommitsBudgetAndApprovalCarriesProject() throws Exception {
        String body = """
                {"amount":800,"currency":"CNY","category":"TRAVEL","remark":"跨域测试报销",
                 "projectId":"pm_demo_001"}
                """;
        String response = mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", USER)
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String reportId = MAPPER.readTree(response).path("data").path("id").asText();

        assertEquals("pm_demo_001", jdbc.queryForObject("""
                SELECT project_id FROM expense_report WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, reportId));
        assertEquals("PRJ-2026-0001", jdbc.queryForObject("""
                SELECT project_no FROM expense_report WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, reportId));
        assertEquals("COMMITTED", jdbc.queryForObject("""
                SELECT budget_status FROM expense_report WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, reportId));
        verify(integrationClient).commitBudget(eq(TENANT), any());

        mockMvc.perform(post("/internal/events")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", TENANT)
                        .header("X-FL-Event-Topic", "fl.workbench.todo.resolved")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"evt_exp_approve_001",
                                 "eventType":"fl.workbench.todo.resolved","schemaVersion":1,
                                 "source":"integration-test","tenantId":"tnt_demo",
                                 "occurredAt":"2026-12-20T10:00:00Z",
                                 "payload":{"reportId":"%s","action":"APPROVED",
                                            "operator":"u_tadmin","comment":"同意"}}
                                """.formatted(reportId)))
                .andExpect(status().isOk());

        String payload = jdbc.queryForObject("""
                SELECT payload FROM outbox_event WHERE tenant_id = ?
                  AND topic = 'fl.expense.report.approved' ORDER BY created_at DESC LIMIT 1
                """, String.class, TENANT);
        Assertions.assertTrue(payload != null
                && payload.contains("pm_demo_001") && payload.contains("PRJ-2026-0001"));
    }

    @Test
    void rejectionReleasesBudget() throws Exception {
        String body = """
                {"amount":200,"currency":"CNY","category":"OFFICE","projectId":"pm_demo_001"}
                """;
        String response = mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", USER)
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String reportId = MAPPER.readTree(response).path("data").path("id").asText();
        mockMvc.perform(post("/internal/events")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", TENANT)
                        .header("X-FL-Event-Topic", "fl.workbench.todo.resolved")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"evt_exp_reject_001",
                                 "eventType":"fl.workbench.todo.resolved","schemaVersion":1,
                                 "source":"integration-test","tenantId":"tnt_demo",
                                 "occurredAt":"2026-12-20T10:00:00Z",
                                 "payload":{"reportId":"%s","action":"REJECTED",
                                            "operator":"u_tadmin","comment":"资料不全"}}
                                """.formatted(reportId)))
                .andExpect(status().isOk());
        assertEquals("RELEASED", jdbc.queryForObject("""
                SELECT budget_status FROM expense_report WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, reportId));
        verify(integrationClient).releaseBudget(eq(TENANT), eq(reportId), anyString());
    }

    private static void assertEquals(Object expected, Object actual) {
        Assertions.assertEquals(expected, actual);
    }
}
