package com.fenglin.cloud.ai.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.ai.dao.AiRepository;
import com.fenglin.cloud.ai.dto.AiDtos.BacktestSample;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastAccuracy;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastPoint;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRun;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunDetail;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunPage;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRunRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ModelProfile;
import com.fenglin.cloud.ai.dto.AiDtos.ModelProfileRequest;
import com.fenglin.cloud.ai.event.AiTopics;
import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.ForecastEngine;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 智能预测：销售预测（客户/物料/区域/期间）与现金流预测。
 * 历史序列来自跨域只读同步，模型可选移动平均/指数平滑/线性回归，
 * 输出预测值与置信区间，并以回测 MAPE、偏差率评估准确率；支持手动重算。
 */
@Service
public class AiForecastService {

    /** 批次号被历史数据占用时的最大重新取号次数。 */
    private static final int MAX_RUN_NO_ATTEMPTS = 32;

    private final AiRepository repository;
    private final ForecastEngine engine;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AiForecastService(AiRepository repository, ForecastEngine engine,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.engine = engine;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 模型与阈值

    /**
     * 处理相关数据，入参依次为targetType 入参。
     *
     * @param targetType targetType 入参
     *
     * @return 相关数据
     */
    public List<ModelProfile> models(String targetType) {
        String tenantId = AiSupport.requireTenant();
        String type = AiSupport.optionalEnumValue(targetType, AiSupport.TARGET_TYPES, "targetType");
        return repository.findModelProfiles(tenantId, type);
    }

    /**
     * 处理模型，入参依次为模型。
     *
     * @param modelId 模型
     *
     * @return 模型
     */
    public ModelProfile model(String modelId) {
        String tenantId = AiSupport.requireTenant();
        return requireModel(tenantId, modelId);
    }

    /**
     * 更新模型，入参依次为模型、请求体。
     *
     * @param modelId 模型
     *
     * @param request 请求体
     *
     * @return 模型
     */
    @Transactional
    public ModelProfile updateModel(String modelId, ModelProfileRequest request) {
        String tenantId = AiSupport.requireTenant();
        ModelProfile existing = requireModel(tenantId, modelId);
        if (request == null) {
            throw ApiException.badRequest("模型配置不能为空");
        }
        String algorithm = AiSupport.enumValue(request.algorithm(), AiSupport.ALGORITHMS,
                "algorithm", existing.algorithm());
        int windowSize = AiSupport.intValue(request.windowSize(), existing.windowSize(),
                "windowSize", 1, 24);
        BigDecimal alpha = AiSupport.decimalValue(request.alpha(), existing.alpha(), "alpha",
                new BigDecimal("0.0100"), new BigDecimal("0.9900"));
        BigDecimal confidence = AiSupport.decimalValue(request.confidenceLevel(),
                existing.confidenceLevel(), "confidenceLevel", new BigDecimal("0.5000"),
                new BigDecimal("0.9900"));
        int minHistory = AiSupport.intValue(request.minHistoryPoints(),
                existing.minHistoryPoints(), "minHistoryPoints", 3, 36);
        ModelProfile updated = new ModelProfile(existing.id(), existing.code(),
                AiSupport.trimToNull(request.name()) == null ? existing.name()
                        : request.name().trim(),
                existing.targetType(), algorithm, windowSize, alpha, confidence, minHistory,
                AiSupport.enumValue(request.status(), AiSupport.MODEL_STATUSES, "status",
                        existing.status()),
                AiSupport.trimToNull(request.description()) == null ? existing.description()
                        : request.description().trim(),
                existing.modelVersion() + 1, AiSupport.operatorId(), Instant.now().toString());
        repository.updateModelProfile(tenantId, updated);
        audit("AI_FORECAST_MODEL_UPDATE", "ai_model_profile", updated.id(),
                "更新预测模型「" + updated.name() + "」算法 " + algorithm + "，版本 "
                        + updated.modelVersion());
        return requireModel(tenantId, updated.id());
    }

    // ---------------------------------------------------------------- 预测批次

    /**
     * 处理相关数据，入参依次为targetType 入参、subjectId 入参、页码、每页条数。
     *
     * @param targetType targetType 入参
     *
     * @param subjectId subjectId 入参
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public ForecastRunPage runs(String targetType, String subjectId, String page, String size) {
        String tenantId = AiSupport.requireTenant();
        String type = AiSupport.optionalEnumValue(targetType, AiSupport.TARGET_TYPES, "targetType");
        String subject = AiSupport.trimToNull(subjectId);
        int pageNo = AiSupport.page(page);
        int pageSize = AiSupport.size(size);
        List<ForecastRun> items = repository.findForecastRuns(tenantId, type, subject, pageSize,
                (pageNo - 1) * pageSize);
        int total = repository.countForecastRuns(tenantId, type, subject);
        return new ForecastRunPage(items, total, pageNo, pageSize);
    }

    /**
     * 执行相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public ForecastRunDetail run(String runId) {
        String tenantId = AiSupport.requireTenant();
        ForecastRun run = repository.findForecastRun(tenantId, runId)
                .orElseThrow(() -> ApiException.notFound("预测批次不存在：" + runId));
        return detail(tenantId, run);
    }

    /**
     * 处理相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public ForecastAccuracy accuracy(String runId) {
        String tenantId = AiSupport.requireTenant();
        ForecastRun run = repository.findForecastRun(tenantId, runId)
                .orElseThrow(() -> ApiException.notFound("预测批次不存在：" + runId));
        String method = switch (run.algorithm()) {
            case "MOVING_AVERAGE" -> "回测留出最后 " + run.backtestPoints()
                    + " 期，以滑动窗口均值外推，MAPE 与偏差率按逐期实际值计算";
            case "EXPONENTIAL_SMOOTHING" -> "回测留出最后 " + run.backtestPoints()
                    + " 期，以一次指数平滑外推，MAPE 与偏差率按逐期实际值计算";
            default -> "回测留出最后 " + run.backtestPoints()
                    + " 期，以最小二乘趋势外推，MAPE 与偏差率按逐期实际值计算";
        };
        return new ForecastAccuracy(run.id(), run.runNo(), run.algorithm(), run.historyPoints(),
                run.backtestPoints(), run.mape(), run.biasRate(), run.accuracyRate(), method,
                repository.findBacktest(tenantId, run.id()));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ForecastRunDetail createRun(ForecastRunRequest request) {
        if (request == null) {
            throw ApiException.badRequest("预测请求不能为空");
        }
        return execute(request, "MANUAL", null);
    }

    /**
     * 处理相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ForecastRunDetail rerun(String runId) {
        String tenantId = AiSupport.requireTenant();
        ForecastRun source = repository.findForecastRun(tenantId, runId)
                .orElseThrow(() -> ApiException.notFound("预测批次不存在：" + runId));
        ForecastRunRequest request = new ForecastRunRequest(source.targetType(),
                source.subjectType(), source.subjectId(), source.algorithm(), source.modelCode(),
                source.horizon(), source.historyPoints(), source.backtestPoints(),
                source.confidenceLevel());
        return execute(request, "RERUN", source.id());
    }

    private ForecastRunDetail execute(ForecastRunRequest request, String triggeredBy,
                                      String sourceRunId) {
        String tenantId = AiSupport.requireTenant();
        String targetType = AiSupport.enumValue(request.targetType(), AiSupport.TARGET_TYPES,
                "targetType", "SALES");
        String subjectType = AiSupport.enumValue(request.subjectType(), AiSupport.SUBJECT_TYPES,
                "subjectType", "SALES".equals(targetType) ? "REGION" : "TOTAL");
        String subjectId = AiSupport.trimToNull(request.subjectId());
        if (subjectId == null) {
            subjectId = defaultSubject(tenantId, targetType, subjectType);
        }
        ModelProfile profile = resolveProfile(tenantId, targetType, request.modelCode(),
                request.algorithm());
        String algorithm = profile == null
                ? AiSupport.enumValue(request.algorithm(), AiSupport.ALGORITHMS, "algorithm",
                "LINEAR_REGRESSION")
                : profile.algorithm();
        int windowSize = profile == null ? 3 : profile.windowSize();
        BigDecimal alpha = profile == null ? new BigDecimal("0.4000") : profile.alpha();
        BigDecimal confidence = AiSupport.decimalValue(request.confidenceLevel(),
                profile == null ? new BigDecimal("0.9500") : profile.confidenceLevel(),
                "confidenceLevel", new BigDecimal("0.5000"), new BigDecimal("0.9900"));
        int horizon = AiSupport.intValue(request.horizon(), 3, "horizon", 1,
                AiSupport.MAX_HORIZON);
        int historyPeriods = AiSupport.intValue(request.historyPeriods(), 36, "historyPeriods",
                3, 36);
        int backtestPoints = AiSupport.intValue(request.backtestPoints(), 3, "backtestPoints",
                1, 12);
        int minHistory = profile == null ? 3 : profile.minHistoryPoints();

        List<ForecastAlgorithm.ForecastSample> series = repository.findSeries(tenantId, targetType,
                subjectType, subjectId);
        if (series.size() < minHistory) {
            throw ApiException.badRequest("历史序列不足 " + minHistory + " 期，无法执行预测："
                    + targetType + "/" + subjectId);
        }
        if (series.size() > historyPeriods) {
            series = series.subList(series.size() - historyPeriods, series.size());
        }
        ForecastAlgorithm.ForecastConfig config =
                new ForecastAlgorithm.ForecastConfig(windowSize, alpha, confidence);
        ForecastAlgorithm.ForecastOutput output = engine.forecast(series, horizon, algorithm,
                config);
        ForecastEngine.BacktestOutcome backtest = engine.backtest(series, backtestPoints,
                algorithm, config);

        YearMonth start = YearMonth.parse(series.get(series.size() - 1).period()).plusMonths(1);
        List<ForecastPoint> points = new ArrayList<>();
        for (int index = 0; index < output.values().size(); index++) {
            points.add(new ForecastPoint(start.plusMonths(index).toString(),
                    output.values().get(index), output.lower().get(index),
                    output.upper().get(index), null));
        }
        String subjectName = repository.findSubjectName(tenantId, targetType, subjectType,
                subjectId).orElse(subjectId);
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("windowSize", windowSize);
        parameters.put("alpha", alpha);
        parameters.put("backtestPoints", backtestPoints);
        parameters.put("confidenceLevel", confidence);
        String now = Instant.now().toString();
        List<BacktestSample> samples = backtest.samples().stream()
                .map(item -> new BacktestSample(item.period(), item.actual(), item.predicted(),
                        item.errorRate()))
                .toList();
        // 取号与写入在同一事务内：序号行锁保证并发唯一；若历史数据已占用该号，
        // ON CONFLICT DO NOTHING 跳过而不是抛异常（PostgreSQL 事务保持可用），重新取号重试。
        ForecastRun run = null;
        for (int attempt = 0; attempt < MAX_RUN_NO_ATTEMPTS && run == null; attempt++) {
            String runNo = nextRunNo(tenantId);
            ForecastRun candidate = new ForecastRun(AiSupport.id("fcst"), runNo, targetType,
                    subjectType, subjectId, subjectName, algorithm,
                    profile == null ? null : profile.code(), horizon, points.get(0).period(),
                    points.get(points.size() - 1).period(), series.size(),
                    backtest.samples().size(), confidence, backtest.mape(), backtest.biasRate(),
                    backtest.accuracyRate(), "SUCCEEDED", triggeredBy, sourceRunId,
                    AiSupport.operatorId(), AiSupport.operatorName(), parameters, now, now);
            if (repository.insertForecastRun(tenantId, candidate, points, samples)) {
                run = candidate;
            }
        }
        if (run == null) {
            throw AiSupport.conflict("预测批次号分配冲突，请稍后重试");
        }
        audit("AI_FORECAST_RUN", "ai_forecast_run", run.id(),
                "执行" + ("SALES".equals(targetType) ? "销售" : "现金流") + "预测批次 " + run.runNo()
                        + "，算法 " + algorithm + "，MAPE " + run.mape() + "%");
        publishCompleted(tenantId, run, parameters);
        return detail(tenantId, run);
    }

    private ForecastRunDetail detail(String tenantId, ForecastRun run) {
        return new ForecastRunDetail(run, repository.findForecastPoints(tenantId, run.id()),
                repository.findBacktest(tenantId, run.id()));
    }

    private String defaultSubject(String tenantId, String targetType, String subjectType) {
        List<AiRepository.SeriesRow> headers = repository.findSeriesHeaders(tenantId,
                List.of(targetType));
        return headers.stream()
                .filter(row -> subjectType.equals(row.subjectType()))
                .map(AiRepository.SeriesRow::subjectId)
                .findFirst()
                .or(() -> headers.stream().map(AiRepository.SeriesRow::subjectId).findFirst())
                .orElseThrow(() -> ApiException.badRequest("暂无可用历史序列，无法执行预测"));
    }

    private ModelProfile resolveProfile(String tenantId, String targetType, String modelCode,
                                        String algorithm) {
        String code = AiSupport.trimToNull(modelCode);
        if (code != null) {
            return repository.findModelProfile(tenantId, code)
                    .orElseThrow(() -> ApiException.notFound("预测模型不存在：" + code));
        }
        String algorithmCode = AiSupport.optionalEnumValue(algorithm, AiSupport.ALGORITHMS,
                "algorithm");
        if (algorithmCode != null) {
            return repository.findModelProfileByAlgorithm(tenantId, targetType, algorithmCode)
                    .orElse(null);
        }
        return repository.findModelProfiles(tenantId, targetType).stream()
                .filter(profile -> "ACTIVE".equals(profile.status()))
                .findFirst().orElse(null);
    }

    private ModelProfile requireModel(String tenantId, String modelId) {
        return repository.findModelProfile(tenantId, modelId)
                .orElseThrow(() -> ApiException.notFound("预测模型不存在：" + modelId));
    }

    private String nextRunNo(String tenantId) {
        String prefix = AiSupport.numberPrefix("FC");
        long sequence = repository.nextRunSequence(tenantId, prefix);
        return prefix + String.format("%04d", sequence);
    }

    private void publishCompleted(String tenantId, ForecastRun run, Map<String, Object> parameters) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.id());
        payload.put("runNo", run.runNo());
        payload.put("targetType", run.targetType());
        payload.put("subjectType", run.subjectType());
        payload.put("subjectId", run.subjectId());
        payload.put("subjectName", run.subjectName());
        payload.put("algorithm", run.algorithm());
        payload.put("modelCode", run.modelCode());
        payload.put("horizon", run.horizon());
        payload.put("periodFrom", run.periodFrom());
        payload.put("periodTo", run.periodTo());
        payload.put("historyPoints", run.historyPoints());
        payload.put("backtestPoints", run.backtestPoints());
        payload.put("confidenceLevel", run.confidenceLevel());
        payload.put("mape", run.mape());
        payload.put("biasRate", run.biasRate());
        payload.put("accuracyRate", run.accuracyRate());
        payload.put("triggeredBy", run.triggeredBy());
        payload.put("parameters", parameters);
        payload.put("operator", AiSupport.operatorId());
        payload.put("completedAt", run.completedAt());
        eventPublisher.publish(AiTopics.FORECAST_COMPLETED, AiTopics.FORECAST_COMPLETED, payload);
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

}
