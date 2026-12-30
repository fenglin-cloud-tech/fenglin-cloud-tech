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
import static com.fenglin.cloud.pay.PayTestSupport.batchDetail;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.expectError;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static com.fenglin.cloud.pay.PayTestSupport.submit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 审批与锁定：草稿 → 待审批 → 审批通过 → 已锁定，非法流转全部拒绝并留下审批痕迹。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_lock;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayrollApprovalLockTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void enforcesApprovalStateMachineAndLocksPayroll() throws Exception {
        String batchId = createBatch(mockMvc, "2026-09").path("id").asText();

        // 未算薪直接提交被拒绝
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/submit"), "{}", 422);
        // 草稿不能审批
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/approve"),
                "{\"decision\":\"APPROVE\"}", 409);

        calculate(mockMvc, batchId);
        JsonNode submitted = submit(mockMvc, batchId);
        assertEquals("PENDING_APPROVAL", submitted.path("status").asText());

        // 待审批状态下不允许重新算薪
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/calculate"), null, 409);

        JsonNode approved = approve(mockMvc, batchId);
        assertEquals("APPROVED", approved.path("status").asText());
        assertEquals("薪酬测试用户", approved.path("approvedBy").asText());

        JsonNode locked = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/lock"), "{\"comment\":\"锁定工资表\"}");
        assertEquals("LOCKED", locked.path("status").asText());

        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/submit"), "{}", 409);
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/approve"),
                "{\"decision\":\"APPROVE\"}", 409);
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/calculate"), null, 409);

        JsonNode detail = batchDetail(mockMvc, batchId);
        JsonNode approvals = detail.path("approvals");
        assertEquals(3, approvals.size(), "提交 + 审批 + 锁定");
        assertEquals("SUBMIT", approvals.get(0).path("action").asText());
        assertEquals("APPROVE", approvals.get(1).path("action").asText());
        assertEquals("LOCK", approvals.get(2).path("action").asText());

        Integer events = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class,
                PayTopics.PAYROLL_APPROVED);
        assertEquals(1, events);
        String payload = jdbc.queryForObject(
                "SELECT payload FROM outbox_event WHERE topic = ?", String.class,
                PayTopics.PAYROLL_APPROVED);
        assertTrue(payload.contains(batchId), payload);
        assertTrue(payload.contains("netTotal"), payload);
    }
}
