package com.fenglin.cloud.tenant.customization;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationDraft;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationList;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationView;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.RollbackRequest;
import com.fenglin.cloud.tenant.suite.SuiteJson;

/**
 * 租户级套件自定义 API（contracts/suite-factory.openapi.yaml · Customization）。
 */
@Tag(name = "租户 · Customization")
@RestController
@RequestMapping({
        "/api/v1/admin/tenants/{tenantId}/suite-customizations",
        "/api/admin/tenants/{tenantId}/suite-customizations"})
/**
 * 租户平台接口层：租户定制相关端点的入参校验与统一返回体封装。
 */
public class CustomizationController {

    private final CustomizationService service;

    public CustomizationController(CustomizationService service) {
        this.service = service;
    }

    @GetMapping
    @RequirePermission({"admin.suite.customization.read"})
    public ApiResponse<CustomizationList> list(@PathVariable String tenantId,
                                               @RequestParam(required = false) String objectType) {
        return ApiResponse.ok(service.list(tenantId, objectType));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission({"admin.suite.customization.write"})
    public ApiResponse<CustomizationView> create(
            @PathVariable String tenantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CustomizationDraft draft) {
        requireKey(idempotencyKey);
        return ApiResponse.ok(service.create(tenantId, draft, idempotencyKey,
                SuiteJson.requestHash(draft)));
    }

    @GetMapping("/{customizationId}")
    @RequirePermission({"admin.suite.customization.read"})
    public ApiResponse<CustomizationView> get(@PathVariable String tenantId,
                                              @PathVariable String customizationId) {
        return ApiResponse.ok(service.get(tenantId, customizationId));
    }

    @PutMapping("/{customizationId}")
    @RequirePermission({"admin.suite.customization.write"})
    public ApiResponse<CustomizationView> update(
            @PathVariable String tenantId,
            @PathVariable String customizationId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CustomizationDraft draft) {
        requireKey(idempotencyKey);
        return ApiResponse.ok(service.update(tenantId, customizationId, draft, idempotencyKey,
                SuiteJson.requestHash(draft)));
    }

    @PostMapping("/{customizationId}/publish")
    @RequirePermission({"admin.suite.customization.write"})
    public ApiResponse<CustomizationView> publish(
            @PathVariable String tenantId,
            @PathVariable String customizationId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        requireKey(idempotencyKey);
        return ApiResponse.ok(service.publish(tenantId, customizationId, idempotencyKey,
                SuiteJson.sha256("publish:" + customizationId)));
    }

    @PostMapping("/{customizationId}/rollback")
    @RequirePermission({"admin.suite.customization.write"})
    public ApiResponse<CustomizationView> rollback(
            @PathVariable String tenantId,
            @PathVariable String customizationId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RollbackRequest request) {
        requireKey(idempotencyKey);
        if (request == null || request.targetVersion() == null) {
            throw SuiteFactoryErrors.manifestInvalid("targetVersion 为必填");
        }
        return ApiResponse.ok(service.rollback(tenantId, customizationId, request.targetVersion(),
                request.reason(), idempotencyKey, SuiteJson.requestHash(request)));
    }

    private static void requireKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 80) {
            throw SuiteFactoryErrors.manifestInvalid("Idempotency-Key 长度必须为 8~80");
        }
    }
}
