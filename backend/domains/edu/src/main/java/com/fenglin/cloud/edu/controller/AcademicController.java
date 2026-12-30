package com.fenglin.cloud.edu.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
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
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.edu.dto.AcademicDtos;
import com.fenglin.cloud.edu.dto.AcademicDtos.ApproveRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassMemberRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassUpdateRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ConflictCheckRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.CourseRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ExamRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleAdjustRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleBatchRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.SchedulePublishRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleSubstituteRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.TeachingPlanRequest;
import com.fenglin.cloud.edu.service.AcademicService;
import com.fenglin.cloud.edu.service.EduErrors;

/**
 * 教务排课与考务接口（EDU-V01）：/api/edu/academic/**。
 * 冲突时返回 409 + FL220221，冲突明细放在 data.conflicts（契约要求）。
 */
@Tag(name = "教育 · Academic")
@RestController
@RequestMapping({"/api/v1/edu/academic", "/api/edu/academic"})
public class AcademicController {

    private final AcademicService academicService;

    AcademicController(AcademicService academicService) {
        this.academicService = academicService;
    }

    // ---------------------------------------------------------------- 课程库

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/courses")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> createCourse(@Valid @RequestBody CourseRequest request) {
        return ApiResponse.ok(academicService.createCourse(request));
    }

    @GetMapping("/courses")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> courses(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String courseType,
                                       @RequestParam(required = false) String departmentId,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(academicService.listCourses(keyword, courseType, departmentId, page,
                size));
    }

    @PatchMapping("/courses/{courseId}")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> updateCourse(
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @PathVariable String courseId, @Valid @RequestBody CourseRequest request) {
        return ApiResponse.ok(academicService.updateCourse(courseId, request,
                parseVersion(ifMatch)));
    }

    // ---------------------------------------------------------------- 教学计划

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/teaching-plans")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> createTeachingPlan(@Valid @RequestBody TeachingPlanRequest request) {
        return ApiResponse.ok(academicService.createTeachingPlan(request));
    }

    @GetMapping("/teaching-plans")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> teachingPlans(@RequestParam(required = false) String term,
                                             @RequestParam(required = false) String majorCode,
                                             @RequestParam(required = false) String grade,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(academicService.listTeachingPlans(term, majorCode, grade, status, page,
                size));
    }

    @PostMapping("/teaching-plans/{planId}/approve")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> approveTeachingPlan(@PathVariable String planId,
                                                   @Valid @RequestBody(required = false) ApproveRequest
                                                           request) {
        return ApiResponse.ok(academicService.approveTeachingPlan(planId, request));
    }

    // ---------------------------------------------------------------- 班级

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/classes")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> createClass(@Valid @RequestBody ClassRequest request) {
        return ApiResponse.ok(academicService.createClass(request));
    }

    @GetMapping("/classes")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> classes(@RequestParam(required = false) String term,
                                       @RequestParam(required = false) String classType,
                                       @RequestParam(required = false) String campusId,
                                       @RequestParam(required = false) String departmentId,
                                       @RequestParam(required = false) String teacherId,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(academicService.listClasses(term, classType, campusId, departmentId,
                teacherId, status, page, size));
    }

    @PatchMapping("/classes/{classId}")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> updateClass(
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @PathVariable String classId, @Valid @RequestBody ClassUpdateRequest request) {
        return ApiResponse.ok(academicService.updateClass(classId, request, parseVersion(ifMatch)));
    }

    @PostMapping("/classes/{classId}/students")
    @RequirePermission("edu:academic:write")
    public ApiResponse<Object> classMembers(@PathVariable String classId,
                                            @Valid @RequestBody ClassMemberRequest request) {
        return ApiResponse.ok(academicService.changeClassMembers(classId, request));
    }

    // ---------------------------------------------------------------- 排课

    /**
     * 创建排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 排班
     */
    @PostMapping("/schedules")
    @RequirePermission("edu:academic:schedule")
    public ResponseEntity<ApiResponse<Object>> createSchedule(@Valid @RequestBody ScheduleRequest request) {
        return respond(academicService.createSchedule(request));
    }

    /**
     * 处理批次排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次排班
     */
    @PostMapping("/schedules/batch")
    @RequirePermission("edu:academic:schedule")
    public ResponseEntity<ApiResponse<Object>> batchSchedule(@Valid @RequestBody ScheduleBatchRequest request) {
        return respond(academicService.batchSchedule(request));
    }

    /**
     * 校验相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/schedules/conflicts/check")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> checkConflicts(@Valid @RequestBody ConflictCheckRequest request) {
        return ApiResponse.ok(academicService.checkConflicts(request));
    }

    @PostMapping("/schedules/{scheduleId}/adjust")
    @RequirePermission("edu:academic:schedule")
    public ResponseEntity<ApiResponse<Object>> adjustSchedule(
            @PathVariable String scheduleId, @Valid @RequestBody ScheduleAdjustRequest request) {
        return respond(academicService.adjustSchedule(scheduleId, request));
    }

    @PostMapping("/schedules/{scheduleId}/substitute")
    @RequirePermission("edu:academic:schedule")
    public ResponseEntity<ApiResponse<Object>> substitute(
            @PathVariable String scheduleId, @Valid @RequestBody ScheduleSubstituteRequest request) {
        return respond(academicService.substituteTeacher(scheduleId, request));
    }

    @PostMapping("/schedules/{scheduleId}/cancel")
    @RequirePermission("edu:academic:schedule")
    public ApiResponse<Object> cancelSchedule(
            @PathVariable String scheduleId,
            @Valid @RequestBody(required = false) AcademicDtos.CancelRequest request) {
        return ApiResponse.ok(academicService.cancelSchedule(scheduleId,
                request == null ? null : request.reason()));
    }

    @PostMapping("/schedules/publish")
    @RequirePermission("edu:academic:schedule")
    public ResponseEntity<ApiResponse<Object>> publishSchedules(
            @Valid @RequestBody SchedulePublishRequest request) {
        return respond(academicService.publishSchedules(request));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/schedules/unpublish")
    @RequirePermission("edu:academic:schedule")
    public ApiResponse<Object> unpublishSchedules(@Valid @RequestBody SchedulePublishRequest request) {
        return ApiResponse.ok(academicService.unpublishSchedules(request));
    }

    @GetMapping("/schedules")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> schedules(@RequestParam(required = false) String term,
                                         @RequestParam(required = false) String classId,
                                         @RequestParam(required = false) String teacherId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(academicService.listSchedules(term, classId, teacherId, status, page,
                size));
    }

    /**
     * 课表查询：学生端仅返回 PUBLISHED 课表（班主任/教务可见草稿用于调整）。
     */
    @GetMapping("/timetables")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> timetables(@RequestParam String term,
                                          @RequestParam(required = false) String classId,
                                          @RequestParam(required = false) String teacherId,
                                          @RequestParam(required = false) String studentId,
                                          @RequestParam(required = false) Integer week) {
        return ApiResponse.ok(academicService.timetable(term, classId, teacherId, studentId, week));
    }

    // ---------------------------------------------------------------- 考务

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/exams")
    @RequirePermission("edu:academic:exam")
    public ApiResponse<Object> createExam(@Valid @RequestBody ExamRequest request) {
        return ApiResponse.ok(academicService.createExam(request));
    }

    @GetMapping("/exams")
    @RequirePermission("edu:academic:read")
    public ApiResponse<Object> exams(@RequestParam(required = false) String term,
                                     @RequestParam(required = false) String classId,
                                     @RequestParam(required = false) String dateFrom,
                                     @RequestParam(required = false) String dateTo,
                                     @RequestParam(required = false) String page,
                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(academicService.listExams(term, classId, dateFrom, dateTo, page, size));
    }

    /**
     * 发布相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/exams/{examId}/publish")
    @RequirePermission("edu:academic:exam")
    public ApiResponse<Object> publishExam(@PathVariable String examId) {
        return ApiResponse.ok(academicService.publishExam(examId));
    }

    @PostMapping("/exams/{examId}/cancel")
    @RequirePermission("edu:academic:exam")
    public ApiResponse<Object> cancelExam(@PathVariable String examId,
                                          @Valid @RequestBody(required = false) AcademicDtos.CancelRequest
                                                  request) {
        return ApiResponse.ok(academicService.cancelExam(examId,
                request == null ? null : request.reason()));
    }

    /**
     * 处理相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/exams/{examId}/finish")
    @RequirePermission("edu:academic:exam")
    public ApiResponse<Object> finishExam(@PathVariable String examId) {
        return ApiResponse.ok(academicService.finishExam(examId));
    }

    private ResponseEntity<ApiResponse<Object>> respond(AcademicService.Outcome outcome) {
        if (outcome.hasConflicts()) {
            return ResponseEntity.status(409).body(new ApiResponse<>("FL220221",
                    "排课冲突，已拒绝写入（明细见 data.conflicts）", TenantContext.requestId(),
                    Map.of("conflicts", outcome.conflicts())));
        }
        return ResponseEntity.ok(ApiResponse.ok(outcome.data()));
    }

    private static Integer parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(ifMatch.trim().replace("\"", "").replace("W/", ""));
        } catch (NumberFormatException ex) {
            throw EduErrors.academicParam("If-Match 必须为版本号");
        }
    }
}
