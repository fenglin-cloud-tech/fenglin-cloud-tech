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
import static com.fenglin.cloud.pay.PayTestSupport.assertAmount;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.expectError;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static com.fenglin.cloud.pay.PayTestSupport.slipOf;
import static com.fenglin.cloud.pay.PayTestSupport.submit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 工资条与银行代发：审批通过后逐人发放、重复发放幂等、银行 CSV 可下载。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_payslip;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayPayslipBankFileTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void issuesPayslipsIdempotentlyAndBuildsBankCsv() throws Exception {
        String batchId = createBatch(mockMvc, "2026-08").path("id").asText();
        expectError(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/payslips"), null, 409);

        calculate(mockMvc, batchId);
        submit(mockMvc, batchId);
        approve(mockMvc, batchId);

        JsonNode issued = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertEquals(10, issued.path("issuedCount").asInt());
        assertEquals(0, issued.path("existingCount").asInt());
        assertEquals(10, issued.path("payslips").size());

        JsonNode reissued = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertEquals(0, reissued.path("issuedCount").asInt());
        assertEquals(10, reissued.path("existingCount").asInt());

        JsonNode page = read(mockMvc, get("/api/pay/payslips?period=2026-08"), null);
        assertEquals(10, page.path("total").asInt());
        JsonNode payslip = slipOf(page.path("items"), "emp_demo_001");
        assertAmount("33000.00", payslip.path("grossAmount"));
        assertAmount("633.00", payslip.path("taxAmount"));
        assertAmount("27467.00", payslip.path("netAmount"));
        assertEquals("ISSUED", payslip.path("status").asText());

        JsonNode detail = read(mockMvc,
                get("/api/pay/payslips/" + payslip.path("id").asText()), null);
        assertAmount("28000.00", detail.path("baseSalary"));
        assertAmount("2940.00", detail.path("socialInsurance"));
        assertAmount("1960.00", detail.path("housingFund"));

        JsonNode bankFile = read(mockMvc,
                get("/api/pay/payroll/batches/" + batchId + "/bank-file"), null);
        assertEquals(10, bankFile.path("recordCount").asInt());
        assertEquals("GENERATED", bankFile.path("status").asText());
        assertAmount("246314.94", bankFile.path("totalAmount"));
        String content = bankFile.path("content").asText();
        assertTrue(content.startsWith("工号,姓名,开户银行,银行账号,实发金额,摘要"), content);
        assertTrue(content.contains("EMP-2024-001,张三,招商银行"), content);
        assertTrue(content.contains("27467.00"), content);
        assertEquals(10, content.split("\n").length - 1, "一行表头 + 十行明细");

        // 银行文件按批次幂等
        JsonNode again = read(mockMvc,
                get("/api/pay/payroll/batches/" + batchId + "/bank-file"), null);
        assertEquals(bankFile.path("id").asText(), again.path("id").asText());

        Integer payslipEvents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class,
                PayTopics.PAYSLIP_ISSUED);
        assertEquals(10, payslipEvents);
    }
}
