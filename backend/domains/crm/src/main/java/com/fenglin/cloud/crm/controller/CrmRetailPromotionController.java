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
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceCalcRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PriceCalcResult;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Promotion;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PromotionRequest;
import com.fenglin.cloud.crm.service.CrmRetailPromotionService;

/**
 * 促销、价格与优惠分摊接口。权限点：crm:promo:read/write。
 */
@Tag(name = "客户关系 · CrmRetailPromotion")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmRetailPromotionController {

    private final CrmRetailPromotionService promotionService;

    public CrmRetailPromotionController(CrmRetailPromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @GetMapping("/promotions")
    @RequirePermission({"crm:promo:read"})
    public ApiResponse<List<Promotion>> promotions(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String storeId) {
        return ApiResponse.ok(promotionService.promotions(status, storeId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/promotions")
    @RequirePermission({"crm:promo:write"})
    public ApiResponse<Promotion> create(@Valid @RequestBody PromotionRequest request) {
        return ApiResponse.ok(promotionService.create(request));
    }

    /**
     * 处理相关数据，入参依次为promotionId 入参。
     *
     * @param promotionId promotionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/promotions/{promotionId}")
    @RequirePermission({"crm:promo:read"})
    public ApiResponse<Promotion> promotion(@PathVariable String promotionId) {
        return ApiResponse.ok(promotionService.promotion(promotionId));
    }

    /**
     * 发布相关数据，入参依次为promotionId 入参。
     *
     * @param promotionId promotionId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/promotions/{promotionId}/publish")
    @RequirePermission({"crm:promo:write"})
    public ApiResponse<Promotion> publish(@PathVariable String promotionId) {
        return ApiResponse.ok(promotionService.publish(promotionId));
    }

    /**
     * 计算相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/pricing/calculate")
    @RequirePermission({"crm:promo:read"})
    public ApiResponse<PriceCalcResult> calculate(@Valid @RequestBody PriceCalcRequest request) {
        return ApiResponse.ok(promotionService.calculate(request));
    }
}
