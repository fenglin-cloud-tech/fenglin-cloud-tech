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
 * 跨租户隔离：同名数据集/报表按租户隔离，查询只返回本租户快照。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiTenantIsolationTest {

    private static final String USER = "u_bi_tenant";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void queriesAreScopedToTenantSnapshots() throws Exception {
        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[\"region\"]",
                                        "[{\"field\":\"revenue_amount\","
                                                + "\"aggregation\":\"SUM\",\"alias\":\"revenue_sum\"}]",
                                        "[]", "[{\"field\":\"region\",\"direction\":\"ASC\"}]")),
                        "tnt_demo", USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(2))
                .andExpect(jsonPath("$.data.totals.revenue_sum").value(4100000.0));

        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[\"region\"]",
                                        "[{\"field\":\"revenue_amount\","
                                                + "\"aggregation\":\"SUM\",\"alias\":\"revenue_sum\"}]",
                                        "[]", "[{\"field\":\"region\",\"direction\":\"ASC\"}]")),
                        "tnt_second", USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(1))
                .andExpect(jsonPath("$.data.rows[0].region").value("华北"))
                .andExpect(jsonPath("$.data.totals.revenue_sum").value(1100000.0));
    }

    @Test
    void seededResourcesAreNotVisibleAcrossTenants() throws Exception {
        mockMvc.perform(as(get("/api/bi/reports/rpt_region_tnt_demo"), "tnt_second", USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/bi/dashboards/dsh_cockpit_tnt_demo"), "tnt_second", USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/bi/metrics/mtc_revenue_tnt_demo"), "tnt_second", USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/bi/dashboards/dsh_cockpit_tnt_second"), "tnt_demo", USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void sameReportCodeCanExistInDifferentTenants() throws Exception {
        String body = """
                {"code":"rpt_cross_tenant","name":"跨租户同码报表","datasetId":"ds_order_revenue",
                 "definition":{"dimensions":["region"],
                 "measures":[{"field":"revenue_amount","aggregation":"SUM","alias":"revenue_sum"}],
                 "filters":[],"sorts":[],"limit":100}}
                """;
        mockMvc.perform(as(post("/api/bi/reports").contentType("application/json").content(body),
                        "tnt_demo", USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("rpt_cross_tenant"));
        mockMvc.perform(as(post("/api/bi/reports").contentType("application/json").content(body),
                        "tnt_second", USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("rpt_cross_tenant"));

        mockMvc.perform(as(post("/api/bi/reports").contentType("application/json").content(body),
                        "tnt_demo", USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isConflict());
    }
}
