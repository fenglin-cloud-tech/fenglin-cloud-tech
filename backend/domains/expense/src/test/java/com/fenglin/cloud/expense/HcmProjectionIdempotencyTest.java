package com.fenglin.cloud.expense;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 费用域消费 HCM 员工事件：入职/异动/离职投影、重复投递幂等、跨租户隔离。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_hcm_projection;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.expense.hcm-base-url="
})
@AutoConfigureMockMvc
class HcmProjectionIdempotencyTest {

    private static final String ONBOARDED = """
            {
              "eventId": "evt_hcm_onboard_0001",
              "eventType": "fl.hcm.employee.onboarded.v1",
              "schemaVersion": 1,
              "source": "fl-biz-hcm",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T02:00:00Z",
              "payload": {
                "employeeId": "emp_test_001", "employeeNo": "EMP-TEST-001", "name": "测试员工",
                "tenantId": "tnt_demo", "legalEntityId": "le_demo",
                "departmentId": "dept_demo_rd", "departmentName": "研发中心",
                "costCenter": "CC-RD-001", "positionId": "pos_demo_engineer",
                "managerId": "emp_demo_004", "managerName": "李雷",
                "hireDate": "2026-12-17", "status": "ACTIVE", "iamUserId": "u_testemp",
                "onboardedAt": "2026-12-17T02:00:00Z"
              }
            }
            """;

    private static final String CHANGED = """
            {
              "eventId": "evt_hcm_changed_0001",
              "eventType": "fl.hcm.employee.changed.v1",
              "schemaVersion": 1,
              "source": "fl-biz-hcm",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T03:00:00Z",
              "payload": {
                "employeeId": "emp_test_001", "employeeNo": "EMP-TEST-001", "name": "测试员工",
                "tenantId": "tnt_demo", "changeType": "TRANSFER",
                "departmentId": "dept_demo_fin", "departmentName": "财务部",
                "costCenter": "CC-FIN-001", "managerId": "emp_demo_008", "managerName": "周敏",
                "fromDepartmentId": "dept_demo_rd", "toDepartmentId": "dept_demo_fin",
                "fromPositionId": "pos_demo_engineer", "toPositionId": "pos_demo_finance",
                "fromManagerId": "emp_demo_004", "toManagerId": "emp_demo_008",
                "effectiveDate": "2027-01-01", "status": "ACTIVE", "iamUserId": "u_testemp",
                "changedAt": "2026-12-17T03:00:00Z"
              }
            }
            """;

    private static final String OFFBOARDED = """
            {
              "eventId": "evt_hcm_offboard_0001",
              "eventType": "fl.hcm.employee.offboarded.v1",
              "schemaVersion": 1,
              "source": "fl-biz-hcm",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T04:00:00Z",
              "payload": {
                "employeeId": "emp_test_001", "employeeNo": "EMP-TEST-001", "name": "测试员工",
                "tenantId": "tnt_demo", "departmentId": "dept_demo_fin",
                "departmentName": "财务部", "costCenter": "CC-FIN-001",
                "managerId": "emp_demo_008", "managerName": "周敏",
                "leaveDate": "2026-12-31", "reason": "个人原因",
                "iamUserId": "u_testemp", "offboardedAt": "2026-12-17T04:00:00Z"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetProjection() {
        jdbc.update("DELETE FROM expense_employee_projection");
        jdbc.update("DELETE FROM consumed_event WHERE consumer = 'expense-employee-projection'");
    }

    @Test
    void employeeEventsProjectAndAreIdempotent() throws Exception {
        postEvent(ONBOARDED, "fl.hcm.employee.onboarded.v1", "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        postEvent(ONBOARDED, "fl.hcm.employee.onboarded.v1", "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));

        assertEquals(1, projectionCount("tnt_demo", "emp_test_001"));
        assertEquals("研发中心", projectionValue("tnt_demo", "emp_test_001", "department_name"));
        assertEquals("CC-RD-001", projectionValue("tnt_demo", "emp_test_001", "cost_center"));
        assertEquals("李雷", projectionValue("tnt_demo", "emp_test_001", "manager_name"));

        postEvent(CHANGED, "fl.hcm.employee.changed.v1", "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        assertEquals("财务部", projectionValue("tnt_demo", "emp_test_001", "department_name"));
        assertEquals("CC-FIN-001", projectionValue("tnt_demo", "emp_test_001", "cost_center"));
        assertEquals("周敏", projectionValue("tnt_demo", "emp_test_001", "manager_name"));
        assertEquals(1, projectionCount("tnt_demo", "emp_test_001"));

        postEvent(OFFBOARDED, "fl.hcm.employee.offboarded.v1", "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        postEvent(OFFBOARDED, "fl.hcm.employee.offboarded.v1", "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));
        assertEquals("LEFT", projectionValue("tnt_demo", "emp_test_001", "status"));
        assertEquals(1, consumedEvents("evt_hcm_offboard_0001"));
    }

    @Test
    void sameEmployeeInAnotherTenantIsIsolated() throws Exception {
        postEvent(ONBOARDED, "fl.hcm.employee.onboarded.v1", "tnt_demo")
                .andExpect(status().isOk());
        String secondEvent = ONBOARDED
                .replace("evt_hcm_onboard_0001", "evt_hcm_onboard_0002")
                .replace("tnt_demo", "tnt_second")
                .replace("dept_demo_rd", "dept_second_prod")
                .replace("研发中心", "生产部")
                .replace("CC-RD-001", "CC-PROD-001");
        postEvent(secondEvent, "fl.hcm.employee.onboarded.v1", "tnt_second")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        assertEquals(1, projectionCount("tnt_second", "emp_test_001"));
        assertEquals("生产部", projectionValue("tnt_second", "emp_test_001", "department_name"));
        assertEquals("CC-RD-001",
                projectionValue("tnt_demo", "emp_test_001", "cost_center"));
    }

    @Test
    void tenantMismatchIsRejected() throws Exception {
        postEvent(ONBOARDED.replace("\"tenantId\": \"tnt_demo\"", "\"tenantId\": \"tnt_second\"")
                        .replace("\"tenantId\": \"tnt_demo\",", "\"tenantId\": \"tnt_second\","),
                "fl.hcm.employee.onboarded.v1", "tnt_demo")
                .andExpect(status().isBadRequest());
        assertEquals(0, projectionCount("tnt_demo", "emp_test_001"));
    }

    private ResultActions postEvent(String body, String topic,
                                                                        String tenantId)
            throws Exception {
        return mockMvc.perform(post("/internal/events")
                .header("X-FL-User", "event-relay")
                .header("X-FL-User-Name", "事件中继")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Event-Topic", topic)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private int projectionCount(String tenantId, String employeeId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM expense_employee_projection
                WHERE tenant_id = ? AND employee_id = ?
                """, Integer.class, tenantId, employeeId);
        return count == null ? 0 : count;
    }

    private String projectionValue(String tenantId, String employeeId, String column) {
        return jdbc.query("SELECT " + column + " FROM expense_employee_projection"
                        + " WHERE tenant_id = ? AND employee_id = ?",
                (rs, i) -> rs.getString(1), tenantId, employeeId).stream().findFirst().orElse(null);
    }

    private int consumedEvents(String eventId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM consumed_event WHERE event_id = ?", Integer.class, eventId);
        return count == null ? 0 : count;
    }
}
