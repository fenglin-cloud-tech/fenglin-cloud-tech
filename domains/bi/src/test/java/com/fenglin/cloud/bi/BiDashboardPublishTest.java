package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 驾驶舱：组件与布局、KPI 钻取、刷新、发布版本与重复发布幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_dashboard;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiDashboardPublishTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_dashboard";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void publishCreatesVersionSnapshotAndDoesNotDuplicateWithoutChange() throws Exception {
        String dashboardId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content(BiTestSupport.dashboardBody("发布测试驾驶舱", "SUM", "region")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.widgets[0].type").value("KPI"))
                .andExpect(jsonPath("$.data.widgets[0].drill.target")
                        .value("/apps/bi?tab=analysis"))
                .andReturn());

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.publishedBy").value(USER));

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));
        assertEquals(1, count("SELECT COUNT(*) FROM bi_dashboard_version WHERE dashboard_id = ?",
                dashboardId));
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                "fl.bi.dashboard.published.v1"));

        mockMvc.perform(as(put("/api/bi/dashboards/" + dashboardId)
                                .contentType("application/json")
                                .content(BiTestSupport.dashboardBody("发布测试驾驶舱-改版", "SUM",
                                        "channel")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.widgets[1].dimension").value("channel"));

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2));
        assertEquals(2, count("SELECT COUNT(*) FROM bi_dashboard_version WHERE dashboard_id = ?",
                dashboardId));
        assertEquals(2, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                "fl.bi.dashboard.published.v1"));
    }

    @Test
    void publishRejectsEmptyOrNonKpiDashboard() throws Exception {
        String emptyId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content("""
                                        {"name":"空驾驶舱","widgets":[]}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/bi/dashboards/" + emptyId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isBadRequest());

        String chartOnlyId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content("""
                                        {"name":"仅有图表","widgets":[
                                          {"code":"bar_only","title":"区域收入","type":"BAR",
                                           "datasetId":"ds_order_revenue","dimension":"region",
                                           "measure":"revenue_amount","aggregation":"SUM"}
                                        ]}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/bi/dashboards/" + chartOnlyId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refreshAppliesDashboardFiltersAndKpiDrill() throws Exception {
        mockMvc.perform(as(post("/api/bi/dashboards/dsh_cockpit_tnt_demo/refresh"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.widgets.length()").value(5))
                .andExpect(jsonPath("$.data.widgets[0].widgetCode").value("kpi_revenue"))
                .andExpect(jsonPath("$.data.widgets[0].value").value(1500000.0))
                .andExpect(jsonPath("$.data.widgets[0].drill.type").value("DRILL"))
                .andExpect(jsonPath("$.data.widgets[4].rows.length()").value(1));

        mockMvc.perform(as(get("/api/bi/dashboards/dsh_cockpit_tnt_demo"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.lastRefreshedAt").isNotEmpty());
    }

    private int count(String sql, Object argument) {
        Integer value = jdbc.queryForObject(sql, Integer.class, argument);
        return value == null ? 0 : value;
    }
}
