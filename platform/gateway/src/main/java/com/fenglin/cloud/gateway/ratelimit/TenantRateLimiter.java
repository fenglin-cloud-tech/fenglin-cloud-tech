package com.fenglin.cloud.gateway.ratelimit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户级令牌桶限流（单实例内存实现，P1 先解决单租户打爆网关的问题）。
 * 多实例部署时每个实例独立计数，后续接 Redis 令牌桶做全局限流（见 README 待办）。
 */
public class TenantRateLimiter {

    private final int capacity;
    private final double refillPerSecond;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public TenantRateLimiter(int capacity, double refillPerSecond) {
        this.capacity = Math.max(1, capacity);
        this.refillPerSecond = Math.max(0.0001, refillPerSecond);
    }

    public Decision tryAcquire(String key) {
        Bucket bucket = buckets.computeIfAbsent(key.trim().isEmpty() ? "anonymous" : key,
                ignored -> new Bucket(capacity, System.nanoTime()));
        synchronized (bucket) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - bucket.lastRefillNanos) / 1_000_000_000.0;
            bucket.tokens = Math.min(capacity, bucket.tokens + elapsedSeconds * refillPerSecond);
            bucket.lastRefillNanos = now;
            if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0;
                return new Decision(true, 0);
            }
            double missing = 1.0 - bucket.tokens;
            long retryAfter = Math.max(1, (long) Math.ceil(missing / refillPerSecond));
            return new Decision(false, retryAfter);
        }
    }

    public int trackedKeys() {
        return buckets.size();
    }

    public void reset() {
        buckets.clear();
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillNanos;

        private Bucket(double tokens, long lastRefillNanos) {
            this.tokens = tokens;
            this.lastRefillNanos = lastRefillNanos;
        }
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {
    }
}
