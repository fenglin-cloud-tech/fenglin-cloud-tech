package com.fenglin.cloud.common.tenant;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 异步透传：线程池线程执行任务时能看到提交线程的租户上下文，执行结束后不残留。
 */
class TenantContextAsyncTest {

    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    @AfterEach
    void tearDown() throws InterruptedException {
        pool.shutdown();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        TenantContext.clear();
    }

    @Test
    void wrapPropagatesTenantAndClearsAfterRun() throws Exception {
        TenantContext.set("req-async-1", "t_acme", "u_1", "张三",
                Set.of("EMPLOYEE"), Set.of("workbench:read"), "fl-work");

        String observed = pool.submit(TenantContext.wrap(() ->
                TenantContext.tenantId() + "/" + TenantContext.userId() + "/"
                        + TenantContext.requestId())).get(5, TimeUnit.SECONDS);

        assertThat(observed).isEqualTo("t_acme/u_1/req-async-1");
        String afterRun = pool.submit(() -> String.valueOf(TenantContext.tenantId()))
                .get(5, TimeUnit.SECONDS);
        assertThat(afterRun).isEqualTo("null");
    }

    @Test
    void taskDecoratorKeepsCallerContextWithoutLeaking() throws Exception {
        TenantContext.set("req-async-2", "t_beta", "u_2", "李四",
                Set.of("TENANT_ADMIN"), Set.of("workbench:read"), "fl-admin");

        Runnable decorated = new TenantContextTaskDecorator().decorate(() ->
                assertThat(TenantContext.tenantId()).isEqualTo("t_beta"));
        pool.submit(decorated).get(5, TimeUnit.SECONDS);

        TenantContext.clear();
        pool.submit(new TenantContextTaskDecorator().decorate(() ->
                assertThat(TenantContext.tenantId()).isNull())).get(5, TimeUnit.SECONDS);
    }
}
