package com.fenglin.cloud.eam.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.service.EamInternalService;
import com.fenglin.cloud.eam.service.EamInternalService.SourceAssetIssueRequest;
import com.fenglin.cloud.eam.service.EamInternalService.SourceWorkOrderRequest;

/**
 * 资产内部接口：供 OAC 把「报修」转为 EAM 工单、把「资产领用」转为 EAM 领用。
 * 均以 {@code (sourceType, sourceRef)} 幂等。
 */
@Tag(name = "设备资产 · EamInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/eam", "/api/internal/eam"})
public class EamInternalController {

    private final EamInternalService internalService;

    public EamInternalController(EamInternalService internalService) {
        this.internalService = internalService;
    }

    @PostMapping("/work-orders")
    public ApiResponse<Map<String, Object>> createWorkOrder(
            @Valid @RequestBody SourceWorkOrderRequest request) {
        String tenantId = TenantContext.requireTenantId();
        return ApiResponse.ok(internalService.createWorkOrder(tenantId, request));
    }

    /**
     * 关闭订单，入参依次为订单。
     *
     * @param workOrderId 待关闭的 EAM 工单标识
     *
     * @return 工单闭环结果
     */
    @PostMapping("/work-orders/{workOrderId}/close")
    public ApiResponse<Map<String, Object>> closeWorkOrder(@PathVariable String workOrderId) {
        String tenantId = TenantContext.requireTenantId();
        return ApiResponse.ok(internalService.closeWorkOrder(tenantId, workOrderId));
    }

    @PostMapping("/assets/{assetId}/issue")
    public ApiResponse<Map<String, Object>> issueAsset(@PathVariable String assetId,
                                                       @Valid @RequestBody SourceAssetIssueRequest request) {
        String tenantId = TenantContext.requireTenantId();
        return ApiResponse.ok(internalService.issueAsset(tenantId, assetId, request));
    }
}
