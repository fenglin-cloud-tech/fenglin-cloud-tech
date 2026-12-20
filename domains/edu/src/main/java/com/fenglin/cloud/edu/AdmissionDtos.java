package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

/**
 * 招生与录取（EDU-V03）请求体：字段与 contracts/education.openapi.yaml 一致。
 */
final class AdmissionDtos {

    private AdmissionDtos() {
    }

    record Attachment(String fileId, String fileName, String fileType, Long size) {
    }

    record PlanRequest(String schoolYear, String batchCode, String campusId, String departmentId,
                       String majorCode, String majorName, String level, Integer planCount,
                       String feeStandardItemId, BigDecimal depositAmount, String applicationStartAt,
                       String applicationEndAt, Boolean examRequired, BigDecimal minScore,
                       Integer version, String remark) {
    }

    record ApplicationRequest(String planId, String applicantName, String idCard, String gender,
                              String birthDate, String phone, String guardianName,
                              String guardianPhone, String channel, String crmLeadId,
                              String firstChoiceMajor, String secondChoiceMajor,
                              List<Attachment> attachments, String remark) {
    }

    record ReviewRequest(String result, String reasonCode, String reason, String resubmitDeadline,
                         Integer version) {
    }

    record ExamResultRequest(String examId, BigDecimal examScore, BigDecimal interviewScore,
                             String remark) {
    }

    record AdmissionExamRequest(String planId, String campusId, String examType, String examDate,
                                String startTime, String endTime, String venueRoomId,
                                String venueText, Integer capacity, List<String> invigilatorIds) {
    }

    record OfferBatchRequest(List<String> applicationIds, String acceptDeadline,
                             BigDecimal depositAmount, List<String> notifyChannel) {
    }

    record OfferConfirmRequest(String manualPaymentNo, BigDecimal manualAmount, String remark) {
    }

    record EnrollmentRequest(String offerId, String campusId, String departmentId, String majorCode,
                             String classId, String checkinAt) {
    }

    record DeferRequest(String deferToYear, String reason) {
    }

    record CancelRequest(String reason, String reasonCode) {
    }
}
