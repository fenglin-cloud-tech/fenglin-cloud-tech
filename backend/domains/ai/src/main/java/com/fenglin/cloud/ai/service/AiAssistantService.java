package com.fenglin.cloud.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.ai.dao.AiRepository;
import com.fenglin.cloud.ai.dto.AiDtos.AnomalyPoint;
import com.fenglin.cloud.ai.dto.AiDtos.AnswerCaliber;
import com.fenglin.cloud.ai.dto.AiDtos.AnswerSource;
import com.fenglin.cloud.ai.dto.AiDtos.AskRequest;
import com.fenglin.cloud.ai.dto.AiDtos.AssistantAnswer;
import com.fenglin.cloud.ai.dto.AiDtos.CatalogEntry;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnScore;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastPoint;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRun;
import com.fenglin.cloud.ai.dto.AiDtos.QuestionPage;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCase;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewFinding;
import com.fenglin.cloud.ai.event.AiTopics;
import com.fenglin.cloud.ai.inference.service.AssistantReasoner;
import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.ForecastEngine;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 智能问答：检索租户内指标口径与业务数据 → 查询 → 编排答案。
 * 答案必须附带数据来源与口径引用；检索不到数据时明确返回 NO_DATA，不编造数值。
 * 报表与指标资产归数据域，本服务只引用指标编码、口径与版本。
 */
@Service
public class AiAssistantService {

    private static final Pattern UNKNOWN_ENTITY = Pattern.compile(
            "([\\u4e00-\\u9fa5A-Za-z0-9]{2,10})(基地|工厂|园区|门店|区域|事业部)");

    private final AiRepository repository;
    private final AssistantReasoner reasoner;
    private final ForecastEngine forecastEngine;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AiAssistantService(AiRepository repository, AssistantReasoner reasoner,
                              ForecastEngine forecastEngine, DomainEventPublisher eventPublisher,
                              AuditClient auditClient) {
        this.repository = repository;
        this.reasoner = reasoner;
        this.forecastEngine = forecastEngine;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 处理目录，入参依次为分类、检索关键字。
     *
     * @param category 分类
     *
     * @param keyword 检索关键字
     *
     * @return 目录
     */
    public List<CatalogEntry> catalog(String category, String keyword) {
        String tenantId = AiSupport.requireTenant();
        String resolved = AiSupport.optionalEnumValue(category, AiSupport.CATALOG_CATEGORIES,
                "category");
        return repository.findCatalog(tenantId, resolved, keyword);
    }

    /**
     * 处理相关数据，入参依次为页码、每页条数。
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public QuestionPage questions(String page, String size) {
        String tenantId = AiSupport.requireTenant();
        int pageNo = AiSupport.page(page);
        int pageSize = AiSupport.size(size);
        return new QuestionPage(repository.findAnswers(tenantId, pageSize,
                (pageNo - 1) * pageSize), repository.countAnswers(tenantId), pageNo, pageSize);
    }

    /**
     * 处理相关数据，入参依次为questionId 入参。
     *
     * @param questionId questionId 入参
     *
     * @return 相关数据
     */
    public AssistantAnswer question(String questionId) {
        String tenantId = AiSupport.requireTenant();
        return repository.findAnswerByQuestion(tenantId, questionId)
                .orElseThrow(() -> ApiException.notFound("问答记录不存在：" + questionId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AssistantAnswer ask(AskRequest request) {
        String tenantId = AiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("问题不能为空");
        }
        String question = AiSupport.requireText(request.question(), "question");
        String intent = reasoner.classify(question);
        String category = AiSupport.trimToNull(request.category()) == null
                ? categoryOf(intent)
                : AiSupport.enumValue(request.category(), AiSupport.QUESTION_CATEGORIES,
                "category", "OTHER");
        Draft draft = switch (intent) {
            case "FORECAST" -> forecastDraft(tenantId, question);
            case "METRIC" -> metricDraft(tenantId, question);
            case "CHURN" -> churnDraft(tenantId, question);
            case "ANOMALY" -> anomalyDraft(tenantId, question);
            case "REVIEW" -> reviewDraft(tenantId, question);
            default -> Draft.noData(question, intent);
        };
        String questionId = AiSupport.id("q");
        String questionNo = nextQuestionNo(tenantId);
        String status = draft.answer() == null ? "NO_DATA" : "ANSWERED";
        String answerText = draft.answer() == null ? reasoner.noDataAnswer(question) : draft.answer();
        BigDecimal confidence = reasoner.confidence(intent, draft.sources().size());
        Instant askedAt = Instant.now();
        repository.insertQuestion(tenantId, questionId, questionNo, question, category, intent,
                status, AiSupport.operatorId(), AiSupport.operatorName(),
                Timestamp.from(askedAt));
        repository.insertAnswer(tenantId, AiSupport.id("ans"), questionId, answerText, confidence,
                repository.json(draft.sources()), repository.json(draft.calibers()),
                repository.json(draft.query()));
        audit("AI_ASSISTANT_ASK", "ai_assistant_question", questionId,
                "受限问答「" + question + "」→ " + status + "，来源 " + draft.sources().size() + " 项");
        publishAnswered(tenantId, questionId, questionNo, intent, status, confidence,
                draft.sources().size(), askedAt);
        return repository.findAnswerByQuestion(tenantId, questionId)
                .orElseThrow(() -> ApiException.notFound("问答记录写入失败：" + questionId));
    }

    // ---------------------------------------------------------------- 各意图检索与查询

    private Draft forecastDraft(String tenantId, String question) {
        if (mentionsUnknownEntity(tenantId, question)) {
            return Draft.noData(question, "FORECAST");
        }
        CatalogEntry caliber = repository.findCatalogByCode(tenantId, "forecast_sales")
                .orElse(null);
        if (caliber == null) {
            return Draft.noData(question, "FORECAST");
        }
        boolean cashflow = question.contains("现金流");
        String targetType = cashflow ? "CASHFLOW" : "SALES";
        String targetLabel = cashflow ? "现金流" : "销售";
        List<AnswerSource> sources = new ArrayList<>();
        Map<String, Object> facts = new LinkedHashMap<>();
        ForecastRun run = repository.findLatestRun(tenantId, targetType).orElse(null);
        if (run != null) {
            List<ForecastPoint> points = repository.findForecastPoints(tenantId, run.id());
            facts.put("subjectName", run.subjectName());
            facts.put("targetLabel", targetLabel);
            facts.put("algorithmLabel", algorithmLabel(run.algorithm()));
            facts.put("runNo", run.runNo());
            facts.put("summary", summaryOf(points));
            facts.put("mape", plain(run.mape()));
            facts.put("biasRate", plain(run.biasRate()));
            facts.put("accuracyRate", plain(run.accuracyRate()));
            sources.add(new AnswerSource("FORECAST_RUN", run.id(),
                    (run.subjectName() == null ? run.subjectId() : run.subjectName()) + targetLabel
                            + "预测 " + run.runNo(),
                    "算法 " + run.algorithm() + "，历史 " + run.historyPoints() + " 期，回测 "
                            + run.backtestPoints() + " 期"));
            repository.findSeries(tenantId, targetType, run.subjectType(), run.subjectId())
                    .stream().reduce((first, second) -> second)
                    .ifPresent(sample -> sources.add(new AnswerSource("OBSERVATION_SERIES",
                            targetType + "/" + run.subjectType() + "/" + run.subjectId(),
                            (run.subjectName() == null ? run.subjectId() : run.subjectName())
                                    + "历史序列",
                            "最近实际期间 " + sample.period())));
            return new Draft(reasoner.forecastAnswer(facts), sources,
                    List.of(caliber(caliber)), queryOf(facts));
        }
        List<AiRepository.SeriesRow> headers = repository.findSeriesHeaders(tenantId,
                List.of(targetType));
        if (headers.isEmpty()) {
            return Draft.noData(question, "FORECAST");
        }
        AiRepository.SeriesRow header = headers.stream()
                .filter(row -> "REGION".equals(row.subjectType()))
                .findFirst().orElse(headers.get(0));
        List<ForecastAlgorithm.ForecastSample> series = repository.findSeries(tenantId, targetType,
                header.subjectType(), header.subjectId());
        if (series.size() < 4) {
            return Draft.noData(question, "FORECAST");
        }
        ForecastAlgorithm.ForecastConfig config = new ForecastAlgorithm.ForecastConfig(3,
                new BigDecimal("0.4000"), new BigDecimal("0.9500"));
        ForecastAlgorithm.ForecastOutput output = forecastEngine.forecast(series, 3,
                "LINEAR_REGRESSION", config);
        ForecastEngine.BacktestOutcome backtest = forecastEngine.backtest(series, 3,
                "LINEAR_REGRESSION", config);
        List<String> parts = new ArrayList<>();
        YearMonth start = YearMonth.parse(series.get(series.size() - 1).period()).plusMonths(1);
        for (int index = 0; index < output.values().size(); index++) {
            parts.add(start.plusMonths(index) + " 约 "
                    + amount(output.values().get(index)) + " 元");
        }
        facts.put("subjectName", header.subjectName() == null ? header.subjectId()
                : header.subjectName());
        facts.put("targetLabel", targetLabel);
        facts.put("algorithmLabel", algorithmLabel("LINEAR_REGRESSION"));
        facts.put("runNo", "实时计算（未落库）");
        facts.put("summary", String.join("，", parts));
        facts.put("mape", plain(backtest.mape()));
        facts.put("biasRate", plain(backtest.biasRate()));
        facts.put("accuracyRate", plain(backtest.accuracyRate()));
        sources.add(new AnswerSource("OBSERVATION_SERIES",
                targetType + "/" + header.subjectType() + "/" + header.subjectId(),
                (header.subjectName() == null ? header.subjectId() : header.subjectName())
                        + "历史序列",
                "2026-01 至 " + series.get(series.size() - 1).period() + " 共 " + series.size() + " 期"));
        return new Draft(reasoner.forecastAnswer(facts), sources, List.of(caliber(caliber)),
                queryOf(facts));
    }

    private Draft metricDraft(String tenantId, String question) {
        if (question.contains("应收") || question.contains("逾期") || question.contains("账龄")) {
            return Draft.noData(question, "METRIC");
        }
        if (mentionsUnknownEntity(tenantId, question)) {
            return Draft.noData(question, "METRIC");
        }
        boolean margin = question.contains("毛利");
        String code = margin ? "metric_gross_margin" : "metric_revenue";
        CatalogEntry caliber = repository.findCatalogByCode(tenantId, code).orElse(null);
        if (caliber == null) {
            return Draft.noData(question, "METRIC");
        }
        ForecastAlgorithm.ForecastSample revenue = repository
                .findLatestObservation(tenantId, "REVENUE").orElse(null);
        if (revenue == null) {
            return Draft.noData(question, "METRIC");
        }
        Map<String, Object> facts = new LinkedHashMap<>();
        List<AnswerSource> sources = new ArrayList<>();
        String latestValue;
        String unit = caliber.unit() == null ? "元" : caliber.unit();
        if (margin) {
            ForecastAlgorithm.ForecastSample cost = repository
                    .findLatestObservation(tenantId, "COST").orElse(null);
            if (cost == null || revenue.value().signum() <= 0) {
                return Draft.noData(question, "METRIC");
            }
            BigDecimal value = revenue.value().subtract(cost.value())
                    .divide(revenue.value(), 6, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
            latestValue = value.setScale(2, RoundingMode.HALF_UP).toPlainString();
            unit = "%";
            sources.add(new AnswerSource("OBSERVATION_SERIES", "REVENUE",
                    "营业收入序列", "期间 " + revenue.period()));
            sources.add(new AnswerSource("OBSERVATION_SERIES", "COST",
                    "营业成本序列", "期间 " + cost.period()));
            facts.put("latestPeriod", revenue.period());
        } else {
            latestValue = amount(revenue.value());
            sources.add(new AnswerSource("OBSERVATION_SERIES", "REVENUE",
                    "营业收入序列", "期间 " + revenue.period()));
            facts.put("latestPeriod", revenue.period());
        }
        facts.put("metricName", caliber.name());
        facts.put("metricCode", caliber.metricCode());
        facts.put("version", caliber.sourceVersion());
        facts.put("latestValue", latestValue);
        facts.put("unit", unit);
        facts.put("caliber", caliber.caliber());
        sources.add(new AnswerSource("METRIC", caliber.metricCode(), caliber.name(),
                "口径版本 v" + caliber.sourceVersion() + "，来源域 " + caliber.sourceDomain()));
        return new Draft(reasoner.metricAnswer(facts), sources, List.of(caliber(caliber)),
                queryOf(facts));
    }

    private Draft churnDraft(String tenantId, String question) {
        CatalogEntry caliber = repository.findCatalogByCode(tenantId, "risk_churn").orElse(null);
        List<ChurnScore> scores = repository.findChurnScores(tenantId, null, null);
        if (caliber == null || scores.isEmpty()) {
            return Draft.noData(question, "CHURN");
        }
        int high = (int) scores.stream().filter(item -> "HIGH".equals(item.level())).count();
        int medium = (int) scores.stream().filter(item -> "MEDIUM".equals(item.level())).count();
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("total", scores.size());
        facts.put("high", high);
        facts.put("medium", medium);
        facts.put("low", scores.size() - high - medium);
        facts.put("highNames", repository.highRiskCustomerNames(tenantId, 5));
        List<AnswerSource> sources = List.of(
                new AnswerSource("CHURN_SCORE", "ai_churn_score", "客户流失评分",
                        "共 " + scores.size() + " 家客户，高风险 " + high + " 家"),
                new AnswerSource("AI_RISK_MODEL", "risk_churn_v1", "客户流失评分模型",
                        "权重与阈值按租户配置"));
        return new Draft(reasoner.churnAnswer(facts), sources, List.of(caliber(caliber)),
                queryOf(facts));
    }

    private Draft anomalyDraft(String tenantId, String question) {
        CatalogEntry caliber = repository.findCatalogByCode(tenantId, "risk_anomaly").orElse(null);
        List<AnomalyPoint> anomalies = repository.findAnomalies(tenantId, null, null, 20);
        if (caliber == null || repository.latestPeriod(tenantId).isEmpty()) {
            return Draft.noData(question, "ANOMALY");
        }
        int high = (int) anomalies.stream().filter(item -> "HIGH".equals(item.severity())).count();
        int medium = (int) anomalies.stream()
                .filter(item -> "MEDIUM".equals(item.severity())).count();
        String latest = anomalies.isEmpty() ? "暂无离群点"
                : anomalies.get(0).period() + " " + seriesLabel(anomalies.get(0).seriesType())
                + " 实际 " + amount(anomalies.get(0).actualValue()) + "，期望 "
                + amount(anomalies.get(0).expectedValue()) + "，偏离 "
                + anomalies.get(0).deviationRate().movePointRight(2)
                .setScale(2, RoundingMode.HALF_UP) + "%";
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("total", anomalies.size());
        facts.put("high", high);
        facts.put("medium", medium);
        facts.put("latestSummary", latest);
        List<AnswerSource> sources = List.of(
                new AnswerSource("ANOMALY_POINT", "ai_anomaly_point", "经营异常离群点",
                        "共 " + anomalies.size() + " 个，高严重度 " + high + " 个"),
                new AnswerSource("AI_RISK_MODEL", "risk_anomaly_v1", "经营异常检测模型",
                        "滚动窗口 Z 分数，阈值可配置"));
        return new Draft(reasoner.anomalyAnswer(facts), sources, List.of(caliber(caliber)),
                queryOf(facts));
    }

    private Draft reviewDraft(String tenantId, String question) {
        CatalogEntry caliber = repository.findCatalogByCode(tenantId, "audit_expense").orElse(null);
        if (caliber == null) {
            return Draft.noData(question, "REVIEW");
        }
        int pending = repository.countCasesByStatus(tenantId, "PENDING");
        int high = repository.countCases(tenantId, null, "PENDING", "HIGH");
        List<ReviewCase> samples = repository.findCases(tenantId, null, "PENDING", null, 1, 0);
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("pending", pending);
        facts.put("high", high);
        List<AnswerSource> sources = new ArrayList<>();
        sources.add(new AnswerSource("REVIEW_RULE_SET", "ai_review_rule", "智能审单规则集",
                "报销/发票/合同规则 + 模型建议"));
        if (samples.isEmpty()) {
            facts.put("sampleCaseNo", "暂无待确认单据");
            facts.put("sampleScore", "—");
            facts.put("sampleRiskLevel", "—");
            facts.put("sampleFindings", "无");
        } else {
            ReviewCase sample = samples.get(0);
            List<ReviewFinding> findings = repository.findFindings(tenantId, sample.id());
            facts.put("sampleCaseNo", sample.caseNo());
            facts.put("sampleScore", plain(sample.riskScore()));
            facts.put("sampleRiskLevel", sample.riskLevel());
            facts.put("sampleFindings", findings.isEmpty() ? "无"
                    : String.join("；", findings.stream().map(ReviewFinding::message).toList()));
            sources.add(new AnswerSource("REVIEW_CASE", sample.id(), sample.caseNo(),
                    sample.title() == null ? sample.docType() : sample.title()));
        }
        return new Draft(reasoner.reviewAnswer(facts), sources, List.of(caliber(caliber)),
                queryOf(facts));
    }

    // ---------------------------------------------------------------- 内部

    /**
     * 未知主体识别：问题中出现「XX基地/工厂/园区/门店/区域」等主体且租户内无同名数据时，
     * 直接判定为无数据支撑，避免把全公司口径套用到不存在的主体上。
     */
    private boolean mentionsUnknownEntity(String tenantId, String question) {
        List<String> known = new ArrayList<>();
        for (AiRepository.SeriesRow row : repository.findSeriesHeaders(tenantId, null)) {
            if (row.subjectName() != null) {
                known.add(row.subjectName());
            }
            known.add(row.subjectId());
        }
        known.addAll(repository.findChurnScores(tenantId, null, null).stream()
                .map(ChurnScore::customerName).toList());
        var matcher = UNKNOWN_ENTITY.matcher(question);
        while (matcher.find()) {
            String entity = matcher.group();
            String prefix = matcher.group(1);
            boolean matched = known.stream().filter(name -> name != null && !name.isBlank())
                    .anyMatch(name -> name.contains(prefix) || entity.contains(name));
            if (!matched) {
                return true;
            }
        }
        return false;
    }

    private String categoryOf(String intent) {        return switch (intent) {
            case "FORECAST" -> "FORECAST";
            case "METRIC" -> "METRIC";
            case "CHURN", "ANOMALY" -> "RISK";
            case "REVIEW" -> "REVIEW";
            default -> "OTHER";
        };
    }

    private AnswerCaliber caliber(CatalogEntry entry) {
        return new AnswerCaliber(entry.code(), entry.name(), entry.caliber(),
                entry.sourceDomain(), entry.sourceVersion());
    }

    private String summaryOf(List<ForecastPoint> points) {
        List<String> parts = new ArrayList<>();
        for (ForecastPoint point : points) {
            parts.add(point.period() + " 约 " + amount(point.forecastValue()) + " 元");
        }
        return String.join("，", parts);
    }

    private Map<String, Object> queryOf(Map<String, Object> facts) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("retrieval", "TENANT_SCOPED");
        query.put("facts", facts.keySet().stream().toList());
        return query;
    }

    private String algorithmLabel(String algorithm) {
        return switch (algorithm) {
            case "MOVING_AVERAGE" -> "移动平均";
            case "EXPONENTIAL_SMOOTHING" -> "指数平滑";
            case "LINEAR_REGRESSION" -> "线性回归";
            default -> algorithm;
        };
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

    private String amount(BigDecimal value) {
        return String.format("%,.2f", (value == null ? BigDecimal.ZERO : value)
                .setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    private String plain(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).stripTrailingZeros().toPlainString();
    }

    private String nextQuestionNo(String tenantId) {
        String prefix = AiSupport.numberPrefix("QA");
        return prefix + String.format("%04d",
                repository.countQuestionsWithPrefix(tenantId, prefix) + 1);
    }

    private void publishAnswered(String tenantId, String questionId, String questionNo,
                                 String intent, String status, BigDecimal confidence,
                                 int sourceCount, Instant askedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("questionId", questionId);
        payload.put("questionNo", questionNo);
        payload.put("intent", intent);
        payload.put("status", status);
        payload.put("confidence", confidence);
        payload.put("sourceCount", sourceCount);
        payload.put("askedBy", AiSupport.operatorId());
        payload.put("askedAt", askedAt.toString());
        eventPublisher.publish(AiTopics.ASSISTANT_ANSWERED, AiTopics.ASSISTANT_ANSWERED, payload);
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    /** 单次问答草稿：answer 为 null 表示无数据支撑。 */
    private record Draft(String answer, List<AnswerSource> sources, List<AnswerCaliber> calibers,
                         Map<String, Object> query) {

        static Draft noData(String question, String intent) {
            return new Draft(null, List.of(), List.of(), Map.of("intent", intent,
                    "reason", "NO_MATCHING_DATA"));
        }
    }
}
