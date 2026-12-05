package com.fenglin.message.ws;

import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLAT-45：{@code ws-ticket} 取票接口限流。
 *
 * <p>票据本身已是一次性的，但接口仍可被高频调用刷取票与 Redis 占位。这里按
 * <b>用户 10 次/分钟</b>、<b>租户 100 次/分钟</b> 做固定分钟窗口限流，超限返回 429
 * 并写一条 MEDIUM 审计事件（失败不阻断限流判定）。</p>
 *
 * <p>多实例计数走 Redis {@code INCR}；Redis 不可用时退回本实例内存，行为与
 * {@link WsRedisFallback} 的降级口径一致，并通过指标暴露降级。</p>
 */
@Component
public class WsTicketRateLimiter {

    private static final long WINDOW_SECONDS = 60;
    private static final String USER_KEY_PREFIX = "fenglin:ws:ticket:rate:user:";
    private static final String TENANT_KEY_PREFIX = "fenglin:ws:ticket:rate:tenant:";
    private static final int LOCAL_CLEANUP_THRESHOLD = 1024;

    private final StringRedisTemplate redis;
    private final WsRedisFallback fallback;
    private final AuditSink auditSink;
    private final boolean enabled;
    private final int userPerMinute;
    private final int tenantPerMinute;

    /** Redis 降级时的本实例兜底：key（含分钟与用户/租户） -> 窗口计数 */
    private final Map<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    public WsTicketRateLimiter(StringRedisTemplate redis,
                               WsRedisFallback fallback,
                               AuditSink auditSink,
                               @Value("${fenglin.message.ws-ticket-rate-limit.enabled:true}") boolean enabled,
                               @Value("${fenglin.message.ws-ticket-rate-limit.user-per-minute:10}") int userPerMinute,
                               @Value("${fenglin.message.ws-ticket-rate-limit.tenant-per-minute:100}") int tenantPerMinute) {
        this.redis = redis;
        this.fallback = fallback;
        this.auditSink = auditSink;
        this.enabled = enabled;
        this.userPerMinute = userPerMinute;
        this.tenantPerMinute = tenantPerMinute;
    }

    /** 记录一次取票并返回是否放行；先判用户维度，再判租户维度。 */
    public Decision acquire(long tenantId, long userId) {
        if (!enabled) {
            return Decision.permit();
        }
        String minute = String.valueOf(Instant.now().getEpochSecond() / WINDOW_SECONDS);
        int userCount = increment(USER_KEY_PREFIX + tenantId + ":" + userId + ":" + minute);
        if (userCount > userPerMinute) {
            return new Decision(false, "USER", userPerMinute, retryAfterSeconds());
        }
        int tenantCount = increment(TENANT_KEY_PREFIX + tenantId + ":" + minute);
        if (tenantCount > tenantPerMinute) {
            return new Decision(false, "TENANT", tenantPerMinute, retryAfterSeconds());
        }
        return Decision.permit();
    }

    /** 超限审计：只记录命中维度、阈值与窗口，不记录票据内容。 */
    public void auditDenied(Decision decision) {
        TenantContext.Snapshot snapshot = TenantContext.get();
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "MESSAGE_WS_TICKET_RATE_LIMITED",
                "message",
                "MESSAGE_WS_TICKET_RATE_LIMITED",
                "MEDIUM",
                snapshot == null ? null : snapshot.tenantId(),
                snapshot == null ? null : snapshot.userId(),
                snapshot == null ? null : snapshot.clientType(),
                RequestContext.requestId(),
                "MESSAGE",
                "ws-ticket",
                Instant.now(),
                Map.of("scope", decision.scope(),
                        "limit", decision.limit(),
                        "window_seconds", WINDOW_SECONDS)));
    }

    private int increment(String key) {
        try {
            Long count = redis.opsForValue().increment(key);
            fallback.success();
            if (count != null && count == 1L) {
                redis.expire(key, Duration.ofSeconds(WINDOW_SECONDS + 10));
            }
            return count == null ? 0 : count.intValue();
        } catch (RuntimeException ex) {
            fallback.failure("ws-ticket-rate-limit", ex);
            return localIncrement(key);
        }
    }

    private int localIncrement(String key) {
        if (localWindows.size() > LOCAL_CLEANUP_THRESHOLD) {
            String currentMinute = String.valueOf(Instant.now().getEpochSecond() / WINDOW_SECONDS);
            localWindows.keySet().removeIf(existing -> !existing.endsWith(":" + currentMinute));
        }
        LocalWindow window = localWindows.computeIfAbsent(key, ignored -> new LocalWindow());
        synchronized (window) {
            return ++window.count;
        }
    }

    private long retryAfterSeconds() {
        long now = Instant.now().getEpochSecond();
        return WINDOW_SECONDS - (now % WINDOW_SECONDS);
    }

    public record Decision(boolean allowed, String scope, int limit, long retryAfterSeconds) {

        static Decision permit() {
            return new Decision(true, null, 0, 0);
        }
    }

    private static final class LocalWindow {
        private int count;
    }
}
