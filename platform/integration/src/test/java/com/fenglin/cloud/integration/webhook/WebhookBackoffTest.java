package com.fenglin.cloud.integration.webhook;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 8 次退避与熔断阈值（AC-02-07）。
 */
class WebhookBackoffTest {

    @Test
    void followsEightAttemptSchedule() {
        assertEquals(Duration.ofMinutes(1), WebhookBackoff.delayAfterFailure(1));
        assertEquals(Duration.ofMinutes(5), WebhookBackoff.delayAfterFailure(2));
        assertEquals(Duration.ofMinutes(30), WebhookBackoff.delayAfterFailure(3));
        assertEquals(Duration.ofMinutes(120), WebhookBackoff.delayAfterFailure(4));
        assertEquals(Duration.ofMinutes(360), WebhookBackoff.delayAfterFailure(5));
        assertEquals(Duration.ofMinutes(1440), WebhookBackoff.delayAfterFailure(6));
        assertEquals(Duration.ofMinutes(1440), WebhookBackoff.delayAfterFailure(7));
        assertEquals(Duration.ZERO, WebhookBackoff.delayAfterFailure(8));
        assertEquals(8, WebhookBackoff.defaultMaxAttempts());
    }

    @Test
    void appliesTwentyPercentJitter() {
        Duration base = Duration.ofMinutes(10);
        assertEquals(Duration.ofMinutes(8), WebhookBackoff.jitter(base, 0.0));
        Duration upper = WebhookBackoff.jitter(base, 0.999_999);
        assertTrue(upper.compareTo(Duration.ofMinutes(11).plusSeconds(59)) >= 0
                && upper.compareTo(Duration.ofMinutes(12)) <= 0);
        Duration middle = WebhookBackoff.jitter(base, 0.5);
        assertTrue(middle.toMinutes() >= 9 && middle.toMinutes() <= 11);
    }

    @Test
    void pausesAfterTwentyConsecutiveFailures() {
        WebhookCircuitBreaker breaker = new WebhookCircuitBreaker();
        boolean paused = false;
        for (int i = 0; i < 20; i++) {
            paused = breaker.recordFailure("sub-1", 20, 300);
        }
        assertTrue(paused);
        assertEquals(20, breaker.consecutiveFailures("sub-1"));
        breaker.recordSuccess("sub-1");
        assertEquals(0, breaker.consecutiveFailures("sub-1"));
        breaker.reset("sub-1");
        assertFalse(breaker.recordFailure("sub-1", 20, 300));
    }

    @Test
    void pausesWhenSuccessRateBelowHalf() {
        WebhookCircuitBreaker breaker = new WebhookCircuitBreaker();
        breaker.recordSuccess("sub-2");
        breaker.recordSuccess("sub-2");
        breaker.recordFailure("sub-2", 100, 300);
        breaker.recordFailure("sub-2", 100, 300);
        assertTrue(breaker.recordFailure("sub-2", 100, 300));
    }

    @Test
    void verifiesSignatureAndTimestampWindow() {
        String body = "{\"id\":\"evt_1\"}";
        long timestamp = System.currentTimeMillis() / 1000;
        String header = WebhookSigner.header("secret", timestamp, body);
        assertTrue(WebhookSigner.verify("secret", header, timestamp, body, 300));
        assertFalse(WebhookSigner.verify("other", header, timestamp, body, 300));
        assertFalse(WebhookSigner.verify("secret", header, timestamp - 1000, body, 300));
    }
}
