package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pay.PayTestSupport.as;
import static com.fenglin.cloud.pay.PayTestSupport.assertAmount;
import static com.fenglin.cloud.pay.PayTestSupport.itemOf;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：租户只能看到自己的薪资档案、算薪批次与工资条，跨租户读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void keepsTenantDataIsolated() throws Exception {
        JsonNode demoBatches = read(mockMvc, get("/api/pay/payroll/batches"), null);
        assertEquals(1, demoBatches.path("total").asInt());
        assertEquals("pbt_demo_202612", demoBatches.path("items").get(0).path("id").asText());

        JsonNode secondBatches = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS, get("/api/pay/payroll/batches"), null);
        assertEquals(0, secondBatches.path("total").asInt());

        JsonNode secondProfiles = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS, get("/api/pay/profiles"), null);
        assertEquals(2, secondProfiles.path("total").asInt());
        assertEquals("emp_second_001",
                secondProfiles.path("items").get(0).path("employeeId").asText());

        JsonNode secondDeductions = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS, get("/api/pay/special-deductions"), null);
        assertEquals(1, secondDeductions.size());

        // 第二租户看不到演示租户的批次明细
        mockMvc.perform(as(get("/api/pay/payroll/batches/pbt_demo_202612"), "tnt_second",
                        "u_pay_second", "HR_ADMIN", PayTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        // 第二租户独立算薪：深圳社保公积金比例，2 名员工
        JsonNode created = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS, post("/api/pay/payroll/batches"),
                "{\"periodNo\":\"2026-12\",\"remark\":\"第二租户算薪\"}");
        String batchId = created.path("id").asText();
        JsonNode calculated = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS,
                post("/api/pay/payroll/batches/" + batchId + "/calculate"), null);
        assertEquals(2, calculated.path("employeeCount").asInt());
        assertAmount("22800.00", calculated.path("grossTotal"));

        JsonNode items = read(mockMvc, "tnt_second", "u_pay_second", "HR_ADMIN",
                PayTestSupport.ALL_PERMISSIONS,
                get("/api/pay/payroll/batches/" + batchId + "/items"), null);
        JsonNode li = itemOf(items, "emp_second_001");
        assertAmount("13300.00", li.path("grossAmount"));
        // 深圳：养老 8% + 医疗 2% + 失业 0.3% = 10.3%，基数 12000
        assertAmount("1236.00", li.path("socialEmployee"));
        // 公积金 5%
        assertAmount("600.00", li.path("fundEmployee"));

        // 演示租户的批次总数不受第二租户影响
        JsonNode demoAgain = read(mockMvc, get("/api/pay/payroll/batches"), null);
        assertEquals(1, demoAgain.path("total").asInt());
    }
}
