package com.fenglin.cloud.ai.controller;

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

import com.fenglin.cloud.ai.dto.AiDtos.AnomalyDetectRequest;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyDetection;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyPoint;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnEvaluateRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnEvaluation;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnScore;
import com.fenglin.cloud.ai.dto.AiDtos.RiskAlert;
import com.fenglin.cloud.ai.service.AiRiskService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 风险预警接口，契约见 ecosystem/contracts/openapi/ai.yaml。
 * 权限点：ai:risk:read（客户流失分层、经营异常、预警确认）。
 * 风险评分与异常检测只读业务序列并回写本域结果，不修改来源域数据。
 */
@Tag(name = "智能助手 · AiRisk")
@RestController
@RequestMapping({"/api/v1/ai/risk", "/api/ai/risk"})
public class AiRiskController {

    private final AiRiskService riskService;

    public AiRiskController(AiRiskService riskService) {
        this.riskService = riskService;
    }

    @GetMapping("/churn")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<List<ChurnScore>> churn(@RequestParam(required = false) String level,
                                                @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(riskService.churnScores(level, keyword));
    }

    /**
     * 处理相关数据，入参依次为客户标识。
     *
     * @param customerId 客户标识
     *
     * @return 相关数据
     */
    @GetMapping("/churn/{customerId}")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<ChurnScore> churnScore(@PathVariable String customerId) {
        return ApiResponse.ok(riskService.churnScore(customerId));
    }

    @PostMapping("/churn/evaluate")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<ChurnEvaluation> evaluateChurn(
            @Valid @RequestBody(required = false) ChurnEvaluateRequest request) {
        return ApiResponse.ok(riskService.evaluateChurn(request));
    }

    @GetMapping("/anomalies")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<List<AnomalyPoint>> anomalies(
            @RequestParam(required = false) String seriesType,
            @RequestParam(required = false) String severity) {
        return ApiResponse.ok(riskService.anomalies(seriesType, severity));
    }

    @PostMapping("/anomalies/detect")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<AnomalyDetection> detect(
            @Valid @RequestBody(required = false) AnomalyDetectRequest request) {
        return ApiResponse.ok(riskService.detectAnomalies(request));
    }

    @GetMapping("/alerts")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<List<RiskAlert>> alerts(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String riskType) {
        return ApiResponse.ok(riskService.alerts(status, riskType));
    }

    /**
     * 处理相关数据，入参依次为alertId 入参。
     *
     * @param alertId alertId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/alerts/{alertId}/ack")
    @RequirePermission({"ai:risk:read"})
    public ApiResponse<RiskAlert> ack(@PathVariable String alertId) {
        return ApiResponse.ok(riskService.ackAlert(alertId));
    }
}
