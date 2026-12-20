package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 缺陷 D5 回归：同租户并发跑 MRP。
 *
 * <p>压测现象：并发运行取到相同批次号，{@code uk_mom_mrp_run_no} /
 * {@code uk_mom_planned_order_no} 冲突导致 500。修复后按租户行级锁串行化，
 * 序号在锁内原子分配，所有并发请求成功且批次号、计划订单号唯一。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_mrp_concurrent;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomMrpConcurrencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_mrp_concurrent";
    private static final String[] PERMS = {"mom:bom:read", "mom:plan:read", "mom:plan:write",
            "mom:plan:run"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void concurrentRunsAreSerializedPerTenant() throws Exception {
        MvcResult mps = mockMvc.perform(MomTestSupport.as(post("/api/mom/mps")
                                .contentType("application/json")
                                .content(MomTestSupport.mpsBody("MRP 并发测试", "plant_demo_001",
                                        "mat_demo_fg", "2026-12-28", 10)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String mpsId = MomTestSupport.readId(mps);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/mps/" + mpsId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        int workers = 6;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        Set<String> runNos = new HashSet<>();
        List<String> runIds = new ArrayList<>();
        try {
            CountDownLatch ready = new CountDownLatch(workers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(MomTestSupport.as(post("/api/mom/mrp/runs")
                                    .contentType("application/json")
                                    .content(MomTestSupport.mrpBody(mpsId)),
                            TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                            .andReturn();
                }));
            }
            assertTrue(ready.await(20, TimeUnit.SECONDS), "并发线程未全部就绪");
            start.countDown();

            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(120, TimeUnit.SECONDS);
                assertEquals(200, result.getResponse().getStatus(),
                        result.getResponse().getContentAsString());
                JsonNode run = objectMapper.readTree(result.getResponse().getContentAsString())
                        .path("data").path("run");
                runNos.add(run.path("runNo").asText());
                runIds.add(run.path("id").asText());
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(workers, runNos.size(), "并发 MRP 批次号重复：" + runNos);
        assertEquals(workers, count("SELECT COUNT(*) FROM mom_mrp_run WHERE tenant_id = ?"
                + " AND mps_id = ?", TENANT, mpsId));
        for (String runId : runIds) {
            Integer orders = count("SELECT COUNT(*) FROM mom_planned_order"
                    + " WHERE tenant_id = ? AND run_id = ?", TENANT, runId);
            Integer distinctOrders = count("SELECT COUNT(DISTINCT order_no)"
                    + " FROM mom_planned_order WHERE tenant_id = ? AND run_id = ?", TENANT, runId);
            assertEquals(orders, distinctOrders, "计划订单号在批次内重复：" + runId);
        }
        assertEquals(count("SELECT COUNT(*) FROM mom_planned_order WHERE tenant_id = ?", TENANT),
                count("SELECT COUNT(DISTINCT order_no) FROM mom_planned_order WHERE tenant_id = ?",
                        TENANT), "计划订单号跨批次重复");
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
