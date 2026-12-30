package com.fenglin.cloud.edu.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.AdmissionDtos.ApplicationRequest;
import com.fenglin.cloud.edu.service.AcademicService;
import com.fenglin.cloud.edu.service.AdmissionService;
import com.fenglin.cloud.edu.service.EduErrors;
import com.fenglin.cloud.edu.service.EduSupport;
import com.fenglin.cloud.edu.service.StudentService;
import com.fenglin.cloud.edu.service.TuitionService;

/**
 * 教育域开放 API（/open/v1/edu/**）：合作渠道报名、学籍状态自助查询、课表与账单自助查询。
 * 开放接口仍走 tenant + scope 鉴权与校区数据范围，不暴露内部实体 ID。
 */
@Tag(name = "教育 · EduOpen")
@RestController
@RequestMapping("/open/v1/edu")
public class EduOpenController {

    private final AdmissionService admissionService;
    private final StudentService studentService;
    private final AcademicService academicService;
    private final TuitionService tuitionService;

    EduOpenController(AdmissionService admissionService, StudentService studentService,
                      AcademicService academicService, TuitionService tuitionService) {
        this.admissionService = admissionService;
        this.studentService = studentService;
        this.academicService = academicService;
        this.tuitionService = tuitionService;
    }

    @PostMapping("/admissions/applications")
    @RequirePermission("edu.admission.write")
    public ApiResponse<Object> createApplication(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ApplicationRequest request) {
        Map<String, Object> created = admissionService.createApplication(request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applicationNo", created.get("applicationNo"));
        result.put("status", created.get("status"));
        result.put("submittedAt", created.get("submittedAt"));
        result.put("reviewDeadline", created.get("reviewDeadline"));
        result.put("planId", created.get("planId"));
        return ApiResponse.ok(result);
    }

    /**
     * 处理学生，入参依次为学生标识。
     *
     * @param studentId 学生标识
     *
     * @return 学生
     */
    @GetMapping("/students/{studentId}/status")
    @RequirePermission("edu.student.read")
    public ApiResponse<Object> studentStatus(@PathVariable String studentId) {
        return ApiResponse.ok(studentService.openStatus(studentId));
    }

    @GetMapping("/academic/timetables")
    @RequirePermission("edu.academic.read")
    public ApiResponse<Object> timetable(@RequestParam String term,
                                         @RequestParam String classId,
                                         @RequestParam Integer week) {
        return ApiResponse.ok(academicService.timetable(term, classId, null, null, week));
    }

    /**
     * 学生账单自助查询：学生身份由网关/APP 透传 {@code X-FL-Student-No}，避免越权枚举。
     */
    @GetMapping("/tuition/bills")
    @RequirePermission("edu.tuition.read")
    public ApiResponse<Object> bills(
            @RequestHeader(value = "X-FL-Student-No", required = false) String studentNo,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> student = studentNo == null ? null
                : studentService.findByStudentNo(tenantId, studentNo);
        if (student == null) {
            throw EduErrors.studentNotFound();
        }
        Map<String, Object> bills = tuitionService.listBills(
                EduRows.str(student, "id"), term, null, null, null, page, size);
        Map<String, Object> result = new LinkedHashMap<>(bills);
        result.put("studentNo", studentNo);
        return ApiResponse.ok(result);
    }
}
