package com.fenglin.cloud.scm;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.tenant.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 供应链服务间内部接口：向制造域（fl-mom）提供只读库存快照，用于 MRP 净需求计算。
 * 不经过用户端网关，调用方通过受信头携带租户；禁止跨租户读取。
 */
@RestController
@RequestMapping("/internal/scm")
public class ScmInternalController {

    private final ScmInventoryService inventoryService;

    public ScmInternalController(ScmInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/stock-snapshot")
    public ApiResponse<List<ScmDtos.StockSnapshot>> stockSnapshot(
            @RequestParam(required = false) String tenantId) {
        String contextTenant = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = contextTenant;
        } else if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden("内部库存快照接口不允许跨租户读取");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return ApiResponse.ok(inventoryService.stockSnapshot(tenantId));
    }
}
