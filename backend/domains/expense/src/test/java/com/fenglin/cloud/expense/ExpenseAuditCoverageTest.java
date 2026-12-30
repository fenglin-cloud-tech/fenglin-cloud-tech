package com.fenglin.cloud.expense;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;

import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 费用域变更类操作审计：HCM 员工事件投影（入转调离）必须留痕，
 * 与既有报销审批审计使用同一 AuditClient/Outbox 链路。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.expense.hcm-base-url="
})
@AutoConfigureMockMvc
class ExpenseAuditCoverageTest {

    private static final String ONBOARDED = """
            {
              "eventId": "evt_hcm_audit_0001",
              "eventType": "fl.hcm.employee.onboarded.v1",
              "schemaVersion": 1,
              "source": "fl-biz-hcm",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-18T02:00:00Z",
              "payload": {
                "employeeId": "emp_audit_9001", "employeeNo": "EMP-AUDIT-9001",
                "name": "审计投影员工", "tenantId": "tnt_demo",
                "departmentId": "dept_demo_rd", "departmentName": "研发中心",
                "status": "ACTIVE", "iamUserId": "u_audit_9001"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void employeeProjectionSyncIsAudited() throws Exception {
        mockMvc.perform(post("/internal/events")
                        .header("X-FL-User", "event-relay")
                        .header("X-FL-User-Name", "事件中继")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Event-Topic", "fl.hcm.employee.onboarded.v1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ONBOARDED))
                .andExpect(status().isOk());

        Mockito.verify(auditClient).record(argThat((AuditEvent event) -> event != null
                && "EXPENSE_EMPLOYEE_PROJECTION_SYNC".equals(event.action())
                && "emp_audit_9001".equals(event.objectId())
                && event.detail() != null
                && event.detail().contains("fl.hcm.employee.onboarded.v1")));
    }
}
