package com.fenglin.cloud.eventbus.service.impl;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

/**
 * 本地/私有化 HTTP 事件总线适配器：把 Outbox 中的事件信封投递到订阅方内部事件端点，
 * 用于未接入 Kafka 但需要跨服务消费事件的部署形态（P1 本地联调与私有化小规模场景）。
 *
 * <p>投递失败抛出异常，由 Outbox 中继按退避策略重试；事件 id 随请求头透传，消费端据此幂等。</p>
 */
public class HttpEventTransport implements EventTransport {

    private static final Logger log = LoggerFactory.getLogger(HttpEventTransport.class);

    private final List<String> subscribers;
    private final RestClient restClient;

    public HttpEventTransport(List<String> subscribers, long timeoutMillis) {
        this(subscribers, timeoutMillis, null);
    }

    public HttpEventTransport(List<String> subscribers, long timeoutMillis,
                              ServiceTokenService
                                      serviceTokenService) {
        this.subscribers = subscribers == null ? List.of() : List.copyOf(subscribers);
        Duration timeout = Duration.ofMillis(Math.max(100, timeoutMillis));
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        var builder = RestClient.builder().requestFactory(factory);
        if (serviceTokenService != null) {
            builder.requestInterceptor(new com.fenglin.cloud.common.serviceauth
                    .ServiceAuthInterceptor(serviceTokenService));
        }
        this.restClient = builder.build();
    }

    @Override
    public void send(OutboxMessage message) {
        if (subscribers.isEmpty()) {
            log.debug("[eventbus-http] 未配置订阅方，跳过投递 eventId={}", message.id());
            return;
        }
        for (String subscriber : subscribers) {
            restClient.post()
                    .uri(subscriber)
                    .header("X-FL-Event-Id", message.id())
                    .header("X-FL-Event-Topic", message.topic())
                    .header("X-FL-Tenant", message.tenantId() == null ? "" : message.tenantId())
                    .header("X-FL-User", "event-relay")
                    .header("X-FL-User-Name", encodedUserName())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(message.payload())
                    .retrieve()
                    .toBodilessEntity();
            // 逐条投递日志降到 DEBUG：写压测下这里是 200 万行/分钟级别的日志（每条事件 1 行 × 订阅方数），
            // 既拖慢中继本身，也把磁盘 IO 抢走。需要排障时用 --logging.level.com.fenglin.cloud.eventbus=DEBUG 打开。
            log.debug("[eventbus-http] 已投递 eventId={} topic={} subscriber={}",
                    message.id(), message.topic(), subscriber);
        }
    }

    /**
     * HTTP 头只允许 ASCII；与网关保持一致，使用 b64: 前缀编码中文操作人，下游过滤器负责解码。
     */
    private static String encodedUserName() {
        return "b64:" + Base64.getEncoder()
                .encodeToString("事件中继".getBytes(StandardCharsets.UTF_8));
    }
}
