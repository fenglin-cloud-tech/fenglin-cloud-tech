package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static com.fenglin.cloud.workbench.WorkbenchTestSupport.internalEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件消费幂等：同一报销提交事件重复投递只生成一条待办、一条消息与一条动态；
 * 审批结果事件重复投递只解析一次；事件租户与请求租户不一致直接拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_event_idempotency;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchEventIdempotencyTest {

    private static final String SUBMITTED_TOPIC = "fl.expense.report.submitted";
    private static final String RESOLVED_TOPIC = "fl.expense.report.approved";

    private static final String SUBMITTED_EVENT = """
            {
              "eventId": "evt_test_submit_0001",
              "eventType": "fl.expense.report.submitted",
              "schemaVersion": 1,
              "source": "fl-biz-expense",
              "tenantId": "tnt_demo",
              "actorId": "u_zhangsan",
              "actorName": "张三",
              "clientId": "fl-work",
              "requestId": "req-test-1",
              "occurredAt": "2026-12-17T02:00:00Z",
              "payload": {
                "reportId": "exp_test_0001",
                "reportNo": "EXP202612990001",
                "tenantId": "tnt_demo",
                "applicant": "张三",
                "amount": 1800.00,
                "currency": "CNY",
                "category": "TRAVEL",
                "status": "PENDING",
                "submittedAt": "2026-12-17T02:00:00Z"
              }
            }
            """;

    private static final String RESOLVED_EVENT = """
            {
              "eventId": "evt_test_resolved_0001",
              "eventType": "fl.expense.report.approved",
              "schemaVersion": 1,
              "source": "fl-biz-workbench",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T03:00:00Z",
              "payload": {
                "todoId": "td_exp_exp_demo_001",
                "reportId": "exp_demo_001",
                "reportNo": "EXP202612010001",
                "tenantId": "tnt_demo",
                "action": "APPROVED",
                "operator": "王经理",
                "comment": "同意报销",
                "resolvedAt": "2026-12-17T03:00:00Z"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void duplicateSubmittedEventCreatesSingleProjection() throws Exception {
        postEvent(SUBMITTED_EVENT, SUBMITTED_TOPIC, "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true))
                .andExpect(jsonPath("$.data.duplicated").value(false));

        postEvent(SUBMITTED_EVENT, SUBMITTED_TOPIC, "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(false))
                .andExpect(jsonPath("$.data.duplicated").value(true));

        mockMvc.perform(as(get("/api/workbench/todos/td_exp_exp_test_0001"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("EXPENSE_APPROVAL"))
                .andExpect(jsonPath("$.data.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.data.detail.fields[0].value").value("EXP202612990001"));

        assertEquals(1, count("wb_todo", "business_id", "exp_test_0001"));
        assertEquals(1, count("wb_message", "id", "msg_exp_submitted_exp_test_0001"));
        assertEquals(1, count("wb_activity", "id", "act_exp_submitted_exp_test_0001"));
        assertEquals(1, consumedEvents("evt_test_submit_0001"));
    }

    @Test
    void duplicateResolvedEventResolvesProjectionOnce() throws Exception {
        postEvent(RESOLVED_EVENT, RESOLVED_TOPIC, "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));
        postEvent(RESOLVED_EVENT, RESOLVED_TOPIC, "tnt_demo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));

        mockMvc.perform(as(get("/api/workbench/todos/td_exp_exp_demo_001"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.resolution.operator").value("王经理"));
        assertEquals(1, consumedEvents("evt_test_resolved_0001"));
    }

    @Test
    void eventTenantMustMatchRequestTenant() throws Exception {
        postEvent(SUBMITTED_EVENT, SUBMITTED_TOPIC, "tnt_second")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }

    private ResultActions postEvent(String body, String topic,
                                                                        String tenantId)
            throws Exception {
        return mockMvc.perform(internalEvent(post("/internal/events"), tenantId, topic)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private int count(String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE " + column + " = ?", Integer.class, value);
        return count == null ? 0 : count;
    }

    private int consumedEvents(String eventId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM consumed_event WHERE event_id = ?", Integer.class, eventId);
        return count == null ? 0 : count;
    }
}
