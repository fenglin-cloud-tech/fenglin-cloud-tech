package com.fenglin.cloud.integration.mapping;


import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import com.fenglin.cloud.integration.mapping.MappingDtos.MappingPreview;
import com.fenglin.cloud.integration.mapping.MappingDtos.PreviewRequest;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.ValidationResult;
import com.fenglin.cloud.integration.support.IdempotencyService;
import com.fenglin.cloud.integration.support.Json;

/**
 * 字段映射 API（契约 Mapping 4 个 operation）。
 */
@Tag(name = "集成中台 · Mapping")
@RestController
@RequestMapping({
        "/api/v1/admin/connectors/instances/{instanceId}/mappings/{objectCode}",
        "/api/admin/connectors/instances/{instanceId}/mappings/{objectCode}"})
/**
 * 集成平台接口层：映射相关端点的入参校验与统一返回体封装。
 */
@RequirePermission({"admin.connector.write"})
public class MappingController {

    private final MappingService service;
    private final IdempotencyService idempotency;
    private final Json json;

    public MappingController(MappingService service, IdempotencyService idempotency, Json json) {
        this.service = service;
        this.idempotency = idempotency;
        this.json = json;
    }

    @PutMapping
    public ApiResponse<MappingDocument> save(
            @PathVariable String instanceId, @PathVariable String objectCode,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody MappingDocument document) {
        String idempotencyKey = idempotency.requireKey(key);
        MappingDocument result = service.save(instanceId, objectCode, document);
        idempotency.remember("connector.mapping.save:" + instanceId + ":" + objectCode,
                idempotencyKey, json.write(document), instanceId);
        return ApiResponse.ok(result);
    }

    @GetMapping
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<MappingDocument> get(@PathVariable String instanceId,
                                            @PathVariable String objectCode,
                                            @RequestParam(required = false) String direction) {
        return ApiResponse.ok(service.active(instanceId, objectCode, direction));
    }

    @PostMapping("/preview")
    public ApiResponse<MappingPreview> preview(@PathVariable String instanceId,
                                               @PathVariable String objectCode,
                                               @Valid @RequestBody(required = false) PreviewRequest request) {
        return ApiResponse.ok(service.preview(instanceId, objectCode,
                request == null ? new PreviewRequest(20, "INBOUND", null) : request));
    }

    @PostMapping("/validate")
    public ApiResponse<ValidationResult> validate(@PathVariable String instanceId,
                                                  @PathVariable String objectCode,
                                                  @RequestParam(required = false) String direction) {
        return ApiResponse.ok(service.validate(instanceId, objectCode, direction));
    }
}
