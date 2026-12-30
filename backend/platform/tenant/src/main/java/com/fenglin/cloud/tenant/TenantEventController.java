package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 内部事件入口（不通过网关暴露）：订阅状态变更驱动租户停用/恢复/过期。
 */
@RestController
public class TenantEventController {

    private final BillingEventConsumer consumer;

    public TenantEventController(BillingEventConsumer consumer) {
        this.consumer = consumer;
    }

    @PostMapping("/internal/events")
    public ApiResponse<Map<String, Object>> ingest(
            @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
        return ApiResponse.ok(consumer.ingest(body, topic));
    }
}
