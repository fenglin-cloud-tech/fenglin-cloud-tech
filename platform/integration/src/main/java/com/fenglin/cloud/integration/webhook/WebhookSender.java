package com.fenglin.cloud.integration.webhook;

import java.util.Map;

/**
 * Webhook 发送通道（可替换为测试桩）。
 */
public interface WebhookSender {

    record SendResult(boolean success, int httpStatus, String error, boolean retryable) {
    }

    SendResult send(String url, Map<String, String> headers, String body, int timeoutMs);
}
