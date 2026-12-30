package com.fenglin.cloud.hcm;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

import com.fenglin.cloud.hcm.HcmDtos.Attachment;

/**
 * 招聘与人才接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的 recruit schema 一一对应。
 */
public final class RecruitDtos {

    private RecruitDtos() {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Requisition(String id, String requisitionNo, String title, String departmentId,
                              String departmentName, String positionId, String positionName,
                              int headcount, int filledCount, String employmentType, String status,
                              String ownerEmployeeId, String ownerName, String description,
                              String openedAt, String closedAt, String createdBy, String createdAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record RequisitionPage(List<Requisition> items, int total, int page, int size) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Candidate(String id, String requisitionId, String requisitionNo, String name,
                            String mobile, String email, String source, String stage,
                            String currentCompany, BigDecimal expectedSalary, Attachment resume,
                            String ownerEmployeeId, String ownerName, String employeeId,
                            String rejectReason, String createdAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record CandidatePage(List<Candidate> items, int total, int page, int size) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Interview(String id, String candidateId, int roundNo, String roundName,
                            String interviewerEmployeeId, String interviewerName, String scheduledAt,
                            int durationMinutes, String mode, String status, String feedback,
                            Integer score, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Offer(String id, String candidateId, String candidateName, String requisitionId,
                        String requisitionNo, BigDecimal baseSalary, BigDecimal bonus, String currency,
                        String status, String approverEmployeeId, String approverName,
                        String approvedAt, String approvalComment, String acceptedAt,
                        String declinedAt, String declineReason, String expiresOn, String createdBy,
                        String createdAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record OfferPage(List<Offer> items, long total, int page, int size) {
    }

    /**
     * 明细记录，作为人力资源域内部传递的数据载体。
     */
    public record CandidateDetail(Candidate candidate, Requisition requisition,
                                  List<Interview> interviews, List<Offer> offers) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record RequisitionRequest(@NotBlank String requisitionNo, @NotBlank String title,
                                     @NotBlank String departmentId, @NotBlank String positionId, Integer headcount,
                                     @NotBlank String employmentType, String ownerEmployeeId, String description) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record RequisitionStatusRequest(@NotBlank String status, String reason) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CandidateRequest(@NotBlank String requisitionId, @NotBlank String name, String mobile, String email,
                                   @NotBlank String source, String currentCompany, BigDecimal expectedSalary,
                                   Attachment resume, String ownerEmployeeId) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CandidateStageRequest(@NotBlank String stage, String reason) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record InterviewRequest(Integer roundNo, String roundName, String interviewerEmployeeId,
                                   String scheduledAt, Integer durationMinutes, @NotBlank String mode) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record InterviewFeedbackRequest(@NotBlank String feedback, Integer score, String result) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OfferRequest(BigDecimal baseSalary, BigDecimal bonus, String currency,
                               String expiresOn) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OfferApprovalRequest(String comment) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OfferAcceptRequest(String acceptedAt, String plannedOnboardDate) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OfferDeclineRequest(String reason) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ConvertRequest(String employeeNo, String departmentId, String positionId,
                                 String managerId, String legalEntityId, String hireDate,
                                 Integer probationMonths, String username, String gender,
                                 String mobile, String email, String birthDate, String idCardNo) {
    }
}
