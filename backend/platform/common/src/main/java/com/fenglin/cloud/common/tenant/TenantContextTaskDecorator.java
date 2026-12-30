package com.fenglin.cloud.common.tenant;

import org.springframework.core.task.TaskDecorator;

/**
 * Spring 线程池任务装饰器：把提交线程的租户上下文透传到执行线程，执行结束后清理。
 *
 * <p>Spring Boot 会把唯一的 {@link TaskDecorator} Bean 自动装配到
 * {@code applicationTaskExecutor}，因此 {@code @Async}、{@code CompletableFuture}
 * 等默认线程池任务无需逐个改造即可获得租户上下文。</p>
 */
public class TenantContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return TenantContext.wrap(runnable);
    }
}
