package com.fenglin.cloud.expense;

import java.util.Optional;

import org.hamcrest.Matchers;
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
 * 组织人事 × 费用报销主链：新建报销自动带出组织与审批人、组织字段不可手工修改、
 * 员工不存在/离职阻断、直属上级优先与回退审批人、跨租户隔离。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_hcm_submit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.expense.hcm-base-url="
})
@AutoConfigureMockMvc
class ExpenseHcmSubmissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private TenantApproverClient approverClient;

    @BeforeEach
    void resetProjection() {
        jdbc.update("DELETE FROM expense_employee_projection");
        insertProjection("tnt_demo", "emp_demo_001", "EMP-2024-001", "张三", "u_zhangsan",
                "dept_demo_rd", "研发中心", "CC-RD-001", "emp_demo_004", "李雷", "ACTIVE");
        insertProjection("tnt_demo", "emp_demo_004", "EMP-2021-001", "李雷", null,
                "dept_demo_rd", "研发中心", "CC-RD-001", null, null, "ACTIVE");
        when(approverClient.findFallback(anyString(), any()))
                .thenReturn(Optional.of(new TenantApproverClient.Approver(
                        "u_tadmin", "租户管理员", "TENANT_ADMIN")));
    }

    @Test
    void employeeViewAutoFillsOrganizationAndFallbackApprover() throws Exception {
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("张三"))
                .andExpect(jsonPath("$.data.departmentName").value("研发中心"))
                .andExpect(jsonPath("$.data.costCenter").value("CC-RD-001"))
                .andExpect(jsonPath("$.data.managerName").value("李雷"))
                .andExpect(jsonPath("$.data.approverId").value("u_tadmin"))
                .andExpect(jsonPath("$.data.approverName").value("租户管理员"))
                .andExpect(jsonPath("$.data.approverSource").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.data.canSubmit").value(true));
    }

    @Test
    void submitStoresOrgSnapshotAndRejectsManualOrganizationFields() throws Exception {
        mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 88.8, "currency": "CNY", "category": "MEAL",
                                 "departmentId": "dept_demo_fin"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"));

        mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 88.8, "currency": "CNY", "category": "MEAL"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicant").value("张三"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        String reportId = jdbc.queryForObject("""
                SELECT id FROM expense_report WHERE tenant_id = 'tnt_demo'
                ORDER BY submitted_at DESC LIMIT 1
                """, String.class);
        String department = jdbc.queryForObject(
                "SELECT department_name FROM expense_report WHERE id = ?", String.class, reportId);
        String costCenter = jdbc.queryForObject(
                "SELECT cost_center FROM expense_report WHERE id = ?", String.class, reportId);
        String approver = jdbc.queryForObject(
                "SELECT approver_id FROM expense_report WHERE id = ?", String.class, reportId);
        Assertions.assertEquals("研发中心", department);
        Assertions.assertEquals("CC-RD-001", costCenter);
        Assertions.assertEquals("u_tadmin", approver);
    }

    @Test
    void missingOrLeftEmployeeIsBlocked() throws Exception {
        jdbc.update("DELETE FROM expense_employee_projection WHERE employee_id = 'emp_demo_001'");
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canSubmit").value(false))
                .andExpect(jsonPath("$.data.blockedReason").isNotEmpty());
        submit().andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"));

        insertProjection("tnt_demo", "emp_demo_001", "EMP-2024-001", "张三", "u_zhangsan",
                "dept_demo_rd", "研发中心", "CC-RD-001", "emp_demo_004", "李雷", "LEFT");
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canSubmit").value(false))
                .andExpect(jsonPath("$.data.blockedReason").value(
                        Matchers.containsString("离职")));
        submit().andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));
    }

    @Test
    void actionableManagerBecomesFirstApprover() throws Exception {
        jdbc.update("""
                UPDATE expense_employee_projection SET iam_user_id = 'u_lilei'
                WHERE tenant_id = 'tnt_demo' AND employee_id = 'emp_demo_004'
                """);
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approverId").value("u_lilei"))
                .andExpect(jsonPath("$.data.approverName").value("李雷"))
                .andExpect(jsonPath("$.data.approverSource").value("MANAGER"));

        submit().andExpect(status().isOk());
        String approver = jdbc.queryForObject("""
                SELECT approver_id FROM expense_report WHERE tenant_id = 'tnt_demo'
                ORDER BY submitted_at DESC LIMIT 1
                """, String.class);
        Assertions.assertEquals("u_lilei", approver);
    }

    @Test
    void crossTenantProjectionIsIsolated() throws Exception {
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-Tenant", "tnt_second")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canSubmit").value(false));
        mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-Tenant", "tnt_second")
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10, "currency": "CNY", "category": "MEAL"}
                                """))
                .andExpect(status().isUnprocessableEntity());

        insertProjection("tnt_second", "emp_second_001", "MFG-2023-001", "李四", "u_lisi",
                "dept_second_hq", "制造基地", "CC-MFG-001", null, null, "ACTIVE");
        mockMvc.perform(get("/api/expense/employee/me")
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-Tenant", "tnt_second")
                        .header("X-FL-Perms", "expense.report.submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("李四"))
                .andExpect(jsonPath("$.data.departmentName").value("制造基地"))
                .andExpect(jsonPath("$.data.approverId").value("u_tadmin"));
    }

    private ResultActions submit() throws Exception {
        return mockMvc.perform(post("/api/expense/reports")
                .header("X-FL-User", "u_zhangsan")
                .header("X-FL-User-Name", "张三")
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Perms", "expense.report.submit")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"amount": 66.6, "currency": "CNY", "category": "TRAVEL"}
                        """));
    }

    private void insertProjection(String tenantId, String employeeId, String employeeNo,
                                  String name, String iamUserId, String departmentId,
                                  String departmentName, String costCenter, String managerId,
                                  String managerName, String status) {
        jdbc.update("""
                        INSERT INTO expense_employee_projection (tenant_id, employee_id, employee_no,
                            name, iam_user_id, department_id, department_name, cost_center,
                            manager_id, manager_name, status, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                tenantId, employeeId, employeeNo, name, iamUserId, departmentId,
                departmentName, costCenter, managerId, managerName, status);
    }
}
