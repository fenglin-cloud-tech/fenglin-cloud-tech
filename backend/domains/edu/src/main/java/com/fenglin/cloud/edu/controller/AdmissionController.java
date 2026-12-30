package com.fenglin.cloud.edu.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.edu.dto.AdmissionDtos.AdmissionExamRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ApplicationRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.CancelRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.DeferRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.EnrollmentRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ExamResultRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.OfferBatchRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.OfferConfirmRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.PlanRequest;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ReviewRequest;
import com.fenglin.cloud.edu.service.AdmissionService;
import com.fenglin.cloud.edu.service.EduErrors;
import com.fenglin.cloud.edu.service.EduIdempotency;
import com.fenglin.cloud.edu.service.EduSupport;

/**
 * 招生与录取接口（EDU-V03）：路径与契约 /api/edu/admissions/** 一致。
 */
@Tag(name = "教育 · Admission")
@RestController
@RequestMapping({"/api/v1/edu/admissions", "/api/edu/admissions"})
public class AdmissionController {

    private final AdmissionService admissionService;
    private final EduIdempotency idempotency;

    AdmissionController(AdmissionService admissionService, EduIdempotency idempotency) {
        this.admissionService = admissionService;
        this.idempotency = idempotency;
    }

    @PostMapping("/plans")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> createPlan(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PlanRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.plan.create", key, request, Map.class,
                () -> admissionService.createPlan(request)));
    }

    @GetMapping("/plans")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> plans(@RequestParam(required = false) String schoolYear,
                                     @RequestParam(required = false) String campusId,
                                     @RequestParam(required = false) String majorCode,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String page,
                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(admissionService.listPlans(schoolYear, campusId, majorCode, status,
                page, size));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/plans/{planId}")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> plan(@PathVariable String planId) {
        return ApiResponse.ok(admissionService.getPlan(planId));
    }

    @PatchMapping("/plans/{planId}")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> updatePlan(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @PathVariable String planId, @Valid @RequestBody PlanRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        Integer version = parseVersion(ifMatch);
        return ApiResponse.ok(idempotency.execute("admission.plan.update:" + planId, key, request,
                Map.class, () -> admissionService.updatePlan(planId, request, version)));
    }

    @PostMapping("/plans/{planId}/publish")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> publishPlan(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String planId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.plan.publish:" + planId, key, null,
                Map.class, () -> admissionService.publishPlan(planId)));
    }

    @PostMapping("/plans/{planId}/close")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> closePlan(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String planId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.plan.close:" + planId, key, null,
                Map.class, () -> admissionService.closePlan(planId)));
    }

    @PostMapping("/applications")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> createApplication(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ApplicationRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.application.create", key, request,
                Map.class, () -> admissionService.createApplication(request)));
    }

    @GetMapping("/applications")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> applications(@RequestParam(required = false) String planId,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String channel,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String page,
                                            @RequestParam(required = false) String size) {
        return ApiResponse.ok(admissionService.listApplications(planId, status, channel, keyword,
                page, size));
    }

    /**
     * 处理应用入口，入参依次为应用入口。
     *
     * @param applicationId 应用入口
     *
     * @return 应用入口
     */
    @GetMapping("/applications/{applicationId}")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> application(@PathVariable String applicationId) {
        return ApiResponse.ok(admissionService.getApplication(applicationId));
    }

    @PostMapping("/applications/{applicationId}/review")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> review(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String applicationId, @Valid @RequestBody ReviewRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.application.review:" + applicationId,
                key, request, Map.class, () -> admissionService.review(applicationId, request)));
    }

    @PostMapping("/applications/{applicationId}/exam-result")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> examResult(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String applicationId, @Valid @RequestBody ExamResultRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.exam.result:" + applicationId, key,
                request, Map.class, () -> admissionService.recordExamResult(applicationId, request)));
    }

    @PostMapping("/applications/{applicationId}/cancel")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> cancelApplication(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String applicationId,
            @Valid @RequestBody(required = false) CancelRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.application.cancel:" + applicationId,
                key, request, Map.class,
                () -> admissionService.cancelApplication(applicationId, request)));
    }

    @PostMapping("/exams")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> createExam(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AdmissionExamRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.exam.create", key, request, Map.class,
                () -> admissionService.createExam(request)));
    }

    @PostMapping("/exams/{examId}/publish")
    @RequirePermission("edu:admission:write")
    public ApiResponse<Object> publishExam(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String examId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.exam.publish:" + examId, key, null,
                Map.class, () -> admissionService.publishExam(examId)));
    }

    @PostMapping("/offers")
    @RequirePermission("edu:admission:offer")
    public ApiResponse<Object> offers(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OfferBatchRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.offer.batch", key, request, Map.class,
                () -> admissionService.createOffers(request)));
    }

    @GetMapping("/offers")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> listOffers(@RequestParam(required = false) String planId,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String page,
                                          @RequestParam(required = false) String size) {
        return ApiResponse.ok(admissionService.listOffers(planId, status, page, size));
    }

    @PostMapping("/offers/{offerId}/confirm")
    @RequirePermission("edu:admission:confirm")
    public ApiResponse<Object> confirmOffer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String offerId,
            @Valid @RequestBody(required = false) OfferConfirmRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.offer.confirm:" + offerId, key, request,
                Map.class, () -> admissionService.confirmOffer(offerId, request)));
    }

    @PostMapping("/offers/{offerId}/decline")
    @RequirePermission("edu:admission:confirm")
    public ApiResponse<Object> declineOffer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String offerId,
            @Valid @RequestBody(required = false) CancelRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.offer.decline:" + offerId, key, request,
                Map.class, () -> admissionService.declineOffer(offerId, request)));
    }

    @PostMapping("/offers/{offerId}/revoke")
    @RequirePermission("edu:admission:offer")
    public ApiResponse<Object> revokeOffer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String offerId,
            @Valid @RequestBody(required = false) CancelRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.offer.revoke:" + offerId, key, request,
                Map.class, () -> admissionService.revokeOffer(offerId, request)));
    }

    @PostMapping("/enrollments")
    @RequirePermission("edu:admission:confirm")
    public ApiResponse<Object> enroll(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody EnrollmentRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.enrollment.create", key, request,
                Map.class, () -> admissionService.createEnrollment(request)));
    }

    @GetMapping("/enrollments")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> enrollments(@RequestParam(required = false) String campusId,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(admissionService.listEnrollments(campusId, status, page, size));
    }

    @PostMapping("/enrollments/{enrollmentId}/defer")
    @RequirePermission("edu:admission:confirm")
    public ApiResponse<Object> defer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String enrollmentId, @Valid @RequestBody DeferRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("admission.enrollment.defer:" + enrollmentId, key,
                request, Map.class, () -> admissionService.deferEnrollment(enrollmentId, request)));
    }

    @GetMapping("/funnel")
    @RequirePermission("edu:admission:read")
    public ApiResponse<Object> funnel(@RequestParam(required = false) String planId,
                                      @RequestParam(required = false) String schoolYear) {
        return ApiResponse.ok(admissionService.funnel(planId, schoolYear));
    }

    private static Integer parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        String normalized = ifMatch.trim().replace("\"", "").replace("W/", "");
        try {
            return Integer.valueOf(normalized);
        } catch (NumberFormatException ex) {
            throw EduErrors.admissionParam("If-Match 必须为版本号");
        }
    }
}
