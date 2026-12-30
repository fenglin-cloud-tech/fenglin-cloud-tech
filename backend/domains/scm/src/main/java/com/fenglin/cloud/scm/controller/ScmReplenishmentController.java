package com.fenglin.cloud.scm.controller;

import java.util.List;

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
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecast;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecastDetail;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecastPage;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandHistory;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ForecastRunRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentPolicy;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentPolicyRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentRunRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentRunResult;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentSuggestion;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.SafetyStockPolicy;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.SafetyStockPolicyRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageAlert;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageScanRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageScanResult;
import com.fenglin.cloud.scm.service.ScmReplenishmentService;

/**
 * 需求计划与补货（SCM-05）对外接口，契约见 ecosystem/contracts/openapi/scm.yaml。
 * 权限点：scm:replenish:read/write/run。
 */
@Tag(name = "供应链 · ScmReplenishment")
@RestController
@RequestMapping({"/api/v1/scm", "/api/scm"})
public class ScmReplenishmentController {

    private final ScmReplenishmentService replenishmentService;

    public ScmReplenishmentController(ScmReplenishmentService replenishmentService) {
        this.replenishmentService = replenishmentService;
    }

    // ---------------------------------------------------------------- 需求历史与预测

    @GetMapping("/demand-history")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<List<DemandHistory>> history(
            @RequestParam(required = false) String materialId,
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String periodNo) {
        return ApiResponse.ok(replenishmentService.history(materialId, warehouseId, periodNo));
    }

    @GetMapping("/demand-forecasts")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<DemandForecastPage> forecasts(@RequestParam(required = false) String periodNo,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String warehouseId,
                                                     @RequestParam(required = false) String page,
                                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(replenishmentService.forecasts(periodNo, status, warehouseId, page,
                size));
    }

    /**
     * 处理预测，入参依次为预测。
     *
     * @param forecastId 预测
     *
     * @return 预测
     */
    @GetMapping("/demand-forecasts/{forecastId}")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<DemandForecastDetail> forecast(@PathVariable String forecastId) {
        return ApiResponse.ok(replenishmentService.forecastDetail(forecastId));
    }

    /**
     * 执行预测，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 预测
     */
    @PostMapping("/demand-forecasts/run")
    @RequirePermission({"scm:replenish:run"})
    public ApiResponse<DemandForecastDetail> runForecast(@Valid @RequestBody ForecastRunRequest request) {
        return ApiResponse.ok(replenishmentService.runForecast(request));
    }

    @PostMapping("/demand-forecasts/{forecastId}/accuracy")
    @RequirePermission({"scm:replenish:run"})
    public ApiResponse<DemandForecastDetail> recalculateAccuracy(
            @PathVariable String forecastId) {
        return ApiResponse.ok(replenishmentService.recalculateAccuracy(forecastId));
    }

    @PostMapping("/demand-forecasts/{forecastId}/confirm")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<DemandForecast> confirmForecast(
            @PathVariable String forecastId,
            @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(replenishmentService.confirmForecast(forecastId));
    }

    // ---------------------------------------------------------------- 安全库存与服务水平

    @GetMapping("/safety-stock-policies")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<List<SafetyStockPolicy>> safetyStocks(
            @RequestParam(required = false) String materialId,
            @RequestParam(required = false) String warehouseId) {
        return ApiResponse.ok(replenishmentService.safetyStocks(materialId, warehouseId));
    }

    @PostMapping("/safety-stock-policies")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<SafetyStockPolicy> upsertSafetyStock(
            @Valid @RequestBody SafetyStockPolicyRequest request) {
        return ApiResponse.ok(replenishmentService.upsertSafetyStock(request));
    }

    @PutMapping("/safety-stock-policies/{policyId}")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<SafetyStockPolicy> updateSafetyStock(
            @PathVariable String policyId,
            @Valid @RequestBody SafetyStockPolicyRequest request) {
        return ApiResponse.ok(replenishmentService.upsertSafetyStock(request));
    }

    @PostMapping("/safety-stock-policies/{policyId}/calculate")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<SafetyStockPolicy> recalculateSafetyStock(
            @PathVariable String policyId) {
        return ApiResponse.ok(replenishmentService.recalculateSafetyStock(policyId));
    }

    // ---------------------------------------------------------------- 补货策略

    @GetMapping("/replenishment-policies")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<List<ReplenishmentPolicy>> policies(
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(replenishmentService.policies(warehouseId, status, type));
    }

    @PostMapping("/replenishment-policies")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ReplenishmentPolicy> createPolicy(
            @Valid @RequestBody ReplenishmentPolicyRequest request) {
        return ApiResponse.ok(replenishmentService.createPolicy(request));
    }

    @PutMapping("/replenishment-policies/{policyId}")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ReplenishmentPolicy> updatePolicy(
            @PathVariable String policyId,
            @Valid @RequestBody ReplenishmentPolicyRequest request) {
        return ApiResponse.ok(replenishmentService.updatePolicy(policyId, request));
    }

    // ---------------------------------------------------------------- 补货与调拨建议

    @GetMapping("/replenishment-suggestions")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<List<ReplenishmentSuggestion>> suggestions(
            @RequestParam(required = false) String periodNo,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String warehouseId) {
        return ApiResponse.ok(replenishmentService.suggestions(periodNo, type, status, warehouseId));
    }

    @PostMapping("/replenishment/run")
    @RequirePermission({"scm:replenish:run"})
    public ApiResponse<ReplenishmentRunResult> runReplenishment(
            @Valid @RequestBody(required = false) ReplenishmentRunRequest request) {
        return ApiResponse.ok(replenishmentService.runReplenishment(request));
    }

    @PostMapping("/replenishment-suggestions/{suggestionId}/accept")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ReplenishmentSuggestion> acceptSuggestion(
            @PathVariable String suggestionId) {
        return ApiResponse.ok(replenishmentService.acceptSuggestion(suggestionId));
    }

    @PostMapping("/replenishment-suggestions/{suggestionId}/reject")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ReplenishmentSuggestion> rejectSuggestion(
            @PathVariable String suggestionId,
            @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(replenishmentService.rejectSuggestion(suggestionId));
    }

    @PostMapping("/replenishment-suggestions/{suggestionId}/execute")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ReplenishmentSuggestion> executeSuggestion(
            @PathVariable String suggestionId) {
        return ApiResponse.ok(replenishmentService.executeSuggestion(suggestionId));
    }

    // ---------------------------------------------------------------- 缺料与齐套预警

    @GetMapping("/shortage-alerts")
    @RequirePermission({"scm:replenish:read"})
    public ApiResponse<List<ShortageAlert>> shortageAlerts(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String warehouseId) {
        return ApiResponse.ok(replenishmentService.shortageAlerts(status, type, warehouseId));
    }

    @PostMapping("/shortage-alerts/scan")
    @RequirePermission({"scm:replenish:run"})
    public ApiResponse<ShortageScanResult> scanShortage(
            @Valid @RequestBody(required = false) ShortageScanRequest request) {
        return ApiResponse.ok(replenishmentService.scanShortage(request));
    }

    /**
     * 关闭相关数据，入参依次为alertId 入参。
     *
     * @param alertId alertId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/shortage-alerts/{alertId}/close")
    @RequirePermission({"scm:replenish:write"})
    public ApiResponse<ShortageAlert> closeShortageAlert(@PathVariable String alertId) {
        return ApiResponse.ok(replenishmentService.closeShortageAlert(alertId));
    }
}
