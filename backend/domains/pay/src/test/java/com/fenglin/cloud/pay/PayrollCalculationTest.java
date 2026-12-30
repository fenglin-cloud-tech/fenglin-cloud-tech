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

/**
 * 月度算薪：拉取在职员工薪资档案，计算应发、社保、公积金、应纳税所得额、个税与实发。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_calc;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayrollCalculationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void calculatesGrossInsuranceTaxAndNetForActiveProfiles() throws Exception {
        JsonNode meta = read(mockMvc, get("/api/pay/meta/options"), null);
        assertEquals(2, meta.path("salaryItemTypes").size());
        assertEquals(6, meta.path("deductionTypes").size());
        assertEquals("SHANGHAI", meta.path("defaultCity").asText());

        assertEquals(6, read(mockMvc, get("/api/pay/salary-items"), null).size());
        assertEquals(2, read(mockMvc, get("/api/pay/social-configs"), null).size());
        assertEquals(10, read(mockMvc, get("/api/pay/profiles"), null).path("total").asInt());

        JsonNode batch = createBatch(mockMvc, "2026-10");
        assertEquals("DRAFT", batch.path("status").asText());
        String batchId = batch.path("id").asText();

        JsonNode calculated = calculate(mockMvc, batchId);
        assertEquals(10, calculated.path("employeeCount").asInt());
        assertEquals("DRAFT", calculated.path("status").asText());
        assertAmount("296800.00", calculated.path("grossTotal"));
        assertAmount("26556.71", calculated.path("socialEmployeeTotal"));
        assertAmount("68794.51", calculated.path("socialEmployerTotal"));
        assertAmount("17704.47", calculated.path("fundEmployeeTotal"));
        assertAmount("17704.47", calculated.path("fundEmployerTotal"));
        assertAmount("6211.88", calculated.path("taxTotal"));
        assertAmount("246326.94", calculated.path("netTotal"));
        assertEquals(false, calculated.path("attendanceClosed").asBoolean());

        JsonNode items = read(mockMvc, get("/api/pay/payroll/batches/" + batchId + "/items"), null);
        assertEquals(10, items.size());
        JsonNode zhang = itemOf(items, "emp_demo_001");
        assertAmount("28000.00", zhang.path("baseSalary"));
        assertAmount("2000.00", zhang.path("allowanceAmount"));
        assertAmount("3000.00", zhang.path("bonusAmount"));
        assertAmount("33000.00", zhang.path("grossAmount"));
        assertAmount("2940.00", zhang.path("socialEmployee"));
        assertAmount("7616.00", zhang.path("socialEmployer"));
        assertAmount("1960.00", zhang.path("fundEmployee"));
        assertAmount("1960.00", zhang.path("fundEmployer"));
        assertAmount("2000.00", zhang.path("specialDeduction"));
        assertAmount("21100.00", zhang.path("taxableIncome"));
        assertAmount("633.00", zhang.path("taxAmount"));
        assertAmount("27467.00", zhang.path("netAmount"));
        assertAmount("33000.00", zhang.path("cumulativeIncome"));
        assertAmount("633.00", zhang.path("cumulativeTax"));

        // 高薪员工社保基数按城市上限封顶
        JsonNode li = itemOf(items, "emp_demo_004");
        assertAmount("3876.71", li.path("socialEmployee"));
        assertAmount("10042.51", li.path("socialEmployer"));
        assertAmount("54000.00", li.path("grossAmount"));

        JsonNode taxRecords = read(mockMvc,
                get("/api/pay/tax-details?period=2026-10"), null);
        assertEquals(10, taxRecords.size());
    }
}
