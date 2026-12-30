package com.fenglin.cloud.crm.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ApproveRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ChannelOrder;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.ChannelOrderRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Dealer;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.DealerPage;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.DealerRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.InventoryItem;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.InventoryReportRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Policy;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PolicyRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.PortalView;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RebateRule;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RebateRuleRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.RejectRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.Settlement;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.SettlementRequest;
import com.fenglin.cloud.crm.dto.CrmChannelDtos.SuspendRequest;
import com.fenglin.cloud.crm.service.CrmChannelService;

/**
 * 渠道与经销对外接口，契约见 ecosystem/contracts/openapi/crm.yaml。
 * 权限点：crm:channel:read/write/settle。
 */
@Tag(name = "客户关系 · CrmChannel")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmChannelController {

    private final CrmChannelService channelService;

    public CrmChannelController(CrmChannelService channelService) {
        this.channelService = channelService;
    }

    // ---------------------------------------------------------------- 经销商

    @GetMapping("/channel/dealers")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<DealerPage> dealers(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String level,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(channelService.dealers(keyword, status, level, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/channel/dealers")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Dealer> createDealer(@Valid @RequestBody DealerRequest request) {
        return ApiResponse.ok(channelService.createDealer(request));
    }

    /**
     * 处理相关数据，入参依次为dealerId 入参。
     *
     * @param dealerId dealerId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/channel/dealers/{dealerId}")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<Dealer> dealer(@PathVariable String dealerId) {
        return ApiResponse.ok(channelService.dealer(dealerId));
    }

    @PutMapping("/channel/dealers/{dealerId}")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Dealer> updateDealer(@PathVariable String dealerId,
                                            @Valid @RequestBody DealerRequest request) {
        return ApiResponse.ok(channelService.updateDealer(dealerId, request));
    }

    @PostMapping("/channel/dealers/{dealerId}/approve")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Dealer> approveDealer(@PathVariable String dealerId,
                                             @Valid @RequestBody(required = false) ApproveRequest request) {
        return ApiResponse.ok(channelService.approveDealer(dealerId, request));
    }

    @PostMapping("/channel/dealers/{dealerId}/reject")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Dealer> rejectDealer(@PathVariable String dealerId,
                                            @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(channelService.rejectDealer(dealerId, request));
    }

    @PostMapping("/channel/dealers/{dealerId}/suspend")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Dealer> suspendDealer(@PathVariable String dealerId,
                                             @Valid @RequestBody SuspendRequest request) {
        return ApiResponse.ok(channelService.suspendDealer(dealerId, request));
    }

    /**
     * 处理相关数据，入参依次为dealerId 入参。
     *
     * @param dealerId dealerId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/channel/dealers/{dealerId}/portal")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<PortalView> dealerPortal(@PathVariable String dealerId) {
        return ApiResponse.ok(channelService.portal(dealerId));
    }

    // ---------------------------------------------------------------- 渠道政策与价格

    @GetMapping("/channel/policies")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<List<Policy>> policies(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String dealerLevel) {
        return ApiResponse.ok(channelService.policies(keyword, status, dealerLevel));
    }

    /**
     * 创建策略，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 策略
     */
    @PostMapping("/channel/policies")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<Policy> createPolicy(@Valid @RequestBody PolicyRequest request) {
        return ApiResponse.ok(channelService.createPolicy(request));
    }

    /**
     * 处理策略，入参依次为策略。
     *
     * @param policyId 策略
     *
     * @return 策略
     */
    @GetMapping("/channel/policies/{policyId}")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<Policy> policy(@PathVariable String policyId) {
        return ApiResponse.ok(channelService.policy(policyId));
    }

    // ---------------------------------------------------------------- 返利规则与结算

    @GetMapping("/channel/rebate-rules")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<List<RebateRule>> rebateRules(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false)
                                                     String dealerLevel) {
        return ApiResponse.ok(channelService.rebateRules(status, dealerLevel));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/channel/rebate-rules")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<RebateRule> createRebateRule(@Valid @RequestBody RebateRuleRequest request) {
        return ApiResponse.ok(channelService.createRebateRule(request));
    }

    @GetMapping("/channel/rebate-settlements")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<Map<String, Object>> settlements(@RequestParam(required = false)
                                                        String keyword,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false)
                                                        String dealerId,
                                                        @RequestParam(required = false) String page,
                                                        @RequestParam(required = false)
                                                        String size) {
        return ApiResponse.ok(channelService.settlements(keyword, status, dealerId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/channel/rebate-settlements")
    @RequirePermission({"crm:channel:settle"})
    public ApiResponse<Settlement> createSettlement(@Valid @RequestBody SettlementRequest request) {
        return ApiResponse.ok(channelService.createSettlement(request));
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/channel/rebate-settlements/{settlementId}")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<Settlement> settlement(@PathVariable String settlementId) {
        return ApiResponse.ok(channelService.settlement(settlementId));
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/channel/rebate-settlements/{settlementId}/settle")
    @RequirePermission({"crm:channel:settle"})
    public ApiResponse<Settlement> settle(@PathVariable String settlementId) {
        return ApiResponse.ok(channelService.settle(settlementId));
    }

    // ---------------------------------------------------------------- 渠道订单

    @GetMapping("/channel/orders")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<Map<String, Object>> orders(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String dealerId,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(channelService.orders(keyword, status, dealerId, page, size));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/channel/orders")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<ChannelOrder> createOrder(@Valid @RequestBody ChannelOrderRequest request) {
        return ApiResponse.ok(channelService.createOrder(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/channel/orders/{orderId}")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<ChannelOrder> order(@PathVariable String orderId) {
        return ApiResponse.ok(channelService.order(orderId));
    }

    /**
     * 确认订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/channel/orders/{orderId}/confirm")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<ChannelOrder> confirmOrder(@PathVariable String orderId) {
        return ApiResponse.ok(channelService.confirmOrder(orderId));
    }

    // ---------------------------------------------------------------- 渠道库存上报

    @GetMapping("/channel/inventory-reports")
    @RequirePermission({"crm:channel:read"})
    public ApiResponse<List<InventoryItem>> inventoryReports(
            @RequestParam(required = false) String dealerId,
            @RequestParam(required = false) String limit) {
        return ApiResponse.ok(channelService.inventoryReports(dealerId, limit));
    }

    @PostMapping("/channel/inventory-reports")
    @RequirePermission({"crm:channel:write"})
    public ApiResponse<List<InventoryItem>> reportInventory(
            @Valid @RequestBody InventoryReportRequest request) {
        return ApiResponse.ok(channelService.reportInventory(request));
    }
}
