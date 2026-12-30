package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.pay.event.PayTopics;

import static com.fenglin.cloud.pay.PayTestSupport.approve;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.expectError;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static com.fenglin.cloud.pay.PayTestSupport.submit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 事件幂等：工资审批与工资条发放每个业务节点只发布一次事件，重复操作被状态机拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayEventIdempotencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void approvalAndPayslipEventsArePublishedOnce() throws Exception {
        String batchId = createBatch(mockMvc, "2026-07").path("id").asText();
        calculate(mockMvc, batchId);
        submit(mockMvc, batchId);
        approve(mockMvc, batchId);
        assertEquals(1, countEvents(PayTopics.PAYROLL_APPROVED));

        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/approve"),
                "{\"decision\":\"APPROVE\"}", 409);
        assertEquals(1, countEvents(PayTopics.PAYROLL_APPROVED), "重复审批不得重复发布事件");

        String payload = jdbc.queryForObject(
                "SELECT payload FROM outbox_event WHERE topic = ?", String.class,
                PayTopics.PAYROLL_APPROVED);
        assertTrue(payload.contains(batchId), payload);
        assertTrue(payload.contains("PAY-202607-001"), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);

        JsonNode first = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertEquals(10, first.path("issuedCount").asInt());
        assertEquals(10, countEvents(PayTopics.PAYSLIP_ISSUED));

        JsonNode second = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertEquals(0, second.path("issuedCount").asInt());
        assertEquals(10, second.path("existingCount").asInt());
        assertEquals(10, countEvents(PayTopics.PAYSLIP_ISSUED), "重复发放不得重复发布事件");

        Integer duplicatePayslips = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pay_payslip WHERE tenant_id = ? AND batch_id = ?",
                Integer.class, "tnt_demo", batchId);
        assertEquals(10, duplicatePayslips);
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
