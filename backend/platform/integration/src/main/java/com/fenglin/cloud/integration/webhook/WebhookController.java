package com.fenglin.cloud.integration.webhook;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.integration.support.IdempotencyService;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.Paged;
import com.fenglin.cloud.integration.webhook.WebhookDtos.DeliveryView;
import com.fenglin.cloud.integration.webhook.WebhookDtos.SubscriptionRequest;
import com.fenglin.cloud.integration.webhook.WebhookDtos.SubscriptionView;

/**
 * Webhook 订阅与投递 API（契约 Webhook 3 个 operation）。
 */
@Tag(name = "集成中台 · Webhook")
@RestController
@RequestMapping({"/api/v1/admin/connectors", "/api/admin/connectors"})
public class WebhookController {

    private final WebhookService service;
    private final IdempotencyService idempotency;
    private final Json json;

    public WebhookController(WebhookService service, IdempotencyService idempotency, Json json) {
        this.service = service;
        this.idempotency = idempotency;
        this.json = json;
    }

    /**
     * 查询列表相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    @GetMapping("/instances/{instanceId}/webhooks")
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Map<String, Object>> list(@PathVariable String instanceId) {
        List<SubscriptionView> items = service.list(instanceId);
        return ApiResponse.ok(Map.of("items", items));
    }

    @PostMapping("/instances/{instanceId}/webhooks")
    @RequirePermission({"admin.connector.write"})
    public ResponseEntity<ApiResponse<SubscriptionView>> create(
            @PathVariable String instanceId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody SubscriptionRequest request) {
        String idempotencyKey = idempotency.requireKey(key);
        SubscriptionView view = service.create(instanceId, request);
        idempotency.remember("connector.webhook.create:" + instanceId, idempotencyKey,
                json.write(request), view.subscriptionId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(view));
    }

    @GetMapping("/webhook-deliveries")
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Paged<DeliveryView>> deliveries(
            @RequestParam(required = false) String subscriptionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.listDeliveries(subscriptionId, status,
                Pages.page(page, 1), Pages.size(size, 20)));
    }

    @PostMapping("/webhook-deliveries/{deliveryId}/replay")
    @RequirePermission({"admin.connector.write"})
    public ResponseEntity<ApiResponse<DeliveryView>> replay(
            @PathVariable String deliveryId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        idempotency.requireKey(key);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(service.replayDelivery(deliveryId)));
    }
}
