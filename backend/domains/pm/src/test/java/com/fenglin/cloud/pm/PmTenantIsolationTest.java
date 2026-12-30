package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：项目、工时、成本收入均按租户过滤，跨租户按 ID 读取返回 404，
 * 两个租户各自拥有独立的项目编号序列与数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class PmTenantIsolationTest {

    private static final String USER = "u_pm_tenant";
    private static final String[] PERMS = {"pm:project:read", "pm:timesheet:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void projectQueriesAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects?keyword=PRJ-2026-0001"), "tnt_demo", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("华东智造 MES 升级实施项目"));

        mockMvc.perform(as(get("/api/pm/projects?keyword=PRJ-2026-0001"), "tnt_second", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("制造基地数字工厂一期"));

        mockMvc.perform(as(get("/api/pm/projects/pm_demo_001"), "tnt_second", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/pm/projects/pm_second_001"), "tnt_demo", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void timesheetAndFinanceAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/pm/timesheets"), "tnt_demo", USER, "PROJECT_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));

        mockMvc.perform(as(get("/api/pm/timesheets"), "tnt_second", USER, "PROJECT_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].timesheetNo").value("TS-2026-0001"));

        mockMvc.perform(as(get("/api/pm/timesheets/ts_demo_001"), "tnt_second", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/pm/projects/pm_second_001/profit-loss"), "tnt_demo", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/pm/projects/pm_second_001/profit-loss"), "tnt_second", USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recognizedRevenue").value(430000.0))
                .andExpect(jsonPath("$.data.laborCost").value(9200.0))
                .andExpect(jsonPath("$.data.expenseCost").value(5000.0));
    }
}
