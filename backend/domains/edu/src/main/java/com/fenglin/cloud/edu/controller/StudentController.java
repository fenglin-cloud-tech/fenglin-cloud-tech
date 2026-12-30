package com.fenglin.cloud.edu.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
import com.fenglin.cloud.edu.dto.StudentDtos.ApprovalRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.GraduationRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StatusChangeRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentImportRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentUpdateRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.TermRegisterBatchRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.TermRegisterRequest;
import com.fenglin.cloud.edu.service.EduErrors;
import com.fenglin.cloud.edu.service.EduIdempotency;
import com.fenglin.cloud.edu.service.EduSupport;
import com.fenglin.cloud.edu.service.StudentService;

/**
 * 学籍与异动接口（EDU-V02）：/api/edu/students/**。
 */
@Tag(name = "教育 · Student")
@RestController
@RequestMapping({"/api/v1/edu/students", "/api/edu/students"})
public class StudentController {

    private static final Logger log = LoggerFactory.getLogger(StudentController.class);

    private final StudentService studentService;
    private final EduIdempotency idempotency;

    StudentController(StudentService studentService, EduIdempotency idempotency) {
        this.studentService = studentService;
        this.idempotency = idempotency;
    }

    @PostMapping
    @RequirePermission("edu:student:write")
    public ApiResponse<Object> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StudentRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.create", key, request, Map.class,
                () -> studentService.create(request)));
    }

    @GetMapping
    @RequirePermission("edu:student:read")
    public ApiResponse<Object> list(@RequestParam(required = false) String campusId,
                                    @RequestParam(required = false) String departmentId,
                                    @RequestParam(required = false) String majorCode,
                                    @RequestParam(required = false) String grade,
                                    @RequestParam(required = false) String classId,
                                    @RequestParam(required = false) String status,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String page,
                                    @RequestParam(required = false) String size) {
        return ApiResponse.ok(studentService.list(campusId, departmentId, majorCode, grade, classId,
                status, keyword, page, size));
    }

    @GetMapping("/statistics")
    @RequirePermission("edu:student:read")
    public ApiResponse<Object> statistics(@RequestParam(required = false) String term,
                                          @RequestParam(required = false) String campusId) {
        return ApiResponse.ok(studentService.statistics(term, campusId));
    }

    /**
     * 处理明细，入参依次为学生标识。
     *
     * @param studentId 学生标识
     *
     * @return 明细
     */
    @GetMapping("/{studentId}")
    @RequirePermission("edu:student:read")
    public ApiResponse<Object> detail(@PathVariable String studentId) {
        return ApiResponse.ok(studentService.get(studentId));
    }

    @PatchMapping("/{studentId}")
    @RequirePermission("edu:student:write")
    public ApiResponse<Object> update(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @PathVariable String studentId, @Valid @RequestBody StudentUpdateRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.update:" + studentId, key, request,
                Map.class, () -> studentService.update(studentId, request, parseVersion(ifMatch))));
    }

    /**
     * 处理相关数据，入参依次为学生标识。
     *
     * @param studentId 学生标识
     *
     * @return 相关数据
     */
    @GetMapping("/{studentId}/status")
    @RequirePermission("edu:student:read")
    public ApiResponse<Object> status(@PathVariable String studentId) {
        return ApiResponse.ok(studentService.get(studentId));
    }

    @PostMapping("/{studentId}/registrations")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> registerTerm(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId,
            @RequestParam(value = "ignoreFeeGate", required = false, defaultValue = "false")
            boolean ignoreFeeGate,
            @Valid @RequestBody TermRegisterRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.term.register:" + studentId, key, request,
                Map.class, () -> studentService.registerTerm(studentId, request, ignoreFeeGate)));
    }

    @PostMapping("/registrations/batch")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> registerBatch(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TermRegisterBatchRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.term.register.batch", key, request,
                Map.class, () -> studentService.registerTermBatch(request)));
    }

    @PostMapping("/{studentId}/status-changes")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> createStatusChange(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId, @Valid @RequestBody StatusChangeRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.status-change:" + studentId, key, request,
                Map.class, () -> studentService.createStatusChange(studentId, request)));
    }

    @GetMapping("/{studentId}/status-changes")
    @RequirePermission("edu:student:read")
    public ApiResponse<Object> statusChanges(@PathVariable String studentId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(studentService.listStatusChanges(studentId, status, page, size));
    }

    @PostMapping("/{studentId}/status-changes/{changeId}/approve")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> approveStatusChange(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId, @PathVariable String changeId,
            @Valid @RequestBody ApprovalRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.status-change.approve:" + changeId, key,
                request, Map.class, () -> studentService.approveStatusChange(changeId,
                        request.decision(), request.comment())));
    }

    @PostMapping("/{studentId}/status-changes/{changeId}/cancel")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> cancelStatusChange(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId, @PathVariable String changeId,
            @Valid @RequestBody(required = false) ApprovalRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.status-change.cancel:" + changeId, key,
                request, Map.class, () -> studentService.cancelStatusChange(changeId,
                        request == null ? null : request.comment())));
    }

    @PostMapping("/{studentId}/graduation")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> graduation(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId, @Valid @RequestBody GraduationRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.graduation:" + studentId, key, request,
                Map.class, () -> studentService.createGraduation(studentId, request)));
    }

    @PostMapping("/{studentId}/graduation/approve")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> approveGraduation(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId,
            @Valid @RequestBody ApprovalRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.graduation.approve:" + studentId, key,
                request, Map.class, () -> studentService.approveGraduationByStudent(studentId,
                        request.decision(), request.comment())));
    }

    @PostMapping("/{studentId}/graduation/issue")
    @RequirePermission("edu:student:status")
    public ApiResponse<Object> issueGraduation(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String studentId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.graduation.issue:" + studentId, key, null,
                Map.class, () -> studentService.issueGraduationByStudent(studentId)));
    }

    @PostMapping("/import")
    @RequirePermission("edu:student:write")
    public ApiResponse<Object> importStudents(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StudentImportRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("student.import", key, request, Map.class,
                () -> studentService.importStudents(request)));
    }

    /**
     * 学籍卡 PDF（姓名/证件号脱敏 + 业务水印），下载留痕用于等保三级审计。
     */
    @GetMapping("/{studentId}/card")
    @RequirePermission("edu:student:read")
    public ResponseEntity<byte[]> card(@PathVariable String studentId) {
        Map<String, Object> student = studentService.get(studentId);
        log.info("学籍卡下载审计 studentId={} operator={} requestId={}", studentId,
                EduSupport.operatorId(), TenantContext.requestId());
        byte[] content = studentCardPdf(student);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("student-card-" + student.get("studentNo") + ".pdf",
                        StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(content);
    }

    private byte[] studentCardPdf(Map<String, Object> student) {
        String text = "Fenglin Cloud Hub | Student Card | StudentNo: " + student.get("studentNo")
                + " | Name: " + student.get("name") + " | ID: " + student.get("idCardMasked")
                + " | Major: " + student.get("majorCode") + " Grade: " + student.get("grade")
                + " | Status: " + student.get("status")
                + " | WATERMARK: FL-EDU AUDIT COPY";
        String escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        String stream = "BT /F1 10 Tf 40 800 Td (" + escaped + ") Tj ET";
        String[] objects = {
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
                "<< /Length " + stream.length() + " >>\nstream\n" + stream + "\nendstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
        };
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        int[] offsets = new int[objects.length];
        for (int i = 0; i < objects.length; i++) {
            offsets[i] = pdf.length();
            pdf.append(i + 1).append(" 0 obj\n").append(objects[i]).append("\nendobj\n");
        }
        int xref = pdf.length();
        pdf.append("xref\n0 ").append(objects.length + 1).append("\n0000000000 65535 f \n");
        for (int offset : offsets) {
            pdf.append(String.format("%010d 00000 n \n", offset));
        }
        pdf.append("trailer\n<< /Size ").append(objects.length + 1)
                .append(" /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Integer parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(ifMatch.trim().replace("\"", "").replace("W/", ""));
        } catch (NumberFormatException ex) {
            throw EduErrors.studentParam("If-Match 必须为版本号");
        }
    }
}
