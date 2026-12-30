package com.fenglin.cloud.grc.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 法务与诉讼（GRC-02）、内控与审计（GRC-03）接口出参/入参：
 * 与 ecosystem/contracts/openapi/grc.yaml 的 Legal* / Audit* schema 一一对应。
 */
public final class GrcLegalAuditDtos {

    private GrcLegalAuditDtos() {
    }

    // ---------------------------------------------------------------- GRC-02 法务：律所与律师

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record LawFirm(String id, String code, String name, String grade, String contact,
                          String phone, String email, String address, String status,
                          String remark, int lawyerCount) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record LawFirmRequest(String code, String name, String grade, String contact,
                                 String phone, String email, String address, String status,
                                 String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Lawyer(String id, String code, String firmId, String firmName, String name,
                         String licenseNo, String specialty, String phone, String email,
                         BigDecimal hourlyRate, String status, String remark, int caseCount) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record LawyerRequest(String code, String firmId, String name, String licenseNo,
                                String specialty, String phone, String email,
                                BigDecimal hourlyRate, String status, String remark) {
    }

    // ---------------------------------------------------------------- GRC-02 法务：案件

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalCase(String id, String caseNo, String title, String caseType,
                            String caseTypeLabel, String stage, String stageLabel, String court,
                            String cause, String opposingParty, BigDecimal claimAmount,
                            String currency, String departmentId, String departmentName,
                            String ownerId, String ownerName, String lawFirmId,
                            String lawFirmName, String lawyerId, String lawyerName,
                            String filingDate, String judgmentDate, String enforcementDate,
                            String closedAt, String result, String resultLabel, String remark,
                            BigDecimal feeTotal, BigDecimal paidFeeTotal,
                            BigDecimal recoveryTotal, String createdAt, String updatedAt) {
    }

    /**
     * 法务分页记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalCasePage(List<LegalCase> items, int total, int page, int size,
                                Map<String, Integer> stageCounts) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record CreateLegalCaseRequest(String caseNo, @NotBlank String title, String caseType, String court,
                                         String cause, String opposingParty,
                                         BigDecimal claimAmount, String currency,
                                         String departmentId, String departmentName,
                                         String ownerId, String ownerName, String lawFirmId,
                                         String lawyerId, String filingDate, String remark) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record UpdateLegalCaseRequest(String title, String court, String cause,
                                         String opposingParty, BigDecimal claimAmount,
                                         String currency, String departmentId,
                                         String departmentName, String ownerId, String ownerName,
                                         String lawFirmId, String lawyerId, String result,
                                         String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record CaseStage(String id, String caseId, String stage, String stageLabel,
                           String occurredAt, String operator, String summary) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record CaseStageRequest(String stage, String occurredAt, String summary) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record CloseCaseRequest(String result, String closedAt, String summary) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalFee(String id, String caseId, String feeNo, String feeType,
                           String feeTypeLabel, BigDecimal amount, String currency,
                           String incurredDate, String payee, String status, String statusLabel,
                           String paidAt, String invoiceNo, String remark) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record LegalFeeRequest(String feeType, BigDecimal amount, String currency,
                                  String incurredDate, String payee, String status,
                                  String invoiceNo, String remark) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalRecovery(String id, String caseId, String recoveryNo, BigDecimal amount,
                                String currency, String receivedDate, String payer, String method,
                                String remark) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record LegalRecoveryRequest(BigDecimal amount, String currency, String receivedDate,
                                       String payer, String method, String remark) {
    }

    /**
     * 法务明细记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalCaseDetail(LegalCase legalCase, List<CaseStage> stages,
                                  List<LegalFee> fees, List<LegalRecovery> recoveries) {
    }

    // ---------------------------------------------------------------- GRC-02 法务：咨询 / 知识产权 / 风险

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalConsultation(String id, String ticketNo, String subject, String category,
                                    String priority, String priorityLabel, String status,
                                    String statusLabel, String requesterId, String requesterName,
                                    String departmentName, String question, String assigneeId,
                                    String assigneeName, String answer, String answeredAt,
                                    String closedAt, String createdAt, String updatedAt) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record LegalConsultationRequest(String subject, String category, String priority,
                                           String requesterId, String requesterName,
                                           String departmentName, String question,
                                           String assigneeId, String assigneeName) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ConsultationAnswerRequest(String answer) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record IpAsset(String id, String ipNo, String ipType, String ipTypeLabel, String name,
                          String applicant, String ownerDept, String status, String statusLabel,
                          String applyDate, String grantDate, String expiryDate, String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record IpAssetRequest(String ipNo, String ipType, String name, String applicant,
                                 String ownerDept, String status, String applyDate,
                                 String grantDate, String expiryDate, String remark) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalRisk(String id, String riskNo, String title, String category, String level,
                            String levelLabel, String probability, String impact, String status,
                            String statusLabel, String ownerId, String ownerName,
                            String departmentName, String dueDate, String mitigation,
                            String source, String relatedCaseId, String createdAt,
                            String updatedAt) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record LegalRiskRequest(String title, String category, String level, String probability,
                                   String impact, String status, String ownerId, String ownerName,
                                   String departmentName, String dueDate, String mitigation,
                                   String source, String relatedCaseId) {
    }

    /**
     * 法务请求体，字段与契约 schema 一一对应。
     */
    public record LegalRiskStatusRequest(String status, String mitigation) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalOverviewTotals(int caseCount, int openCaseCount, int closedCaseCount,
                                      BigDecimal claimAmount, BigDecimal feeAmount,
                                      BigDecimal paidFeeAmount, BigDecimal recoveryAmount,
                                      int highRiskCount, int openConsultationCount,
                                      int expiringIpCount) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalStageCount(String stage, String name, int count) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalTypeCount(String caseType, String name, int count, BigDecimal claimAmount) {
    }

    /**
     * 法务记录，作为治理合规域内部传递的数据载体。
     */
    public record LegalOverview(LegalOverviewTotals totals, List<LegalStageCount> byStage,
                                List<LegalTypeCount> byType, List<LegalRisk> highRisks) {
    }

    // ---------------------------------------------------------------- GRC-03 内控：风险矩阵与控制

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditRisk(String id, String riskNo, String name, String category,
                            String categoryLabel, int likelihood, int impact, int score,
                            String level, String levelLabel, String response, String ownerName,
                            String departmentName, String status, String statusLabel,
                            String remark) {
    }

    /**
     * 审计请求体，字段与契约 schema 一一对应。
     */
    public record AuditRiskRequest(String name, String category, Integer likelihood,
                                   Integer impact, String response, String ownerName,
                                   String departmentName, String status, String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record ControlPoint(String id, String processId, String code, String name,
                               String controlType, String controlTypeLabel, String frequency,
                               boolean keyControl, String testMethod, String ownerName,
                               String status) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ControlPointRequest(String code, String name, String controlType,
                                      String frequency, Boolean keyControl, String testMethod,
                                      String ownerName, String status) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record ControlProcess(String id, String code, String name, String domain,
                                 String ownerName, String departmentName, String status,
                                 String description, int keyControlCount,
                                 List<ControlPoint> controlPoints) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ControlProcessRequest(String code, String name, String domain, String ownerName,
                                        String departmentName, String status, String description) {
    }

    // ---------------------------------------------------------------- GRC-03 审计：计划 / 项目 / 底稿

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditPlan(String id, String planNo, String name, int planYear,
                            String planType, String planTypeLabel, String scope,
                            String startDate, String endDate, String status,
                            String statusLabel, String ownerName, String approvedAt,
                            String remark, int projectCount) {
    }

    /**
     * 审计请求体，字段与契约 schema 一一对应。
     */
    public record AuditPlanRequest(String name, Integer planYear, String planType, String scope,
                                   String startDate, String endDate, String ownerName,
                                   String remark) {
    }

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditProject(String id, String projectNo, String planId, String planNo,
                               String name, String auditType, String objective,
                               String riskLevel, String startDate, String endDate,
                               String leadAuditor, String departmentName, String status,
                               String statusLabel, String closedAt, int workpaperCount,
                               int findingCount, int openFindingCount) {
    }

    /**
     * 审计请求体，字段与契约 schema 一一对应。
     */
    public record AuditProjectRequest(String planId, String name, String auditType,
                                      String objective, String riskLevel, String startDate,
                                      String endDate, String leadAuditor,
                                      String departmentName) {
    }

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditWorkpaper(String id, String projectId, String workpaperNo, String title,
                                 String procedureDesc, int sampleSize, String conclusion,
                                 String status, String statusLabel, String preparedBy,
                                 String reviewedBy, String submittedAt, String reviewedAt) {
    }

    /**
     * 审计请求体，字段与契约 schema 一一对应。
     */
    public record AuditWorkpaperRequest(String title, String procedureDesc, Integer sampleSize,
                                        String conclusion, String preparedBy) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record WorkpaperReviewRequest(String conclusion) {
    }

    // ---------------------------------------------------------------- GRC-03 审计：问题 / 整改

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditFinding(String id, String projectId, String projectNo, String findingNo,
                               String title, String description, String severity,
                               String severityLabel, String category, String categoryLabel,
                               String responsibleDept, String responsiblePerson, String status,
                               String statusLabel, String dueDate, String raisedBy,
                               String raisedAt, String closedAt, int rectificationCount,
                               int verifiedRectificationCount) {
    }

    /**
     * 审计请求体，字段与契约 schema 一一对应。
     */
    public record AuditFindingRequest(String projectId, String title, String description,
                                      String severity, String category, String responsibleDept,
                                      String responsiblePerson, String dueDate) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Rectification(String id, String findingId, String action, String ownerName,
                                String dueDate, String status, String statusLabel,
                                String evidence, String submittedAt, String verifiedAt,
                                String verifiedBy, String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record RectificationRequest(String action, String ownerName, String dueDate,
                                       String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record RectificationSubmitRequest(String evidence) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record RectificationVerifyRequest(String result, String remark) {
    }

    // ---------------------------------------------------------------- GRC-03 审计：举报 / 调查

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record MisconductReport(String id, String reportNo, String channel, String category,
                                   String categoryLabel, boolean anonymous, String reporterCode,
                                   String content, String status, String statusLabel,
                                   String receivedAt, String closedAt, String investigationNo) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record MisconductReportRequest(String channel, String category, Boolean anonymous,
                                          String content, String receivedAt) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Investigation(String id, String reportId, String reportNo,
                                String investigationNo, String leadInvestigator,
                                String teamMembers, String startDate, String conclusion,
                                String status, String statusLabel, String closedAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record InvestigationRequest(String leadInvestigator, String teamMembers,
                                       String startDate) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record InvestigationCloseRequest(String conclusion) {
    }

    // ---------------------------------------------------------------- GRC-03 审计看板

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditOverviewTotals(int planCount, int projectCount, int openProjectCount,
                                      int findingCount, int openFindingCount,
                                      int rectificationCount, int verifiedRectificationCount,
                                      BigDecimal rectificationRate, int riskCount,
                                      int criticalRiskCount, int reportCount,
                                      int investigatingReportCount) {
    }

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditSeverityCount(String severity, String name, int count) {
    }

    /**
     * 审计记录，作为治理合规域内部传递的数据载体。
     */
    public record AuditOverview(AuditOverviewTotals totals, List<AuditSeverityCount> bySeverity,
                                List<AuditSeverityCount> byProjectStatus,
                                List<AuditFinding> openFindings) {
    }
}
