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
import com.fenglin.cloud.hcm.dto.TrainingDtos.AttemptRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Attendance;
import com.fenglin.cloud.hcm.dto.TrainingDtos.AttendanceRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Certificate;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CertificatePage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CertificateRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ComplianceReport;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Course;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseDetail;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseMaterial;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CoursePage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Enrollment;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentApprovalRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Exam;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ExamAttempt;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ExamRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.HoursSummary;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Instructor;
import com.fenglin.cloud.hcm.dto.TrainingDtos.InstructorRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.MaterialRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.PlanStatusRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Question;
import com.fenglin.cloud.hcm.dto.TrainingDtos.QuestionRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.RecordPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Session;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionDetail;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.SessionStatusRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingMeta;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingPlan;
import com.fenglin.cloud.hcm.service.TrainingCatalogService;
import com.fenglin.cloud.hcm.service.TrainingLearningService;

/**
 * 丰麟云人力·培训与学习对外接口，契约见 ecosystem/contracts/openapi/hcm.yaml 的 training 部分。
 * 权限点：hcm:training:read / hcm:training:write / hcm:training:publish。
 */
@Tag(name = "人力资本 · Training")
@RestController
@RequestMapping({"/api/v1/hcm/training", "/api/hcm/training"})
public class TrainingController {

    private final TrainingCatalogService catalogService;
    private final TrainingLearningService learningService;

    public TrainingController(TrainingCatalogService catalogService,
                              TrainingLearningService learningService) {
        this.catalogService = catalogService;
        this.learningService = learningService;
    }

    // ---------------------------------------------------------------- 课程与课件

    @GetMapping("/meta")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<TrainingMeta> meta() {
        return ApiResponse.ok(learningService.meta());
    }

    @GetMapping("/courses")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<CoursePage> courses(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(catalogService.courses(status, category, keyword, page, size));
    }

    /**
     * 处理相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    @GetMapping("/courses/{courseId}")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<CourseDetail> course(@PathVariable String courseId) {
        return ApiResponse.ok(catalogService.course(courseId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/courses")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Course> createCourse(@Valid @RequestBody CourseRequest request) {
        return ApiResponse.ok(catalogService.createCourse(request));
    }

    @PutMapping("/courses/{courseId}")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Course> updateCourse(@PathVariable String courseId,
                                            @Valid @RequestBody CourseRequest request) {
        return ApiResponse.ok(catalogService.updateCourse(courseId, request));
    }

    /**
     * 发布相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    @PostMapping("/courses/{courseId}/publish")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<Course> publishCourse(@PathVariable String courseId) {
        return ApiResponse.ok(catalogService.publishCourse(courseId));
    }

    @PostMapping("/courses/{courseId}/materials")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<CourseMaterial> addMaterial(@PathVariable String courseId,
                                                   @Valid @RequestBody MaterialRequest request) {
        return ApiResponse.ok(catalogService.addMaterial(courseId, request));
    }

    // ---------------------------------------------------------------- 讲师

    @GetMapping("/instructors")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<List<Instructor>> instructors(
            @RequestParam(required = false) String instructorType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(catalogService.instructors(instructorType, status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/instructors")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Instructor> createInstructor(@Valid @RequestBody InstructorRequest request) {
        return ApiResponse.ok(catalogService.createInstructor(request));
    }

    @PutMapping("/instructors/{instructorId}")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Instructor> updateInstructor(@PathVariable String instructorId,
                                                    @Valid @RequestBody InstructorRequest request) {
        return ApiResponse.ok(catalogService.updateInstructor(instructorId, request));
    }

    // ---------------------------------------------------------------- 计划与预算

    @GetMapping("/plans")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<PlanPage> plans(@RequestParam(required = false) String year,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(catalogService.plans(year, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/plans/{planId}")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<TrainingPlan> plan(@PathVariable String planId) {
        return ApiResponse.ok(catalogService.plan(planId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/plans")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<TrainingPlan> createPlan(@Valid @RequestBody PlanRequest request) {
        return ApiResponse.ok(catalogService.createPlan(request));
    }

    @PostMapping("/plans/{planId}/status")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<TrainingPlan> changePlanStatus(@PathVariable String planId,
                                                      @Valid @RequestBody PlanStatusRequest request) {
        return ApiResponse.ok(catalogService.changePlanStatus(planId, request));
    }

    // ---------------------------------------------------------------- 班次与排课

    @GetMapping("/sessions")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<SessionPage> sessions(@RequestParam(required = false) String planId,
                                             @RequestParam(required = false) String courseId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String from,
                                             @RequestParam(required = false) String to,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(catalogService.sessions(planId, courseId, status, from, to, page,
                size));
    }

    /**
     * 处理相关数据，入参依次为sessionId 入参。
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/sessions/{sessionId}")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<SessionDetail> session(@PathVariable String sessionId) {
        return ApiResponse.ok(catalogService.session(sessionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/sessions")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Session> createSession(@Valid @RequestBody SessionRequest request) {
        return ApiResponse.ok(catalogService.createSession(request));
    }

    @PostMapping("/sessions/{sessionId}/status")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Session> changeSessionStatus(@PathVariable String sessionId,
                                                    @Valid @RequestBody SessionStatusRequest request) {
        return ApiResponse.ok(catalogService.changeSessionStatus(sessionId, request));
    }

    // ---------------------------------------------------------------- 报名与审批

    @GetMapping("/enrollments")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<EnrollmentPage> enrollments(@RequestParam(required = false) String sessionId,
                                                   @RequestParam(required = false) String employeeId,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(learningService.enrollments(sessionId, employeeId, status, page,
                size));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/enrollments")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Enrollment> enroll(@Valid @RequestBody EnrollmentRequest request) {
        return ApiResponse.ok(learningService.enroll(request));
    }

    @PostMapping("/enrollments/{enrollmentId}/approve")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<Enrollment> approveEnrollment(
            @PathVariable String enrollmentId,
            @Valid @RequestBody(required = false) EnrollmentApprovalRequest request) {
        return ApiResponse.ok(learningService.approveEnrollment(enrollmentId, request));
    }

    @PostMapping("/enrollments/{enrollmentId}/reject")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<Enrollment> rejectEnrollment(
            @PathVariable String enrollmentId,
            @Valid @RequestBody(required = false) EnrollmentApprovalRequest request) {
        return ApiResponse.ok(learningService.rejectEnrollment(enrollmentId, request));
    }

    // ---------------------------------------------------------------- 签到与学时

    /**
     * 处理相关数据，入参依次为sessionId 入参。
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/sessions/{sessionId}/attendance")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<List<Attendance>> attendances(@PathVariable String sessionId) {
        return ApiResponse.ok(learningService.attendances(sessionId));
    }

    @PostMapping("/sessions/{sessionId}/attendance")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Attendance> checkIn(@PathVariable String sessionId,
                                           @Valid @RequestBody AttendanceRequest request) {
        return ApiResponse.ok(learningService.checkIn(sessionId, request));
    }

    // ---------------------------------------------------------------- 考试与题库

    @GetMapping("/exams")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<List<Exam>> exams(@RequestParam(required = false) String courseId,
                                         @RequestParam(required = false) String status) {
        return ApiResponse.ok(learningService.exams(courseId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/exams")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Exam> createExam(@Valid @RequestBody ExamRequest request) {
        return ApiResponse.ok(learningService.createExam(request));
    }

    @PostMapping("/exams/{examId}/questions")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<Question> addQuestion(@PathVariable String examId,
                                             @Valid @RequestBody QuestionRequest request) {
        return ApiResponse.ok(learningService.addQuestion(examId, request));
    }

    /**
     * 发布相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/exams/{examId}/publish")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<Exam> publishExam(@PathVariable String examId) {
        return ApiResponse.ok(learningService.publishExam(examId));
    }

    @GetMapping("/exams/{examId}/attempts")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<List<ExamAttempt>> attempts(@PathVariable String examId,
                                                   @RequestParam(required = false)
                                                   String employeeId) {
        return ApiResponse.ok(learningService.attempts(examId, employeeId));
    }

    @PostMapping("/exams/{examId}/attempts")
    @RequirePermission({"hcm:training:write"})
    public ApiResponse<ExamAttempt> submitAttempt(@PathVariable String examId,
                                                  @Valid @RequestBody AttemptRequest request) {
        return ApiResponse.ok(learningService.submitAttempt(examId, request));
    }

    // ---------------------------------------------------------------- 证书

    @GetMapping("/certificates")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<CertificatePage> certificates(
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(learningService.certificates(employeeId, status, page, size));
    }

    @GetMapping("/certificates/expiring")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<List<Certificate>> expiring(
            @RequestParam(required = false) String days,
            @RequestParam(required = false) String employeeId) {
        return ApiResponse.ok(learningService.expiringCertificates(days, employeeId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/certificates")
    @RequirePermission({"hcm:training:publish"})
    public ApiResponse<Certificate> issueCertificate(@Valid @RequestBody CertificateRequest request) {
        return ApiResponse.ok(learningService.issueCertificate(request));
    }

    // ---------------------------------------------------------------- 档案、学时与合规

    @GetMapping("/records")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<RecordPage> records(@RequestParam(required = false) String employeeId,
                                           @RequestParam(required = false) String courseId,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(learningService.records(employeeId, courseId, status, page, size));
    }

    @GetMapping("/stats/hours")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<HoursSummary> hours(@RequestParam(required = false) String employeeId,
                                           @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to) {
        return ApiResponse.ok(learningService.hours(employeeId, from, to));
    }

    @GetMapping("/compliance")
    @RequirePermission({"hcm:training:read"})
    public ApiResponse<ComplianceReport> compliance() {
        return ApiResponse.ok(learningService.compliance());
    }
}
