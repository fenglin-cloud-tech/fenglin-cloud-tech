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

import com.fenglin.cloud.ai.dto.AiDtos.ReviewCaseDetail;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCasePage;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCaseRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewDecisionRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewRule;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewRuleRequest;
import com.fenglin.cloud.ai.service.AiAuditService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 智能审单接口，契约见 ecosystem/contracts/openapi/ai.yaml。
 * 权限点：ai:audit:read（查看规则/批次/建议）、ai:audit:review（人工确认与规则调整）。
 * 全部接口只输出建议或记录人工结论，不调用财务过账接口。
 */
@Tag(name = "智能助手 · AiAudit")
@RestController
@RequestMapping({"/api/v1/ai/audit", "/api/ai/audit"})
public class AiAuditController {

    private final AiAuditService auditService;

    public AiAuditController(AiAuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * 处理相关数据，入参依次为docType 入参。
     *
     * @param docType docType 入参
     *
     * @return 相关数据
     */
    @GetMapping("/rules")
    @RequirePermission({"ai:audit:read"})
    public ApiResponse<List<ReviewRule>> rules(@RequestParam(required = false) String docType) {
        return ApiResponse.ok(auditService.rules(docType));
    }

    @PutMapping("/rules/{ruleId}")
    @RequirePermission({"ai:audit:review"})
    public ApiResponse<ReviewRule> updateRule(@PathVariable String ruleId,
                                              @Valid @RequestBody ReviewRuleRequest request) {
        return ApiResponse.ok(auditService.updateRule(ruleId, request));
    }

    @GetMapping("/cases")
    @RequirePermission({"ai:audit:read"})
    public ApiResponse<ReviewCasePage> cases(@RequestParam(required = false) String docType,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String riskLevel,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(auditService.cases(docType, status, riskLevel, page, size));
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/cases")
    @RequirePermission({"ai:audit:read"})
    public ApiResponse<ReviewCaseDetail> submit(@Valid @RequestBody ReviewCaseRequest request) {
        return ApiResponse.ok(auditService.submit(request));
    }

    /**
     * 处理审阅，入参依次为caseId 入参。
     *
     * @param caseId caseId 入参
     *
     * @return 审阅
     */
    @GetMapping("/cases/{caseId}")
    @RequirePermission({"ai:audit:read"})
    public ApiResponse<ReviewCaseDetail> reviewCase(@PathVariable String caseId) {
        return ApiResponse.ok(auditService.reviewCase(caseId));
    }

    @PostMapping("/cases/{caseId}/review")
    @RequirePermission({"ai:audit:review"})
    public ApiResponse<ReviewCaseDetail> review(@PathVariable String caseId,
                                                @Valid @RequestBody ReviewDecisionRequest request) {
        return ApiResponse.ok(auditService.review(caseId, request));
    }
}
