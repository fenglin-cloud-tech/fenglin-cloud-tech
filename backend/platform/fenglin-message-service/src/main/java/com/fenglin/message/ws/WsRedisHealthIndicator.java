package com.fenglin.message.ws;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 站内信 WebSocket 链路的 Redis 健康表达。
 *
 * <p>Redis 只承载 WS 跨实例广播与在线集合；故障时服务自动退回本实例推送，
 * 消息持久化与 HTTP 接口不受影响。因此本指示器<b>始终返回 UP</b>（主健康状态反映服务可用性），
 * 通过 details 明确区分 {@code redis_pubsub} 与 {@code local_fallback} 两种模式，
 * 避免把 Redis 软依赖误判为服务不可用。</p>
 *
 * <p>探针包含一次真实 PING（连接超时沿用 spring.data.redis 的 500ms），结果缓存 5 秒，
 * 避免健康检查被高频轮询时反复阻塞。</p>
 */
@Component("wsRedis")
public class WsRedisHealthIndicator implements HealthIndicator {

    private static final Duration PROBE_CACHE_TTL = Duration.ofSeconds(5);

    private final RedisConnectionFactory connectionFactory;
    private final WsRedisFallback fallback;
    private volatile Probe cached;

    public WsRedisHealthIndicator(RedisConnectionFactory connectionFactory, WsRedisFallback fallback) {
        this.connectionFactory = connectionFactory;
        this.fallback = fallback;
    }

    @Override
    public Health health() {
        Probe probe = probe();
        boolean degraded = !probe.reachable();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("redis_reachable", probe.reachable());
        details.put("degraded", degraded);
        details.put("mode", degraded ? "local_fallback" : "redis_pubsub");
        details.put("impact", degraded
                ? "WS 推送仅本实例可达，跨实例广播暂不可用；站内信落库与 HTTP 接口不受影响"
                : "WS 推送经 Redis 广播，跨实例可达");
        details.put("checked_at", probe.checkedAt().toString());
        Map<String, Double> errorCounts = fallback.errorCounts();
        if (!errorCounts.isEmpty()) {
            details.put("error_counts", errorCounts);
        }
        if (probe.error() != null) {
            details.put("last_error", probe.error());
        }
        return Health.up().withDetails(details).build();
    }

    private Probe probe() {
        Probe snapshot = cached;
        if (snapshot != null && Duration.between(snapshot.checkedAt(), Instant.now())
                .compareTo(PROBE_CACHE_TTL) < 0) {
            return snapshot;
        }
        synchronized (this) {
            snapshot = cached;
            if (snapshot != null && Duration.between(snapshot.checkedAt(), Instant.now())
                    .compareTo(PROBE_CACHE_TTL) < 0) {
                return snapshot;
            }
            cached = doProbe(Instant.now());
            return cached;
        }
    }

    private Probe doProbe(Instant now) {
        try (RedisConnection connection = connectionFactory.getConnection()) {
            connection.ping();
            return new Probe(true, now, null);
        } catch (RuntimeException ex) {
            String message = ex.getClass().getSimpleName()
                    + (ex.getMessage() == null ? "" : ": " + ex.getMessage());
            return new Probe(false, now, message);
        }
    }

    private record Probe(boolean reachable, Instant checkedAt, String error) {
    }
}
