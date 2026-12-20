package com.fenglin.cloud.ai;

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

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 缺陷 D1 回归：预测批次号并发取号。
 *
 * <p>压测现象：200 VU 阶段 {@code duplicate key value violates unique constraint
 * "uk_ai_forecast_run_no"} 导致错误率 35%+。修复后要求：并发执行全部成功，
 * 批次号严格唯一，且历史/外部数据占用序号时自动跳过重试而不是 500。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_forecast_concurrent;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiForecastConcurrencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_concurrent";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void concurrentRunsAllocateUniqueRunNumbers() throws Exception {
        int workers = 12;
        int before = runCount(TENANT);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            CountDownLatch ready = new CountDownLatch(workers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(as(post("/api/ai/forecast/runs")
                                    .contentType("application/json")
                                    .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                            "LINEAR_REGRESSION")),
                            TENANT, USER, "FINANCE_MANAGER", PERMS))
                            .andReturn();
                }));
            }
            assertTrue(ready.await(20, TimeUnit.SECONDS), "并发线程未全部就绪");
            start.countDown();

            Set<String> runNos = new HashSet<>();
            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(60, TimeUnit.SECONDS);
                assertEquals(200, result.getResponse().getStatus(),
                        result.getResponse().getContentAsString());
                runNos.add(AiTestSupport.readPath(result, "run", "runNo"));
            }
            assertEquals(workers, runNos.size(), "并发批次号出现重复：" + runNos);
            assertEquals(before + workers, runCount(TENANT), "并发写入的预测批次数不一致");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void occupiedRunNumberIsSkippedInsteadOfFailing() throws Exception {
        MvcResult first = mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                        "LINEAR_REGRESSION")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andReturn();
        assertEquals(200, first.getResponse().getStatus(),
                first.getResponse().getContentAsString());
        String runNo = AiTestSupport.readPath(first, "run", "runNo");
        int digitStart = runNo.length();
        while (digitStart > 0 && Character.isDigit(runNo.charAt(digitStart - 1))) {
            digitStart--;
        }
        int width = runNo.length() - digitStart;
        long next = Long.parseLong(runNo.substring(digitStart)) + 1;
        String occupied = runNo.substring(0, digitStart)
                + String.format("%0" + width + "d", next);

        // 模拟外部/历史数据先占用了下一个号码（唯一索引仍会拦截撞号）
        jdbc.update("""
                INSERT INTO ai_forecast_run (id, tenant_id, run_no, target_type, subject_type,
                    subject_id, subject_name, algorithm, horizon, period_from, period_to,
                    history_points, backtest_points, confidence_level, status, triggered_by,
                    created_at, completed_at)
                VALUES ('fcst_occupied_probe', ?, ?, 'SALES', 'REGION', 'rg_east', '华东',
                    'LINEAR_REGRESSION', 3, '2026-12', '2027-02', 11, 3, 0.9500, 'SUCCEEDED',
                    'MANUAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, TENANT, occupied);

        MvcResult retried = mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                        "LINEAR_REGRESSION")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andReturn();
        assertEquals(200, retried.getResponse().getStatus(),
                retried.getResponse().getContentAsString());
        assertTrue(!occupied.equals(AiTestSupport.readPath(retried, "run", "runNo")),
                "撞号后应重新取号");
        jdbc.update("DELETE FROM ai_forecast_run WHERE id = 'fcst_occupied_probe'");
    }

    private int runCount(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_forecast_run WHERE tenant_id = ?", Integer.class, tenantId);
        return count == null ? 0 : count;
    }
}
