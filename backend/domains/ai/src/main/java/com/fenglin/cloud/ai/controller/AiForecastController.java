package com.fenglin.cloud.ai.controller;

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

import com.fenglin.cloud.ai.dto.AiDtos.ForecastAccuracy;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunDetail;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunPage;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ModelProfile;
import com.fenglin.cloud.ai.dto.AiDtos.ModelProfileRequest;
import com.fenglin.cloud.ai.service.AiForecastService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 智能预测接口，契约见 ecosystem/contracts/openapi/ai.yaml。
 * 权限点：ai:forecast:read（查看模型/批次/准确率）、ai:forecast:run（执行与重算、调整模型参数）。
 */
@Tag(name = "智能助手 · AiForecast")
@RestController
@RequestMapping({"/api/v1/ai/forecast", "/api/ai/forecast"})
public class AiForecastController {

    private final AiForecastService forecastService;

    public AiForecastController(AiForecastService forecastService) {
        this.forecastService = forecastService;
    }

    /**
     * 处理相关数据，入参依次为targetType 入参。
     *
     * @param targetType targetType 入参
     *
     * @return 相关数据
     */
    @GetMapping("/models")
    @RequirePermission({"ai:forecast:read"})
    public ApiResponse<List<ModelProfile>> models(@RequestParam(required = false) String targetType) {
        return ApiResponse.ok(forecastService.models(targetType));
    }

    /**
     * 处理模型，入参依次为模型。
     *
     * @param modelId 模型
     *
     * @return 模型
     */
    @GetMapping("/models/{modelId}")
    @RequirePermission({"ai:forecast:read"})
    public ApiResponse<ModelProfile> model(@PathVariable String modelId) {
        return ApiResponse.ok(forecastService.model(modelId));
    }

    @PutMapping("/models/{modelId}")
    @RequirePermission({"ai:forecast:run"})
    public ApiResponse<ModelProfile> updateModel(@PathVariable String modelId,
                                                 @Valid @RequestBody ModelProfileRequest request) {
        return ApiResponse.ok(forecastService.updateModel(modelId, request));
    }

    @GetMapping("/runs")
    @RequirePermission({"ai:forecast:read"})
    public ApiResponse<ForecastRunPage> runs(@RequestParam(required = false) String targetType,
                                             @RequestParam(required = false) String subjectId,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(forecastService.runs(targetType, subjectId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/runs")
    @RequirePermission({"ai:forecast:run"})
    public ApiResponse<ForecastRunDetail> createRun(@Valid @RequestBody ForecastRunRequest request) {
        return ApiResponse.ok(forecastService.createRun(request));
    }

    /**
     * 执行相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/runs/{runId}")
    @RequirePermission({"ai:forecast:read"})
    public ApiResponse<ForecastRunDetail> run(@PathVariable String runId) {
        return ApiResponse.ok(forecastService.run(runId));
    }

    /**
     * 处理相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/runs/{runId}/accuracy")
    @RequirePermission({"ai:forecast:read"})
    public ApiResponse<ForecastAccuracy> accuracy(@PathVariable String runId) {
        return ApiResponse.ok(forecastService.accuracy(runId));
    }

    /**
     * 处理相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/runs/{runId}/rerun")
    @RequirePermission({"ai:forecast:run"})
    public ApiResponse<ForecastRunDetail> rerun(@PathVariable String runId) {
        return ApiResponse.ok(forecastService.rerun(runId));
    }
}
