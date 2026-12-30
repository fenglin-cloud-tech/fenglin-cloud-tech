package com.fenglin.cloud.tenant.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.tenant.event.BillingEventConsumer;

/**
 * 内部事件入口（不通过网关暴露）：订阅状态变更驱动租户停用/恢复/过期。
 */
@Tag(name = "租户 · TenantEvent")
@RestController
@InternalEndpoint
public class TenantEventController {

    private final BillingEventConsumer consumer;

    public TenantEventController(BillingEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
