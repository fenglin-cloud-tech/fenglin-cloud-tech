package com.fenglin.cloud.crm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Channel;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ChannelRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.FulfillRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniOrder;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniOrderRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniRouteRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniSplitRequest;
import com.fenglin.cloud.crm.service.CrmRetailOmniService;

/**
 * 全渠道订单接口：渠道、接入、路由、拆单、发货与自提核销。
 * 权限点：crm:omni:read/write/split/fulfill。
 */
@Tag(name = "客户关系 · CrmOmni")
@RestController
@RequestMapping({"/api/v1/crm/omni", "/api/crm/omni"})
public class CrmOmniController {

    private final CrmRetailOmniService omniService;

    public CrmOmniController(CrmRetailOmniService omniService) {
        this.omniService = omniService;
    }

    @GetMapping("/channels")
    @RequirePermission({"crm:omni:read"})
    public ApiResponse<List<Channel>> channels() {
        return ApiResponse.ok(omniService.channels());
    }

    /**
     * 创建渠道，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 渠道
     */
    @PostMapping("/channels")
    @RequirePermission({"crm:omni:write"})
    public ApiResponse<Channel> createChannel(@Valid @RequestBody ChannelRequest request) {
        return ApiResponse.ok(omniService.createChannel(request));
    }

    @GetMapping("/orders")
    @RequirePermission({"crm:omni:read"})
    public ApiResponse<List<OmniOrder>> orders(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(omniService.orders(keyword, status));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/orders")
    @RequirePermission({"crm:omni:write"})
    public ApiResponse<OmniOrder> accept(@Valid @RequestBody OmniOrderRequest request) {
        return ApiResponse.ok(omniService.accept(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/orders/{orderId}")
    @RequirePermission({"crm:omni:read"})
    public ApiResponse<OmniOrder> order(@PathVariable String orderId) {
        return ApiResponse.ok(omniService.order(orderId));
    }

    @PostMapping("/orders/{orderId}/route")
    @RequirePermission({"crm:omni:write"})
    public ApiResponse<OmniOrder> route(@PathVariable String orderId,
                                        @Valid @RequestBody(required = false) OmniRouteRequest request) {
        return ApiResponse.ok(omniService.route(orderId, request));
    }

    @PostMapping("/orders/{orderId}/split")
    @RequirePermission({"crm:omni:split"})
    public ApiResponse<OmniOrder> split(@PathVariable String orderId,
                                        @Valid @RequestBody OmniSplitRequest request) {
        return ApiResponse.ok(omniService.split(orderId, request));
    }

    @PostMapping("/fulfillments/{fulfillmentId}/ship")
    @RequirePermission({"crm:omni:fulfill"})
    public ApiResponse<OmniOrder> ship(@PathVariable String fulfillmentId,
                                       @Valid @RequestBody(required = false) FulfillRequest request) {
        return ApiResponse.ok(omniService.ship(fulfillmentId, request));
    }

    /**
     * 处理相关数据，入参依次为fulfillmentId 入参。
     *
     * @param fulfillmentId fulfillmentId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/fulfillments/{fulfillmentId}/ready-pickup")
    @RequirePermission({"crm:omni:fulfill"})
    public ApiResponse<OmniOrder> readyPickup(@PathVariable String fulfillmentId) {
        return ApiResponse.ok(omniService.readyPickup(fulfillmentId));
    }

    /**
     * 核验相关数据，入参依次为编码。
     *
     * @param pickupCode 编码
     *
     * @return 相关数据
     */
    @PostMapping("/pickup/{pickupCode}/verify")
    @RequirePermission({"crm:omni:fulfill"})
    public ApiResponse<OmniOrder> verifyPickup(@PathVariable String pickupCode) {
        return ApiResponse.ok(omniService.verifyPickup(pickupCode));
    }
}
