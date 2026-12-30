package com.fenglin.cloud.workbench;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 工作台 × HCM/费用联动：待办展示申请人、部门、金额与审批人；非审批人不能处理；
 * HCM 离职事件生成工作台消息且重复投递幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_hcm_linkage;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchHcmLinkageTest {

    private static final String SUBMITTED = """
            {
              "eventId": "evt_wb_hcm_submit_0001",
              "eventType": "fl.expense.report.submitted",
              "schemaVersion": 1,
              "source": "fl-biz-expense",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T05:00:00Z",
              "payload": {
                "reportId": "exp_hcm_link_0001", "reportNo": "EXP202612970001",
                "tenantId": "tnt_demo", "applicant": "张三", "departmentName": "研发中心",
                "costCenter": "CC-RD-001", "amount": 1888.00, "currency": "CNY",
                "category": "TRAVEL", "status": "PENDING", "employeeId": "emp_demo_001",
                "managerId": "emp_demo_004", "managerName": "李雷",
                "approverId": "u_tadmin", "approverName": "租户管理员",
                "approverSource": "TENANT_ADMIN", "submittedAt": "2026-12-17T05:00:00Z"
              }
            }
            """;

    private static final String OFFBOARDED = """
            {
              "eventId": "evt_wb_hcm_offboard_0001",
              "eventType": "fl.hcm.employee.offboarded.v1",
              "schemaVersion": 1,
              "source": "fl-biz-hcm",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T06:00:00Z",
              "payload": {
                "employeeId": "emp_demo_001", "employeeNo": "EMP-2024-001", "name": "张三",
                "tenantId": "tnt_demo", "departmentId": "dept_demo_rd",
                "departmentName": "研发中心", "costCenter": "CC-RD-001",
                "managerId": "emp_demo_004", "managerName": "李雷",
                "leaveDate": "2026-12-31", "reason": "个人原因",
                "iamUserId": "u_zhangsan", "offboardedAt": "2026-12-17T06:00:00Z"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void todoShowsApplicantDepartmentAmountAndApprover() throws Exception {
        postEvent(SUBMITTED, "fl.expense.report.submitted").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        mockMvc.perform(get("/api/workbench/todos/td_exp_exp_hcm_link_0001")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-User-Name", "租户管理员")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "TENANT_ADMIN")
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicant").value("张三"))
                .andExpect(jsonPath("$.data.department").value("研发中心"))
                .andExpect(jsonPath("$.data.amount").value(1888.0))
                .andExpect(jsonPath("$.data.approver.id").value("u_tadmin"))
                .andExpect(jsonPath("$.data.approver.name").value("租户管理员"))
                .andExpect(jsonPath("$.data.approver.source").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.data.detail.fields[3].label").value("部门"))
                .andExpect(jsonPath("$.data.detail.fields[3].value").value("研发中心"))
                .andExpect(jsonPath("$.data.detail.fields[5].label").value("审批人"))
                .andExpect(jsonPath("$.data.detail.fields[5].value").value("租户管理员"));
    }

    @Test
    void onlyRoutedApproverCanApprove() throws Exception {
        postEvent(SUBMITTED, "fl.expense.report.submitted").andExpect(status().isOk());

        mockMvc.perform(post("/api/workbench/todos/td_exp_exp_hcm_link_0001/approve")
                        .header("X-FL-User", "u_other")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "EMPLOYEE")
                        .header("X-FL-Perms", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"越权审批\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(post("/api/workbench/todos/td_exp_exp_hcm_link_0001/approve")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-User-Name", "租户管理员")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Roles", "TENANT_ADMIN")
                        .header("X-FL-Perms", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意报销\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void offboardedEventCreatesWorkbenchMessageIdempotently() throws Exception {
        postEvent(OFFBOARDED, "fl.hcm.employee.offboarded.v1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        postEvent(OFFBOARDED, "fl.hcm.employee.offboarded.v1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));

        mockMvc.perform(get("/api/workbench/messages?keyword=离职")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].body").value(
                        Matchers.containsString("研发中心")))
                .andExpect(jsonPath("$.data.items[0].body").value(
                        Matchers.containsString("费用报销等业务已停止受理")));
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM wb_message WHERE id LIKE 'msg_hcm_offboard_%'
                """, Integer.class);
        Assertions.assertEquals(1, count);
    }

    private ResultActions postEvent(String body, String topic)
            throws Exception {
        return mockMvc.perform(post("/internal/events")
                .header("X-FL-User", "event-relay")
                .header("X-FL-User-Name", "事件中继")
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Event-Topic", topic)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
