package com.fenglin.tenant.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.tenant.service.GatewayConfigService;
import com.fenglin.tenant.web.dto.GatewayDtos.SnapshotView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网关控制面内部接口：网关每 1 秒拉取已发布路由与启用规则快照，version 变化即热刷新。
 * 仅限内网直连 tenant-service，不经过网关对外暴露。
 */
@RestController
@RequestMapping("/internal/v1/gateway")
public class InternalGatewayController {

    private final GatewayConfigService gatewayConfigService;

    public InternalGatewayController(GatewayConfigService gatewayConfigService) {
        this.gatewayConfigService = gatewayConfigService;
    }

    @GetMapping("/snapshot")
    public ApiResponse<SnapshotView> snapshot() {
        return ApiResponse.success(gatewayConfigService.snapshot());
    }
}
