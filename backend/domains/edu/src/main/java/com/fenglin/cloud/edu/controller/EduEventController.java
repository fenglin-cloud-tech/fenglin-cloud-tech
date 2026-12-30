package com.fenglin.cloud.edu.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.edu.event.EduEventConsumer;

/**
 * 内部事件入口（不经用户端网关暴露）：接收 FIN 教育账单/收款/退费事件。
 */
@Tag(name = "教育 · EduEvent")
@RestController
@InternalEndpoint
public class EduEventController {

    private final EduEventConsumer consumer;

    EduEventController(EduEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
