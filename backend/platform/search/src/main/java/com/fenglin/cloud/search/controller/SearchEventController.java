package com.fenglin.cloud.search.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.search.event.SearchIndexEventConsumer;

/**
 * 内部事件入口：由 Kafka/HTTP 事件适配器投递领域事件，不通过用户端网关暴露。
 * 租户上下文由事件信封或 X-FL-Tenant 头恢复，消费按 eventId 与 docId+version 双幂等。
 */
@Tag(name = "统一搜索 · SearchEvent")
@RestController
@InternalEndpoint
public class SearchEventController {

    private final SearchIndexEventConsumer consumer;

    public SearchEventController(SearchIndexEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
