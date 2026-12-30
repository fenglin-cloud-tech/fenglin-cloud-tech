package com.fenglin.cloud.cln.dto;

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

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record Address(String province, String city, String district, String detail) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientCreateRequest(@NotBlank String name, String gender, String birthDate, String idType,
                                       String idNo, String phone, String insuranceType,
                                       String insuranceNo, String primaryCampusId,
                                       String guardianName, String guardianPhone, Address address,
                                       Boolean privacyConsent, String allergySummary) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientUpdateRequest(@NotBlank String name, String gender, String birthDate, String phone,
                                       String insuranceType, String insuranceNo,
                                       String primaryCampusId, String guardianName,
                                       String guardianPhone, Address address, String allergySummary,
                                       Integer version) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record PatientView(String patientId, String patientNo, String name, String gender,
                              String birthDate, String idNoMasked, String phoneMasked,
                              String insuranceType, String campusId, String status,
                              String mergedInto, Integer version,
                              List<PatientMatchCandidate> duplicateCandidates) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record PatientPage(List<PatientView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientMatchRequest(String idType, String idNo, String name, String gender,
                                      String birthDate, String phone) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record PatientMatchCandidate(String patientId, String patientNo, String name,
                                        String gender, String birthDate, String idNoMasked,
                                        double matchScore, List<String> matchedFields) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record PatientMatchResponse(String matchType, PatientView patient,
                                       List<PatientMatchCandidate> candidates) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientMergeRequest(String targetPatientId, String reason, Boolean confirmed) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record Affected(int visits, int orders, int charges) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record PatientMergeResult(String mergeLogId, String sourcePatientId,
                                     String targetPatientId, Affected affected, String mergedAt) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientSplitRequest(String reason, Boolean restoreIdentifiers) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PatientIdentifierRequest(String idType, @NotBlank String idNo, String issuer,
                                           Boolean isPrimary) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record PatientIdentifierView(String identifierId, String patientId, String idType,
                                        String idNoMasked, boolean primary, String status,
                                        String sourceSystem) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record TimelineEntry(String type, String id, String occurredAt, String status,
                                String summary) {
    }

    // ---------------------------------------------------------------- 号源与挂号

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SlotCreateRequest(String campusId, String departmentId, @NotBlank String doctorId,
                                    @NotBlank String doctorName, String slotDate, String period,
                                    String startTime, String endTime, String regType,
                                    BigDecimal feeAmount, Integer capacity) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SlotView(String slotId, String campusId, String departmentId, String doctorId,
                           String doctorName, String slotDate, String period, String startTime,
                           String endTime, String regType, BigDecimal feeAmount, int capacity,
                           int bookedCount, int heldCount, int available, String status,
                           int version, String campusName, String departmentName) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record SlotPage(List<SlotView> items, int total, int page, int size, int pages) {
    }

    /**
     * 批次记录，作为临床医疗域内部传递的数据载体。
     */
    public record SlotBatchResult(int created, int skipped, List<String> slotIds) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SlotPublishRequest(List<String> slotIds) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SlotCloseRequest(String reason) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record RegistrationCreateRequest(String patientId, String slotId, String regType,
                                            String channel, String insuranceType, String remark) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record RegistrationView(String registrationId, String registrationNo, String patientId,
                                   String patientName, String slotId, String campusId,
                                   String departmentId, String departmentName, String doctorId,
                                   String doctorName, String visitDate, String period, String regType,
                                   String channel, String queueNo, BigDecimal feeAmount,
                                   String chargeId, String insuranceType, String status,
                                   String paymentStatus, String holdExpiresAt, String cancelReason,
                                   int version) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record RegistrationPage(List<RegistrationView> items, int total, int page, int size,
                                   int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record RegistrationCancelRequest(String reason, Boolean refundFee) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record RegistrationCancelResult(String registrationId, String status,
                                           String paymentStatus, BigDecimal refundAmount,
                                           boolean slotReleased) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record RegistrationReassignRequest(String targetSlotId, String reason) {
    }

    // ---------------------------------------------------------------- 就诊与队列

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record CheckInResult(String visitId, String visitNo, String queueTicketId, String queueNo,
                                String departmentName, String doctorName, int waitingAhead,
                                String triageLevel, String status) {
    }

    /**
     * 工单视图对象，仅承载对外展示字段。
     */
    public record QueueTicketView(String ticketId, String visitId, String queueNo, String patientId,
                                  int priority, String status, int callCount, String calledAt,
                                  int waitingMinutes) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record QueueView(String departmentId, String queueDate, List<QueueTicketView> currentCalled,
                            List<QueueTicketView> waiting, int estimatedWaitMinutes) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record VisitStartRequest(String registrationId, String doctorId, String visitType) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record TriageView(String triageId, String visitId, BigDecimal temperature, Integer pulse,
                             Integer respiration, Integer systolic, Integer diastolic,
                             BigDecimal height, BigDecimal weight, Integer painScore,
                             String triageLevel, String overrideReason, String nurseId,
                             String recordedAt) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record VisitView(String visitId, String visitNo, String patientId, String registrationId,
                            String campusId, String departmentId, String doctorId, String visitType,
                            String triageLevel, String status, String startedAt, String finishedAt,
                            int orderCount, int version, TriageView latestTriage,
                            QueueTicketView queueTicket, String patientName,
                            String departmentName, String doctorName) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record VisitPage(List<VisitView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record VisitFinishRequest(String diagnosisSummary, Boolean needFollowUp,
                                     Integer followUpDays) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record ChargeReference(String chargeId, String status) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record VisitFinishResult(String visitId, String status, String finishedAt,
                                    ChargeReference charge) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record TriageRequest(BigDecimal temperature, Integer pulse, Integer respiration,
                                Integer systolic, Integer diastolic, BigDecimal height,
                                BigDecimal weight, Integer painScore, String triageLevel,
                                String overrideReason, String note) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record VisitTransferRequest(@NotBlank String toDepartmentId, String toDoctorId, @NotBlank String reason) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record QueueSkipRequest(String reason) {
    }

    // ---------------------------------------------------------------- 医嘱与病历

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record OrderLineRequest(String orderType, String chargeItemId, String itemName, String spec,
                                   String unit, BigDecimal quantity, String priority,
                                   BigDecimal dosage, String dosageUnit, String frequency,
                                   String route, Integer days, String clinicalNote) {
    }

    /**
     * 订单批次请求体，字段与契约 schema 一一对应。
     */
    public record OrderBatchRequest(String visitId, List<OrderLineRequest> orders) {
    }

    /**
     * 订单视图对象，仅承载对外展示字段。
     */
    public record OrderView(String orderId, String orderNo, String visitId, String orderType,
                            String chargeItemId, String itemName, String spec, String unit,
                            BigDecimal quantity, BigDecimal dosage, String dosageUnit,
                            String frequency, String route, Integer days, BigDecimal amount,
                            String status, String clinicalNote, String executedAt, int revision) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record RejectedLine(int index, String code, String message) {
    }

    /**
     * 订单批次记录，作为临床医疗域内部传递的数据载体。
     */
    public record OrderBatchResult(String visitId, List<OrderView> created,
                                   List<RejectedLine> rejected) {
    }

    /**
     * 订单分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record OrderPage(List<OrderView> items, int total, int page, int size, int pages) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record OrderExecuteRequest(String executionNote, String executedAt) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record OrderReasonRequest(String reason) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record Diagnosis(String icdCode, String icdName, String type, String certainty) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record EmrCreateRequest(String visitId, String templateId, String chiefComplaint,
                                   String presentIllness, String pastHistory, String physicalExam,
                                   List<Diagnosis> diagnosis, String treatmentPlan) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record EmrUpdateRequest(String chiefComplaint, String presentIllness, String pastHistory,
                                   String physicalExam, List<Diagnosis> diagnosis,
                                   String treatmentPlan, Integer version) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record EmrVersionView(int revision, String status, String savedAt, String savedBy,
                                 String changeReason) {
    }

    /**
     * 文档视图对象，仅承载对外展示字段。
     */
    public record EmrDocumentView(String documentId, String visitId, String patientId,
                                  String doctorId, String templateId, String chiefComplaint,
                                  String presentIllness, String pastHistory, String physicalExam,
                                  String treatmentPlan, List<Diagnosis> diagnosis, String status,
                                  String signedAt, String signedBy, String signatureHash,
                                  String amendedFrom, String amendReason, Integer version,
                                  List<EmrVersionView> history) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record EmrSignRequest(Boolean confirm, String signatureMethod) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record EmrAmendRequest(String reason, Map<String, Object> changes) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record EmrTemplateView(String templateId, String name, String departmentId,
                                  String docType, boolean isDefault, String status, int version) {
    }

    /**
     * 项目视图对象，仅承载对外展示字段。
     */
    public record PrescriptionItemView(String itemId, String orderId, String drugName, String spec,
                                       BigDecimal dosage, String frequency, String route,
                                       Integer days, BigDecimal quantity, String unit,
                                       BigDecimal unitPrice, BigDecimal amount) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record PrescriptionView(String prescriptionId, String rxNo, String visitId,
                                   String orderId, String status, BigDecimal totalAmount,
                                   String rejectReason, String verifiedBy, String dispensedAt,
                                   int revision, List<PrescriptionItemView> items) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record DispenseRequest(String warehouseId, List<DispenseItem> items) {
    }

    /**
     * 项目记录，作为临床医疗域内部传递的数据载体。
     */
    public record DispenseItem(String itemId, BigDecimal quantity) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record DispenseShortage(String itemId, String drugName, BigDecimal required,
                                   BigDecimal available) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record DispenseResult(String prescriptionId, String status, String stockMovementId,
                                 List<DispenseShortage> shortages) {
    }

    /**
     * 项目记录，作为临床医疗域内部传递的数据载体。
     */
    public record LisResultItem(String code, String name, String value, String unit,
                                String refRange, String abnormalFlag) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record LisResultRequest(String specimenNo, String resultNo, String patientId,
                                   String visitId, String orderId, String reportedAt,
                                   Boolean criticalFlag, List<LisResultItem> items) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record LisResultAck(boolean accepted, String resultId, String orderStatus,
                               boolean duplicated) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record LisResultView(String resultId, String specimenNo, String resultNo, String orderId,
                                String visitId, String patientId, String reportedAt,
                                boolean criticalFlag, int abnormalCount,
                                List<LisResultItem> items) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record LisResultPage(List<LisResultView> items, int total, int page, int size,
                                int pages) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record PacsReportView(String reportId, String studyId, String studyInstanceUid,
                                 String visitId, String patientId, String orderId, String modality,
                                 String studyAt, int reportVersion, String conclusion,
                                 String reportUrl, String releasedAt) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record PacsReportPage(List<PacsReportView> items, int total, int page, int size,
                                 int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record LisSpecimenRequest(String specimenNo, String orderId, String status,
                                     String occurredAt) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PacsStudyRequest(String studyInstanceUid, String visitId, String orderId,
                                   String modality, String studyAt) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record PacsReportRequest(String studyInstanceUid, String visitId, String orderId,
                                    String modality, Integer reportVersion, String conclusion,
                                    String reportUrl, String releasedAt) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record HisPatientRequest(String hisPatientNo, String name, String gender,
                                    String birthDate, String phone) {
    }
}
