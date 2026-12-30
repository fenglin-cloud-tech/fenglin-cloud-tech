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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 种子数据：跨域分析快照由 ETL/同步任务写入，三块业务域均有可演示数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiSeedDataTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_seed";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void datasetsFieldsAndSnapshotsAreSeeded() throws Exception {
        mockMvc.perform(as(get("/api/bi/datasets"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].code").value("ds_headcount_cost"))
                .andExpect(jsonPath("$.data[0].fields.length()").value(7))
                .andExpect(jsonPath("$.data[0].syncMode").value("SYNC"))
                .andExpect(jsonPath("$.data[0].semanticModel.name").value("人力人数语义模型"));

        mockMvc.perform(as(get("/api/bi/datasets/ds_order_revenue"), TENANT, USER, "DATA_ANALYST",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fields.length()").value(9))
                .andExpect(jsonPath("$.data.syncMode").value("ETL"))
                .andExpect(jsonPath("$.data.syncOwner").value("etl-order-revenue"))
                .andExpect(jsonPath("$.data.rowCount").value(4));

        assertEquals(9, count("SELECT COUNT(*) FROM bi_dataset_row WHERE tenant_id = ?",
                TENANT));
        assertEquals(6, count("SELECT COUNT(*) FROM bi_dataset_row WHERE tenant_id = ?",
                "tnt_second"));
    }

    @Test
    void dashboardsReportsMetricsAssetsAndGlossaryAreSeeded() throws Exception {
        mockMvc.perform(as(get("/api/bi/dashboards"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].code").value("cockpit_main"))
                .andExpect(jsonPath("$.data[0].widgets.length()").value(5));

        mockMvc.perform(as(get("/api/bi/reports"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].code").value("rpt_region_revenue"));

        mockMvc.perform(as(get("/api/bi/metrics"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[0].versions.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].lineage.length()").value(1));

        mockMvc.perform(as(get("/api/bi/assets"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6));

        mockMvc.perform(as(get("/api/bi/quality-rules"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(as(get("/api/bi/glossary"), TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].term").value("毛利率"));
    }

    @Test
    void semanticModelCanBeUpdatedWithNewVersion() throws Exception {
        mockMvc.perform(as(get("/api/bi/datasets/ds_headcount_cost/semantic-model"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.name").value("人力人数语义模型"));

        mockMvc.perform(as(put("/api/bi/datasets/ds_headcount_cost/semantic-model")
                                .contentType("application/json")
                                .content("""
                                        {"name":"人力人数语义模型","description":"增加部门维度说明",
                                         "status":"ACTIVE",
                                         "dimensions":["period","department","region"],
                                         "measures":["headcount","new_hires","turnover_count"],
                                         "relationships":[]}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.dimensions.length()").value(3))
                .andExpect(jsonPath("$.data.measures.length()").value(3));
    }

    private int count(String sql, Object argument) {
        Integer value = jdbc.queryForObject(sql, Integer.class, argument);
        return value == null ? 0 : value;
    }
}
