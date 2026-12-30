package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 查询构建：维度分组、度量聚合、筛选、排序、limit 与字段白名单校验。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_query;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiQueryAggregationTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_query";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void groupsMeasuresWithFiltersAndSorts() throws Exception {
        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody(
                                        "[\"region\",\"channel\"]",
                                        "[{\"field\":\"revenue_amount\","
                                                + "\"aggregation\":\"SUM\",\"alias\":\"revenue_sum\"},"
                                                + "{\"field\":\"order_count\","
                                                + "\"aggregation\":\"SUM\",\"alias\":\"order_sum\"},"
                                                + "{\"field\":\"product_category\","
                                                + "\"aggregation\":\"COUNT_DISTINCT\","
                                                + "\"alias\":\"category_count\"}]",
                                        "[{\"field\":\"period\",\"operator\":\"EQ\",\"values\":[\"2026-11\"]}]",
                                        "[{\"field\":\"revenue_sum\",\"direction\":\"DESC\"}]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(3))
                .andExpect(jsonPath("$.data.rows[0].region").value("华东"))
                .andExpect(jsonPath("$.data.rows[0].channel").value("直销"))
                .andExpect(jsonPath("$.data.rows[0].revenue_sum").value(1200000.0))
                .andExpect(jsonPath("$.data.rows[0].order_sum").value(120))
                .andExpect(jsonPath("$.data.rows[0].category_count").value(1))
                .andExpect(jsonPath("$.data.rows[1].channel").value("渠道"))
                .andExpect(jsonPath("$.data.rows[2].region").value("华南"))
                .andExpect(jsonPath("$.data.totals.revenue_sum").value(2600000.0))
                .andExpect(jsonPath("$.data.totals.order_sum").value(260))
                .andExpect(jsonPath("$.data.totals.category_count").value(2));
    }

    @Test
    void aggregatesWithoutDimensionsUsesTotals() throws Exception {
        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[]",
                                        "[{\"field\":\"revenue_amount\",\"aggregation\":\"SUM\"},"
                                                + "{\"field\":\"revenue_amount\","
                                                        + "\"aggregation\":\"AVG\",\"alias\":\"avg_revenue\"},"
                                                + "{\"field\":\"order_count\","
                                                        + "\"aggregation\":\"COUNT\",\"alias\":\"row_count\"}]",
                                        "[{\"field\":\"channel\",\"operator\":\"EQ\",\"values\":[\"直销\"]}]",
                                        "[]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(1))
                .andExpect(jsonPath("$.data.totals.sum_revenue_amount").value(3300000.0))
                .andExpect(jsonPath("$.data.totals.avg_revenue").value(1100000.0))
                .andExpect(jsonPath("$.data.totals.row_count").value(3));
    }

    @Test
    void limitAndBetweenFilterWork() throws Exception {
        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content("""
                                        {"dimensions":["region"],
                                         "measures":[{"field":"revenue_amount","aggregation":"SUM",
                                           "alias":"revenue_sum"}],
                                         "filters":[{"field":"revenue_amount","operator":"BETWEEN",
                                           "values":["500000","1500000"]}],
                                         "sorts":[{"field":"region","direction":"ASC"}],"limit":1}
                                        """),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows.length()").value(1));
    }

    @Test
    void rejectsUnknownFieldsAndWrongRoles() throws Exception {
        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[\"unknown_dim\"]",
                                        "[{\"field\":\"revenue_amount\",\"aggregation\":\"SUM\"}]",
                                        "[]", "[]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[\"region\"]",
                                        "[{\"field\":\"region\",\"aggregation\":\"SUM\"}]",
                                        "[]", "[]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/bi/datasets/ds_order_revenue/query")
                                .contentType("application/json")
                                .content(BiTestSupport.queryBody("[]", "[]", "[]", "[]")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isBadRequest());
    }
}
