package com.fenglin.cloud.bi;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.bi.dao.BiRepository;
import com.fenglin.cloud.bi.service.BiSnapshotCache;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 缺陷 D4 回归：BI 并发刷新。
 *
 * <p>压测现象：50 并发刷新时每个请求各自载入并解析 1.2 万行数据集，320 MB 堆 OOM。
 * 修复后：并发刷新共享同一份数据集快照（PostgreSQL 下聚合直接下推 SQL），
 * 信号量限制同时刷新数；并发结果与串行刷新逐字段一致。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_refresh_concurrent;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.bi.refresh.max-concurrency=2"
})
@AutoConfigureMockMvc
class BiRefreshConcurrencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_refresh";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");
    private static final String DASHBOARD = "dsh_cockpit_tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BiSnapshotCache snapshotCache;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void concurrentRefreshSharesSnapshotAndReturnsSameValues() throws Exception {
        JsonNode baseline = refresh();
        assertTrue(baseline.path("widgets").size() >= 4, "驾驶舱组件数量异常");

        int workers = 12;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            CountDownLatch ready = new CountDownLatch(workers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(as(post("/api/bi/dashboards/" + DASHBOARD + "/refresh"),
                                    TENANT, USER, "DATA_ANALYST", PERMS))
                            .andReturn();
                }));
            }
            assertTrue(ready.await(20, TimeUnit.SECONDS), "并发线程未全部就绪");
            start.countDown();

            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(60, TimeUnit.SECONDS);
                assertEquals(200, result.getResponse().getStatus(),
                        result.getResponse().getContentAsString());
                JsonNode widgets = objectMapper.readTree(result.getResponse().getContentAsString())
                        .path("data").path("widgets");
                assertEquals(baseline.path("widgets"), widgets, "并发刷新结果与串行刷新不一致");
            }
            // 驾驶舱组件只引用三个数据集：并发刷新后快照只按数据集保留三份（而非每次刷新一份）
            assertTrue(snapshotCache.cachedDatasets() <= 3,
                    "数据集快照未共享：" + snapshotCache.cachedDatasets());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void snapshotIsLoadedOnceForConcurrentCallers() throws Exception {
        BiRepository repository = mock(BiRepository.class);
        when(repository.findRowJson(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            Thread.sleep(80);
            return List.of("{\"revenue_amount\":100.00,\"period\":\"2026-12\"}");
        });
        BiSnapshotCache cache = new BiSnapshotCache(repository, new ObjectMapper());

        int workers = 16;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<List<?>>> futures = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return cache.rows("tnt_demo", "ds_order_revenue");
                }));
            }
            start.countDown();
            for (Future<List<?>> future : futures) {
                assertEquals(1, future.get(20, TimeUnit.SECONDS).size());
            }
            verify(repository, times(1)).findRowJson("tnt_demo", "ds_order_revenue", 10000);
            assertEquals(1, cache.cachedDatasets());
        } finally {
            pool.shutdownNow();
        }
    }

    private JsonNode refresh() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/bi/dashboards/" + DASHBOARD + "/refresh"),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(),
                result.getResponse().getContentAsString());
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
