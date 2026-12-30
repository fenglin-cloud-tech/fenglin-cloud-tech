package com.fenglin.cloud.expense;

import java.util.Optional;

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
import org.springframework.test.web.servlet.ResultActions;

import com.fenglin.cloud.expense.service.TenantApproverClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 金额阈值可配置：默认不启用（见 ExpenseHcmSubmissionTest），启用后达到阈值升级到回退审批人。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_hcm_threshold;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.expense.hcm-base-url=",
        "fl.expense.approval.amount-threshold=5000"
})
@AutoConfigureMockMvc
class ExpenseApprovalThresholdTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private TenantApproverClient approverClient;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM expense_employee_projection");
        insertProjection("emp_demo_001", "张三", "u_zhangsan", "emp_demo_004", "李雷", "ACTIVE");
        insertProjection("emp_demo_004", "李雷", "u_lilei", null, null, "ACTIVE");
        when(approverClient.findFallback(anyString(), any()))
                .thenReturn(Optional.of(new TenantApproverClient.Approver(
                        "u_tadmin", "租户管理员", "TENANT_ADMIN")));
    }

    @Test
    void amountBelowThresholdKeepsManager() throws Exception {
        submit("100").andExpect(status().isOk());
        String approver = latestApprover();
        Assertions.assertEquals("u_lilei", approver);
    }

    @Test
    void amountAtOrAboveThresholdEscalatesToFallbackApprover() throws Exception {
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalThresholdEnabled").value(true))
                .andExpect(jsonPath("$.data.approvalThreshold").value(5000));

        submit("6000").andExpect(status().isOk());
        Assertions.assertEquals("u_tadmin", latestApprover());
    }

    private ResultActions submit(String amount) throws Exception {
        return mockMvc.perform(post("/api/expense/reports")
                .header("X-FL-User", "u_zhangsan")
                .header("X-FL-User-Name", "张三")
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Perms", "expense.report.submit")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + ",\"currency\":\"CNY\",\"category\":\"TRAVEL\"}"));
    }

    private String latestApprover() {
        return jdbc.queryForObject("""
                SELECT approver_id FROM expense_report WHERE tenant_id = 'tnt_demo'
                ORDER BY submitted_at DESC, id DESC LIMIT 1
                """, String.class);
    }

    private void insertProjection(String employeeId, String name, String iamUserId,
                                  String managerId, String managerName, String status) {
        jdbc.update("""
                        INSERT INTO expense_employee_projection (tenant_id, employee_id, employee_no,
                            name, iam_user_id, department_id, department_name, cost_center,
                            manager_id, manager_name, status, updated_at)
                        VALUES ('tnt_demo', ?, ?, ?, ?, 'dept_demo_rd', '研发中心', 'CC-RD-001',
                            ?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                employeeId, "NO-" + employeeId, name, iamUserId, managerId, managerName, status);
    }
}
