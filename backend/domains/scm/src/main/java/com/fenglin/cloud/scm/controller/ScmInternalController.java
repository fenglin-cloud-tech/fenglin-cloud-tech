package com.fenglin.cloud.scm.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.scm.dto.ScmCrossDomainDtos;
import com.fenglin.cloud.scm.dto.ScmDtos;
import com.fenglin.cloud.scm.service.ScmInventoryService;

/**
 * 供应链服务间内部接口：
 * <ul>
 *   <li>{@code /internal/scm/stock-snapshot}：向制造域（fl-mom）提供只读库存快照；</li>
 *   <li>{@code /api/internal/scm/**}：供 CRM 按预留做库存分配、发货出库、退货入库与释放。</li>
 * </ul>
 * 不经过用户端网关，调用方通过受信头携带租户；禁止跨租户读取/写入。
 */
@Tag(name = "供应链 · ScmInternal")
@RestController
@InternalEndpoint
public class ScmInternalController {

    private final ScmInventoryService inventoryService;

    public ScmInternalController(ScmInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping({"/internal/v1/scm/stock-snapshot", "/internal/scm/stock-snapshot"})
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

    @PostMapping({"/api/v1/internal/scm/stock-reservations", "/api/internal/scm/stock-reservations"})
    public ApiResponse<Map<String, Object>> reserve(
            @Valid @RequestBody ScmCrossDomainDtos.ReserveBatch request) {
        return ApiResponse.ok(inventoryService.reserveForSource(request));
    }

    @PostMapping({"/api/v1/internal/scm/stock-issues", "/api/internal/scm/stock-issues"})
    public ApiResponse<Map<String, Object>> issue(
            @Valid @RequestBody ScmCrossDomainDtos.IssueBatch request) {
        return ApiResponse.ok(inventoryService.issueFromReservation(request));
    }

    @PostMapping({"/api/v1/internal/scm/stock-returns", "/api/internal/scm/stock-returns"})
    public ApiResponse<Map<String, Object>> stockReturn(
            @Valid @RequestBody ScmCrossDomainDtos.ReturnBatch request) {
        return ApiResponse.ok(inventoryService.stockReturn(request));
    }

    @PostMapping({"/api/v1/internal/scm/stock-reservations/release", "/api/internal/scm/stock-reservations/release"})
    public ApiResponse<Map<String, Object>> release(
            @Valid @RequestBody ScmCrossDomainDtos.ReleaseRequest request) {
        return ApiResponse.ok(inventoryService.releaseBySource(request));
    }
}
