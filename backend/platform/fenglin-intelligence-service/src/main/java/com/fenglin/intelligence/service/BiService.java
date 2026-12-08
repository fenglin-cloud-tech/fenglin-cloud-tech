package com.fenglin.intelligence.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.intelligence.IntelligenceErrorCode;
import com.fenglin.intelligence.mapper.BiMapper;
import com.fenglin.intelligence.mapper.KnowledgeMapper;
import com.fenglin.intelligence.support.IntelligenceAudit;
import com.fenglin.intelligence.support.IntelligenceContext;
import com.fenglin.intelligence.support.IntelligenceMaps;
import com.fenglin.intelligence.support.Rows;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * H3 BI/洞察：指标、数据集、看板/图表、洞察任务与结果、归因、NL2SQL、订阅、数据权限。
 * NL2SQL 仅做业务语义模板解析；需要大模型时由平台 AI 中台网关提供，不在此重复模型调用。
 */
@Service
@Transactional
public class BiService {

    /** 洞察时间序列最少样本数，低于该值视为数据不足。 */
    private static final int MIN_SERIES_POINTS = 4;

    private static final ExecutorService INSIGHT_EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "insight-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final BiMapper biMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final IntelligenceAudit audit;
    private final BiQueryService queryService;
    private final TransactionTemplate transactionTemplate;

    public BiService(BiMapper biMapper, KnowledgeMapper knowledgeMapper, IntelligenceAudit audit,
                     BiQueryService queryService, PlatformTransactionManager transactionManager) {
        this.biMapper = biMapper;
        this.knowledgeMapper = knowledgeMapper;
        this.audit = audit;
        this.queryService = queryService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public Map<String, Object> createMetric(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String code = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "code")));
        if (biMapper.countMetricCode(tenantId, code) > 0) {
            throw new BizException(IntelligenceErrorCode.CODE_EXISTS);
        }
        long id = IdWorker.getId();
        biMapper.insertMetric(id, tenantId, code,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                IntelligenceContext.string(IntelligenceContext.first(body, "category")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "metric_type", "metricType")),
                        "ATOMIC"),
                IntelligenceContext.requireText(
                        IntelligenceContext.string(IntelligenceContext.first(body, "formula"))),
                IntelligenceContext.string(IntelligenceContext.first(body, "unit")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "grain")), "DAY"),
                IntelligenceMaps.json(IntelligenceContext.first(body, "dimensions")), userId,
                IntelligenceMaps.json(IntelligenceContext.first(body, "lineage")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "status")), "PUBLISHED"), 1);
        audit.low("bi.metric.create", "metric", id);
        return Map.of("id", id, "code", code);
    }

    public PageResult<Map<String, Object>> listMetrics(String keyword, Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        return PageResult.of(biMapper.listMetrics(tenantId, IntelligenceContext.text(keyword),
                        IntelligenceContext.size(size), IntelligenceContext.offset(page, size)),
                biMapper.countMetrics(tenantId, IntelligenceContext.text(keyword)),
                IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> createDataset(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String code = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "code")));
        if (biMapper.countDatasetCode(tenantId, code) > 0) {
            throw new BizException(IntelligenceErrorCode.CODE_EXISTS);
        }
        long dataSourceId = IntelligenceContext.requireLong(
                IntelligenceContext.first(body, "data_source_id", "dataSourceId"));
        if (knowledgeMapper.findDataSource(tenantId, dataSourceId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "BI 数据源不存在");
        }
        long id = IdWorker.getId();
        biMapper.insertDataset(id, tenantId, code,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                dataSourceId,
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "mode")), "DIRECT"),
                IntelligenceContext.string(IntelligenceContext.first(body, "sql_text", "sqlText")),
                IntelligenceContext.string(IntelligenceContext.first(body, "accel_engine", "accelEngine")),
                IntelligenceContext.string(IntelligenceContext.first(body, "row_filter", "rowFilter")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "status")), "DRAFT"),
                IntelligenceContext.string(IntelligenceContext.first(body, "refresh_cron", "refreshCron")), userId);
        audit.low("bi.dataset.create", "dataset", id);
        return Map.of("id", id, "code", code, "data_source_id", dataSourceId);
    }

    public PageResult<Map<String, Object>> listDatasets(Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        return PageResult.of(biMapper.listDatasets(tenantId, IntelligenceContext.size(size),
                        IntelligenceContext.offset(page, size)),
                biMapper.countDatasets(tenantId), IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> addField(long datasetId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findDataset(tenantId, datasetId) == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        long id = IdWorker.getId();
        biMapper.insertDatasetField(id, tenantId, datasetId,
                IntelligenceContext.requireText(
                        IntelligenceContext.string(IntelligenceContext.first(body, "field_name", "fieldName"))),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "field_type", "fieldType")),
                        "DIMENSION"),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "data_type", "dataType")),
                        "STRING"),
                IntelligenceContext.string(IntelligenceContext.first(body, "expression")),
                IntelligenceContext.longValue(IntelligenceContext.first(body, "metric_id", "metricId")),
                IntelligenceContext.string(IntelligenceContext.first(body, "dimension_table", "dimensionTable")),
                Boolean.parseBoolean(String.valueOf(
                        IntelligenceContext.first(body, "is_sensitive", "isSensitive"))),
                IntelligenceContext.intValue(IntelligenceContext.first(body, "sort_no", "sortNo"), 0), userId);
        return Map.of("id", id, "dataset_id", datasetId);
    }

    public List<Map<String, Object>> listFields(long datasetId) {
        return biMapper.listDatasetFields(IntelligenceContext.tenantId(), datasetId);
    }

    @Transactional
    public Map<String, Object> createDashboard(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        String code = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "code")));
        if (biMapper.countDashboardCode(tenantId, code) > 0) {
            throw new BizException(IntelligenceErrorCode.CODE_EXISTS);
        }
        long id = IdWorker.getId();
        biMapper.insertDashboard(id, tenantId, code,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                IntelligenceMaps.json(IntelligenceContext.first(body, "layout", "layout_json")),
                IntelligenceContext.string(IntelligenceContext.first(body, "theme")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "status")), "DRAFT"),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "share_type", "shareType")),
                        "PRIVATE"),
                Boolean.parseBoolean(String.valueOf(
                        IntelligenceContext.first(body, "mobile_enabled", "mobileEnabled"))), userId);
        audit.low("bi.dashboard.create", "dashboard", id);
        return Map.of("id", id, "code", code);
    }

    public PageResult<Map<String, Object>> listDashboards(Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        return PageResult.of(biMapper.listDashboards(tenantId, IntelligenceContext.size(size),
                        IntelligenceContext.offset(page, size)),
                biMapper.countDashboards(tenantId), IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> createChart(long dashboardId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findDashboard(tenantId, dashboardId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "看板不存在");
        }
        long datasetId = IntelligenceContext.requireLong(
                IntelligenceContext.first(body, "dataset_id", "datasetId"));
        if (biMapper.findDataset(tenantId, datasetId) == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        long id = IdWorker.getId();
        biMapper.insertChart(id, tenantId, dashboardId,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "chart_type", "chartType")),
                        "TABLE"),
                datasetId,
                IntelligenceMaps.json(IntelligenceContext.first(body, "query")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "style")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "drill")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "alert")), userId);
        audit.low("bi.chart.create", "chart", id);
        return Map.of("id", id, "dashboard_id", dashboardId);
    }

    public Map<String, Object> dashboardDetail(long dashboardId) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> dashboard = biMapper.findDashboard(tenantId, dashboardId);
        if (dashboard == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "看板不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>(dashboard);
        result.put("layout", IntelligenceMaps.node(dashboard.get("layout_json")));
        result.remove("layout_json");
        List<Map<String, Object>> charts = new ArrayList<>(IntelligenceMaps.parseAll(
                biMapper.listCharts(tenantId, dashboardId), "query_json", "style_json"));
        com.fasterxml.jackson.databind.JsonNode order =
                IntelligenceMaps.node(dashboard.get("layout_json")).get("chart_order");
        if (order != null && order.isArray()) {
            Map<Long, Integer> positions = new LinkedHashMap<>();
            for (int i = 0; i < order.size(); i++) {
                positions.put(order.get(i).asLong(), i);
            }
            charts.sort((left, right) -> Integer.compare(
                    positions.getOrDefault(Rows.lngVal(left, "id"), Integer.MAX_VALUE),
                    positions.getOrDefault(Rows.lngVal(right, "id"), Integer.MAX_VALUE)));
        }
        result.put("charts", charts);
        return result;
    }

    @Transactional
    public Map<String, Object> createInsightTask(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        long id = IdWorker.getId();
        biMapper.insertInsightTask(id, tenantId,
                IntelligenceContext.requireText(IntelligenceContext.string(IntelligenceContext.first(body, "name"))),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "target_type", "targetType")),
                        "METRIC"),
                IntelligenceContext.requireLong(IntelligenceContext.first(body, "target_id", "targetId")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "trigger_type", "triggerType")),
                        "MANUAL"),
                IntelligenceContext.string(IntelligenceContext.first(body, "cron_expr", "cronExpr")),
                IntelligenceMaps.json(IntelligenceContext.first(body, "rule")), "PENDING", userId);
        audit.low("bi.insight.create", "insight_task", id);
        return Map.of("id", id, "status", "PENDING");
    }

    public PageResult<Map<String, Object>> listInsightTasks(Integer page, Integer size) {
        long tenantId = IntelligenceContext.tenantId();
        return PageResult.of(biMapper.listInsightTasks(tenantId, IntelligenceContext.size(size),
                        IntelligenceContext.offset(page, size)),
                biMapper.countInsightTasks(tenantId), IntelligenceContext.page(page), IntelligenceContext.size(size));
    }

    @Transactional
    public Map<String, Object> runInsightTask(long taskId) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> task = biMapper.findInsightTask(tenantId, taskId);
        if (task == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "洞察任务不存在");
        }
        biMapper.updateInsightTaskRun(tenantId, taskId, "RUNNING", userId);
        Long metricId = "METRIC".equals(Rows.str(task, "target_type")) ? Rows.lng(task, "target_id") : null;
        InsightComputation computation = computeInsight(tenantId, task);
        long resultId = IdWorker.getId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task_id", taskId);
        result.put("result_id", resultId);
        result.put("data_sufficient", computation.sufficient());
        if (!computation.sufficient()) {
            String conclusion = "数据不足：" + computation.reason() + "；未生成推断结论。";
            biMapper.insertInsightResult(resultId, tenantId, taskId, metricId, "INSUFFICIENT_DATA",
                    null, conclusion,
                    "请先完成指标与数据集字段绑定，并确保数据集可查询出至少 " + MIN_SERIES_POINTS
                            + " 个周期样本后重试。",
                    BigDecimal.ZERO,
                    IntelligenceMaps.json(IntelligenceMaps.of("reason", computation.reason(),
                            "required_samples", MIN_SERIES_POINTS)), userId);
            biMapper.updateInsightTaskRun(tenantId, taskId, "SUCCESS", userId);
            audit.low("bi.insight.run", "insight_task", taskId);
            result.put("anomaly_type", "INSUFFICIENT_DATA");
            result.put("conclusion", conclusion);
            result.put("message", "数据不足：" + computation.reason());
            result.put("confidence", BigDecimal.ZERO);
            return result;
        }
        biMapper.insertInsightResult(resultId, tenantId, taskId, metricId, computation.anomalyType(),
                computation.magnitude(), computation.conclusion(), computation.suggestion(),
                computation.confidence(), IntelligenceMaps.json(computation.evidence()), userId);
        Long attributionId = null;
        if (computation.contributions() != null && !computation.contributions().isEmpty()) {
            attributionId = IdWorker.getId();
            biMapper.insertAttribution(attributionId, tenantId, resultId,
                    metricId == null ? 0L : metricId, computation.dimensionField(), "CONTRIBUTION",
                    IntelligenceMaps.json(computation.contributions()), computation.mainFactor(), userId);
        }
        biMapper.updateInsightTaskRun(tenantId, taskId, "SUCCESS", userId);
        audit.low("bi.insight.run", "insight_task", taskId);
        result.put("attribution_id", attributionId);
        result.put("anomaly_type", computation.anomalyType());
        result.put("magnitude", computation.magnitude());
        result.put("conclusion", computation.conclusion());
        result.put("suggestion", computation.suggestion());
        result.put("confidence", computation.confidence());
        result.put("evidence", computation.evidence());
        return result;
    }

    /**
     * 异步入洞察：立即返回任务受理结果，后台线程继承租户/用户上下文执行同一套计算逻辑；
     * 执行状态通过任务列表或 run-status 查询，结果可按既有导出接口下载。
     */
    public Map<String, Object> runInsightTaskAsync(long taskId) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> task = biMapper.findInsightTask(tenantId, taskId);
        if (task == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "洞察任务不存在");
        }
        biMapper.updateInsightTaskRun(tenantId, taskId, "RUNNING", userId);
        TenantContext.Snapshot snapshot = TenantContext.get();
        CompletableFuture.runAsync(() -> {
            TenantContext.restore(snapshot);
            try {
                transactionTemplate.executeWithoutResult(status -> runInsightTask(taskId));
            } catch (Exception ex) {
                try {
                    transactionTemplate.executeWithoutResult(status ->
                            biMapper.updateInsightTaskRun(tenantId, taskId, "FAILED", userId));
                } catch (Exception ignored) {
                    // 后台失败不覆盖原始异常
                }
            } finally {
                TenantContext.clear();
            }
        }, INSIGHT_EXECUTOR);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task_id", taskId);
        result.put("status", "RUNNING");
        result.put("async", true);
        result.put("message", "洞察任务已提交后台执行，可通过任务列表或状态接口查询");
        return result;
    }

    public Map<String, Object> insightTaskStatus(long taskId) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> task = biMapper.findInsightTask(tenantId, taskId);
        if (task == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "洞察任务不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task_id", taskId);
        result.put("status", Rows.str(task, "status"));
        result.put("last_run_at", task.get("last_run_at"));
        result.put("last_run_by", task.get("updated_by"));
        return result;
    }

    /**
     * 基于语义层真实数据计算洞察：通过指标绑定的数据集字段取时间序列，
     * 计算偏离均值、标准差、置信度，并按维度拆解周期变化贡献。
     * 任一步缺少真实数据即返回“数据不足”，绝不使用预设数值填充。
     */
    private InsightComputation computeInsight(long tenantId, Map<String, Object> task) {
        String targetType = Rows.str(task, "target_type");
        if (!"METRIC".equals(targetType)) {
            return InsightComputation.insufficient("当前仅支持 METRIC 类型洞察，实际为 " + targetType);
        }
        long metricId = Rows.lngVal(task, "target_id");
        Map<String, Object> metric = biMapper.findMetric(tenantId, metricId);
        if (metric == null) {
            return InsightComputation.insufficient("指标 " + metricId + " 不存在或不可见");
        }
        Map<String, Object> bound = biMapper.findDatasetFieldByMetric(tenantId, metricId);
        if (bound == null) {
            return InsightComputation.insufficient(
                    "指标「" + Rows.str(metric, "name") + "」未绑定任何数据集字段，无法取数");
        }
        long datasetId = Rows.lngVal(bound, "dataset_id");
        Map<String, Object> dataset = biMapper.findDataset(tenantId, datasetId);
        if (dataset == null) {
            return InsightComputation.insufficient("指标绑定的数据集 " + datasetId + " 不存在");
        }
        String measure = Rows.str(bound, "field_name");
        if (measure == null || measure.isBlank()) {
            return InsightComputation.insufficient("指标绑定的数据集字段缺少字段名");
        }
        List<Map<String, Object>> fields = biMapper.listDatasetFields(tenantId, datasetId);
        String timeField = null;
        String dimension = null;
        for (Map<String, Object> field : fields) {
            if (!"DIMENSION".equals(Rows.str(field, "field_type"))) {
                continue;
            }
            String name = Rows.str(field, "field_name");
            if (name == null || name.isBlank()) {
                continue;
            }
            String dataType = Rows.str(field, "data_type");
            boolean timeLike = "DATE".equals(dataType) || "DATETIME".equals(dataType)
                    || name.toLowerCase(java.util.Locale.ROOT)
                    .matches(".*(date|day|time|month|week|period|year).*");
            if (timeField == null && timeLike) {
                timeField = name;
            } else if (dimension == null && !name.equals(timeField)) {
                dimension = name;
            }
        }
        if (timeField == null) {
            return InsightComputation.insufficient("数据集缺少可用于时间序列的日期维度");
        }
        Map<String, Object> series;
        try {
            series = queryService.query(dataset, IntelligenceMaps.of(
                    "dimensions", List.of(timeField), "measures", List.of(measure),
                    "aggregation", "SUM", "limit", 60));
        } catch (BizException ex) {
            return InsightComputation.insufficient("数据查询失败：" + ex.getMessage());
        }
        List<Double> values = numericColumn(series, measure + "_value");
        if (values.size() < MIN_SERIES_POINTS) {
            return InsightComputation.insufficient("有效周期样本不足，需至少 " + MIN_SERIES_POINTS
                    + " 个，实际 " + values.size() + " 个");
        }
        double latest = values.get(0);
        List<Double> history = values.subList(1, values.size());
        double mean = history.stream().mapToDouble(Double::doubleValue).average().orElse(0d);
        double variance = 0d;
        for (double value : history) {
            variance += (value - mean) * (value - mean);
        }
        double stddev = history.size() > 1 ? Math.sqrt(variance / (history.size() - 1)) : 0d;
        double sigma = stddev == 0d ? 0d : (latest - mean) / stddev;
        String anomalyType = sigma >= 2d ? "SPIKE"
                : sigma <= -2d ? "DROP" : Math.abs(sigma) >= 1d ? "TREND" : "NORMAL";
        BigDecimal magnitude = round(mean == 0d ? 0d : (latest - mean) / Math.abs(mean) * 100d, 2);
        double confidenceValue = (values.size() / (values.size() + 3d))
                * (1d - 1d / (1d + Math.abs(sigma)));
        BigDecimal confidence = round(Math.min(confidenceValue, 0.99d), 4);
        String name = Rows.str(metric, "name");
        String conclusion = "指标「" + name + "」最近周期值 " + format(latest)
                + "，相对历史均值 " + format(mean) + " 偏离 " + format(sigma) + " 个标准差（样本 "
                + values.size() + " 个周期），判定为 " + anomalyText(anomalyType) + "。";
        String suggestion = switch (anomalyType) {
            case "SPIKE" -> "关注异常增长来源，复核近期投放、价格或大客户订单，确认是否为一次性因素。";
            case "DROP" -> "排查异常下降原因，检查数据口径、渠道可用性与近期变更，必要时启动预警。";
            case "TREND" -> "持续观察趋势变化，结合同环比与维度下钻确认驱动因素。";
            default -> "当前未见显著异动，保持常规监控。";
        };
        Map<String, Object> evidence = IntelligenceMaps.of(
                "time_field", timeField, "measure", measure, "samples", values.size(),
                "latest", round(latest, 4), "history_mean", round(mean, 4),
                "history_stddev", round(stddev, 4), "deviation_sigma", round(sigma, 4),
                "window", "latest vs previous " + history.size() + " periods");
        List<Map<String, Object>> contributions = null;
        String mainFactor = null;
        if (dimension != null) {
            Map<String, Object> grouped;
            try {
                grouped = queryService.query(dataset, IntelligenceMaps.of(
                        "dimensions", List.of(timeField, dimension), "measures", List.of(measure),
                        "aggregation", "SUM", "limit", 200));
            } catch (BizException ex) {
                grouped = null;
            }
            if (grouped != null) {
                Contributions calculated = contributions(rows(grouped), timeField, dimension, measure);
                if (calculated != null) {
                    contributions = calculated.items();
                    mainFactor = calculated.mainFactor();
                }
            }
        }
        return new InsightComputation(true, null, anomalyType, magnitude, confidence, conclusion,
                suggestion, evidence, contributions, mainFactor, dimension);
    }

    private Contributions contributions(List<Map<String, Object>> groupedRows, String timeField,
                                        String dimension, String measure) {
        List<String> periods = new ArrayList<>();
        for (Map<String, Object> row : groupedRows) {
            Object period = row.get(timeField);
            String text = period == null ? null : String.valueOf(period);
            if (text != null && !periods.contains(text)) {
                periods.add(text);
            }
        }
        if (periods.size() < 2) {
            return null;
        }
        String current = periods.get(0);
        String previous = periods.get(1);
        Map<String, Double> currentValues = new LinkedHashMap<>();
        Map<String, Double> previousValues = new LinkedHashMap<>();
        for (Map<String, Object> row : groupedRows) {
            Object period = row.get(timeField);
            String periodText = period == null ? null : String.valueOf(period);
            Object dim = row.get(dimension);
            String dimValue = dim == null ? "未知" : String.valueOf(dim);
            Double value = toDouble(row.get(measure + "_value"));
            if (value == null) {
                continue;
            }
            if (current.equals(periodText)) {
                currentValues.merge(dimValue, value, Double::sum);
            } else if (previous.equals(periodText)) {
                previousValues.merge(dimValue, value, Double::sum);
            }
        }
        java.util.LinkedHashSet<String> keys = new java.util.LinkedHashSet<>();
        keys.addAll(currentValues.keySet());
        keys.addAll(previousValues.keySet());
        List<Map<String, Object>> items = new ArrayList<>();
        double totalAbs = 0d;
        for (String key : keys) {
            double delta = currentValues.getOrDefault(key, 0d) - previousValues.getOrDefault(key, 0d);
            items.add(IntelligenceMaps.of("dimension", key, "delta", round(delta, 2), "_abs", Math.abs(delta)));
            totalAbs += Math.abs(delta);
        }
        if (totalAbs == 0d) {
            return null;
        }
        for (Map<String, Object> item : items) {
            double abs = ((Number) item.remove("_abs")).doubleValue();
            item.put("contribution", round(abs / totalAbs, 4));
        }
        items.sort((left, right) -> Double.compare(
                ((Number) right.get("contribution")).doubleValue(),
                ((Number) left.get("contribution")).doubleValue()));
        return new Contributions(items, String.valueOf(items.get(0).get("dimension")));
    }

    private List<Map<String, Object>> rows(Map<String, Object> queryResult) {
        Object columnsRaw = queryResult.get("columns");
        Object rowsRaw = queryResult.get("rows");
        if (!(columnsRaw instanceof List<?> columns) || !(rowsRaw instanceof List<?> rows)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object rowRaw : rows) {
            if (!(rowRaw instanceof List<?> row)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            for (int i = 0; i < columns.size() && i < row.size(); i++) {
                item.put(String.valueOf(columns.get(i)), row.get(i));
            }
            result.add(item);
        }
        return result;
    }

    private List<Double> numericColumn(Map<String, Object> queryResult, String column) {
        List<Double> values = new ArrayList<>();
        for (Map<String, Object> row : rows(queryResult)) {
            Double value = toDouble(row.get(column));
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private Double toDouble(Object value) {
        if (value instanceof Number number) {
            double result = number.doubleValue();
            return Double.isNaN(result) || Double.isInfinite(result) ? null : result;
        }
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal round(double value, int scale) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(value).setScale(scale, java.math.RoundingMode.HALF_UP);
    }

    private String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private String anomalyText(String anomalyType) {
        return switch (anomalyType) {
            case "SPIKE" -> "异常上升（SPIKE）";
            case "DROP" -> "异常下降（DROP）";
            case "TREND" -> "趋势偏移（TREND）";
            default -> "无显著异动（NORMAL）";
        };
    }

    private record Contributions(List<Map<String, Object>> items, String mainFactor) {
    }

    private record InsightComputation(boolean sufficient, String reason, String anomalyType,
                                      BigDecimal magnitude, BigDecimal confidence, String conclusion,
                                      String suggestion, Map<String, Object> evidence,
                                      List<Map<String, Object>> contributions, String mainFactor,
                                      String dimensionField) {

        static InsightComputation insufficient(String reason) {
            return new InsightComputation(false, reason, null, null, null, null, null,
                    Map.of(), null, null, null);
        }
    }

    public List<Map<String, Object>> listInsightResults(long taskId) {
        return biMapper.listInsightResults(IntelligenceContext.tenantId(), taskId);
    }

    @Transactional
    public Map<String, Object> attribution(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        long metricId = IntelligenceContext.requireLong(
                IntelligenceContext.first(body, "metric_id", "metricId"));
        long id = IdWorker.getId();
        biMapper.insertAttribution(id, tenantId,
                IntelligenceContext.longValue(IntelligenceContext.first(body, "insight_result_id", "insightResultId")),
                metricId,
                IntelligenceContext.requireText(
                        IntelligenceContext.string(IntelligenceContext.first(body, "dimension_field", "dimensionField"))),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "algorithm")), "CONTRIBUTION"),
                IntelligenceMaps.json(IntelligenceContext.first(body, "contributions")),
                IntelligenceContext.string(IntelligenceContext.first(body, "main_factor", "mainFactor")), userId);
        audit.low("bi.attribution", "attribution", id);
        return Map.of("id", id, "metric_id", metricId);
    }

    public List<Map<String, Object>> listAttributions(long metricId, Integer limit) {
        return biMapper.listAttributions(IntelligenceContext.tenantId(), metricId,
                IntelligenceContext.clamp(limit == null ? 20 : limit, 1, 100));
    }

    public Map<String, Object> nl2sql(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        String question = IntelligenceContext.requireText(
                IntelligenceContext.string(IntelligenceContext.first(body, "question")));
        long datasetId = IntelligenceContext.requireLong(
                IntelligenceContext.first(body, "dataset_id", "datasetId"));
        Map<String, Object> dataset = biMapper.findDataset(tenantId, datasetId);
        if (dataset == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        List<Map<String, Object>> fields = biMapper.listDatasetFields(tenantId, datasetId);
        String dimension = null;
        String measure = null;
        for (Map<String, Object> field : fields) {
            if (dimension == null && "DIMENSION".equals(Rows.str(field, "field_type"))) {
                dimension = Rows.str(field, "field_name");
            }
            if (measure == null && "MEASURE".equals(Rows.str(field, "field_type"))) {
                measure = Rows.str(field, "field_name");
            }
        }
        if (dimension == null && measure == null) {
            throw new BizException(IntelligenceErrorCode.NL2SQL_UNPARSABLE);
        }
        String source = Rows.str(dataset, "sql_text");
        if (source == null || source.isBlank()) {
            source = "SELECT * FROM " + Rows.str(dataset, "code");
        }
        String select = dimension == null ? "SUM(" + measure + ") AS measure_value"
                : measure == null ? dimension
                : dimension + ", SUM(" + measure + ") AS measure_value";
        String groupBy = dimension == null ? "" : " GROUP BY " + dimension;
        String orderBy = measure == null ? "" : " ORDER BY measure_value DESC";
        String sql = "SELECT " + select + " FROM (" + source + ") t" + groupBy + orderBy + " LIMIT 100";
        audit.low("bi.nl2sql", "dataset", datasetId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("question", question);
        result.put("dataset_id", datasetId);
        result.put("sql", sql);
        result.put("degraded", true);
        result.put("note", "模板解析版 NL2SQL；复杂语义解析由平台 AI 中台模型网关生成 SQL 后在本域校验执行");
        return result;
    }

    public Map<String, Object> export(Map<String, Object> body) {
        String exportId = UUID.randomUUID().toString().replace("-", "");
        audit.high("bi.export", "export", exportId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("export_id", exportId);
        result.put("status", "QUEUED");
        result.put("delegate", "fenglin-report-service");
        result.put("note", "大文件导出由平台报表服务异步执行，云智只提交导出参数");
        return result;
    }

    @Transactional
    public Map<String, Object> subscribe(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        long taskId = IntelligenceContext.requireLong(
                IntelligenceContext.first(body, "task_id", "taskId"));
        if (biMapper.findInsightTask(tenantId, taskId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "洞察任务不存在");
        }
        long id = IdWorker.getId();
        biMapper.insertSubscription(id, tenantId, taskId,
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "channels")), "STATION"),
                IntelligenceContext.string(IntelligenceContext.first(body, "receivers")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "frequency")), "DAILY"),
                "ENABLED", userId);
        audit.low("bi.insight.subscribe", "insight_subscription", id);
        return Map.of("id", id, "task_id", taskId, "status", "ENABLED");
    }

    public List<Map<String, Object>> listSubscriptions(Integer limit) {
        return biMapper.listSubscriptions(IntelligenceContext.tenantId(),
                IntelligenceContext.clamp(limit == null ? 20 : limit, 1, 100));
    }

    @Transactional
    public Map<String, Object> updateSubscription(long id, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> existing = biMapper.findSubscription(tenantId, id);
        if (existing == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "订阅不存在");
        }
        long taskId = Rows.lngVal(existing, "task_id");
        String channels = defaultValue(
                IntelligenceContext.string(IntelligenceContext.first(body, "channels")),
                Rows.str(existing, "channels"));
        String receivers = IntelligenceContext.first(body, "receivers") == null
                ? Rows.str(existing, "receivers")
                : IntelligenceContext.string(IntelligenceContext.first(body, "receivers"));
        String frequency = defaultValue(
                IntelligenceContext.string(IntelligenceContext.first(body, "frequency")),
                Rows.str(existing, "frequency"));
        if (biMapper.countOtherSubscription(tenantId, taskId, frequency, id) > 0) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "该洞察任务已存在相同频率的订阅");
        }
        biMapper.updateSubscription(tenantId, id, channels, receivers, frequency, userId);
        audit.low("bi.insight.subscribe.update", "insight_subscription", id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("task_id", taskId);
        result.put("channels", channels);
        result.put("receivers", receivers);
        result.put("frequency", frequency);
        result.put("status", "ENABLED");
        return result;
    }

    @Transactional
    public Map<String, Object> cancelSubscription(long id) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findSubscription(tenantId, id) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "订阅不存在");
        }
        biMapper.cancelSubscription(tenantId, id, userId);
        audit.low("bi.insight.subscribe.cancel", "insight_subscription", id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("status", "CANCELLED");
        return result;
    }

    @Transactional
    public Map<String, Object> configDataPermission(Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        long id = IdWorker.getId();
        biMapper.insertDataPermission(id, tenantId,
                IntelligenceContext.requireText(
                        IntelligenceContext.string(IntelligenceContext.first(body, "subject_type", "subjectType"))),
                IntelligenceContext.requireLong(IntelligenceContext.first(body, "subject_id", "subjectId")),
                IntelligenceContext.requireText(
                        IntelligenceContext.string(IntelligenceContext.first(body, "resource_type", "resourceType"))),
                IntelligenceContext.longValue(IntelligenceContext.first(body, "resource_id", "resourceId")),
                defaultValue(IntelligenceContext.string(IntelligenceContext.first(body, "data_scope", "dataScope")),
                        "SELF"),
                IntelligenceContext.string(IntelligenceContext.first(body, "scope_dept_ids", "scopeDeptIds")),
                IntelligenceContext.string(IntelligenceContext.first(body, "column_hidden", "columnHidden")),
                IntelligenceContext.string(IntelligenceContext.first(body, "row_filter_expr", "rowFilterExpr")), userId);
        audit.high("bi.datapermission", "data_permission", id);
        return Map.of("id", id);
    }

    public Map<String, Object> overview(String from, String to) {
        long tenantId = IntelligenceContext.tenantId();
        String fromText = IntelligenceContext.text(from);
        String toText = IntelligenceContext.text(to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("knowledge_bases", knowledgeMapper.countKnowledgeBasesInRange(tenantId, fromText, toText));
        result.put("data_sources", knowledgeMapper.countDataSourcesInRange(tenantId, fromText, toText));
        result.put("chunks", knowledgeMapper.countChunksInRange(tenantId, fromText, toText));
        result.put("datasets", biMapper.countDatasetsInRange(tenantId, fromText, toText));
        result.put("dashboards", biMapper.countDashboardsInRange(tenantId, fromText, toText));
        result.put("insight_tasks", biMapper.countInsightTasksInRange(tenantId, fromText, toText));
        result.put("from", fromText);
        result.put("to", toText);
        return result;
    }

    // ---------- 数据集预览 / 字段删除 ----------

    public Map<String, Object> previewDataset(long datasetId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> dataset = biMapper.findDataset(tenantId, datasetId);
        if (dataset == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        return queryService.preview(dataset,
                IntelligenceContext.intValue(IntelligenceContext.first(body, "limit"), 20));
    }

    public Map<String, Object> queryDataset(long datasetId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> dataset = biMapper.findDataset(tenantId, datasetId);
        if (dataset == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        return queryService.query(dataset, body == null ? Map.of() : body);
    }

    @Transactional
    public Map<String, Object> deleteDatasetField(long datasetId, long fieldId) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findDataset(tenantId, datasetId) == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        int affected = biMapper.deleteDatasetField(tenantId, datasetId, fieldId, userId);
        if (affected == 0) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "字段不存在");
        }
        audit.low("bi.dataset.field.delete", "dataset_field", fieldId);
        return Map.of("dataset_id", datasetId, "field_id", fieldId, "deleted", true);
    }

    // ---------- 图表数据 / 删除 / 排序 / 告警 ----------

    public Map<String, Object> chartData(long dashboardId, long chartId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> chart = biMapper.findChart(tenantId, dashboardId, chartId);
        if (chart == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "图表不存在");
        }
        Map<String, Object> dataset = biMapper.findDataset(tenantId, Rows.lngVal(chart, "dataset_id"));
        if (dataset == null) {
            throw new BizException(IntelligenceErrorCode.DATASET_INVALID);
        }
        Map<String, Object> request = body == null ? new LinkedHashMap<>() : new LinkedHashMap<>(body);
        if (!request.containsKey("dimensions") && !request.containsKey("measures")
                && !request.containsKey("query")) {
            String queryText = Rows.str(chart, "query_text");
            if (queryText != null && !queryText.isBlank()) {
                request.put("query", IntelligenceMaps.node(queryText));
            }
        }
        Map<String, Object> result = queryService.query(dataset, request);
        result.put("chart_id", chartId);
        result.put("chart_type", Rows.str(chart, "chart_type"));
        return result;
    }

    /**
     * 看板 CSV 导出：按图表汇总查询结果，列取各图表列名并集。
     * 单个图表查询失败时保留该图表并写明数据不足原因，不阻断整份导出。
     */
    public Map<String, Object> dashboardCsv(long dashboardId) {
        long tenantId = IntelligenceContext.tenantId();
        if (biMapper.findDashboard(tenantId, dashboardId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "看板不存在");
        }
        List<Map<String, Object>> charts = biMapper.listCharts(tenantId, dashboardId);
        LinkedHashSet<String> columns = new LinkedHashSet<>();
        List<Map<String, Object>> chartResults = new ArrayList<>();
        int recordCount = 0;
        for (Map<String, Object> chart : charts) {
            long chartId = Rows.lngVal(chart, "id");
            String chartName = Rows.str(chart, "name");
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("chart_id", chartId);
            entry.put("chart_name", chartName);
            try {
                Map<String, Object> data = chartData(dashboardId, chartId, Map.of());
                List<?> dataColumns = (List<?>) data.getOrDefault("columns", List.of());
                List<?> dataRows = (List<?>) data.getOrDefault("rows", List.of());
                List<String> names = new ArrayList<>();
                for (Object column : dataColumns) {
                    names.add(String.valueOf(column));
                    columns.add(String.valueOf(column));
                }
                entry.put("columns", names);
                entry.put("rows", dataRows);
                recordCount += dataRows.size();
            } catch (BizException ex) {
                entry.put("columns", List.of());
                entry.put("rows", List.of());
                entry.put("note", "数据不足: " + ex.getMessage());
            }
            chartResults.add(entry);
        }

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("图表ID,图表名称");
        for (String column : columns) {
            csv.append(',').append(csvCell(column));
        }
        csv.append(",说明\n");
        for (Map<String, Object> entry : chartResults) {
            @SuppressWarnings("unchecked")
            List<String> names = (List<String>) entry.get("columns");
            @SuppressWarnings("unchecked")
            List<List<Object>> rows = (List<List<Object>>) entry.get("rows");
            String note = (String) entry.get("note");
            if (rows.isEmpty()) {
                csv.append(csvCell(String.valueOf(entry.get("chart_id")))).append(',')
                        .append(csvCell(String.valueOf(entry.get("chart_name"))));
                for (int i = 0; i < columns.size(); i++) {
                    csv.append(',');
                }
                csv.append(',').append(csvCell(note == null ? "无数据行" : note)).append('\n');
                continue;
            }
            for (List<Object> row : rows) {
                Map<String, Object> values = new LinkedHashMap<>();
                for (int i = 0; i < names.size() && i < row.size(); i++) {
                    values.put(names.get(i), row.get(i));
                }
                csv.append(csvCell(String.valueOf(entry.get("chart_id")))).append(',')
                        .append(csvCell(String.valueOf(entry.get("chart_name"))));
                for (String column : columns) {
                    csv.append(',').append(csvCell(values.get(column) == null ? null : String.valueOf(values.get(column))));
                }
                csv.append(",\n");
            }
        }
        audit.low("bi.dashboard.export", "dashboard", dashboardId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dashboard_id", dashboardId);
        result.put("file_name", "dashboard-" + dashboardId + ".csv");
        result.put("chart_count", chartResults.size());
        result.put("record_count", recordCount);
        result.put("content", csv.toString());
        return result;
    }

    @Transactional
    public Map<String, Object> deleteChart(long dashboardId, long chartId) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findChart(tenantId, dashboardId, chartId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "图表不存在");
        }
        biMapper.deleteChart(tenantId, dashboardId, chartId, userId);
        audit.low("bi.chart.delete", "chart", chartId);
        return Map.of("dashboard_id", dashboardId, "chart_id", chartId, "deleted", true);
    }

    @Transactional
    public Map<String, Object> reorderCharts(long dashboardId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        Map<String, Object> dashboard = biMapper.findDashboard(tenantId, dashboardId);
        if (dashboard == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "看板不存在");
        }
        Object raw = IntelligenceContext.first(body, "chart_ids", "chartIds");
        if (!(raw instanceof List<?> ids) || ids.isEmpty()) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "chart_ids 必须为非空数组");
        }
        com.fasterxml.jackson.databind.JsonNode parsedLayout =
                IntelligenceMaps.node(dashboard.get("layout_json"));
        com.fasterxml.jackson.databind.node.ObjectNode layout =
                parsedLayout instanceof com.fasterxml.jackson.databind.node.ObjectNode objectNode
                        ? objectNode
                        : com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        com.fasterxml.jackson.databind.node.ArrayNode order = layout.putArray("chart_order");
        List<Long> normalized = new ArrayList<>();
        for (Object id : ids) {
            long value = IntelligenceContext.requireLong(id);
            if (biMapper.findChart(tenantId, dashboardId, value) == null) {
                throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "图表不属于该看板：" + value);
            }
            normalized.add(value);
            order.add(value);
        }
        biMapper.updateDashboardLayout(tenantId, dashboardId, layout.toString(), userId);
        audit.low("bi.dashboard.chart.reorder", "dashboard", dashboardId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dashboard_id", dashboardId);
        result.put("chart_order", normalized);
        return result;
    }

    @Transactional
    public Map<String, Object> saveChartAlert(long dashboardId, long chartId, Map<String, Object> body) {
        long tenantId = IntelligenceContext.tenantId();
        long userId = IntelligenceContext.userId();
        if (biMapper.findChart(tenantId, dashboardId, chartId) == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "图表不存在");
        }
        boolean enabled = Boolean.parseBoolean(String.valueOf(
                IntelligenceContext.first(body, "enabled")));
        String condition = IntelligenceContext.string(IntelligenceContext.first(body, "condition"));
        String threshold = IntelligenceContext.string(IntelligenceContext.first(body, "threshold"));
        String channels = IntelligenceContext.string(IntelligenceContext.first(body, "channels"));
        String alert = IntelligenceMaps.json(IntelligenceMaps.of(
                "enabled", enabled, "condition", condition, "threshold", threshold, "channels", channels));
        biMapper.updateChartAlert(tenantId, dashboardId, chartId, alert, userId);
        audit.high("bi.chart.alert.save", "chart", chartId);
        return chartAlert(dashboardId, chartId);
    }

    public Map<String, Object> chartAlert(long dashboardId, long chartId) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> chart = biMapper.findChart(tenantId, dashboardId, chartId);
        if (chart == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "图表不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dashboard_id", dashboardId);
        result.put("chart_id", chartId);
        result.put("chart_name", Rows.str(chart, "name"));
        result.put("alert", IntelligenceMaps.node(chart.get("alert_text")));
        return result;
    }

    public List<Map<String, Object>> listAlerts(Integer limit) {
        long tenantId = IntelligenceContext.tenantId();
        List<Map<String, Object>> rows = biMapper.listAlerts(tenantId,
                IntelligenceContext.clamp(limit == null ? 50 : limit, 1, 200));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            item.put("alert", IntelligenceMaps.node(row.get("alert_text")));
            item.remove("alert_text");
            result.add(item);
        }
        return result;
    }

    public List<Map<String, Object>> listDataPermissions(Integer limit) {
        return biMapper.listDataPermissions(IntelligenceContext.tenantId(),
                IntelligenceContext.clamp(limit == null ? 50 : limit, 1, 200));
    }

    // ---------- 洞察结果 CSV 导出 ----------

    public Map<String, Object> insightResultsCsv(long taskId) {
        long tenantId = IntelligenceContext.tenantId();
        Map<String, Object> task = biMapper.findInsightTask(tenantId, taskId);
        if (task == null) {
            throw new BizException(IntelligenceErrorCode.PARAM_INVALID, "洞察任务不存在");
        }
        List<Map<String, Object>> results = biMapper.listInsightResults(tenantId, taskId);
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("result_id,anomaly_type,magnitude,confidence,conclusion,suggestion,created_at\n");
        for (Map<String, Object> row : results) {
            csv.append(csvCell(String.valueOf(Rows.lngVal(row, "id")))).append(',')
                    .append(csvCell(Rows.str(row, "anomaly_type"))).append(',')
                    .append(csvCell(Rows.str(row, "magnitude"))).append(',')
                    .append(csvCell(Rows.str(row, "confidence"))).append(',')
                    .append(csvCell(Rows.str(row, "conclusion"))).append(',')
                    .append(csvCell(Rows.str(row, "suggestion"))).append(',')
                    .append(csvCell(Rows.str(row, "created_at"))).append('\n');
        }
        audit.high("bi.insight.export", "insight_task", taskId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task_id", taskId);
        result.put("file_name", "insight-result-" + taskId + ".csv");
        result.put("record_count", results.size());
        result.put("content", csv.toString());
        return result;
    }

    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private String defaultValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
