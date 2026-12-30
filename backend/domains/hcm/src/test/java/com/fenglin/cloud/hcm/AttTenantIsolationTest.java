package com.fenglin.cloud.hcm;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：打卡、异常与月报一律按 tenant_id 收敛，跨租户读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void recordsAndSummaryAreScopedByTenant() throws Exception {
        mockMvc.perform(as(get("/api/hcm/attendance/records?from=2026-12-01&to=2026-12-16"),
                        "tnt_second", "u_lisi", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].employeeId").value("emp_second_001"));

        mockMvc.perform(as(get("/api/hcm/attendance/records?from=2026-12-01&to=2026-12-17"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.items[0].employeeId").value("emp_demo_001"));

        mockMvc.perform(as(get("/api/hcm/attendance/summary?month=2026-12"), "tnt_second",
                        "u_lisi", "TENANT_ADMIN", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employees.length()").value(2))
                .andExpect(jsonPath("$.data.employees[*].employeeId",
                        Matchers.hasItems("emp_second_001", "emp_second_002")));

        mockMvc.perform(as(get("/api/hcm/attendance/records?employeeId=emp_demo_001"), "tnt_second",
                        "u_lisi", "TENANT_ADMIN", "att:read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL100404"));
    }

    @Test
    void clockIsWrittenToOwnTenantOnly() throws Exception {
        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_second", "u_lisi", "EMPLOYEE",
                        "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN","clockTime":"2026-12-18T08:20:00","source":"MOBILE",
                                 "idempotencyKey":"it-second-001"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.status").value("NORMAL"))
                .andExpect(jsonPath("$.data.record.employeeId").value("emp_second_001"));

        mockMvc.perform(as(get("/api/hcm/attendance/records?from=2026-12-18&to=2026-12-18"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/hcm/attendance/exceptions?from=2026-12-01&to=2026-12-31"),
                        "tnt_second", "u_lisi", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].employeeId").value("emp_second_001"));
    }
}
