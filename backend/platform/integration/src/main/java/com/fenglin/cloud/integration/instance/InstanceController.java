package com.fenglin.cloud.integration.instance;

import java.util.Optional;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.integration.instance.InstanceDtos.ConnectionTestRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.CreateRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.InstanceView;
import com.fenglin.cloud.integration.instance.InstanceDtos.RotateRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.RotateResult;
import com.fenglin.cloud.integration.instance.InstanceDtos.UpdateRequest;
import com.fenglin.cloud.integration.runtime.ConnectionTestService;
import com.fenglin.cloud.integration.support.IdempotencyService;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.Paged;

/**
 * 连接器实例与凭据 API（契约 Instance 6 个 operation）。
 */
@Tag(name = "集成中台 · Instance")
@RestController
@RequestMapping({"/api/v1/admin/connectors/instances", "/api/admin/connectors/instances"})
public class InstanceController {

    private final InstanceService service;
    private final ConnectionTestService connectionTestService;
    private final IdempotencyService idempotency;
    private final Json json;

    public InstanceController(InstanceService service, ConnectionTestService connectionTestService,
                              IdempotencyService idempotency, Json json) {
        this.service = service;
        this.connectionTestService = connectionTestService;
        this.idempotency = idempotency;
        this.json = json;
    }

    @GetMapping
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Paged<InstanceView>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String connectorCode,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.list(status, connectorCode,
                Pages.page(page, 1), Pages.size(size, 20)));
    }

    @PostMapping
    @RequirePermission({"admin.connector.write"})
    public ResponseEntity<ApiResponse<InstanceView>> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CreateRequest request) {
        String idempotencyKey = idempotency.requireKey(key);
        String body = json.write(request);
        Optional<String> replay = idempotency.replay("connector.instance.create",
                idempotencyKey, body);
        if (replay.isPresent()) {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.ok(service.get(replay.get())));
        }
        InstanceView view = service.create(request);
        idempotency.remember("connector.instance.create", idempotencyKey, body,
                view.instanceId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(view));
    }

    /**
     * 获取相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    @GetMapping("/{instanceId}")
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<InstanceView> get(@PathVariable String instanceId) {
        return ApiResponse.ok(service.get(instanceId));
    }

    @PutMapping("/{instanceId}")
    @RequirePermission({"admin.connector.write"})
    public ApiResponse<InstanceView> update(
            @PathVariable String instanceId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody UpdateRequest request) {
        idempotency.requireKey(key);
        return ApiResponse.ok(service.update(instanceId, request));
    }

    @DeleteMapping("/{instanceId}")
    @RequirePermission({"admin.connector.write"})
    public ResponseEntity<Void> disable(
            @PathVariable String instanceId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        idempotency.requireKey(key);
        service.disable(instanceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{instanceId}/test-connection")
    @RequirePermission({"admin.connector.read"})
    public ResponseEntity<ApiResponse<?>> testConnection(
            @PathVariable String instanceId,
            @Valid @RequestBody(required = false) ConnectionTestRequest request) {
        return connectionTestService.test(instanceId, request);
    }

    @PostMapping("/{instanceId}/credentials/rotate")
    @RequirePermission({"admin.connector.write"})
    public ApiResponse<RotateResult> rotate(
            @PathVariable String instanceId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody RotateRequest request) {
        idempotency.requireKey(key);
        return ApiResponse.ok(service.rotate(instanceId, request));
    }
}
