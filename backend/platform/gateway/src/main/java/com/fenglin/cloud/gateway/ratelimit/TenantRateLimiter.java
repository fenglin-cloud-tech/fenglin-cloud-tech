package com.fenglin.cloud.gateway.ratelimit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户级令牌桶限流（单实例内存实现，P1 先解决单租户打爆网关的问题）。
 *
 * <p>按套餐 QPS 动态设置桶容量与每秒补充量：套餐变更后下一次请求即生效；
 * 多实例部署时每个实例独立计数，后续接 Redis 令牌桶做全局限流。</p>
 */
public class TenantRateLimiter {

    private final int capacity;
    private final double refillPerSecond;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public TenantRateLimiter(int capacity, double refillPerSecond) {
        this.capacity = Math.max(1, capacity);
        this.refillPerSecond = Math.max(0.0001, refillPerSecond);
    }

    /**
     * 处理相关数据，入参依次为幂等键。
     *
     * @param key 幂等键
     *
     * @return 相关数据
     */
    public Decision tryAcquire(String key) {
        return tryAcquire(key, capacity);
    }

    /**
     * 按租户套餐配额尝试获取一个令牌。
     *
     * @param limit 该租户的套餐 QPS；≤0 时回退默认容量。桶容量=QPS，补充速率=QPS/秒。
     */
    public Decision tryAcquire(String key, int limit) {
        int effective = Math.max(1, limit);
        double refill = effective == capacity ? refillPerSecond : effective;
        String bucketKey = key == null || key.trim().isEmpty() ? "anonymous" : key;
        Bucket bucket = buckets.compute(bucketKey, (ignored, existing) -> {
            if (existing == null || existing.limit != effective) {
                return new Bucket(effective, System.nanoTime(), refill);
            }
            return existing;
        });
        synchronized (bucket) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - bucket.lastRefillNanos) / 1_000_000_000.0;
            bucket.tokens = Math.min(bucket.limit, bucket.tokens + elapsedSeconds * bucket.refill);
            bucket.lastRefillNanos = now;
            if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0;
                return new Decision(true, 0);
            }
            double missing = 1.0 - bucket.tokens;
            long retryAfter = Math.max(1, (long) Math.ceil(missing / bucket.refill));
            return new Decision(false, retryAfter);
        }
    }

    public int trackedKeys() {
        return buckets.size();
    }

    /**
     * 处理相关数据。
     */
    public void reset() {
        buckets.clear();
    }

    private static final class Bucket {
        private final int limit;
        private final double refill;
        private double tokens;
        private long lastRefillNanos;

        private Bucket(int limit, long lastRefillNanos, double refill) {
            this.limit = limit;
            this.refill = refill;
            this.tokens = limit;
            this.lastRefillNanos = lastRefillNanos;
        }
    }

    /**
     * 网关记录，作为网关域内部传递的数据载体。
     */
    public record Decision(boolean allowed, long retryAfterSeconds) {
    }
}
