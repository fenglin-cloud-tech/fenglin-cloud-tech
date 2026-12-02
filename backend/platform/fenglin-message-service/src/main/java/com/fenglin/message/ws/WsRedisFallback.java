package com.fenglin.message.ws;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis 依赖降级观测：站内信在 Redis 不可用时退回本实例内存，但这必须可观测，
 * 不能只留一条静默 WARN。
 *
 * <p>对外暴露：</p>
 * <ul>
 *   <li>{@code fenglin_ws_redis_degraded}：1 表示最近一次 Redis 操作失败、当前处于本地降级模式；</li>
 *   <li>{@code fenglin_ws_redis_errors_total{op=...}}：按操作类型累计的 Redis 失败次数。</li>
 * </ul>
 *
 * <p>日志：进入降级首次打 ERROR，恢复时打 INFO，持续失败只按 DEBUG 记录，避免刷屏。</p>
 */
@Component
public class WsRedisFallback {

    private static final Logger log = LoggerFactory.getLogger(WsRedisFallback.class);

    private final AtomicBoolean degraded = new AtomicBoolean(false);
    private final MeterRegistry registry;
    private final Map<String, Counter> errorCounters = new ConcurrentHashMap<>();

    public WsRedisFallback(MeterRegistry registry) {
        this.registry = registry;
        Gauge.builder("fenglin.ws.redis.degraded", degraded, value -> value.get() ? 1 : 0)
                .description("1 表示站内信最近一次 Redis 操作失败，已退回本实例本地模式")
                .register(registry);
    }

    /** Redis 操作成功；若此前处于降级，记录恢复。 */
    public void success() {
        if (degraded.compareAndSet(true, false)) {
            log.info("站内信 Redis 依赖已恢复，退出本实例本地降级模式");
        }
    }

    public void failure(String operation, RuntimeException error) {
        errorCounter(operation).increment();
        if (degraded.compareAndSet(false, true)) {
            log.error("站内信 Redis 依赖不可用，进入本实例本地降级模式 op={} 原因={}",
                    operation, error.toString());
        } else {
            log.debug("站内信 Redis 操作失败 op={} 原因={}", operation, error.toString());
        }
    }

    public boolean isDegraded() {
        return degraded.get();
    }

    /** 按操作类型导出的累计失败次数快照，供健康指示器展示，不参与判定。 */
    public Map<String, Double> errorCounts() {
        Map<String, Double> snapshot = new LinkedHashMap<>();
        errorCounters.forEach((operation, counter) -> {
            double count = counter.count();
            if (count > 0) {
                snapshot.put(operation, count);
            }
        });
        return snapshot;
    }

    private Counter errorCounter(String operation) {
        return errorCounters.computeIfAbsent(operation, op -> Counter
                .builder("fenglin.ws.redis.errors")
                .description("站内信 Redis 操作失败次数")
                .tag("op", op)
                .register(registry));
    }
}
