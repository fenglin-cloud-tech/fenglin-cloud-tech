package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点：读权限与写/发布权限分离，平台管理员默认放行。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiPermissionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_permission";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void reportReadOnlyCannotWriteDashboardOrMetric() throws Exception {
        mockMvc.perform(as(get("/api/bi/datasets"), TENANT, USER, "FINANCE_VIEWER",
                        "bi:report:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(get("/api/bi/reports"), TENANT, USER, "FINANCE_VIEWER",
                        "bi:report:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content(BiTestSupport.dashboardBody("越权驾驶舱", "SUM", "region")),
                        TENANT, USER, "FINANCE_VIEWER", "bi:report:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/bi/metrics")
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_denied", "越权指标",
                                        "SUM(revenue_amount)", "越权")),
                        TENANT, USER, "FINANCE_VIEWER", "bi:report:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/bi/assets"), TENANT, USER, "FINANCE_VIEWER",
                        "bi:report:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publishRequiresPublishPermission() throws Exception {
        mockMvc.perform(as(post("/api/bi/dashboards/dsh_cockpit_tnt_demo/publish"), TENANT, USER,
                        "FINANCE_MANAGER", "bi:dashboard:read", "bi:dashboard:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/bi/dashboards/dsh_cockpit_tnt_demo/refresh"), TENANT, USER,
                        "FINANCE_MANAGER", "bi:dashboard:read"))
                .andExpect(status().isOk());
    }

    @Test
    void platformAdminBypassesPermissionChecks() throws Exception {
        mockMvc.perform(as(get("/api/bi/assets"), TENANT, USER, "PLATFORM_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6));
        mockMvc.perform(as(get("/api/bi/metrics"), TENANT, USER, "PLATFORM_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    void missingPermissionIsForbidden() throws Exception {
        mockMvc.perform(as(get("/api/bi/metrics"), TENANT, USER, "EMPLOYEE"))
                .andExpect(status().isForbidden());
    }
}
