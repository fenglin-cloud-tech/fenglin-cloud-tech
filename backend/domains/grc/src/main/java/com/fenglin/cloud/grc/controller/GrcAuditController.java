package com.fenglin.cloud.grc.controller;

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
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditFinding;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditFindingRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditOverview;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditPlan;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditPlanRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditProject;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditProjectRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditRisk;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditRiskRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditWorkpaper;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditWorkpaperRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlPoint;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlPointRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlProcess;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlProcessRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Investigation;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.InvestigationCloseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.InvestigationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.MisconductReport;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.MisconductReportRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Rectification;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationSubmitRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationVerifyRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.WorkpaperReviewRequest;
import com.fenglin.cloud.grc.service.GrcAuditService;

/**
 * 丰麟云合同·内控与审计（FL-GRC-03）对外接口，契约见 ecosystem/contracts/openapi/grc.yaml。
 * 权限点：grc:audit:read / grc:audit:write / grc:audit:execute。
 * 「执行」权限覆盖计划批准、项目启动/结项、底稿复核、问题提出、整改验证与调查结案。
 */
@Tag(name = "治理合规 · GrcAudit")
@RestController
@RequestMapping({"/api/v1/grc/audit", "/api/grc/audit"})
public class GrcAuditController {

    private final GrcAuditService auditService;

    public GrcAuditController(GrcAuditService auditService) {
        this.auditService = auditService;
    }

    // ---------------------------------------------------------------- 看板

    @GetMapping("/overview")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<AuditOverview> overview() {
        return ApiResponse.ok(auditService.overview());
    }

    // ---------------------------------------------------------------- 风险矩阵

    @GetMapping("/risk-matrix")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<AuditRisk>> risks(@RequestParam(required = false) String category,
                                              @RequestParam(required = false) String level,
                                              @RequestParam(required = false) String status) {
        return ApiResponse.ok(auditService.risks(category, level, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/risk-matrix")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<AuditRisk> createRisk(@Valid @RequestBody AuditRiskRequest request) {
        return ApiResponse.ok(auditService.createRisk(request));
    }

    // ---------------------------------------------------------------- 内控流程与关键控制点

    @GetMapping("/processes")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<ControlProcess>> processes(@RequestParam(required = false) String domain,
                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(auditService.processes(domain, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/processes")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<ControlProcess> createProcess(@Valid @RequestBody ControlProcessRequest request) {
        return ApiResponse.ok(auditService.createProcess(request));
    }

    @PostMapping("/processes/{processId}/control-points")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<ControlPoint> addControlPoint(@PathVariable String processId,
                                                     @Valid @RequestBody ControlPointRequest request) {
        return ApiResponse.ok(auditService.addControlPoint(processId, request));
    }

    // ---------------------------------------------------------------- 审计计划

    @GetMapping("/plans")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<AuditPlan>> plans(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) String year) {
        return ApiResponse.ok(auditService.plans(status, year));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/plans")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<AuditPlan> createPlan(@Valid @RequestBody AuditPlanRequest request) {
        return ApiResponse.ok(auditService.createPlan(request));
    }

    /**
     * 审批通过相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/plans/{planId}/approve")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditPlan> approvePlan(@PathVariable String planId) {
        return ApiResponse.ok(auditService.approvePlan(planId));
    }

    // ---------------------------------------------------------------- 审计项目

    @GetMapping("/projects")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<AuditProject>> projects(@RequestParam(required = false) String planId,
                                                    @RequestParam(required = false) String status) {
        return ApiResponse.ok(auditService.projects(planId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/projects")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<AuditProject> createProject(@Valid @RequestBody AuditProjectRequest request) {
        return ApiResponse.ok(auditService.createProject(request));
    }

    /**
     * 启动相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @PostMapping("/projects/{projectId}/start")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditProject> startProject(@PathVariable String projectId) {
        return ApiResponse.ok(auditService.startProject(projectId));
    }

    /**
     * 关闭相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @PostMapping("/projects/{projectId}/close")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditProject> closeProject(@PathVariable String projectId) {
        return ApiResponse.ok(auditService.closeProject(projectId));
    }

    // ---------------------------------------------------------------- 审计底稿

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/workpapers")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<AuditWorkpaper>> workpapers(@PathVariable String projectId) {
        return ApiResponse.ok(auditService.workpapers(projectId));
    }

    @PostMapping("/projects/{projectId}/workpapers")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<AuditWorkpaper> createWorkpaper(
            @PathVariable String projectId, @Valid @RequestBody AuditWorkpaperRequest request) {
        return ApiResponse.ok(auditService.createWorkpaper(projectId, request));
    }

    /**
     * 提交相关数据，入参依次为workpaperId 入参。
     *
     * @param workpaperId workpaperId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/workpapers/{workpaperId}/submit")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditWorkpaper> submitWorkpaper(@PathVariable String workpaperId) {
        return ApiResponse.ok(auditService.submitWorkpaper(workpaperId));
    }

    @PostMapping("/workpapers/{workpaperId}/review")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditWorkpaper> reviewWorkpaper(
            @PathVariable String workpaperId,
            @Valid @RequestBody(required = false) WorkpaperReviewRequest request) {
        return ApiResponse.ok(auditService.reviewWorkpaper(workpaperId, request));
    }

    // ---------------------------------------------------------------- 问题与整改

    @GetMapping("/findings")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<AuditFinding>> findings(@RequestParam(required = false) String projectId,
                                                    @RequestParam(required = false) String severity,
                                                    @RequestParam(required = false) String status) {
        return ApiResponse.ok(auditService.findings(projectId, severity, status));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/findings")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<AuditFinding> raiseFinding(@Valid @RequestBody AuditFindingRequest request) {
        return ApiResponse.ok(auditService.raiseFinding(request));
    }

    /**
     * 处理相关数据，入参依次为findingId 入参。
     *
     * @param findingId findingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/findings/{findingId}/rectifications")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<Rectification>> rectifications(@PathVariable String findingId) {
        return ApiResponse.ok(auditService.rectifications(findingId));
    }

    @PostMapping("/findings/{findingId}/rectifications")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<Rectification> createRectification(
            @PathVariable String findingId, @Valid @RequestBody RectificationRequest request) {
        return ApiResponse.ok(auditService.createRectification(findingId, request));
    }

    @PostMapping("/rectifications/{rectificationId}/submit")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<Rectification> submitRectification(
            @PathVariable String rectificationId,
            @Valid @RequestBody(required = false) RectificationSubmitRequest request) {
        return ApiResponse.ok(auditService.submitRectification(rectificationId, request));
    }

    @PostMapping("/rectifications/{rectificationId}/verify")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<Rectification> verifyRectification(
            @PathVariable String rectificationId,
            @Valid @RequestBody(required = false) RectificationVerifyRequest request) {
        return ApiResponse.ok(auditService.verifyRectification(rectificationId, request));
    }

    // ---------------------------------------------------------------- 举报与调查

    @GetMapping("/reports")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<MisconductReport>> reports(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String category) {
        return ApiResponse.ok(auditService.reports(status, category));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/reports")
    @RequirePermission({"grc:audit:write"})
    public ApiResponse<MisconductReport> createReport(@Valid @RequestBody MisconductReportRequest request) {
        return ApiResponse.ok(auditService.createReport(request));
    }

    @PostMapping("/reports/{reportId}/investigate")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<Investigation> startInvestigation(
            @PathVariable String reportId,
            @Valid @RequestBody(required = false) InvestigationRequest request) {
        return ApiResponse.ok(auditService.startInvestigation(reportId, request));
    }

    @GetMapping("/investigations")
    @RequirePermission({"grc:audit:read"})
    public ApiResponse<List<Investigation>> investigations(
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(auditService.investigations(status));
    }

    @PostMapping("/investigations/{investigationId}/close")
    @RequirePermission({"grc:audit:execute"})
    public ApiResponse<Investigation> closeInvestigation(
            @PathVariable String investigationId,
            @Valid @RequestBody InvestigationCloseRequest request) {
        return ApiResponse.ok(auditService.closeInvestigation(investigationId, request));
    }
}
