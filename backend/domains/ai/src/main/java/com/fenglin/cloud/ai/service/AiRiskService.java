package com.fenglin.cloud.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.ai.dao.AiRepository;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyDetectRequest;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyDetection;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyPoint;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnEvaluateRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnEvaluation;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnFeature;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnScore;
import com.fenglin.cloud.ai.dto.AiDtos.RiskAlert;
import com.fenglin.cloud.ai.event.AiTopics;
import com.fenglin.cloud.ai.inference.service.AnomalyDetector;
import com.fenglin.cloud.ai.inference.service.ChurnScoringModel;
import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 风险预警：客户流失评分分层 + 经营异常（收入/成本/库存/回款）离群点检测。
 * 权重与阈值来自租户可配置的风险模型；产生的预警经 Outbox 投递，人工确认状态可追溯。
 */
@Service
public class AiRiskService {

    private static final List<BigDecimal> DEFAULT_ACTIVITY = List.of(BigDecimal.ZERO,
            BigDecimal.ZERO, BigDecimal.valueOf(30), BigDecimal.valueOf(55), BigDecimal.valueOf(75),
            BigDecimal.valueOf(95));

    private final AiRepository repository;
    private final ChurnScoringModel churnModel;
    private final AnomalyDetector anomalyDetector;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AiRiskService(AiRepository repository, ChurnScoringModel churnModel,
                         AnomalyDetector anomalyDetector, DomainEventPublisher eventPublisher,
                         AuditClient auditClient) {
        this.repository = repository;
        this.churnModel = churnModel;
        this.anomalyDetector = anomalyDetector;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 客户流失

    /**
     * 处理相关数据，入参依次为level 入参、检索关键字。
     *
     * @param level level 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<ChurnScore> churnScores(String level, String keyword) {
        String tenantId = AiSupport.requireTenant();
        String resolved = AiSupport.optionalEnumValue(level, AiSupport.RISK_LEVELS, "level");
        return repository.findChurnScores(tenantId, resolved, keyword);
    }

    /**
     * 处理相关数据，入参依次为客户标识。
     *
     * @param customerId 客户标识
     *
     * @return 相关数据
     */
    public ChurnScore churnScore(String customerId) {
        String tenantId = AiSupport.requireTenant();
        return repository.findChurnScore(tenantId, customerId)
                .orElseThrow(() -> ApiException.notFound("客户流失评分不存在：" + customerId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ChurnEvaluation evaluateChurn(ChurnEvaluateRequest request) {
        String tenantId = AiSupport.requireTenant();
        AiRepository.RiskModelRow model = resolveModel(tenantId,
                request == null ? null : request.modelCode(), "CHURN");
        ChurnScoringModel.ChurnConfig config = churnConfig(repository.readTree(model.weightsJson()),
                repository.readTree(model.thresholdsJson()));
        YearMonth reference = referencePeriod(tenantId);
        List<ChurnScore> stored = repository.findChurnScores(tenantId, null, null);
        if (stored.isEmpty()) {
            throw ApiException.unprocessable("当前租户暂无可评分的客户经营特征");
        }
        List<ChurnScore> scored = new ArrayList<>();
        for (ChurnScore row : stored) {
            YearMonth lastOrder = YearMonth.parse(row.lastOrderPeriod());
            int months = Math.max(0, AiSupport.monthsBetween(lastOrder, reference));
            ChurnScoringModel.ChurnOutcome outcome = churnModel.score(
                    new ChurnScoringModel.ChurnInput(row.customerId(), row.customerName(),
                            row.region(), row.lastOrderPeriod(), months, row.orderCountRecent(),
                            row.orderCountPrevious(), row.amountRecent(), row.amountPrevious(),
                            row.complaintCount(), row.ticketCount()), config);
            List<ChurnFeature> features = outcome.contributions().stream()
                    .map(item -> new ChurnFeature(item.code(), item.label(), item.weight(),
                            item.dimensionScore(), item.contribution(), item.detail()))
                    .toList();
            ChurnScore updated = new ChurnScore(row.customerId(), row.customerName(),
                    row.region(), outcome.level(), outcome.score(), outcome.activityScore(),
                    outcome.frequencyScore(), outcome.declineScore(), outcome.complaintScore(),
                    row.orderCountRecent(), row.orderCountPrevious(), row.amountRecent(),
                    row.amountPrevious(), row.complaintCount(), row.ticketCount(),
                    row.lastOrderPeriod(), model.code(), features, Instant.now().toString());
            repository.updateChurnScore(tenantId, updated);
            scored.add(updated);
            if ("HIGH".equals(updated.level())) {
                raiseChurnAlert(tenantId, updated);
            }
        }
        audit("AI_RISK_CHURN_EVALUATE", "ai_churn_score", model.code(),
                "按模型 " + model.code() + " 重算 " + scored.size() + " 家客户流失评分");
        int high = (int) scored.stream().filter(item -> "HIGH".equals(item.level())).count();
        int medium = (int) scored.stream().filter(item -> "MEDIUM".equals(item.level())).count();
        return new ChurnEvaluation(model.code(), scored.size(), high, medium,
                scored.size() - high - medium, Instant.now().toString(), scored);
    }

    private void raiseChurnAlert(String tenantId, ChurnScore score) {
        if (repository.alertExists(tenantId, "CHURN", score.customerId())) {
            return;
        }
        String alertNo = nextAlertNo(tenantId);
        RiskAlert alert = new RiskAlert(AiSupport.id("alert"), alertNo, "CHURN", score.customerId(),
                score.customerId(), score.customerName(), "HIGH",
                "客户流失高风险：" + score.customerName(),
                "综合评分 " + score.score() + "，距最近成交期间 " + score.lastOrderPeriod()
                        + "，订单频次与金额变化显著", "OPEN", Instant.now().toString(), null, null);
        repository.insertAlert(tenantId, alert);
        publishAlert(tenantId, alert);
    }

    // ---------------------------------------------------------------- 经营异常

    /**
     * 处理相关数据，入参依次为seriesType 入参、severity 入参。
     *
     * @param seriesType seriesType 入参
     *
     * @param severity severity 入参
     *
     * @return 相关数据
     */
    public List<AnomalyPoint> anomalies(String seriesType, String severity) {
        String tenantId = AiSupport.requireTenant();
        String series = AiSupport.optionalEnumValue(seriesType, AiSupport.ANOMALY_SERIES,
                "seriesType");
        String level = AiSupport.optionalEnumValue(severity, AiSupport.RISK_LEVELS, "severity");
        return repository.findAnomalies(tenantId, series, level, 200);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AnomalyDetection detectAnomalies(AnomalyDetectRequest request) {
        String tenantId = AiSupport.requireTenant();
        AiRepository.RiskModelRow model = resolveModel(tenantId, null, "BUSINESS_ANOMALY");
        JsonNode thresholds = repository.readTree(model.thresholdsJson());
        int window = AiSupport.intValue(request == null ? null : request.window(),
                intNode(thresholds, "window", 6), "window", 2, 24);
        BigDecimal zscore = request != null && request.zscore() != null ? request.zscore()
                : decimalNode(thresholds, "zscore", new BigDecimal("2.5"));
        int minPoints = intNode(thresholds, "minPoints", 4);
        BigDecimal highDeviation = decimalNode(thresholds, "highDeviation", new BigDecimal("0.30"));
        BigDecimal mediumDeviation = decimalNode(thresholds, "mediumDeviation",
                new BigDecimal("0.15"));
        String seriesFilter = AiSupport.optionalEnumValue(request == null ? null
                : request.seriesType(), AiSupport.ANOMALY_SERIES, "seriesType");

        AnomalyDetector.AnomalyConfig config = new AnomalyDetector.AnomalyConfig(window,
                minPoints, zscore, highDeviation, mediumDeviation);
        List<AiRepository.SeriesRow> seriesRows = repository.findSeriesHeaders(tenantId,
                seriesFilter == null ? List.copyOf(AiSupport.ANOMALY_SERIES) : List.of(seriesFilter));
        List<AnomalyPoint> detected = new ArrayList<>();
        for (AiRepository.SeriesRow row : seriesRows) {
            List<ForecastAlgorithm.ForecastSample> points = repository.findSeries(tenantId,
                    row.seriesType(), row.subjectType(), row.subjectId());
            for (AnomalyDetector.AnomalyFinding finding : anomalyDetector.detect(points, config)) {
                AnomalyPoint point = new AnomalyPoint(row.seriesType(), row.subjectId(),
                        row.subjectName(), finding.period(), finding.actual(), finding.expected(),
                        finding.deviationRate(), finding.zscore(), finding.direction(),
                        finding.severity(), anomalyDetector.code(), Instant.now().toString());
                repository.upsertAnomaly(tenantId, point);
                detected.add(point);
                if ("HIGH".equals(point.severity())) {
                    raiseAnomalyAlert(tenantId, point);
                }
            }
        }
        audit("AI_RISK_ANOMALY_DETECT", "ai_anomaly_point", model.code(),
                "执行经营异常检测，命中 " + detected.size() + " 个离群点，Z 阈值 " + zscore);
        int high = (int) detected.stream().filter(item -> "HIGH".equals(item.severity())).count();
        int medium = (int) detected.stream().filter(item -> "MEDIUM".equals(item.severity())).count();
        return new AnomalyDetection(seriesFilter, zscore, detected.size(), high, medium,
                detected.size() - high - medium, Instant.now().toString(), detected);
    }

    private void raiseAnomalyAlert(String tenantId, AnomalyPoint point) {
        String sourceId = point.seriesType() + ":" + point.subjectId() + ":" + point.period();
        if (repository.alertExists(tenantId, "ANOMALY", sourceId)) {
            return;
        }
        String alertNo = nextAlertNo(tenantId);
        String seriesLabel = seriesLabel(point.seriesType());
        RiskAlert alert = new RiskAlert(AiSupport.id("alert"), alertNo, "ANOMALY", sourceId,
                point.subjectId(), point.subjectName(), point.severity(),
                "经营异常：" + point.period() + " " + seriesLabel + "异常"
                        + ("HIGH".equals(point.direction()) ? "上升" : "下跌"),
                seriesLabel + " " + AiSupport.formatAmount(point.actualValue()) + "，滚动窗口期望 "
                        + AiSupport.formatAmount(point.expectedValue()) + "，偏离 "
                        + point.deviationRate().movePointRight(2).setScale(2, RoundingMode.HALF_UP)
                        + "%，Z 分数 " + point.zscore(),
                "OPEN", Instant.now().toString(), null, null);
        repository.insertAlert(tenantId, alert);
        publishAlert(tenantId, alert);
    }

    // ---------------------------------------------------------------- 预警

    /**
     * 处理相关数据，入参依次为状态、riskType 入参。
     *
     * @param status 状态
     *
     * @param riskType riskType 入参
     *
     * @return 相关数据
     */
    public List<RiskAlert> alerts(String status, String riskType) {
        String tenantId = AiSupport.requireTenant();
        String resolvedStatus = AiSupport.optionalEnumValue(status, AiSupport.ALERT_STATUSES,
                "status");
        String resolvedType = AiSupport.optionalEnumValue(riskType, AiSupport.RISK_TYPES,
                "riskType");
        return repository.findAlerts(tenantId, resolvedStatus, resolvedType);
    }

    /**
     * 处理相关数据，入参依次为alertId 入参。
     *
     * @param alertId alertId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public RiskAlert ackAlert(String alertId) {
        String tenantId = AiSupport.requireTenant();
        RiskAlert alert = repository.findAlert(tenantId, alertId)
                .orElseThrow(() -> ApiException.notFound("预警不存在：" + alertId));
        if (!"OPEN".equals(alert.status())) {
            throw AiSupport.conflict("预警已处理，无需重复确认：" + alert.alertNo());
        }
        repository.ackAlert(tenantId, alertId, AiSupport.operatorId(), AiSupport.now());
        audit("AI_RISK_ALERT_ACK", "ai_risk_alert", alertId, "确认预警 " + alert.alertNo());
        return repository.findAlert(tenantId, alertId).orElse(alert);
    }

    // ---------------------------------------------------------------- 内部

    private AiRepository.RiskModelRow resolveModel(String tenantId, String modelCode,
                                                   String riskType) {
        if (modelCode != null && !modelCode.isBlank()) {
            return repository.findRiskModel(tenantId, modelCode)
                    .orElseThrow(() -> ApiException.notFound("风险模型不存在：" + modelCode));
        }
        return repository.findRiskModelByType(tenantId, riskType)
                .orElseThrow(() -> ApiException.unprocessable("未配置" + riskType + "风险模型，请先完成模型配置"));
    }

    private ChurnScoringModel.ChurnConfig churnConfig(JsonNode weights, JsonNode thresholds) {
        Map<String, BigDecimal> weightMap = new LinkedHashMap<>();
        for (String key : List.of("activity", "frequency", "decline", "complaint")) {
            weightMap.put(key, decimalNode(weights, key, defaultWeight(key)));
        }
        List<BigDecimal> activitySteps = new ArrayList<>();
        JsonNode steps = thresholds.path("activityByMonths");
        if (steps.isArray() && !steps.isEmpty()) {
            steps.forEach(node -> activitySteps.add(BigDecimal.valueOf(node.asInt())));
        } else {
            activitySteps.addAll(DEFAULT_ACTIVITY);
        }
        return new ChurnScoringModel.ChurnConfig(weightMap,
                decimalNode(thresholds, "high", new BigDecimal("70")),
                decimalNode(thresholds, "medium", new BigDecimal("35")),
                activitySteps.stream().map(BigDecimal::intValue).toList(),
                intNode(thresholds, "complaintWeight", 25),
                intNode(thresholds, "ticketWeight", 10));
    }

    private BigDecimal defaultWeight(String key) {
        return switch (key) {
            case "activity" -> new BigDecimal("0.25");
            case "frequency" -> new BigDecimal("0.20");
            case "decline" -> new BigDecimal("0.30");
            default -> new BigDecimal("0.25");
        };
    }

    private YearMonth referencePeriod(String tenantId) {
        return repository.latestPeriod(tenantId).map(YearMonth::parse).orElse(YearMonth.now());
    }

    private BigDecimal decimalNode(JsonNode node, String field, BigDecimal fallback) {
        JsonNode value = node.path(field);
        if (value.isNumber()) {
            return value.decimalValue();
        }
        if (value.isTextual()) {
            try {
                return new BigDecimal(value.asText());
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }
        return fallback;
    }

    private int intNode(JsonNode node, String field, int fallback) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asInt() : fallback;
    }

    private String nextAlertNo(String tenantId) {
        String prefix = AiSupport.numberPrefix("AL");
        return prefix + String.format("%04d", repository.countAlertsWithPrefix(tenantId, prefix) + 1);
    }

    private String seriesLabel(String seriesType) {
        return switch (seriesType) {
            case "REVENUE" -> "营业收入";
            case "COST" -> "营业成本";
            case "INVENTORY" -> "库存金额";
            case "COLLECTION" -> "销售回款";
            default -> seriesType;
        };
    }

    private void publishAlert(String tenantId, RiskAlert alert) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("alertId", alert.id());
        payload.put("alertNo", alert.alertNo());
        payload.put("riskType", alert.riskType());
        payload.put("sourceId", alert.sourceId());
        payload.put("subjectId", alert.subjectId());
        payload.put("subjectName", alert.subjectName());
        payload.put("level", alert.level());
        payload.put("title", alert.title());
        payload.put("detail", alert.detail());
        payload.put("detectedAt", alert.detectedAt());
        eventPublisher.publish(AiTopics.RISK_ALERT_RAISED, AiTopics.RISK_ALERT_RAISED, payload);
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

}
