package com.fenglin.cloud.grc.controller;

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
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CaseStageRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CloseCaseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ConsultationAnswerRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CreateLegalCaseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.IpAsset;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.IpAssetRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawFirm;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawFirmRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Lawyer;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawyerRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCase;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCaseDetail;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCasePage;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalConsultation;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalConsultationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalFee;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalFeeRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalOverview;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRecovery;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRecoveryRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRisk;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRiskRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRiskStatusRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.UpdateLegalCaseRequest;
import com.fenglin.cloud.grc.service.GrcLegalService;

/**
 * 丰麟云合同·法务与诉讼（FL-GRC-02）对外接口，契约见 ecosystem/contracts/openapi/grc.yaml。
 * 权限点：grc:legal:read / grc:legal:write / grc:legal:close。
 */
@Tag(name = "治理合规 · GrcLegal")
@RestController
@RequestMapping({"/api/v1/grc/legal", "/api/grc/legal"})
public class GrcLegalController {

    private final GrcLegalService legalService;

    public GrcLegalController(GrcLegalService legalService) {
        this.legalService = legalService;
    }

    // ---------------------------------------------------------------- 案件

    @GetMapping("/overview")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<LegalOverview> overview() {
        return ApiResponse.ok(legalService.overview());
    }

    @GetMapping("/cases")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<LegalCasePage> cases(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String caseType,
                                            @RequestParam(required = false) String stage,
                                            @RequestParam(required = false) String ownerId,
                                            @RequestParam(required = false) String page,
                                            @RequestParam(required = false) String size) {
        return ApiResponse.ok(legalService.cases(keyword, caseType, stage, ownerId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/cases")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalCase> createCase(@Valid @RequestBody CreateLegalCaseRequest request) {
        return ApiResponse.ok(legalService.createCase(request));
    }

    /**
     * 处理明细，入参依次为caseId 入参。
     *
     * @param caseId caseId 入参
     *
     * @return 明细
     */
    @GetMapping("/cases/{caseId}")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<LegalCaseDetail> caseDetail(@PathVariable String caseId) {
        return ApiResponse.ok(legalService.detail(caseId));
    }

    @PutMapping("/cases/{caseId}")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalCase> updateCase(@PathVariable String caseId,
                                             @Valid @RequestBody UpdateLegalCaseRequest request) {
        return ApiResponse.ok(legalService.updateCase(caseId, request));
    }

    @PostMapping("/cases/{caseId}/stages")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalCase> advanceStage(@PathVariable String caseId,
                                               @Valid @RequestBody CaseStageRequest request) {
        return ApiResponse.ok(legalService.advanceStage(caseId, request));
    }

    @PostMapping("/cases/{caseId}/close")
    @RequirePermission({"grc:legal:close"})
    public ApiResponse<LegalCase> closeCase(@PathVariable String caseId,
                                            @Valid @RequestBody(required = false) CloseCaseRequest request) {
        return ApiResponse.ok(legalService.closeCase(caseId, request));
    }

    @PostMapping("/cases/{caseId}/fees")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalFee> addFee(@PathVariable String caseId,
                                        @Valid @RequestBody LegalFeeRequest request) {
        return ApiResponse.ok(legalService.addFee(caseId, request));
    }

    @PostMapping("/cases/{caseId}/recoveries")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalRecovery> addRecovery(@PathVariable String caseId,
                                                  @Valid @RequestBody LegalRecoveryRequest request) {
        return ApiResponse.ok(legalService.addRecovery(caseId, request));
    }

    // ---------------------------------------------------------------- 律所与律师

    @GetMapping("/law-firms")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<List<LawFirm>> lawFirms(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(legalService.lawFirms(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/law-firms")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LawFirm> createLawFirm(@Valid @RequestBody LawFirmRequest request) {
        return ApiResponse.ok(legalService.createLawFirm(request));
    }

    @GetMapping("/lawyers")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<List<Lawyer>> lawyers(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String firmId,
                                             @RequestParam(required = false) String status) {
        return ApiResponse.ok(legalService.lawyers(keyword, firmId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/lawyers")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<Lawyer> createLawyer(@Valid @RequestBody LawyerRequest request) {
        return ApiResponse.ok(legalService.createLawyer(request));
    }

    // ---------------------------------------------------------------- 法律咨询工单

    @GetMapping("/consultations")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<List<LegalConsultation>> consultations(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String priority) {
        return ApiResponse.ok(legalService.consultations(status, category, priority));
    }

    @PostMapping("/consultations")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalConsultation> createConsultation(
            @Valid @RequestBody LegalConsultationRequest request) {
        return ApiResponse.ok(legalService.createConsultation(request));
    }

    @PostMapping("/consultations/{consultationId}/answer")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalConsultation> answerConsultation(
            @PathVariable String consultationId,
            @Valid @RequestBody ConsultationAnswerRequest request) {
        return ApiResponse.ok(legalService.answerConsultation(consultationId, request));
    }

    @PostMapping("/consultations/{consultationId}/close")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalConsultation> closeConsultation(
            @PathVariable String consultationId) {
        return ApiResponse.ok(legalService.closeConsultation(consultationId));
    }

    // ---------------------------------------------------------------- 知识产权台账

    @GetMapping("/ip-assets")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<List<IpAsset>> ipAssets(@RequestParam(required = false) String ipType,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(legalService.ipAssets(ipType, status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/ip-assets")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<IpAsset> createIpAsset(@Valid @RequestBody IpAssetRequest request) {
        return ApiResponse.ok(legalService.createIpAsset(request));
    }

    @PutMapping("/ip-assets/{ipAssetId}")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<IpAsset> updateIpAsset(@PathVariable String ipAssetId,
                                              @Valid @RequestBody IpAssetRequest request) {
        return ApiResponse.ok(legalService.updateIpAsset(ipAssetId, request));
    }

    // ---------------------------------------------------------------- 法律风险台账

    @GetMapping("/risks")
    @RequirePermission({"grc:legal:read"})
    public ApiResponse<List<LegalRisk>> risks(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) String level,
                                              @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(legalService.risks(status, level, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/risks")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalRisk> createRisk(@Valid @RequestBody LegalRiskRequest request) {
        return ApiResponse.ok(legalService.createRisk(request));
    }

    @PutMapping("/risks/{riskId}")
    @RequirePermission({"grc:legal:write"})
    public ApiResponse<LegalRisk> updateRisk(@PathVariable String riskId,
                                             @Valid @RequestBody LegalRiskStatusRequest request) {
        return ApiResponse.ok(legalService.updateRisk(riskId, request));
    }
}
