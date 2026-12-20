package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pay.PayTestSupport.assertAmount;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.itemOf;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 个税累计预扣：跨月累计收入、累计减除费用（5000 × 已算薪月数）与已预扣税额抵扣。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_tax;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayTaxCumulativeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void accumulatesIncomeDeductionAndWithheldTaxAcrossMonths() throws Exception {
        String january = createBatch(mockMvc, "2030-01").path("id").asText();
        calculate(mockMvc, january);
        JsonNode januaryItems = read(mockMvc,
                get("/api/pay/payroll/batches/" + january + "/items"), null);
        JsonNode januaryZhang = itemOf(januaryItems, "emp_demo_001");
        assertAmount("21100.00", januaryZhang.path("taxableIncome"));
        assertAmount("633.00", januaryZhang.path("taxAmount"));
        assertAmount("27467.00", januaryZhang.path("netAmount"));

        String february = createBatch(mockMvc, "2030-02").path("id").asText();
        calculate(mockMvc, february);
        JsonNode februaryItems = read(mockMvc,
                get("/api/pay/payroll/batches/" + february + "/items"), null);
        JsonNode februaryZhang = itemOf(februaryItems, "emp_demo_001");
        assertAmount("66000.00", februaryZhang.path("cumulativeIncome"));
        assertAmount("21100.00", februaryZhang.path("taxableIncome"));
        assertAmount("1067.00", februaryZhang.path("taxAmount"));
        assertAmount("1700.00", februaryZhang.path("cumulativeTax"));
        assertAmount("27033.00", februaryZhang.path("netAmount"));

        JsonNode taxDetail = read(mockMvc, get(
                "/api/pay/tax-details?period=2030-02&employeeId=emp_demo_001"), null);
        assertEquals(1, taxDetail.size());
        JsonNode record = taxDetail.get(0);
        assertAmount("42200.00", record.path("cumulativeTaxable"));
        assertAmount("10000.00", record.path("basicDeduction"));
        assertAmount("0.10", record.path("taxRate"));
        assertAmount("2520.00", record.path("quickDeduction"));
        assertAmount("1700.00", record.path("cumulativeTax"));
        assertAmount("1067.00", record.path("periodTax"));

        // 同期间重复算薪：覆盖旧明细，不重复累计
        JsonNode recalculated = read(mockMvc, post("/api/pay/payroll/batches/" + february
                + "/calculate"), null);
        assertEquals(10, recalculated.path("employeeCount").asInt());
        JsonNode recalculatedItems = read(mockMvc,
                get("/api/pay/payroll/batches/" + february + "/items"), null);
        assertAmount("1067.00", itemOf(recalculatedItems, "emp_demo_001").path("taxAmount"));
    }
}
