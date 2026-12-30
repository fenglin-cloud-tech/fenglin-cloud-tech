package com.fenglin.cloud.iam.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.iam.service.SeatQuotaService;

/**
 * 集群内席位用量（billing 快照/tenant 权益展示调用）。
 */
@Tag(name = "身份与权限 · IamInternal")
@RestController
@InternalEndpoint
public class IamInternalController {

    private final SeatQuotaService seatQuotaService;

    public IamInternalController(SeatQuotaService seatQuotaService) {
        this.seatQuotaService = seatQuotaService;
    }

    @GetMapping({
            "/api/v1/internal/iam/tenants/{tenantId}/seat-usage",
            "/api/internal/iam/tenants/{tenantId}/seat-usage"})
    /**
     * 处理席位用量，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 席位用量
     */
    public ApiResponse<Map<String, Object>> seatUsage(@PathVariable String tenantId) {
        SeatQuotaService.SeatUsage usage = seatQuotaService.usage(tenantId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("activeSeats", usage.activeSeats());
        data.put("seatQuota", usage.seatQuota());
        data.put("seatAvailable", usage.seatQuota() < 0 || usage.activeSeats() < usage.seatQuota());
        data.put("entitlementVersion", usage.entitlementVersion());
        data.put("planCode", usage.planCode());
        data.put("subscriptionStatus", usage.subscriptionStatus());
        data.put("fallback", usage.fallback());
        return ApiResponse.ok(data);
    }
}
