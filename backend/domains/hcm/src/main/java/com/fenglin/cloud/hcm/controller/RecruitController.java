package com.fenglin.cloud.hcm.controller;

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
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateDetail;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidatePage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.CandidateStageRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.ConvertRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Interview;
import com.fenglin.cloud.hcm.dto.RecruitDtos.InterviewFeedbackRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.InterviewRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Offer;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferAcceptRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferApprovalRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferDeclineRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferPage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.OfferRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Requisition;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionPage;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionRequest;
import com.fenglin.cloud.hcm.dto.RecruitDtos.RequisitionStatusRequest;
import com.fenglin.cloud.hcm.service.RecruitOfferService;
import com.fenglin.cloud.hcm.service.RecruitService;

/**
 * 丰麟云人力·招聘与人才对外接口，契约见 ecosystem/contracts/openapi/hcm.yaml 的 recruit 部分。
 * 权限点：hcm:recruit:read / hcm:recruit:write / hcm:recruit:approve。
 */
@Tag(name = "人力资本 · Recruit")
@RestController
@RequestMapping({"/api/v1/hcm/recruit", "/api/hcm/recruit"})
public class RecruitController {

    private final RecruitService recruitService;
    private final RecruitOfferService offerService;

    public RecruitController(RecruitService recruitService, RecruitOfferService offerService) {
        this.recruitService = recruitService;
        this.offerService = offerService;
    }

    // ---------------------------------------------------------------- 招聘需求

    @GetMapping("/requisitions")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<RequisitionPage> requisitions(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(recruitService.requisitions(status, departmentId, keyword, page, size));
    }

    /**
     * 处理相关数据，入参依次为requisitionId 入参。
     *
     * @param requisitionId requisitionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/requisitions/{requisitionId}")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<Requisition> requisition(@PathVariable String requisitionId) {
        return ApiResponse.ok(recruitService.requisition(requisitionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/requisitions")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Requisition> createRequisition(@Valid @RequestBody RequisitionRequest request) {
        return ApiResponse.ok(recruitService.createRequisition(request));
    }

    @PutMapping("/requisitions/{requisitionId}")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Requisition> updateRequisition(@PathVariable String requisitionId,
                                                      @Valid @RequestBody RequisitionRequest request) {
        return ApiResponse.ok(recruitService.updateRequisition(requisitionId, request));
    }

    @PostMapping("/requisitions/{requisitionId}/status")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Requisition> changeRequisitionStatus(
            @PathVariable String requisitionId,
            @Valid @RequestBody RequisitionStatusRequest request) {
        return ApiResponse.ok(recruitService.changeRequisitionStatus(requisitionId, request));
    }

    // ---------------------------------------------------------------- 候选人

    @GetMapping("/candidates")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<CandidatePage> candidates(
            @RequestParam(required = false) String requisitionId,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(recruitService.candidates(requisitionId, stage, keyword, page, size));
    }

    /**
     * 处理相关数据，入参依次为candidateId 入参。
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/candidates/{candidateId}")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<CandidateDetail> candidate(@PathVariable String candidateId) {
        return ApiResponse.ok(recruitService.candidate(candidateId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/candidates")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<CandidateDetail> createCandidate(@Valid @RequestBody CandidateRequest request) {
        return ApiResponse.ok(recruitService.createCandidate(request));
    }

    @PostMapping("/candidates/{candidateId}/stage")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<CandidateDetail> changeCandidateStage(
            @PathVariable String candidateId,
            @Valid @RequestBody CandidateStageRequest request) {
        return ApiResponse.ok(recruitService.changeCandidateStage(candidateId, request));
    }

    // ---------------------------------------------------------------- 面试

    /**
     * 处理相关数据，入参依次为candidateId 入参。
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/candidates/{candidateId}/interviews")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<List<Interview>> interviews(@PathVariable String candidateId) {
        return ApiResponse.ok(recruitService.interviews(candidateId));
    }

    @PostMapping("/candidates/{candidateId}/interviews")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Interview> scheduleInterview(@PathVariable String candidateId,
                                                    @Valid @RequestBody InterviewRequest request) {
        return ApiResponse.ok(recruitService.scheduleInterview(candidateId, request));
    }

    @PostMapping("/interviews/{interviewId}/feedback")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Interview> submitFeedback(@PathVariable String interviewId,
                                                 @Valid @RequestBody InterviewFeedbackRequest request) {
        return ApiResponse.ok(recruitService.submitFeedback(interviewId, request));
    }

    // ---------------------------------------------------------------- Offer

    @GetMapping("/offers")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<OfferPage> offers(@RequestParam(required = false) String status,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(offerService.offers(status, page, size));
    }

    /**
     * 处理相关数据，入参依次为offerId 入参。
     *
     * @param offerId offerId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/offers/{offerId}")
    @RequirePermission({"hcm:recruit:read"})
    public ApiResponse<Offer> offer(@PathVariable String offerId) {
        return ApiResponse.ok(offerService.offer(offerId));
    }

    @PostMapping("/candidates/{candidateId}/offers")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<CandidateDetail> createOffer(@PathVariable String candidateId,
                                                    @Valid @RequestBody OfferRequest request) {
        return ApiResponse.ok(offerService.createOffer(candidateId, request));
    }

    @PostMapping("/offers/{offerId}/approve")
    @RequirePermission({"hcm:recruit:approve"})
    public ApiResponse<Offer> approve(@PathVariable String offerId,
                                      @Valid @RequestBody(required = false) OfferApprovalRequest request) {
        return ApiResponse.ok(offerService.approve(offerId, request));
    }

    @PostMapping("/offers/{offerId}/reject")
    @RequirePermission({"hcm:recruit:approve"})
    public ApiResponse<Offer> reject(@PathVariable String offerId,
                                     @Valid @RequestBody(required = false) OfferApprovalRequest request) {
        return ApiResponse.ok(offerService.reject(offerId, request));
    }

    @PostMapping("/offers/{offerId}/accept")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Offer> accept(@PathVariable String offerId,
                                     @Valid @RequestBody(required = false) OfferAcceptRequest request) {
        return ApiResponse.ok(offerService.accept(offerId, request));
    }

    @PostMapping("/offers/{offerId}/decline")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<Offer> decline(@PathVariable String offerId,
                                      @Valid @RequestBody(required = false) OfferDeclineRequest request) {
        return ApiResponse.ok(offerService.decline(offerId, request));
    }

    // ---------------------------------------------------------------- 候选人转员工

    @PostMapping("/candidates/{candidateId}/convert")
    @RequirePermission({"hcm:recruit:write"})
    public ApiResponse<CandidateDetail> convert(@PathVariable String candidateId,
                                                @Valid @RequestBody(required = false) ConvertRequest request) {
        return ApiResponse.ok(offerService.convert(candidateId, request));
    }
}
