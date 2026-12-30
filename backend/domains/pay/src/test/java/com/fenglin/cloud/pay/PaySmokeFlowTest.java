package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pay.PayTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.pay.PayTestSupport.approve;
import static com.fenglin.cloud.pay.PayTestSupport.as;
import static com.fenglin.cloud.pay.PayTestSupport.assertAmount;
import static com.fenglin.cloud.pay.PayTestSupport.batchDetail;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static com.fenglin.cloud.pay.PayTestSupport.submit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 薪酬冒烟链路：种子批次重新算薪 → 提交 → 审批 → 工资条 → 银行文件 → 锁定，并校验权限边界。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PaySmokeFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void payrollSmokeFromCalculationToPayslips() throws Exception {
        // 无薪酬权限的员工不可查看工资表
        mockMvc.perform(as(get("/api/pay/payroll/batches"), "tnt_demo", "u_emp", "EMPLOYEE", ""))
                .andExpect(status().isForbidden());

        JsonNode batches = read(mockMvc, get("/api/pay/payroll/batches"), null);
        assertEquals(1, batches.path("total").asInt());
        JsonNode seeded = batches.path("items").get(0);
        assertEquals("2026-12", seeded.path("periodNo").asText());
        assertEquals("DRAFT", seeded.path("status").asText());
        String batchId = seeded.path("id").asText();

        JsonNode calculated = calculate(mockMvc, batchId);
        assertEquals(10, calculated.path("employeeCount").asInt());
        assertAmount("296800.00", calculated.path("grossTotal"));
        assertAmount("246326.94", calculated.path("netTotal"));

        JsonNode submitted = submit(mockMvc, batchId);
        assertEquals("PENDING_APPROVAL", submitted.path("status").asText());

        assertEquals(10, read(mockMvc, get("/api/pay/tax-details?period=2026-12"), null).size());

        JsonNode approved = approve(mockMvc, batchId);
        assertEquals("APPROVED", approved.path("status").asText());

        JsonNode issued = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertEquals(10, issued.path("issuedCount").asInt());

        JsonNode bankFile = read(mockMvc,
                get("/api/pay/payroll/batches/" + batchId + "/bank-file"), null);
        assertEquals(10, bankFile.path("recordCount").asInt());
        assertAmount("246326.94", bankFile.path("totalAmount"));

        JsonNode locked = read(mockMvc,
                post("/api/pay/payroll/batches/" + batchId + "/lock"), "{\"comment\":\"工资表锁定\"}");
        assertEquals("LOCKED", locked.path("status").asText());

        JsonNode detail = batchDetail(mockMvc, batchId);
        assertEquals(10, detail.path("items").size());
        assertEquals(3, detail.path("approvals").size());
        assertEquals(10, detail.path("taxRecords").size());

        // 其他租户看不到该批次
        JsonNode other = read(mockMvc, "tnt_second", "u_pay_second", "TENANT_ADMIN",
                ALL_PERMISSIONS, get("/api/pay/payroll/batches"), null);
        assertEquals(0, other.path("total").asInt());
    }
}
