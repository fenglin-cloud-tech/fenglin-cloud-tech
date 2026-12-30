package com.fenglin.cloud.integration.webhook;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 订阅熔断（设计 02 §7.2）：连续 20 次失败，或 5 分钟成功率 < 50%，暂停订阅 10 分钟。
 * 计数在内存中按订阅维度维护，进程重启后由数据库 consecutive_failures 兜底。
 */
@Component
public class WebhookCircuitBreaker {

    private final Map<String, Deque<Sample>> windows = new ConcurrentHashMap<>();
    private final Map<String, Integer> consecutive = new ConcurrentHashMap<>();

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     */
    public void recordSuccess(String subscriptionId) {
        consecutive.put(subscriptionId, 0);
        window(subscriptionId).addLast(new Sample(Instant.now(), true));
    }

    /**
     * 记录一次投递失败并判定是否需要熔断订阅。
     *
     * @return true 表示应立即暂停订阅
     */
    public boolean recordFailure(String subscriptionId, int consecutiveThreshold,
                                 int windowSeconds) {
        int count = consecutive.merge(subscriptionId, 1, Integer::sum);
        Deque<Sample> window = window(subscriptionId);
        window.addLast(new Sample(Instant.now(), false));
        trim(window, windowSeconds);
        if (count >= consecutiveThreshold) {
            return true;
        }
        long total = window.size();
        long success = window.stream().filter(Sample::success).count();
        return total >= 5 && success * 100.0 / total < 50.0;
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    public int consecutiveFailures(String subscriptionId) {
        return consecutive.getOrDefault(subscriptionId, 0);
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     */
    public void reset(String subscriptionId) {
        consecutive.remove(subscriptionId);
        windows.remove(subscriptionId);
    }

    private Deque<Sample> window(String subscriptionId) {
        return windows.computeIfAbsent(subscriptionId, key -> new ArrayDeque<>());
    }

    private void trim(Deque<Sample> window, int windowSeconds) {
        Instant threshold = Instant.now().minusSeconds(Math.max(1, windowSeconds));
        while (!window.isEmpty() && window.peekFirst().at().isBefore(threshold)) {
            window.removeFirst();
        }
    }

    private record Sample(Instant at, boolean success) {
    }
}
