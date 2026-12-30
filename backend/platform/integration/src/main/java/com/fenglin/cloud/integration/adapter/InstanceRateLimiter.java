package com.fenglin.cloud.integration.adapter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.LockSupport;

import org.springframework.stereotype.Component;

/**
 * 单实例限流（设计 02 §9.2）：默认 20 rps，上限 5000 rps，保护对端生产。
 * 令牌桶按 instanceId 隔离，多租户互不影响。
 */
@Component
public class InstanceRateLimiter {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * 处理相关数据，入参依次为实例、permitsPerSecond 入参。
     *
     * @param instanceId 实例
     *
     * @param permitsPerSecond permitsPerSecond 入参
     */
    public void acquire(String instanceId, int permitsPerSecond) {
        if (permitsPerSecond <= 0) {
            return;
        }
        buckets.computeIfAbsent(instanceId, key -> new Bucket()).acquire(permitsPerSecond);
    }

    private static final class Bucket {
        private double tokens = 1;
        private long lastRefillNanos = System.nanoTime();

        synchronized void acquire(int permitsPerSecond) {
            while (true) {
                refill(permitsPerSecond);
                if (tokens >= 1) {
                    tokens -= 1;
                    return;
                }
                long waitNanos = (long) ((1 - tokens) / permitsPerSecond * 1_000_000_000L);
                LockSupport.parkNanos(Math.max(1_000_000L, Math.min(waitNanos, 1_000_000_000L)));
            }
        }

        private void refill(int permitsPerSecond) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
            if (elapsedSeconds > 0) {
                tokens = Math.min(permitsPerSecond, tokens + elapsedSeconds * permitsPerSecond);
                lastRefillNanos = now;
            }
        }
    }
}
