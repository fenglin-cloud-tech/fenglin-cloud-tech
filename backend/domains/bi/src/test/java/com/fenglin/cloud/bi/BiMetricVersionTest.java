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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 指标口径版本：公式/口径不变不升版不投递事件，变化时版本递增并保留历史版本。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_metric_version;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiMetricVersionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_metric";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void formulaChangeBumpsVersionAndKeepsHistory() throws Exception {
        String metricId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/metrics")
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_version_test", "版本测试指标",
                                        "SUM(revenue_amount)", "初始口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.versions.length()").value(1))
                .andReturn());

        // 名称变化但公式/口径不变：不升版，不重复投递指标变更事件。
        mockMvc.perform(as(put("/api/bi/metrics/" + metricId)
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_version_test",
                                        "版本测试指标-改名", "SUM(revenue_amount)", "初始口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.versions.length()").value(1));
        assertEquals(1, eventCount("fl.bi.metric.changed.v1"));

        mockMvc.perform(as(put("/api/bi/metrics/" + metricId)
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_version_test",
                                        "版本测试指标-改名", "SUM(revenue_amount) / 10000", "口径调整为万元")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.versions.length()").value(2))
                .andExpect(jsonPath("$.data.versions[0].versionNo").value("2"))
                .andExpect(jsonPath("$.data.versions[1].versionNo").value("1"));
        assertEquals(2, eventCount("fl.bi.metric.changed.v1"));

        MvcResult versions = mockMvc.perform(as(get("/api/bi/metrics/" + metricId + "/versions"),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        assertEquals("口径调整为万元", BiTestSupport.readPath(versions, 0, "caliber"));
    }

    @Test
    void duplicateMetricCodeIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/bi/metrics")
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_revenue", "重复指标",
                                        "SUM(revenue_amount)", "重复口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
