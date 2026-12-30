package com.fenglin.cloud.expense;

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
 * 费用域消费工作台审批结果事件：更新报销单状态、写审批审计与领域事件，重复投递幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expense_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ExpenseEventConsumptionTest {

    private static final String RESOLVED_EVENT = """
            {
              "eventId": "evt_expense_resolve_0001",
              "eventType": "fl.workbench.todo.resolved",
              "schemaVersion": 1,
              "source": "fl-biz-workbench",
              "tenantId": "tnt_demo",
              "occurredAt": "2026-12-17T04:00:00Z",
              "payload": {
                "todoId": "td_exp_exp_demo_001",
                "reportId": "exp_demo_001",
                "reportNo": "EXP202612010001",
                "tenantId": "tnt_demo",
                "action": "APPROVED",
                "operator": "王经理",
                "comment": "同意报销",
                "resolvedAt": "2026-12-17T04:00:00Z"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void resolutionEventUpdatesReportStatusAndIsIdempotent() throws Exception {
        postEvent().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        assertEquals("APPROVED", reportStatus("exp_demo_001"));
        assertEquals(1, outboxCount("fl.expense.report.approved"));

        postEvent().andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));

        assertEquals("APPROVED", reportStatus("exp_demo_001"));
        assertEquals(1, outboxCount("fl.expense.report.approved"));
        Integer consumed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM consumed_event WHERE event_id = ?", Integer.class,
                "evt_expense_resolve_0001");
        assertEquals(1, consumed);
    }

    private ResultActions postEvent() throws Exception {
        return mockMvc.perform(post("/internal/events")
                .header("X-FL-User", "event-relay")
                .header("X-FL-User-Name", "事件中继")
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Event-Topic", "fl.workbench.todo.resolved")
                .contentType(MediaType.APPLICATION_JSON)
                .content(RESOLVED_EVENT));
    }

    private String reportStatus(String reportId) {
        return jdbc.queryForObject("SELECT status FROM expense_report WHERE id = ?",
                String.class, reportId);
    }

    private int outboxCount(String topic) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class, topic);
        return count == null ? 0 : count;
    }
}
