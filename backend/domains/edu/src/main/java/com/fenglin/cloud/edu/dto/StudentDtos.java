package com.fenglin.cloud.edu.dto;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 学籍与异动（EDU-V02）请求体。
 */
public final class StudentDtos {

    private StudentDtos() {
    }

    /**
     * StudentRequest 类型。
     */
    public record StudentRequest(String applicationId, String offerId, String enrollmentId, @NotBlank String name,
                                 String gender, @NotBlank String birthDate, @NotBlank String idCard,
                                 @NotBlank String phone,
                                 String guardianName, String guardianPhone, @NotBlank String campusId,
                                 @NotBlank String departmentId, @NotBlank String majorCode, String majorName,
                                 String classId,
                                 @NotBlank String grade, String level, String studyForm,
                                 @NotBlank String enrollmentDate,
                                 String expectedGraduationDate, String sourceType, String remark) {
    }

    /**
     * StudentUpdateRequest 类型。
     */
    public record StudentUpdateRequest(String name, String idCard, String phone, String classId,
                                String majorCode, String expectedGraduationDate, String remark,
                                Integer version) {
    }

    /**
     * TermRegisterRequest 类型。
     */
    public record TermRegisterRequest(String term, String remark) {
    }

    /**
     * TermRegisterBatchRequest 类型。
     */
    public record TermRegisterBatchRequest(String term, List<String> campusIds, List<String> grades,
                                    List<String> majorCodes, List<String> classIds,
                                    List<String> studentIds, Boolean ignoreFeeGate, String remark) {
    }

    /**
     * StatusChangeRequest 类型。
     */
    public record StatusChangeRequest(String changeType, String effectiveDate, String term, String toStatus,
                               String toMajor, String toDepartmentId, String toClassId,
                               String suspendReason, String expectedResumeDate, String withdrawReason,
                               String extendToTerm, String reason,
                               List<AdmissionDtos.Attachment> attachments) {
    }

    /**
     * GraduationRequest 类型。
     */
    public record GraduationRequest(String term, String graduationType, Boolean creditsOk,
                             Boolean manualMaterialsOk, String remark) {
    }

    /**
     * ApprovalRequest 类型。
     */
    public record ApprovalRequest(String decision, String comment, Integer version) {
    }

    /**
     * 批量导入：PRD 为 Excel 模板（fileId）；MVP 未接对象存储，追加可选 {@code rows}
     * 以 JSON 行承载同一批字段，便于联调与自动化测试。
     */
    public record StudentImportRequest(String fileId, String term, String sourceType, Boolean dryRun,
                                List<Map<String, Object>> rows) {
    }
}
