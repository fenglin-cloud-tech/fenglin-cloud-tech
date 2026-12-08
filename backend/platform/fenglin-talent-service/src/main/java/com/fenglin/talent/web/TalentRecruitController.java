package com.fenglin.talent.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.talent.service.RecruitService;
import com.fenglin.talent.web.dto.TalentDtos.ApplicationCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.ApplicationCreateResult;
import com.fenglin.talent.web.dto.TalentDtos.ApplicationListItem;
import com.fenglin.talent.web.dto.TalentDtos.ApprovalRequest;
import com.fenglin.talent.web.dto.TalentDtos.CandidateCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.CandidateCreateResult;
import com.fenglin.talent.web.dto.TalentDtos.CandidateListItem;
import com.fenglin.talent.web.dto.TalentDtos.CandidateTagCount;
import com.fenglin.talent.web.dto.TalentDtos.CandidateTagCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.CandidateTagResult;
import com.fenglin.talent.web.dto.TalentDtos.CandidateTagUpdateRequest;
import com.fenglin.talent.web.dto.TalentDtos.CandidateTagView;
import com.fenglin.talent.web.dto.TalentDtos.InterviewCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.InterviewCreateResult;
import com.fenglin.talent.web.dto.TalentDtos.InterviewEvaluateRequest;
import com.fenglin.talent.web.dto.TalentDtos.InterviewEvaluateResult;
import com.fenglin.talent.web.dto.TalentDtos.InterviewListItem;
import com.fenglin.talent.web.dto.TalentDtos.MyInterviewItem;
import com.fenglin.talent.web.dto.TalentDtos.OfferCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.OfferListItem;
import com.fenglin.talent.web.dto.TalentDtos.OfferStatusResult;
import com.fenglin.talent.web.dto.TalentDtos.RequisitionApprovalResult;
import com.fenglin.talent.web.dto.TalentDtos.RequisitionCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.RequisitionCreateResult;
import com.fenglin.talent.web.dto.TalentDtos.RequisitionListItem;
import com.fenglin.talent.web.dto.TalentDtos.RequisitionSubmitResult;
import com.fenglin.talent.web.dto.TalentDtos.ResumeParseRequest;
import com.fenglin.talent.web.dto.TalentDtos.ResumeParseResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 招聘接口：需求、候选人、应聘、面试、Offer。
 */
@RestController
@RequestMapping("/api/talent/v1/recruit")
public class TalentRecruitController {

    private static final String REQUISITION_CREATE = "talent:admin:recruit:create";
    private static final String REQUISITION_LIST = "talent:admin:recruit:list";
    private static final String REQUISITION_SUBMIT = "talent:admin:recruit:submit";
    private static final String CANDIDATE_CREATE = "talent:admin:candidate:create";
    private static final String CANDIDATE_LIST = "talent:admin:candidate:list";
    private static final String CANDIDATE_PARSE = "talent:admin:candidate:parse";
    private static final String TAG_MANAGE = "talent:recruit:tag:manage";
    private static final String REQUISITION_APPROVE = "talent:admin:recruit:approve";
    private static final String INTERVIEW_CREATE = "talent:admin:interview:create";
    private static final String INTERVIEW_EVALUATE = "talent:interview:evaluate";
    private static final String INTERVIEW_MY = "biz:talent:interview:my";
    private static final String OFFER_CREATE = "talent:admin:offer:create";
    private static final String OFFER_SEND = "talent:admin:offer:send";
    private static final String OFFER_ACCEPT = "talent:admin:offer:accept";

    private final RecruitService recruitService;

    public TalentRecruitController(RecruitService recruitService) {
        this.recruitService = recruitService;
    }

    @PostMapping("/requisitions")
    public ApiResponse<RequisitionCreateResult> createRequisition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody RequisitionCreateRequest request) {
        PermissionGuard.require(permissions, REQUISITION_CREATE);
        return ApiResponse.success(recruitService.createRequisition(request));
    }

    @GetMapping("/requisitions")
    public ApiResponse<PageResult<RequisitionListItem>> listRequisitions(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "reqStatus", required = false) String reqStatus,
            @RequestParam(value = "orgId", required = false) Long orgId,
            @RequestParam(value = "ownerId", required = false) Long ownerId,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, REQUISITION_LIST);
        return ApiResponse.success(recruitService.listRequisitions(reqStatus, orgId, ownerId, page, size));
    }

    @PostMapping("/requisitions/{id}/submit")
    public ApiResponse<RequisitionSubmitResult> submitRequisition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, REQUISITION_SUBMIT);
        return ApiResponse.success(recruitService.submitRequisition(id, permissions));
    }

    @PostMapping("/candidates")
    public ApiResponse<CandidateCreateResult> createCandidate(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody CandidateCreateRequest request) {
        PermissionGuard.require(permissions, CANDIDATE_CREATE);
        return ApiResponse.success(recruitService.createCandidate(request));
    }

    @PostMapping("/candidates/{id}/resume/parse")
    public ApiResponse<ResumeParseResult> parseResume(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody ResumeParseRequest request) {
        PermissionGuard.require(permissions, CANDIDATE_PARSE);
        return ApiResponse.success(recruitService.parseResume(id, request));
    }

    @PostMapping("/requisitions/{id}/approval")
    public ApiResponse<RequisitionApprovalResult> approveRequisition(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody ApprovalRequest request) {
        PermissionGuard.require(permissions, REQUISITION_APPROVE);
        return ApiResponse.success(recruitService.approveRequisition(id, request));
    }

    @GetMapping("/candidates")
    public ApiResponse<PageResult<CandidateListItem>> listCandidates(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "requisitionId", required = false) Long requisitionId,
            @RequestParam(value = "candStatus", required = false) String candStatus,
            @RequestParam(value = "source", required = false) String source,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "tag", required = false) String tag,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.listCandidates(requisitionId, candStatus, source, keyword, tag,
                page, size));
    }

    /**
     * TAL-11：候选人已使用标签聚合（兼容保留）。标签字典见 GET /recruit/tags。
     */
    @GetMapping("/candidates/tags")
    public ApiResponse<List<CandidateTagCount>> candidateTags(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.candidateTags());
    }

    /** TAL-11：标签字典列表（平台内置只读 + 租户自维护），可按关键字/归属/状态筛选。 */
    @GetMapping("/tags")
    public ApiResponse<List<CandidateTagView>> listCandidateTags(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "scope", required = false) String scope,
            @RequestParam(value = "status", required = false) String status) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.listCandidateTags(keyword, scope, status));
    }

    @PostMapping("/tags")
    public ApiResponse<CandidateTagResult> createCandidateTag(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody CandidateTagCreateRequest request) {
        PermissionGuard.require(permissions, TAG_MANAGE);
        return ApiResponse.success(recruitService.createCandidateTag(request));
    }

    @PutMapping("/tags/{id}")
    public ApiResponse<CandidateTagResult> updateCandidateTag(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody CandidateTagUpdateRequest request) {
        PermissionGuard.require(permissions, TAG_MANAGE);
        return ApiResponse.success(recruitService.updateCandidateTag(id, request));
    }

    @DeleteMapping("/tags/{id}")
    public ApiResponse<Map<String, Object>> deleteCandidateTag(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, TAG_MANAGE);
        recruitService.deleteCandidateTag(id);
        return ApiResponse.success(Map.of("id", id, "deleted", true));
    }

    /**
     * 应聘记录创建（接口文档缺口补齐：面试需以 application 为前置）。
     */
    @PostMapping("/applications")
    public ApiResponse<ApplicationCreateResult> createApplication(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody ApplicationCreateRequest request) {
        PermissionGuard.require(permissions, CANDIDATE_CREATE);
        return ApiResponse.success(recruitService.createApplication(request));
    }

    /**
     * 应聘记录查询：管理端按候选人/需求/阶段筛选，供面试安排选择应聘记录。
     */
    @GetMapping("/applications")
    public ApiResponse<PageResult<ApplicationListItem>> listApplications(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "candidateId", required = false) Long candidateId,
            @RequestParam(value = "requisitionId", required = false) Long requisitionId,
            @RequestParam(value = "stage", required = false) String stage,
            @RequestParam(value = "appStatus", required = false) String appStatus,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.listApplications(candidateId, requisitionId, stage, appStatus,
                page, size));
    }

    /**
     * 面试记录查询：管理端按应聘/面试官/状态筛选，补齐“只有我的面试”的缺口。
     */
    @GetMapping("/interviews")
    public ApiResponse<PageResult<InterviewListItem>> listInterviews(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "applicationId", required = false) Long applicationId,
            @RequestParam(value = "interviewerId", required = false) Long interviewerId,
            @RequestParam(value = "intStatus", required = false) String intStatus,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.listInterviews(applicationId, interviewerId, intStatus,
                page, size));
    }

    @PostMapping("/interviews")
    public ApiResponse<InterviewCreateResult> createInterview(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody InterviewCreateRequest request) {
        PermissionGuard.require(permissions, INTERVIEW_CREATE);
        return ApiResponse.success(recruitService.createInterview(request));
    }

    @PostMapping("/interviews/{id}/evaluate")
    public ApiResponse<InterviewEvaluateResult> evaluateInterview(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody InterviewEvaluateRequest request) {
        PermissionGuard.require(permissions, INTERVIEW_EVALUATE);
        return ApiResponse.success(recruitService.evaluateInterview(id, request));
    }

    @GetMapping("/interviews/my")
    public ApiResponse<List<MyInterviewItem>> myInterviews(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, INTERVIEW_MY);
        return ApiResponse.success(recruitService.myInterviews());
    }

    /**
     * Offer 列表：管理端按状态筛选，供办理发送/接受与入职办理选择。
     * 复用候选人列表权限，避免新增权限点造成存量角色缺失。
     */
    @GetMapping("/offers")
    public ApiResponse<PageResult<OfferListItem>> listOffers(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "offerStatus", required = false) String offerStatus,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, CANDIDATE_LIST);
        return ApiResponse.success(recruitService.listOffers(offerStatus, page, size));
    }

    @PostMapping("/offers")
    public ApiResponse<OfferStatusResult> createOffer(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody OfferCreateRequest request) {
        PermissionGuard.require(permissions, OFFER_CREATE);
        return ApiResponse.success(recruitService.createOffer(request));
    }

    @PostMapping("/offers/{id}/send")
    public ApiResponse<OfferStatusResult> sendOffer(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, OFFER_SEND);
        return ApiResponse.success(recruitService.sendOffer(id));
    }

    @PostMapping("/offers/{id}/accept")
    public ApiResponse<OfferStatusResult> acceptOffer(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, OFFER_ACCEPT);
        return ApiResponse.success(recruitService.acceptOffer(id));
    }
}
