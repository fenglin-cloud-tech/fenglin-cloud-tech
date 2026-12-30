package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 行政服务事件幂等：用车/费用审批与用品出库只在状态真正跃迁时写入 Outbox，
 * 重复请求被状态机拦截，不重复产生事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_admin_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacAdminEventIdempotencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void vehicleApprovalEventEmittedOnce() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/vehicle-requests"), """
                {"purpose":"幂等用车审批","destination":"客户现场","passengerCount":2,
                 "startTime":"2026-12-25T09:00:00","endTime":"2026-12-25T10:00:00"}
                """);
        String requestId = created.path("id").asText();
        assertEquals(0, countForRequest(requestId), "创建阶段不发审批事件");

        read(mockMvc, post("/api/oac/admin/vehicle-requests/" + requestId + "/approve"), null);
        assertEquals(1, countForRequest(requestId));

        expectError(mockMvc,
                post("/api/oac/admin/vehicle-requests/" + requestId + "/approve"), null, 409);
        assertEquals(1, countForRequest(requestId), "重复审批不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?"
                + " AND payload LIKE ?", String.class, OacTopics.ADMIN_REQUEST_APPROVED,
                "%" + requestId + "%");
        assertTrue(payload.contains("\"requestType\":\"VEHICLE\""), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
    }

    @Test
    @Order(2)
    void supplyIssueEventEmittedOnce() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/supply-requests"), """
                {"departmentId":"dept_demo_rd","purpose":"幂等出库",
                 "lines":[{"itemId":"sup_demo_001","quantity":1}]}
                """);
        String requestId = created.path("id").asText();
        read(mockMvc, post("/api/oac/admin/supply-requests/" + requestId + "/approve"), null);
        assertEquals(0, countTopic(OacTopics.ADMIN_SUPPLY_ISSUED), "审批阶段不发跨域出库事件");

        JsonNode issued = read(mockMvc,
                post("/api/oac/admin/supply-requests/" + requestId + "/issue"), null);
        String issueId = issued.path("issue").path("id").asText();
        assertEquals(1, countTopic(OacTopics.ADMIN_SUPPLY_ISSUED));

        expectError(mockMvc,
                post("/api/oac/admin/supply-requests/" + requestId + "/issue"), null, 409);
        assertEquals(1, countTopic(OacTopics.ADMIN_SUPPLY_ISSUED), "重复出库不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.ADMIN_SUPPLY_ISSUED);
        assertTrue(payload.contains(issueId), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
        assertTrue(payload.contains("\"totalQuantity\":1"), payload);
    }

    @Test
    @Order(3)
    void expenseApprovalEventEmittedOnce() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/expenses"), """
                {"category":"OFFICE","title":"幂等费用审批","amount":120.00,
                 "occurredOn":"2026-12-18"}
                """);
        String expenseId = created.path("id").asText();
        read(mockMvc, post("/api/oac/admin/expenses/" + expenseId + "/submit"), null);
        assertEquals(0, countForRequest(expenseId), "提交阶段不发审批事件");

        read(mockMvc, post("/api/oac/admin/expenses/" + expenseId + "/approve"), null);
        assertEquals(1, countForRequest(expenseId));
        expectError(mockMvc, post("/api/oac/admin/expenses/" + expenseId + "/approve"), null,
                409);
        assertEquals(1, countForRequest(expenseId), "重复审批不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?"
                + " AND payload LIKE ?", String.class, OacTopics.ADMIN_REQUEST_APPROVED,
                "%" + expenseId + "%");
        assertTrue(payload.contains("\"requestType\":\"EXPENSE\""), payload);
        assertTrue(payload.contains("\"amount\":120.00"), payload);
    }

    private int countTopic(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private int countForRequest(String requestId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                        + " WHERE topic = ? AND payload LIKE ?", Integer.class,
                OacTopics.ADMIN_REQUEST_APPROVED, "%" + requestId + "%");
        return value == null ? 0 : value;
    }
}
