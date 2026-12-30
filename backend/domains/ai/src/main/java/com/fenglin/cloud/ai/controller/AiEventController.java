package com.fenglin.cloud.ai.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.ai.dto.AiDtos.EventIngestResult;
import com.fenglin.cloud.ai.event.AiEventConsumer;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;

/**
 * 内部事件入口：供事件总线 HTTP 适配器投递领域事件，不通过用户端网关暴露。
 * 租户上下文由事件信封携带的 X-FL-Tenant 头恢复，消费端按事件 ID 幂等。
 */
@Tag(name = "智能助手 · AiEvent")
@RestController
@InternalEndpoint
public class AiEventController {

    private final AiEventConsumer consumer;

    public AiEventController(AiEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<EventIngestResult> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
