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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 指标血缘与数据质量规则：血缘图、重复上游、规则校验失败事件与资产只读。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_lineage_quality;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiLineageQualityTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_lineage";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void lineageGraphIncludesMetricAndDatasetUpstream() throws Exception {
        mockMvc.perform(as(get("/api/bi/metrics/metric_gross_margin/lineage"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metricName").value("毛利率"))
                .andExpect(jsonPath("$.data.nodes.length()").value(2))
                .andExpect(jsonPath("$.data.nodes[1].type").value("METRIC"))
                .andExpect(jsonPath("$.data.edges[0].relation").value("DERIVES_FROM"));

        mockMvc.perform(as(post("/api/bi/metrics/metric_gross_margin/lineage")
                                .contentType("application/json")
                                .content("""
                                        {"upstreamType":"DATASET","upstreamId":"ds_order_revenue",
                                         "upstreamName":"订单收入成本分析数据集"}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.upstreamType").value("DATASET"));

        mockMvc.perform(as(get("/api/bi/metrics/metric_gross_margin/lineage"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nodes.length()").value(3))
                .andExpect(jsonPath("$.data.edges.length()").value(2));

        mockMvc.perform(as(post("/api/bi/metrics/metric_gross_margin/lineage")
                                .contentType("application/json")
                                .content("""
                                        {"upstreamType":"DATASET","upstreamId":"ds_order_revenue",
                                         "upstreamName":"订单收入成本分析数据集"}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    void qualityCheckFailurePublishesEvent() throws Exception {
        mockMvc.perform(as(get("/api/bi/assets?assetType=TABLE"), TENANT, USER, "DATA_ANALYST",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].domain").isNotEmpty());

        mockMvc.perform(as(get("/api/bi/assets/asset_order_snapshot"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assetType").value("TABLE"))
                .andExpect(jsonPath("$.data.sensitivity").value("INTERNAL"));

        mockMvc.perform(as(get("/api/bi/quality-rules?assetId=asset_order_snapshot"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(as(post("/api/bi/quality-rules/qr_order_region_unique/check"), TENANT,
                        USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("FAIL"))
                .andExpect(jsonPath("$.data.totalRows").value(4))
                .andExpect(jsonPath("$.data.failedRows").value(2));
        assertEquals(1, eventCount("fl.bi.quality.failed.v1"));

        mockMvc.perform(as(post("/api/bi/quality-rules/qr_revenue_non_negative/check"), TENANT,
                        USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("PASS"))
                .andExpect(jsonPath("$.data.failedRows").value(0));
        assertEquals(1, eventCount("fl.bi.quality.failed.v1"));

        mockMvc.perform(as(get("/api/bi/quality-rules/qr_order_region_unique/checks"), TENANT,
                        USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].result").value("FAIL"));
    }

    @Test
    void glossaryIsReadableAndCreatable() throws Exception {
        mockMvc.perform(as(get("/api/bi/glossary?keyword=营收"), TENANT, USER, "DATA_ANALYST",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].term").value("营业收入"))
                .andExpect(jsonPath("$.data[0].relatedMetricCode").value("metric_revenue"));

        mockMvc.perform(as(post("/api/bi/glossary")
                                .contentType("application/json")
                                .content("""
                                        {"term":"测试术语","definition":"用于契约测试的业务术语",
                                         "domain":"FIN","synonyms":["测试","术语"],
                                         "relatedMetricCode":"metric_revenue"}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").isNotEmpty())
                .andExpect(jsonPath("$.data.synonyms.length()").value(2));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
