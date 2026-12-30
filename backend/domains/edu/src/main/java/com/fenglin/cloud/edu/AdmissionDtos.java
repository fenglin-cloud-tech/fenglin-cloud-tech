package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 招生与录取（EDU-V03）请求体：字段与 contracts/education.openapi.yaml 一致。
 */
final class AdmissionDtos {

    private AdmissionDtos() {
    }

    record Attachment(String fileId, String fileName, String fileType, Long size) {
    }

    record PlanRequest(String schoolYear, String batchCode, @NotBlank String campusId, @NotBlank String departmentId,
                       @NotBlank String majorCode, @NotBlank String majorName, String level, Integer planCount,
                       @NotBlank String feeStandardItemId, BigDecimal depositAmount, String applicationStartAt,
                       String applicationEndAt, Boolean examRequired, BigDecimal minScore,
                       Integer version, String remark) {
    }

    record ApplicationRequest(@NotBlank String planId, @NotBlank String applicantName, @NotBlank String idCard,
                              String gender, @NotBlank String birthDate, @NotBlank String phone, String guardianName,
                              String guardianPhone, String channel, String crmLeadId,
                              @NotBlank String firstChoiceMajor, String secondChoiceMajor,
                              List<Attachment> attachments, String remark) {
    }

    record ReviewRequest(String result, String reasonCode, String reason, String resubmitDeadline,
                         Integer version) {
    }

    record ExamResultRequest(String examId, BigDecimal examScore, BigDecimal interviewScore,
                             String remark) {
    }

    record AdmissionExamRequest(@NotBlank String planId, @NotBlank String campusId, String examType,
                                @NotBlank String examDate, @NotBlank String startTime, @NotBlank String endTime,
                                String venueRoomId, @NotBlank String venueText, Integer capacity,
                                List<String> invigilatorIds) {
    }

    record OfferBatchRequest(List<String> applicationIds, String acceptDeadline,
                             BigDecimal depositAmount, List<String> notifyChannel) {
    }

    record OfferConfirmRequest(String manualPaymentNo, BigDecimal manualAmount, String remark) {
    }

    record EnrollmentRequest(@NotBlank String offerId, @NotBlank String campusId, @NotBlank String departmentId,
                             @NotBlank String majorCode, String classId, String checkinAt) {
    }

    record DeferRequest(String deferToYear, String reason) {
    }

    record CancelRequest(@NotBlank String reason, String reasonCode) {
    }
}
