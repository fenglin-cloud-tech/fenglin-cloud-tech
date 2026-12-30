package com.fenglin.cloud.integration.webhook;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * HTTP Webhook 投递：连接 2s / 读 5s（可配 1~15s），不跟随 3xx（防 SSRF），
 * 只记录状态码与前 512 字节脱敏摘要（设计 02 §7.1）。
 */
@Component
public class HttpWebhookSender implements WebhookSender {

    private final HttpClient httpClient;

    public HttpWebhookSender(@Qualifier("integrationHttpClient") HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public SendResult send(String url, Map<String, String> headers, String body, int timeoutMs) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(Math.min(15000, Math.max(1000, timeoutMs))))
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(builder::header);
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status / 100 == 2) {
                return new SendResult(true, status, null, false);
            }
            String summary = response.body() == null ? ""
                    : response.body().substring(0, Math.min(512, response.body().length()));
            boolean retryable = status == 408 || status == 429 || status >= 500;
            return new SendResult(false, status, "HTTP " + status + "：" + summary, retryable);
        } catch (IOException ex) {
            return new SendResult(false, 0, "网络异常：" + ex.getClass().getSimpleName(), true);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new SendResult(false, 0, "投递被中断", true);
        }
    }
}
