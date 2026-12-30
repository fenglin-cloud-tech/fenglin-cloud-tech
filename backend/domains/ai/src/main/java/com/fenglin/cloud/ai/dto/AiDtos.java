package com.fenglin.cloud.ai.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 智能应用域接口 DTO：字段命名与 ecosystem/contracts/openapi/ai.yaml 保持一致。
 */
public final class AiDtos {

    private AiDtos() {
    }

    // ---------------------------------------------------------------- 预测

    /**
     * 模型档案记录，作为智能应用域内部传递的数据载体。
     */
    public record ModelProfile(String id, String code, String name, String targetType,
                               String algorithm, int windowSize, BigDecimal alpha,
                               BigDecimal confidenceLevel, int minHistoryPoints, String status,
                               String description, int modelVersion, String updatedBy,
                               String updatedAt) {
    }

    /**
     * 模型档案请求体，字段与契约 schema 一一对应。
     */
    public record ModelProfileRequest(String name, String algorithm, Integer windowSize,
                                      BigDecimal alpha, BigDecimal confidenceLevel,
                                      Integer minHistoryPoints, String status, String description) {
    }

    /**
     * 预测记录，作为智能应用域内部传递的数据载体。
     */
    public record ForecastRun(String id, String runNo, String targetType, String subjectType,
                              String subjectId, String subjectName, String algorithm,
                              String modelCode, int horizon, String periodFrom, String periodTo,
                              int historyPoints, int backtestPoints,
                              BigDecimal confidenceLevel, BigDecimal mape, BigDecimal biasRate,
                              BigDecimal accuracyRate, String status, String triggeredBy,
                              String sourceRunId, String operatorId, String operatorName,
                              Map<String, Object> parameters, String createdAt,
                              String completedAt) {
    }

    /**
     * 预测记录，作为智能应用域内部传递的数据载体。
     */
    public record ForecastPoint(String period, BigDecimal forecastValue, BigDecimal lowerBound,
                                BigDecimal upperBound, BigDecimal actualValue) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record BacktestSample(String period, BigDecimal actual, BigDecimal predicted,
                                 BigDecimal errorRate) {
    }

    /**
     * 预测明细记录，作为智能应用域内部传递的数据载体。
     */
    public record ForecastRunDetail(ForecastRun run, List<ForecastPoint> points,
                                    List<BacktestSample> backtest) {
    }

    /**
     * 预测记录，作为智能应用域内部传递的数据载体。
     */
    public record ForecastAccuracy(String runId, String runNo, String algorithm,
                                   int historyPoints, int backtestPoints,
                                   BigDecimal mape, BigDecimal biasRate, BigDecimal accuracyRate,
                                   String method, List<BacktestSample> samples) {
    }

    /**
     * 预测请求体，字段与契约 schema 一一对应。
     */
    public record ForecastRunRequest(String targetType, String subjectType, String subjectId,
                                     String algorithm, String modelCode, Integer horizon,
                                     Integer historyPeriods, Integer backtestPoints,
                                     BigDecimal confidenceLevel) {
    }

    /**
     * 预测分页记录，作为智能应用域内部传递的数据载体。
     */
    public record ForecastRunPage(List<ForecastRun> items, int total, int page, int size) {
    }

    // ---------------------------------------------------------------- 风险预警

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record ChurnFeature(String code, String label, BigDecimal weight,
                               BigDecimal dimensionScore, BigDecimal contribution, String value) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record ChurnScore(String customerId, String customerName, String region, String level,
                             BigDecimal score, BigDecimal activityScore,
                             BigDecimal frequencyScore, BigDecimal declineScore,
                             BigDecimal complaintScore, int orderCountRecent,
                             int orderCountPrevious, BigDecimal amountRecent,
                             BigDecimal amountPrevious, int complaintCount, int ticketCount,
                             String lastOrderPeriod, String modelCode,
                             List<ChurnFeature> features, String evaluatedAt) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record ChurnEvaluation(String modelCode, int total, int high, int medium, int low,
                                  String evaluatedAt, List<ChurnScore> items) {
    }

    /**
     * 智能应用请求体，字段与契约 schema 一一对应。
     */
    public record ChurnEvaluateRequest(String modelCode) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record AnomalyPoint(String seriesType, String subjectId, String subjectName,
                               String period, BigDecimal actualValue, BigDecimal expectedValue,
                               BigDecimal deviationRate, BigDecimal zscore, String direction,
                               String severity, String method, String detectedAt) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record AnomalyDetection(String seriesType, BigDecimal threshold, int detected,
                                   int high, int medium, int low, String detectedAt,
                                   List<AnomalyPoint> items) {
    }

    /**
     * 智能应用请求体，字段与契约 schema 一一对应。
     */
    public record AnomalyDetectRequest(String seriesType, BigDecimal zscore, Integer window) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record RiskAlert(String id, String alertNo, String riskType, String sourceId,
                            String subjectId, String subjectName, String level, String title,
                            String detail, String status, String detectedAt, String ackedBy,
                            String ackedAt) {
    }

    // ---------------------------------------------------------------- 智能审单

    /**
     * 审阅记录，作为智能应用域内部传递的数据载体。
     */
    public record ReviewRule(String id, String code, String name, String docType, String ruleType,
                             String severity, BigDecimal thresholdValue, String thresholdText,
                             String suggestion, String status, String description,
                             String updatedBy, String updatedAt) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record ReviewRuleRequest(String severity, BigDecimal thresholdValue,
                                    String thresholdText, String suggestion, String status,
                                    String description) {
    }

    /**
     * 审阅记录，作为智能应用域内部传递的数据载体。
     */
    public record ReviewCase(String id, String caseNo, String docType, String docId, String docNo,
                             String title, String applicantId, String applicantName,
                             String department, BigDecimal amount, String currency,
                             String vendorId, String vendorName, String vendorRiskLevel,
                             int attachmentCount, BigDecimal taxRate, String status,
                             BigDecimal riskScore, String riskLevel, String modelCode,
                             String recommendation, String submittedAt, String reviewedAt,
                             String reviewerId, String reviewerName, String decision,
                             String reviewComment, String createdAt, String updatedAt) {
    }

    /**
     * 审阅记录，作为智能应用域内部传递的数据载体。
     */
    public record ReviewFinding(String id, String ruleCode, String findingType, String severity,
                                String message, String suggestion, String evidence,
                                String source, String createdAt) {
    }

    /**
     * 审阅明细记录，作为智能应用域内部传递的数据载体。
     */
    public record ReviewCaseDetail(ReviewCase reviewCase, List<ReviewFinding> findings) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record ReviewCaseRequest(String docType, @NotBlank String docId, @NotBlank String docNo, String title,
                                    String applicantId, String applicantName, String department,
                                    BigDecimal amount, String currency, String vendorId,
                                    String vendorName, String vendorRiskLevel,
                                    Integer attachmentCount, BigDecimal taxRate,
                                    String submittedAt) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record ReviewDecisionRequest(String decision, String comment) {
    }

    /**
     * 审阅分页记录，作为智能应用域内部传递的数据载体。
     */
    public record ReviewCasePage(List<ReviewCase> items, int total, int page, int size) {
    }

    // ---------------------------------------------------------------- 智能问答

    /**
     * 目录记录，作为智能应用域内部传递的数据载体。
     */
    public record CatalogEntry(String id, String code, String name, String category,
                               String sourceType, String sourceDomain, String metricCode,
                               String caliber, String unit, String keywords, int sourceVersion,
                               String status, String updatedAt) {
    }

    /**
     * 来源记录，作为智能应用域内部传递的数据载体。
     */
    public record AnswerSource(String type, String id, String name, String detail) {
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record AnswerCaliber(String code, String name, String caliber, String sourceDomain,
                                int version) {
    }

    /**
     * 智能问答记录，作为智能应用域内部传递的数据载体。
     */
    public record AssistantAnswer(String questionId, String questionNo, String question,
                                  String category, String intent, String status, String answer,
                                  BigDecimal confidence, List<AnswerSource> sources,
                                  List<AnswerCaliber> calibers, Map<String, Object> dataQuery,
                                  String askedBy, String askedByName, String askedAt) {
    }

    /**
     * 智能应用请求体，字段与契约 schema 一一对应。
     */
    public record AskRequest(@NotBlank String question, String category) {
    }

    /**
     * 分页记录，作为智能应用域内部传递的数据载体。
     */
    public record QuestionPage(List<AssistantAnswer> items, int total, int page, int size) {
    }

    // ---------------------------------------------------------------- 事件消费

    /**
     * 采集记录，作为智能应用域内部传递的数据载体。
     */
    public record EventIngestResult(String eventId, String eventType, boolean handled,
                                    boolean duplicated) {
    }
}
