package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：数据集 → 查询 → 报表 → CSV 导出；驾驶舱 → 发布；指标 → 变更 → 血缘。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_smoke";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void datasetQueryReportExportSmoke() throws Exception {
        mockMvc.perform(as(get("/api/bi/datasets?keyword=订单"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("ds_order_revenue"))
                .andExpect(jsonPath("$.data[0].fields.length()").value(9));

        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody(
                                        "[\"region\"]",
                                        "[{\"field\":\"revenue_amount\","
                                                + "\"aggregation\":\"SUM\",\"alias\":\"revenue_sum\"}]",
                                        "[]",
                                        "[{\"field\":\"revenue_sum\",\"direction\":\"DESC\"}]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.datasetCode").value("ds_order_revenue"))
                .andExpect(jsonPath("$.data.rows.length()").value(2))
                .andExpect(jsonPath("$.data.rows[0].region").value("华东"))
                .andExpect(jsonPath("$.data.rows[0].revenue_sum").value(3500000.0))
                .andExpect(jsonPath("$.data.totals.revenue_sum").value(4100000.0))
                .andExpect(jsonPath("$.data.columns[0].role").value("DIMENSION"));

        String definition = """
                {"dimensions":["region","channel"],
                 "measures":[{"field":"revenue_amount","aggregation":"SUM","alias":"revenue_sum",
                 "label":"收入"}],
                 "filters":[],"sorts":[{"field":"revenue_sum","direction":"DESC"}],"limit":100}
                """;
        String reportId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/reports")
                                .contentType("application/json")
                                .content(BiTestSupport.reportBody("冒烟区域收入报表",
                                        "ds_order_revenue", definition)),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SAVED"))
                .andExpect(jsonPath("$.data.datasetCode").value("ds_order_revenue"))
                .andReturn());

        MvcResult csv = mockMvc.perform(as(get("/api/bi/reports/" + reportId + "/export"),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(csv.getResponse().getContentType().startsWith("text/csv"));
        String content = csv.getResponse().getContentAsString();
        assertTrue(content.contains("区域"));
        assertTrue(content.contains("华东"));
        assertTrue(content.lines().count() >= 4, content);

        mockMvc.perform(as(get("/api/bi/reports/" + reportId + "/runs"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].format").value("CSV"))
                .andExpect(jsonPath("$.data[0].status").value("GENERATED"));
        assertEquals(1, eventCount("fl.bi.report.generated.v1"));
    }

    @Test
    void dashboardPublishSmoke() throws Exception {
        String dashboardId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content(BiTestSupport.dashboardBody("冒烟经营驾驶舱", "SUM", "region")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.widgets.length()").value(2))
                .andReturn());

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/refresh"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.widgets.length()").value(2))
                .andExpect(jsonPath("$.data.widgets[0].type").value("KPI"))
                .andExpect(jsonPath("$.data.widgets[0].value").value(1500000.0))
                .andExpect(jsonPath("$.data.widgets[1].rows.length()").value(1));

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.publishedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));
        assertEquals(1, eventCount("fl.bi.dashboard.published.v1"));

        mockMvc.perform(as(get("/api/bi/dashboards/" + dashboardId + "/versions"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].versionNo").value(1));
    }

    @Test
    void metricChangeAndLineageSmoke() throws Exception {
        String metricId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/metrics")
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_smoke_margin",
                                        "冒烟毛利率", "(SUM(revenue_amount) - SUM(cost_amount)) / SUM(revenue_amount)",
                                        "冒烟口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.versions.length()").value(1))
                .andReturn());

        mockMvc.perform(as(put("/api/bi/metrics/" + metricId)
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_smoke_margin",
                                        "冒烟毛利率",
                                        "(SUM(revenue_amount) - SUM(cost_amount)) / SUM(revenue_amount) * 100",
                                        "冒烟口径：百分比")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.versions.length()").value(2));

        mockMvc.perform(as(post("/api/bi/metrics/" + metricId + "/lineage")
                                .contentType("application/json")
                                .content("""
                                        {"upstreamType":"DATASET","upstreamId":"ds_order_revenue",
                                         "upstreamName":"订单收入成本分析数据集"}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.upstreamType").value("DATASET"));

        mockMvc.perform(as(get("/api/bi/metrics/" + metricId + "/lineage"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nodes.length()").value(2))
                .andExpect(jsonPath("$.data.edges.length()").value(1))
                .andExpect(jsonPath("$.data.edges[0].relation").value("DERIVES_FROM"));
        assertEquals(2, eventCount("fl.bi.metric.changed.v1"));
    }

    private int eventCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }
}
