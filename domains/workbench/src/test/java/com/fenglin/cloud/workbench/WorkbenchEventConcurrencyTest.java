package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.internalEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 缺陷 D2 回归：同一事件被并发重复投递时，幂等插入不得中断事务。
 *
 * <p>压测现象：{@code duplicate key value violates unique constraint "wb_message_pkey"}
 * 之后同一事务内的后续语句报 {@code current transaction is aborted}，接口 500。
 * 修复后：并发投递全部返回 200，待办/消息/动态/消费记录各只有一条。</p>
 *
 * <p>PostgreSQL 的 aborted 事务语义由 {@link WorkbenchIdempotencyPostgresTest} 在
 * postgres profile 下单独验证；本用例在默认 H2 profile 下守住幂等结果与无 500。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_event_concurrent;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchEventConcurrencyTest {

    private static final String TOPIC = "fl.expense.report.submitted";
    private static final String EVENT_ID = "evt_concurrent_submit_0001";

    private static final String EVENT = """
            {
              "eventId": "evt_concurrent_submit_0001",
              "eventType": "fl.expense.report.submitted",
              "schemaVersion": 1,
              "source": "fl-biz-expense",
              "tenantId": "tnt_demo",
              "actorId": "u_zhangsan",
              "actorName": "张三",
              "clientId": "fl-work",
              "requestId": "req-concurrent-1",
              "occurredAt": "2026-12-18T02:00:00Z",
              "payload": {
                "reportId": "exp_concurrent_0001",
                "reportNo": "EXP202612990002",
                "tenantId": "tnt_demo",
                "applicant": "张三",
                "amount": 2600.00,
                "currency": "CNY",
                "category": "TRAVEL",
                "status": "PENDING",
                "submittedAt": "2026-12-18T02:00:00Z"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void concurrentDuplicateDeliveryCreatesSingleProjection() throws Exception {
        int workers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            CountDownLatch ready = new CountDownLatch(workers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(internalEvent(post("/internal/events"), "tnt_demo", TOPIC)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(EVENT))
                            .andReturn();
                }));
            }
            assertTrue(ready.await(20, TimeUnit.SECONDS), "并发线程未全部就绪");
            start.countDown();

            int handled = 0;
            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(60, TimeUnit.SECONDS);
                assertEquals(200, result.getResponse().getStatus(),
                        result.getResponse().getContentAsString());
                if (result.getResponse().getContentAsString().contains("\"handled\":true")) {
                    handled++;
                }
            }
            assertEquals(1, handled, "同一事件只应由一个消费者真正处理");
            assertEquals(1, count("wb_todo", "business_id", "exp_concurrent_0001"));
            assertEquals(1, count("wb_message", "id", "msg_exp_submitted_exp_concurrent_0001"));
            assertEquals(1, count("wb_activity", "id", "act_exp_submitted_exp_concurrent_0001"));
            assertEquals(1, count("consumed_event", "event_id", EVENT_ID));
        } finally {
            pool.shutdownNow();
        }
    }

    private int count(String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE " + column + " = ?", Integer.class, value);
        return count == null ? 0 : count;
    }
}
