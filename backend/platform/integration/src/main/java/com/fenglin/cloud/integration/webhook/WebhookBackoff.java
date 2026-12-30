package com.fenglin.cloud.integration.webhook;

import java.time.Duration;

/**
 * Webhook 8 次退避（设计 02 §7.2）：
 * 首次立即；失败后第 1~7 次重试间隔为 1m / 5m / 30m / 2h / 6h / 24h / 24h，
 * 第 8 次仍失败转死信。退避带 ±20% 抖动，避免雪崩。
 */
public final class WebhookBackoff {

    /** 重试间隔（分钟），下标 0 对应第 1 次失败后的等待。 */
    private static final long[] RETRY_MINUTES = {1, 5, 30, 120, 360, 1440, 1440};

    private WebhookBackoff() {
    }

    /**
     * 计算指数退避后的下次重试等待时间。
     *
     * @param failedAttempts 已失败次数（1 = 首次投递失败）
     * @return 下次重试等待；若已达上限返回 {@link Duration#ZERO}
     */
    public static Duration delayAfterFailure(int failedAttempts) {
        if (failedAttempts <= 0 || failedAttempts > RETRY_MINUTES.length) {
            return Duration.ZERO;
        }
        return Duration.ofMinutes(RETRY_MINUTES[failedAttempts - 1]);
    }

    /** 默认 8 次（1 次首投 + 7 次重试）。 */
    public static int defaultMaxAttempts() {
        return RETRY_MINUTES.length + 1;
    }

    /** ±20% 抖动；random 取值 [0,1)。 */
    public static Duration jitter(Duration base, double random) {
        double factor = 0.8 + Math.min(0.999_999, Math.max(0, random)) * 0.4;
        return Duration.ofMillis(Math.max(1000L, (long) (base.toMillis() * factor)));
    }
}
