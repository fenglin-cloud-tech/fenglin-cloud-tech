package com.fenglin.cloud.cln;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 临床域请求/响应模型：字段与 contracts/healthcare.openapi.yaml 的 schema 逐项对齐。
 */
public final class ClnDtos {

    private ClnDtos() {
    }

    // ---------------------------------------------------------------- 患者主索引

    public record Address(String province, String city, String district, String detail) {
    }

    public record PatientCreateRequest(@NotBlank String name, String gender, String birthDate, String idType,
                                       String idNo, String phone, String insuranceType,
                                       String insuranceNo, String primaryCampusId,
                                       String guardianName, String guardianPhone, Address address,
                                       Boolean privacyConsent, String allergySummary) {
    }

    public record PatientUpdateRequest(@NotBlank String name, String gender, String birthDate, String phone,
                                       String insuranceType, String insuranceNo,
                                       String primaryCampusId, String guardianName,
                                       String guardianPhone, Address address, String allergySummary,
                                       Integer version) {
    }

    public record PatientView(String patientId, String patientNo, String name, String gender,
                              String birthDate, String idNoMasked, String phoneMasked,
                              String insuranceType, String campusId, String status,
                              String mergedInto, Integer version,
                              List<PatientMatchCandidate> duplicateCandidates) {
    }

    public record PatientPage(List<PatientView> items, int total, int page, int size, int pages) {
    }

    public record PatientMatchRequest(String idType, String idNo, String name, String gender,
                                      String birthDate, String phone) {
    }

    public record PatientMatchCandidate(String patientId, String patientNo, String name,
                                        String gender, String birthDate, String idNoMasked,
                                        double matchScore, List<String> matchedFields) {
    }

    public record PatientMatchResponse(String matchType, PatientView patient,
                                       List<PatientMatchCandidate> candidates) {
    }

    public record PatientMergeRequest(String targetPatientId, String reason, Boolean confirmed) {
    }

    public record Affected(int visits, int orders, int charges) {
    }

    public record PatientMergeResult(String mergeLogId, String sourcePatientId,
                                     String targetPatientId, Affected affected, String mergedAt) {
    }

    public record PatientSplitRequest(String reason, Boolean restoreIdentifiers) {
    }

    public record PatientIdentifierRequest(String idType, @NotBlank String idNo, String issuer,
                                           Boolean isPrimary) {
    }

    public record PatientIdentifierView(String identifierId, String patientId, String idType,
                                        String idNoMasked, boolean primary, String status,
                                        String sourceSystem) {
    }

    public record TimelineEntry(String type, String id, String occurredAt, String status,
                                String summary) {
    }

    // ---------------------------------------------------------------- 号源与挂号

    public record SlotCreateRequest(String campusId, String departmentId, @NotBlank String doctorId,
                                    @NotBlank String doctorName, String slotDate, String period,
                                    String startTime, String endTime, String regType,
                                    BigDecimal feeAmount, Integer capacity) {
    }

    public record SlotView(String slotId, String campusId, String departmentId, String doctorId,
                           String doctorName, String slotDate, String period, String startTime,
                           String endTime, String regType, BigDecimal feeAmount, int capacity,
                           int bookedCount, int heldCount, int available, String status,
                           int version, String campusName, String departmentName) {
    }

    public record SlotPage(List<SlotView> items, int total, int page, int size, int pages) {
    }

    public record SlotBatchResult(int created, int skipped, List<String> slotIds) {
    }

    public record SlotPublishRequest(List<String> slotIds) {
    }

    public record SlotCloseRequest(String reason) {
    }

    public record RegistrationCreateRequest(String patientId, String slotId, String regType,
                                            String channel, String insuranceType, String remark) {
    }

    public record RegistrationView(String registrationId, String registrationNo, String patientId,
                                   String patientName, String slotId, String campusId,
                                   String departmentId, String departmentName, String doctorId,
                                   String doctorName, String visitDate, String period, String regType,
                                   String channel, String queueNo, BigDecimal feeAmount,
                                   String chargeId, String insuranceType, String status,
                                   String paymentStatus, String holdExpiresAt, String cancelReason,
                                   int version) {
    }

    public record RegistrationPage(List<RegistrationView> items, int total, int page, int size,
                                   int pages) {
    }

    public record RegistrationCancelRequest(String reason, Boolean refundFee) {
    }

    public record RegistrationCancelResult(String registrationId, String status,
                                           String paymentStatus, BigDecimal refundAmount,
                                           boolean slotReleased) {
    }

    public record RegistrationReassignRequest(String targetSlotId, String reason) {
    }

    // ---------------------------------------------------------------- 就诊与队列

    public record CheckInResult(String visitId, String visitNo, String queueTicketId, String queueNo,
                                String departmentName, String doctorName, int waitingAhead,
                                String triageLevel, String status) {
    }

    public record QueueTicketView(String ticketId, String visitId, String queueNo, String patientId,
                                  int priority, String status, int callCount, String calledAt,
                                  int waitingMinutes) {
    }

    public record QueueView(String departmentId, String queueDate, List<QueueTicketView> currentCalled,
                            List<QueueTicketView> waiting, int estimatedWaitMinutes) {
    }

    public record VisitStartRequest(String registrationId, String doctorId, String visitType) {
    }

    public record TriageView(String triageId, String visitId, BigDecimal temperature, Integer pulse,
                             Integer respiration, Integer systolic, Integer diastolic,
                             BigDecimal height, BigDecimal weight, Integer painScore,
                             String triageLevel, String overrideReason, String nurseId,
                             String recordedAt) {
    }

    public record VisitView(String visitId, String visitNo, String patientId, String registrationId,
                            String campusId, String departmentId, String doctorId, String visitType,
                            String triageLevel, String status, String startedAt, String finishedAt,
                            int orderCount, int version, TriageView latestTriage,
                            QueueTicketView queueTicket, String patientName,
                            String departmentName, String doctorName) {
    }

    public record VisitPage(List<VisitView> items, int total, int page, int size, int pages) {
    }

    public record VisitFinishRequest(String diagnosisSummary, Boolean needFollowUp,
                                     Integer followUpDays) {
    }

    public record ChargeReference(String chargeId, String status) {
    }

    public record VisitFinishResult(String visitId, String status, String finishedAt,
                                    ChargeReference charge) {
    }

    public record TriageRequest(BigDecimal temperature, Integer pulse, Integer respiration,
                                Integer systolic, Integer diastolic, BigDecimal height,
                                BigDecimal weight, Integer painScore, String triageLevel,
                                String overrideReason, String note) {
    }

    public record VisitTransferRequest(@NotBlank String toDepartmentId, String toDoctorId, @NotBlank String reason) {
    }

    public record QueueSkipRequest(String reason) {
    }

    // ---------------------------------------------------------------- 医嘱与病历

    public record OrderLineRequest(String orderType, String chargeItemId, String itemName, String spec,
                                   String unit, BigDecimal quantity, String priority,
                                   BigDecimal dosage, String dosageUnit, String frequency,
                                   String route, Integer days, String clinicalNote) {
    }

    public record OrderBatchRequest(String visitId, List<OrderLineRequest> orders) {
    }

    public record OrderView(String orderId, String orderNo, String visitId, String orderType,
                            String chargeItemId, String itemName, String spec, String unit,
                            BigDecimal quantity, BigDecimal dosage, String dosageUnit,
                            String frequency, String route, Integer days, BigDecimal amount,
                            String status, String clinicalNote, String executedAt, int revision) {
    }

    public record RejectedLine(int index, String code, String message) {
    }

    public record OrderBatchResult(String visitId, List<OrderView> created,
                                   List<RejectedLine> rejected) {
    }

    public record OrderPage(List<OrderView> items, int total, int page, int size, int pages) {
    }

    public record OrderExecuteRequest(String executionNote, String executedAt) {
    }

    public record OrderReasonRequest(String reason) {
    }

    public record Diagnosis(String icdCode, String icdName, String type, String certainty) {
    }

    public record EmrCreateRequest(String visitId, String templateId, String chiefComplaint,
                                   String presentIllness, String pastHistory, String physicalExam,
                                   List<Diagnosis> diagnosis, String treatmentPlan) {
    }

    public record EmrUpdateRequest(String chiefComplaint, String presentIllness, String pastHistory,
                                   String physicalExam, List<Diagnosis> diagnosis,
                                   String treatmentPlan, Integer version) {
    }

    public record EmrVersionView(int revision, String status, String savedAt, String savedBy,
                                 String changeReason) {
    }

    public record EmrDocumentView(String documentId, String visitId, String patientId,
                                  String doctorId, String templateId, String chiefComplaint,
                                  String presentIllness, String pastHistory, String physicalExam,
                                  String treatmentPlan, List<Diagnosis> diagnosis, String status,
                                  String signedAt, String signedBy, String signatureHash,
                                  String amendedFrom, String amendReason, Integer version,
                                  List<EmrVersionView> history) {
    }

    public record EmrSignRequest(Boolean confirm, String signatureMethod) {
    }

    public record EmrAmendRequest(String reason, Map<String, Object> changes) {
    }

    public record EmrTemplateView(String templateId, String name, String departmentId,
                                  String docType, boolean isDefault, String status, int version) {
    }

    public record PrescriptionItemView(String itemId, String orderId, String drugName, String spec,
                                       BigDecimal dosage, String frequency, String route,
                                       Integer days, BigDecimal quantity, String unit,
                                       BigDecimal unitPrice, BigDecimal amount) {
    }

    public record PrescriptionView(String prescriptionId, String rxNo, String visitId,
                                   String orderId, String status, BigDecimal totalAmount,
                                   String rejectReason, String verifiedBy, String dispensedAt,
                                   int revision, List<PrescriptionItemView> items) {
    }

    public record DispenseRequest(String warehouseId, List<DispenseItem> items) {
    }

    public record DispenseItem(String itemId, BigDecimal quantity) {
    }

    public record DispenseShortage(String itemId, String drugName, BigDecimal required,
                                   BigDecimal available) {
    }

    public record DispenseResult(String prescriptionId, String status, String stockMovementId,
                                 List<DispenseShortage> shortages) {
    }

    public record LisResultItem(String code, String name, String value, String unit,
                                String refRange, String abnormalFlag) {
    }

    public record LisResultRequest(String specimenNo, String resultNo, String patientId,
                                   String visitId, String orderId, String reportedAt,
                                   Boolean criticalFlag, List<LisResultItem> items) {
    }

    public record LisResultAck(boolean accepted, String resultId, String orderStatus,
                               boolean duplicated) {
    }

    public record LisResultView(String resultId, String specimenNo, String resultNo, String orderId,
                                String visitId, String patientId, String reportedAt,
                                boolean criticalFlag, int abnormalCount,
                                List<LisResultItem> items) {
    }

    public record LisResultPage(List<LisResultView> items, int total, int page, int size,
                                int pages) {
    }

    public record PacsReportView(String reportId, String studyId, String studyInstanceUid,
                                 String visitId, String patientId, String orderId, String modality,
                                 String studyAt, int reportVersion, String conclusion,
                                 String reportUrl, String releasedAt) {
    }

    public record PacsReportPage(List<PacsReportView> items, int total, int page, int size,
                                 int pages) {
    }

    public record LisSpecimenRequest(String specimenNo, String orderId, String status,
                                     String occurredAt) {
    }

    public record PacsStudyRequest(String studyInstanceUid, String visitId, String orderId,
                                   String modality, String studyAt) {
    }

    public record PacsReportRequest(String studyInstanceUid, String visitId, String orderId,
                                    String modality, Integer reportVersion, String conclusion,
                                    String reportUrl, String releasedAt) {
    }

    public record HisPatientRequest(String hisPatientNo, String name, String gender,
                                    String birthDate, String phone) {
    }
}
