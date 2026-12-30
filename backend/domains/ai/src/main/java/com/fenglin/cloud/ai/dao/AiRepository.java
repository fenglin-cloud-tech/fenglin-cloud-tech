package com.fenglin.cloud.ai.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.ai.dto.AiDtos.AnomalyPoint;
import com.fenglin.cloud.ai.dto.AiDtos.AnswerCaliber;
import com.fenglin.cloud.ai.dto.AiDtos.AnswerSource;
import com.fenglin.cloud.ai.dto.AiDtos.AssistantAnswer;
import com.fenglin.cloud.ai.dto.AiDtos.BacktestSample;
import com.fenglin.cloud.ai.dto.AiDtos.CatalogEntry;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnFeature;
import com.fenglin.cloud.ai.dto.AiDtos.ChurnScore;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastPoint;
import com.fenglin.cloud.ai.dto.AiDtos.ForecastRun;
import com.fenglin.cloud.ai.dto.AiDtos.ModelProfile;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCase;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewFinding;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewRule;
import com.fenglin.cloud.ai.dto.AiDtos.RiskAlert;
import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.service.AiSupport;

/**
 * 智能应用域数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 * JSON 列在此层完成序列化/反序列化，服务层只处理 DTO 与推理适配层结构。
 */
@Repository
public class AiRepository {

    private static final TypeReference<List<ChurnFeature>> FEATURE_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<BacktestSample>> BACKTEST_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<AnswerSource>> SOURCE_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<AnswerCaliber>> CALIBER_LIST = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AiRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- 预测模型

    /**
     * 查询模型，入参依次为租户标识、targetType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param targetType targetType 入参
     *
     * @return 模型
     */
    public List<ModelProfile> findModelProfiles(String tenantId, String targetType) {
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, code, name, target_type, algorithm, "
                + "window_size, alpha, confidence_level, min_history_points, status, description, model_version, "
                + "updated_by, created_at, updated_at FROM ai_model_profile WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        if (targetType != null && !targetType.isBlank()) {
            sql.append(" AND target_type = ?");
            params.add(targetType);
        }
        sql.append(" ORDER BY target_type, code");
        return jdbc.query(sql.toString(), (rs, i) -> mapModelProfile(rs), params.toArray());
    }

    /**
     * 查询模型档案，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param idOrCode 编码
     *
     * @return 模型档案
     */
    public Optional<ModelProfile> findModelProfile(String tenantId, String idOrCode) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, target_type, algorithm, window_size, alpha,
                               confidence_level, min_history_points, status, description, model_version, updated_by,
                               created_at, updated_at FROM ai_model_profile
                        WHERE tenant_id = ? AND (id = ? OR code = ?)
                        """,
                (rs, i) -> mapModelProfile(rs), tenantId, idOrCode, idOrCode).stream().findFirst();
    }

    public Optional<ModelProfile> findModelProfileByAlgorithm(String tenantId, String targetType,
                                                              String algorithm) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, target_type, algorithm, window_size, alpha,
                               confidence_level, min_history_points, status, description, model_version, updated_by,
                               created_at, updated_at FROM ai_model_profile
                        WHERE tenant_id = ? AND target_type = ? AND algorithm = ? AND status = 'ACTIVE'
                        ORDER BY code LIMIT 1
                        """,
                (rs, i) -> mapModelProfile(rs), tenantId, targetType, algorithm).stream()
                .findFirst();
    }

    /**
     * 更新模型档案，入参依次为租户标识、档案。
     *
     * @param tenantId 租户标识
     *
     * @param profile 档案
     */
    public void updateModelProfile(String tenantId, ModelProfile profile) {
        jdbc.update("""
                        UPDATE ai_model_profile SET name = ?, algorithm = ?, window_size = ?,
                            alpha = ?, confidence_level = ?, min_history_points = ?, status = ?,
                            description = ?, model_version = ?, updated_by = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                profile.name(), profile.algorithm(), profile.windowSize(), profile.alpha(),
                profile.confidenceLevel(), profile.minHistoryPoints(), profile.status(),
                profile.description(), profile.modelVersion(), profile.updatedBy(),
                Timestamp.from(Instant.now()), tenantId, profile.id());
    }

    private ModelProfile mapModelProfile(ResultSet rs) throws SQLException {
        return new ModelProfile(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("target_type"), rs.getString("algorithm"),
                rs.getInt("window_size"), rs.getBigDecimal("alpha"),
                rs.getBigDecimal("confidence_level"), rs.getInt("min_history_points"),
                rs.getString("status"), rs.getString("description"),
                rs.getInt("model_version"), rs.getString("updated_by"),
                AiSupport.iso(rs.getTimestamp("updated_at")));
    }

    // ---------------------------------------------------------------- 历史序列

    public List<ForecastAlgorithm.ForecastSample> findSeries(String tenantId, String seriesType,
                                                             String subjectType, String subjectId) {
        return jdbc.query("""
                        SELECT period, actual_value FROM ai_observation
                        WHERE tenant_id = ? AND series_type = ? AND subject_type = ?
                          AND subject_id = ?
                        ORDER BY period
                        """,
                (rs, i) -> new ForecastAlgorithm.ForecastSample(rs.getString("period"),
                        rs.getBigDecimal("actual_value")),
                tenantId, seriesType, subjectType, subjectId);
    }

    public Optional<String> findSubjectName(String tenantId, String seriesType, String subjectType,
                                            String subjectId) {
        return jdbc.query("""
                        SELECT subject_name FROM ai_observation
                        WHERE tenant_id = ? AND series_type = ? AND subject_type = ?
                          AND subject_id = ?
                        ORDER BY period DESC LIMIT 1
                        """,
                (rs, i) -> rs.getString("subject_name"),
                tenantId, seriesType, subjectType, subjectId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、seriesTypes 入参。
     *
     * @param tenantId 租户标识
     *
     * @param seriesTypes seriesTypes 入参
     *
     * @return 相关数据
     */
    public List<SeriesRow> findSeriesHeaders(String tenantId, List<String> seriesTypes) {
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        StringBuilder sql = new StringBuilder("""
                SELECT series_type, subject_type, subject_id, MAX(subject_name) AS subject_name
                FROM ai_observation WHERE tenant_id = ?
                """);
        if (seriesTypes != null && !seriesTypes.isEmpty()) {
            sql.append(" AND series_type IN (");
            sql.append(String.join(",", seriesTypes.stream().map(item -> "?").toList()));
            sql.append(")");
            params.addAll(seriesTypes);
        }
        sql.append(" GROUP BY series_type, subject_type, subject_id ORDER BY series_type, subject_id");
        return jdbc.query(sql.toString(),
                (rs, i) -> new SeriesRow(rs.getString("series_type"), rs.getString("subject_type"),
                        rs.getString("subject_id"), rs.getString("subject_name")),
                params.toArray());
    }

    public Optional<ForecastAlgorithm.ForecastSample> findLatestObservation(String tenantId,
                                                                            String seriesType) {
        return jdbc.query("""
                        SELECT period, actual_value FROM ai_observation
                        WHERE tenant_id = ? AND series_type = ?
                        ORDER BY period DESC LIMIT 1
                        """,
                (rs, i) -> new ForecastAlgorithm.ForecastSample(rs.getString("period"),
                        rs.getBigDecimal("actual_value")),
                tenantId, seriesType).stream().findFirst();
    }

    public List<ForecastAlgorithm.ForecastSample> findSeriesByType(String tenantId,
                                                                   String seriesType) {
        return jdbc.query("""
                        SELECT period, actual_value FROM ai_observation
                        WHERE tenant_id = ? AND series_type = ?
                        ORDER BY period
                        """,
                (rs, i) -> new ForecastAlgorithm.ForecastSample(rs.getString("period"),
                        rs.getBigDecimal("actual_value")),
                tenantId, seriesType);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<String> latestPeriod(String tenantId) {
        return jdbc.query("SELECT MAX(period) AS period FROM ai_observation WHERE tenant_id = ?",
                (rs, i) -> rs.getString("period"), tenantId).stream()
                .filter(value -> value != null && !value.isBlank()).findFirst();
    }

    /**
     * 智能应用记录，作为智能应用域内部传递的数据载体。
     */
    public record SeriesRow(String seriesType, String subjectType, String subjectId,
                            String subjectName) {
    }

    // ---------------------------------------------------------------- 预测批次

    /**
     * 租户维度的批次号取号：行级锁原子递增，不使用 COUNT(*)+1。
     *
     * <p>首次取号时以历史批次号的最大数字后缀初始化（兼容种子数据与手工导入），
     * 之后 {@code SELECT ... FOR UPDATE} + {@code UPDATE} 只锁定本租户本前缀的一行，
     * 并发调用会串行拿号，不会取到重复值。必须在调用方事务内执行。</p>
     */
    public long nextRunSequence(String tenantId, String prefix) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO ai_run_sequence (tenant_id, prefix, next_value, updated_at)
                        SELECT ?, ?, COALESCE(MAX(CAST(SUBSTRING(run_no, ?) AS BIGINT)), 0) + 1, ?
                        FROM ai_forecast_run
                        WHERE tenant_id = ? AND run_no LIKE ?
                        ON CONFLICT DO NOTHING
                        """, tenantId, prefix, prefix.length() + 1, now, tenantId, prefix + "%");
        Long current = jdbc.queryForObject("""
                        SELECT next_value FROM ai_run_sequence
                        WHERE tenant_id = ? AND prefix = ? FOR UPDATE
                        """, Long.class, tenantId, prefix);
        long value = current == null ? 1 : current;
        jdbc.update("""
                        UPDATE ai_run_sequence SET next_value = ?, updated_at = ?
                        WHERE tenant_id = ? AND prefix = ?
                        """, value + 1, now, tenantId, prefix);
        return value;
    }

    /**
     * 幂等写入预测批次：批次号已被占用时由唯一索引兜底跳过，不抛异常（避免 PostgreSQL
     * 事务进入 aborted 状态），由调用方重新取号重试。
     *
     * @return true 表示本次真正写入；false 表示批次号已被占用
     */
    public boolean insertForecastRun(String tenantId, ForecastRun run, List<ForecastPoint> points,
                                     List<BacktestSample> backtest) {
        Timestamp now = Timestamp.from(Instant.now());
        int inserted = jdbc.update("""
                        INSERT INTO ai_forecast_run (id, tenant_id, run_no, target_type, subject_type,
                            subject_id, subject_name, algorithm, model_code, horizon, period_from,
                            period_to, history_points, backtest_points, confidence_level, mape,
                            bias_rate, accuracy_rate, backtest_json, parameters_json, status,
                            triggered_by, source_run_id, operator_id, operator_name, created_at,
                            completed_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                run.id(), tenantId, run.runNo(), run.targetType(), run.subjectType(),
                run.subjectId(), run.subjectName(), run.algorithm(), run.modelCode(),
                run.horizon(), run.periodFrom(), run.periodTo(), run.historyPoints(),
                run.backtestPoints(), run.confidenceLevel(), run.mape(), run.biasRate(),
                run.accuracyRate(), json(backtest), json(run.parameters()), run.status(),
                run.triggeredBy(), run.sourceRunId(), run.operatorId(), run.operatorName(),
                now, timestamp(run.completedAt(), now));
        if (inserted == 0) {
            return false;
        }
        for (ForecastPoint point : points) {
            jdbc.update("""
                            INSERT INTO ai_forecast_point (id, tenant_id, run_id, period,
                                forecast_value, lower_bound, upper_bound, actual_value, created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    AiSupport.id("fpt"), tenantId, run.id(), point.period(),
                    point.forecastValue(), point.lowerBound(), point.upperBound(),
                    point.actualValue(), now);
        }
        return true;
    }

    /**
     * 查询预测，入参依次为租户标识、runId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param runId runId 入参
     *
     * @return 预测
     */
    public Optional<ForecastRun> findForecastRun(String tenantId, String runId) {
        return jdbc.query("SELECT id, tenant_id, run_no, target_type, subject_type, subject_id, subject_name, "
                + "algorithm, model_code, horizon, period_from, period_to, history_points, backtest_points, "
                + "confidence_level, mape, bias_rate, accuracy_rate, backtest_json, parameters_json, status, "
                + "triggered_by, source_run_id, operator_id, operator_name, created_at, "
                + "completed_at FROM ai_forecast_run WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapForecastRun(rs), tenantId, runId).stream().findFirst();
    }

    public List<ForecastRun> findForecastRuns(String tenantId, String targetType, String subjectId,
                                              int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = forecastRunWhere(tenantId, targetType, subjectId, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT id, tenant_id, run_no, target_type, subject_type, subject_id, subject_name, "
                + "algorithm, model_code, horizon, period_from, period_to, history_points, backtest_points, "
                + "confidence_level, mape, bias_rate, accuracy_rate, backtest_json, parameters_json, status, "
                + "triggered_by, source_run_id, operator_id, operator_name, created_at, "
                + "completed_at FROM ai_forecast_run" + where
                        + " ORDER BY created_at DESC, run_no DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapForecastRun(rs), params.toArray());
    }

    /**
     * 统计预测，入参依次为租户标识、targetType 入参、subjectId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param targetType targetType 入参
     *
     * @param subjectId subjectId 入参
     *
     * @return 预测
     */
    public int countForecastRuns(String tenantId, String targetType, String subjectId) {
        List<Object> params = new ArrayList<>();
        String where = forecastRunWhere(tenantId, targetType, subjectId, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM ai_forecast_run" + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String forecastRunWhere(String tenantId, String targetType, String subjectId,
                                    List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (targetType != null && !targetType.isBlank()) {
            where.append(" AND target_type = ?");
            params.add(targetType);
        }
        if (subjectId != null && !subjectId.isBlank()) {
            where.append(" AND subject_id = ?");
            params.add(subjectId);
        }
        return where.toString();
    }

    /**
     * 查询预测，入参依次为租户标识、runId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param runId runId 入参
     *
     * @return 预测
     */
    public List<ForecastPoint> findForecastPoints(String tenantId, String runId) {
        return jdbc.query("""
                        SELECT id, tenant_id, run_id, period, forecast_value, lower_bound, upper_bound, actual_value,
                               created_at FROM ai_forecast_point WHERE tenant_id = ? AND run_id = ?
                        ORDER BY period
                        """,
                (rs, i) -> new ForecastPoint(rs.getString("period"),
                        rs.getBigDecimal("forecast_value"), rs.getBigDecimal("lower_bound"),
                        rs.getBigDecimal("upper_bound"), rs.getBigDecimal("actual_value")),
                tenantId, runId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、targetType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param targetType targetType 入参
     *
     * @return 相关数据
     */
    public Optional<ForecastRun> findLatestRun(String tenantId, String targetType) {
        return jdbc.query("""
                        SELECT id, tenant_id, run_no, target_type, subject_type, subject_id, subject_name, algorithm,
                               model_code, horizon, period_from, period_to, history_points, backtest_points,
                               confidence_level, mape, bias_rate, accuracy_rate, backtest_json, parameters_json,
                               status, triggered_by, source_run_id, operator_id, operator_name, created_at,
                               completed_at FROM ai_forecast_run WHERE tenant_id = ? AND target_type = ?
                        ORDER BY created_at DESC LIMIT 1
                        """,
                (rs, i) -> mapForecastRun(rs), tenantId, targetType).stream().findFirst();
    }

    private ForecastRun mapForecastRun(ResultSet rs) throws SQLException {
        return new ForecastRun(rs.getString("id"), rs.getString("run_no"),
                rs.getString("target_type"), rs.getString("subject_type"),
                rs.getString("subject_id"), rs.getString("subject_name"),
                rs.getString("algorithm"), rs.getString("model_code"), rs.getInt("horizon"),
                rs.getString("period_from"), rs.getString("period_to"),
                rs.getInt("history_points"), rs.getInt("backtest_points"),
                rs.getBigDecimal("confidence_level"), rs.getBigDecimal("mape"),
                rs.getBigDecimal("bias_rate"), rs.getBigDecimal("accuracy_rate"),
                rs.getString("status"), rs.getString("triggered_by"),
                rs.getString("source_run_id"), rs.getString("operator_id"),
                rs.getString("operator_name"), readMap(rs.getString("parameters_json")),
                AiSupport.iso(rs.getTimestamp("created_at")),
                AiSupport.iso(rs.getTimestamp("completed_at")));
    }

    /**
     * 处理相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public List<BacktestSample> readBacktest(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, BACKTEST_LIST);
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    /**
     * 查询相关数据，入参依次为租户标识、runId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public List<BacktestSample> findBacktest(String tenantId, String runId) {
        return jdbc.query("""
                        SELECT backtest_json FROM ai_forecast_run WHERE tenant_id = ? AND id = ?
                        """, (rs, i) -> rs.getString("backtest_json"), tenantId, runId).stream()
                .findFirst().map(this::readBacktest).orElse(List.of());
    }

    // ---------------------------------------------------------------- 风险模型

    /**
     * 查询模型，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param idOrCode 编码
     *
     * @return 模型
     */
    public Optional<RiskModelRow> findRiskModel(String tenantId, String idOrCode) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, risk_type, weights_json, thresholds_json, status,
                               description, model_version, updated_by, created_at, updated_at FROM ai_risk_model
                        WHERE tenant_id = ? AND (id = ? OR code = ?)
                        """,
                (rs, i) -> mapRiskModel(rs), tenantId, idOrCode, idOrCode).stream().findFirst();
    }

    /**
     * 查询模型，入参依次为租户标识、riskType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param riskType riskType 入参
     *
     * @return 模型
     */
    public Optional<RiskModelRow> findRiskModelByType(String tenantId, String riskType) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, risk_type, weights_json, thresholds_json, status,
                               description, model_version, updated_by, created_at, updated_at FROM ai_risk_model
                        WHERE tenant_id = ? AND risk_type = ? AND status = 'ACTIVE'
                        ORDER BY code LIMIT 1
                        """,
                (rs, i) -> mapRiskModel(rs), tenantId, riskType).stream().findFirst();
    }

    public void updateRiskModel(String tenantId, RiskModelRow model, String weightsJson,
                                String thresholdsJson) {
        jdbc.update("""
                        UPDATE ai_risk_model SET weights_json = ?, thresholds_json = ?,
                            model_version = model_version + 1, updated_by = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                weightsJson, thresholdsJson, AiSupport.operatorId(),
                Timestamp.from(Instant.now()), tenantId, model.id());
    }

    private RiskModelRow mapRiskModel(ResultSet rs) throws SQLException {
        return new RiskModelRow(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("risk_type"), rs.getString("weights_json"),
                rs.getString("thresholds_json"), rs.getString("status"),
                rs.getInt("model_version"));
    }

    /**
     * 模型记录，作为智能应用域内部传递的数据载体。
     */
    public record RiskModelRow(String id, String code, String name, String riskType,
                               String weightsJson, String thresholdsJson, String status,
                               int modelVersion) {
    }

    // ---------------------------------------------------------------- 客户流失评分

    /**
     * 查询相关数据，入参依次为租户标识、level 入参、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param level level 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<ChurnScore> findChurnScores(String tenantId, String level, String keyword) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (level != null && !level.isBlank() && !"ALL".equalsIgnoreCase(level)) {
            where.append(" AND level = ?");
            params.add(level.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(customer_id) LIKE ? OR LOWER(customer_name) LIKE ?)");
            params.add(like);
            params.add(like);
        }
        where.append(" ORDER BY score DESC, customer_id");
        return jdbc.query("SELECT id, tenant_id, customer_id, customer_name, region, level, score, activity_score, "
                + "frequency_score, decline_score, complaint_score, order_count_recent, order_count_previous, "
                + "amount_recent, amount_previous, complaint_count, ticket_count, last_order_period, features_json, "
                + "model_code, evaluated_at, created_at, updated_at FROM ai_churn_score" + where,
                (rs, i) -> mapChurn(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、客户标识。
     *
     * @param tenantId 租户标识
     *
     * @param customerId 客户标识
     *
     * @return 相关数据
     */
    public Optional<ChurnScore> findChurnScore(String tenantId, String customerId) {
        return jdbc.query("""
                        SELECT id, tenant_id, customer_id, customer_name, region, level, score, activity_score,
                               frequency_score, decline_score, complaint_score, order_count_recent,
                               order_count_previous, amount_recent, amount_previous, complaint_count, ticket_count,
                               last_order_period, features_json, model_code, evaluated_at, created_at,
                               updated_at FROM ai_churn_score WHERE tenant_id = ? AND customer_id = ?
                        """,
                (rs, i) -> mapChurn(rs), tenantId, customerId).stream().findFirst();
    }

    /**
     * 更新相关数据，入参依次为租户标识、score 入参。
     *
     * @param tenantId 租户标识
     *
     * @param score score 入参
     */
    public void updateChurnScore(String tenantId, ChurnScore score) {
        jdbc.update("""
                        UPDATE ai_churn_score SET level = ?, score = ?, activity_score = ?,
                            frequency_score = ?, decline_score = ?, complaint_score = ?,
                            features_json = ?, model_code = ?, evaluated_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND customer_id = ?
                        """,
                score.level(), score.score(), score.activityScore(), score.frequencyScore(),
                score.declineScore(), score.complaintScore(), json(score.features()),
                score.modelCode(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()),
                tenantId, score.customerId());
    }



    /**
     * 处理相关数据，入参依次为租户标识、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public String highRiskCustomerNames(String tenantId, int limit) {
        List<String> names = jdbc.query("""
                        SELECT customer_name FROM ai_churn_score
                        WHERE tenant_id = ? AND level = 'HIGH'
                        ORDER BY score DESC LIMIT ?
                        """,
                (rs, i) -> rs.getString("customer_name"), tenantId, limit);
        return String.join("、", names);
    }

    private ChurnScore mapChurn(ResultSet rs) throws SQLException {
        return new ChurnScore(rs.getString("customer_id"), rs.getString("customer_name"),
                rs.getString("region"), rs.getString("level"), rs.getBigDecimal("score"),
                rs.getBigDecimal("activity_score"), rs.getBigDecimal("frequency_score"),
                rs.getBigDecimal("decline_score"), rs.getBigDecimal("complaint_score"),
                rs.getInt("order_count_recent"), rs.getInt("order_count_previous"),
                rs.getBigDecimal("amount_recent"), rs.getBigDecimal("amount_previous"),
                rs.getInt("complaint_count"), rs.getInt("ticket_count"),
                rs.getString("last_order_period"), rs.getString("model_code"),
                readFeatures(rs.getString("features_json")),
                AiSupport.iso(rs.getTimestamp("evaluated_at")));
    }

    private List<ChurnFeature> readFeatures(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, FEATURE_LIST);
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    // ---------------------------------------------------------------- 经营异常

    public List<AnomalyPoint> findAnomalies(String tenantId, String seriesType, String severity,
                                            int limit) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (seriesType != null && !seriesType.isBlank()) {
            where.append(" AND series_type = ?");
            params.add(seriesType);
        }
        if (severity != null && !severity.isBlank() && !"ALL".equalsIgnoreCase(severity)) {
            where.append(" AND severity = ?");
            params.add(severity.trim().toUpperCase());
        }
        where.append(" ORDER BY detected_at DESC, period DESC LIMIT ?");
        params.add(limit);
        return jdbc.query("SELECT id, tenant_id, series_type, subject_id, subject_name, period, actual_value, "
                + "expected_value, deviation_rate, zscore, direction, severity, method, detected_at, "
                + "created_at FROM ai_anomaly_point" + where,
                (rs, i) -> mapAnomaly(rs), params.toArray());
    }

    /**
     * 保存相关数据，入参依次为租户标识、point 入参。
     *
     * @param tenantId 租户标识
     *
     * @param point point 入参
     */
    public void upsertAnomaly(String tenantId, AnomalyPoint point) {
        Integer existing = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_anomaly_point
                        WHERE tenant_id = ? AND series_type = ? AND subject_id = ? AND period = ?
                        """, Integer.class, tenantId, point.seriesType(), point.subjectId(),
                point.period());
        if (existing != null && existing > 0) {
            jdbc.update("""
                            UPDATE ai_anomaly_point SET actual_value = ?, expected_value = ?,
                                deviation_rate = ?, zscore = ?, direction = ?, severity = ?,
                                method = ?, detected_at = ?
                            WHERE tenant_id = ? AND series_type = ? AND subject_id = ? AND period = ?
                            """,
                    point.actualValue(), point.expectedValue(), point.deviationRate(),
                    point.zscore(), point.direction(), point.severity(), point.method(),
                    Timestamp.from(Instant.now()), tenantId, point.seriesType(),
                    point.subjectId(), point.period());
            return;
        }
        jdbc.update("""
                        INSERT INTO ai_anomaly_point (id, tenant_id, series_type, subject_id,
                            subject_name, period, actual_value, expected_value, deviation_rate,
                            zscore, direction, severity, method, detected_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                AiSupport.id("anm"), tenantId, point.seriesType(), point.subjectId(),
                point.subjectName(), point.period(), point.actualValue(), point.expectedValue(),
                point.deviationRate(), point.zscore(), point.direction(), point.severity(),
                point.method(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }



    private AnomalyPoint mapAnomaly(ResultSet rs) throws SQLException {
        return new AnomalyPoint(rs.getString("series_type"), rs.getString("subject_id"),
                rs.getString("subject_name"), rs.getString("period"),
                rs.getBigDecimal("actual_value"), rs.getBigDecimal("expected_value"),
                rs.getBigDecimal("deviation_rate"), rs.getBigDecimal("zscore"),
                rs.getString("direction"), rs.getString("severity"), rs.getString("method"),
                AiSupport.iso(rs.getTimestamp("detected_at")));
    }

    // ---------------------------------------------------------------- 风险预警

    /**
     * 处理相关数据，入参依次为租户标识、riskType 入参、来源。
     *
     * @param tenantId 租户标识
     *
     * @param riskType riskType 入参
     *
     * @param sourceId 来源
     *
     * @return 相关数据
     */
    public boolean alertExists(String tenantId, String riskType, String sourceId) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_risk_alert
                        WHERE tenant_id = ? AND risk_type = ? AND source_id = ?
                        """, Integer.class, tenantId, riskType, sourceId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为租户标识、alert 入参。
     *
     * @param tenantId 租户标识
     *
     * @param alert alert 入参
     */
    public void insertAlert(String tenantId, RiskAlert alert) {
        jdbc.update("""
                        INSERT INTO ai_risk_alert (id, tenant_id, alert_no, risk_type, source_id,
                            subject_id, subject_name, level, title, detail, status, detected_at,
                            acked_by, acked_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                alert.id(), tenantId, alert.alertNo(), alert.riskType(), alert.sourceId(),
                alert.subjectId(), alert.subjectName(), alert.level(), alert.title(),
                alert.detail(), alert.status(),
                alert.detectedAt() == null ? Timestamp.from(Instant.now())
                        : Timestamp.from(Instant.parse(alert.detectedAt())),
                alert.ackedBy(),
                alert.ackedAt() == null ? null : Timestamp.from(Instant.parse(alert.ackedAt())),
                Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、状态、riskType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param riskType riskType 入参
     *
     * @return 相关数据
     */
    public List<RiskAlert> findAlerts(String tenantId, String status, String riskType) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (riskType != null && !riskType.isBlank()) {
            where.append(" AND risk_type = ?");
            params.add(riskType.trim().toUpperCase());
        }
        where.append(" ORDER BY detected_at DESC, alert_no DESC");
        return jdbc.query("SELECT id, tenant_id, alert_no, risk_type, source_id, subject_id, subject_name, level, "
                + "title, detail, status, detected_at, acked_by, acked_at, created_at FROM ai_risk_alert" + where,
                (rs, i) -> mapAlert(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、alertId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param alertId alertId 入参
     *
     * @return 相关数据
     */
    public Optional<RiskAlert> findAlert(String tenantId, String alertId) {
        return jdbc.query("SELECT id, tenant_id, alert_no, risk_type, source_id, subject_id, subject_name, level, "
                + "title, detail, status, detected_at, acked_by, acked_at, "
                + "created_at FROM ai_risk_alert WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapAlert(rs), tenantId, alertId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、alertId 入参、operatorId 入参、ackedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param alertId alertId 入参
     *
     * @param operatorId operatorId 入参
     *
     * @param ackedAt ackedAt 入参
     */
    public void ackAlert(String tenantId, String alertId, String operatorId, Timestamp ackedAt) {
        jdbc.update("""
                        UPDATE ai_risk_alert SET status = 'ACKNOWLEDGED', acked_by = ?, acked_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, operatorId, ackedAt, tenantId, alertId);
    }

    /**
     * 统计相关数据，入参依次为租户标识、prefix 入参。
     *
     * @param tenantId 租户标识
     *
     * @param prefix prefix 入参
     *
     * @return 相关数据
     */
    public int countAlertsWithPrefix(String tenantId, String prefix) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_risk_alert
                        WHERE tenant_id = ? AND alert_no LIKE ?
                        """, Integer.class, tenantId, prefix + "%");
        return count == null ? 0 : count;
    }

    private RiskAlert mapAlert(ResultSet rs) throws SQLException {
        return new RiskAlert(rs.getString("id"), rs.getString("alert_no"),
                rs.getString("risk_type"), rs.getString("source_id"), rs.getString("subject_id"),
                rs.getString("subject_name"), rs.getString("level"), rs.getString("title"),
                rs.getString("detail"), rs.getString("status"),
                AiSupport.iso(rs.getTimestamp("detected_at")), rs.getString("acked_by"),
                AiSupport.iso(rs.getTimestamp("acked_at")));
    }

    // ---------------------------------------------------------------- 审单规则

    /**
     * 查询相关数据，入参依次为租户标识、docType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docType docType 入参
     *
     * @return 相关数据
     */
    public List<ReviewRule> findRules(String tenantId, String docType) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (docType != null && !docType.isBlank() && !"ALL".equalsIgnoreCase(docType)) {
            where.append(" AND (doc_type = ? OR doc_type = 'ALL')");
            params.add(docType.trim().toUpperCase());
        }
        where.append(" ORDER BY doc_type, rule_type, code");
        return jdbc.query("SELECT id, tenant_id, code, name, doc_type, rule_type, severity, threshold_value, "
                + "threshold_text, suggestion, status, description, updated_by, created_at, "
                + "updated_at FROM ai_review_rule" + where,
                (rs, i) -> mapRule(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、ruleId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    public Optional<ReviewRule> findRule(String tenantId, String ruleId) {
        return jdbc.query("SELECT id, tenant_id, code, name, doc_type, rule_type, severity, threshold_value, "
                + "threshold_text, suggestion, status, description, updated_by, created_at, "
                + "updated_at FROM ai_review_rule WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapRule(rs), tenantId, ruleId).stream().findFirst();
    }

    /**
     * 更新相关数据，入参依次为租户标识、rule 入参。
     *
     * @param tenantId 租户标识
     *
     * @param rule rule 入参
     */
    public void updateRule(String tenantId, ReviewRule rule) {
        jdbc.update("""
                        UPDATE ai_review_rule SET severity = ?, threshold_value = ?,
                            threshold_text = ?, suggestion = ?, status = ?, description = ?,
                            updated_by = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                rule.severity(), rule.thresholdValue(), rule.thresholdText(), rule.suggestion(),
                rule.status(), rule.description(), AiSupport.operatorId(),
                Timestamp.from(Instant.now()), tenantId, rule.id());
    }

    private ReviewRule mapRule(ResultSet rs) throws SQLException {
        return new ReviewRule(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("doc_type"), rs.getString("rule_type"), rs.getString("severity"),
                rs.getBigDecimal("threshold_value"), rs.getString("threshold_text"),
                rs.getString("suggestion"), rs.getString("status"),
                rs.getString("description"), rs.getString("updated_by"),
                AiSupport.iso(rs.getTimestamp("updated_at")));
    }

    // ---------------------------------------------------------------- 审单批次

    /**
     * 写入相关数据，入参依次为租户标识、审阅。
     *
     * @param tenantId 租户标识
     *
     * @param reviewCase 审阅
     */
    public void insertCase(String tenantId, ReviewCase reviewCase) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO ai_review_case (id, tenant_id, case_no, doc_type, doc_id, doc_no,
                            title, applicant_id, applicant_name, department, amount, currency,
                            vendor_id, vendor_name, vendor_risk_level, attachment_count, tax_rate,
                            status, risk_score, risk_level, model_code, recommendation,
                            submitted_at, reviewed_at, reviewer_id, reviewer_name, decision,
                            review_comment, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                reviewCase.id(), tenantId, reviewCase.caseNo(), reviewCase.docType(),
                reviewCase.docId(), reviewCase.docNo(), reviewCase.title(),
                reviewCase.applicantId(), reviewCase.applicantName(), reviewCase.department(),
                reviewCase.amount(), reviewCase.currency(), reviewCase.vendorId(),
                reviewCase.vendorName(), reviewCase.vendorRiskLevel(),
                reviewCase.attachmentCount(), reviewCase.taxRate(), reviewCase.status(),
                reviewCase.riskScore(), reviewCase.riskLevel(), reviewCase.modelCode(),
                reviewCase.recommendation(),
                timestamp(reviewCase.submittedAt(), now), null, null, null, null, null,
                now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、caseId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param caseId caseId 入参
     *
     * @return 相关数据
     */
    public Optional<ReviewCase> findCase(String tenantId, String caseId) {
        return jdbc.query("SELECT id, tenant_id, case_no, doc_type, doc_id, doc_no, title, applicant_id, "
                + "applicant_name, department, amount, currency, vendor_id, vendor_name, vendor_risk_level, "
                + "attachment_count, tax_rate, status, risk_score, risk_level, model_code, recommendation, "
                + "submitted_at, reviewed_at, reviewer_id, reviewer_name, decision, review_comment, created_at, "
                + "updated_at FROM ai_review_case WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapCase(rs), tenantId, caseId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、docType 入参、docId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docType docType 入参
     *
     * @param docId docId 入参
     *
     * @return 相关数据
     */
    public Optional<ReviewCase> findCaseByDoc(String tenantId, String docType, String docId) {
        return jdbc.query("""
                        SELECT id, tenant_id, case_no, doc_type, doc_id, doc_no, title, applicant_id, applicant_name,
                               department, amount, currency, vendor_id, vendor_name, vendor_risk_level,
                               attachment_count, tax_rate, status, risk_score, risk_level, model_code,
                               recommendation, submitted_at, reviewed_at, reviewer_id, reviewer_name, decision,
                               review_comment, created_at, updated_at FROM ai_review_case
                        WHERE tenant_id = ? AND doc_type = ? AND doc_id = ?
                        """,
                (rs, i) -> mapCase(rs), tenantId, docType, docId).stream().findFirst();
    }

    public List<ReviewCase> findCases(String tenantId, String docType, String status,
                                      String riskLevel, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = caseWhere(tenantId, docType, status, riskLevel, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT id, tenant_id, case_no, doc_type, doc_id, doc_no, title, applicant_id, "
                + "applicant_name, department, amount, currency, vendor_id, vendor_name, vendor_risk_level, "
                + "attachment_count, tax_rate, status, risk_score, risk_level, model_code, recommendation, "
                + "submitted_at, reviewed_at, reviewer_id, reviewer_name, decision, review_comment, created_at, "
                + "updated_at FROM ai_review_case" + where
                        + " ORDER BY submitted_at DESC, case_no DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapCase(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、docType 入参、状态、riskLevel 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docType docType 入参
     *
     * @param status 状态
     *
     * @param riskLevel riskLevel 入参
     *
     * @return 相关数据
     */
    public int countCases(String tenantId, String docType, String status, String riskLevel) {
        List<Object> params = new ArrayList<>();
        String where = caseWhere(tenantId, docType, status, riskLevel, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM ai_review_case" + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    /**
     * 统计相关数据，入参依次为租户标识、状态。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countCasesByStatus(String tenantId, String status) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_review_case WHERE tenant_id = ? AND status = ?
                        """, Integer.class, tenantId, status);
        return count == null ? 0 : count;
    }

    private String caseWhere(String tenantId, String docType, String status, String riskLevel,
                             List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (docType != null && !docType.isBlank() && !"ALL".equalsIgnoreCase(docType)) {
            where.append(" AND doc_type = ?");
            params.add(docType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (riskLevel != null && !riskLevel.isBlank() && !"ALL".equalsIgnoreCase(riskLevel)) {
            where.append(" AND risk_level = ?");
            params.add(riskLevel.trim().toUpperCase());
        }
        return where.toString();
    }

    public Optional<ReviewCase> findDuplicateCandidate(String tenantId, String docType,
                                                       String vendorName, BigDecimal amount,
                                                       Timestamp submittedAt, String excludeCaseId) {
        return jdbc.query("""
                        SELECT id, tenant_id, case_no, doc_type, doc_id, doc_no, title, applicant_id, applicant_name,
                               department, amount, currency, vendor_id, vendor_name, vendor_risk_level,
                               attachment_count, tax_rate, status, risk_score, risk_level, model_code,
                               recommendation, submitted_at, reviewed_at, reviewer_id, reviewer_name, decision,
                               review_comment, created_at, updated_at FROM ai_review_case
                        WHERE tenant_id = ? AND doc_type = ? AND vendor_name = ?
                          AND amount = ? AND id <> ? AND submitted_at < ?
                          AND submitted_at >= ?
                        ORDER BY submitted_at DESC LIMIT 1
                        """,
                (rs, i) -> mapCase(rs), tenantId, docType, vendorName, amount, excludeCaseId,
                submittedAt, new Timestamp(submittedAt.getTime() - 30L * 24 * 3600 * 1000))
                .stream().findFirst();
    }

    public void updateCaseReview(String tenantId, String caseId, String status, String decision,
                                 String comment, String reviewerId, String reviewerName,
                                 Timestamp reviewedAt) {
        jdbc.update("""
                        UPDATE ai_review_case SET status = ?, decision = ?, review_comment = ?,
                            reviewer_id = ?, reviewer_name = ?, reviewed_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                status, decision, comment, reviewerId, reviewerName, reviewedAt,
                Timestamp.from(Instant.now()), tenantId, caseId);
    }

    /**
     * 统计相关数据，入参依次为租户标识、prefix 入参。
     *
     * @param tenantId 租户标识
     *
     * @param prefix prefix 入参
     *
     * @return 相关数据
     */
    public int countCasesWithPrefix(String tenantId, String prefix) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_review_case
                        WHERE tenant_id = ? AND case_no LIKE ?
                        """, Integer.class, tenantId, prefix + "%");
        return count == null ? 0 : count;
    }

    private ReviewCase mapCase(ResultSet rs) throws SQLException {
        return new ReviewCase(rs.getString("id"), rs.getString("case_no"),
                rs.getString("doc_type"), rs.getString("doc_id"), rs.getString("doc_no"),
                rs.getString("title"), rs.getString("applicant_id"),
                rs.getString("applicant_name"), rs.getString("department"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("vendor_id"),
                rs.getString("vendor_name"), rs.getString("vendor_risk_level"),
                rs.getInt("attachment_count"), rs.getBigDecimal("tax_rate"),
                rs.getString("status"), rs.getBigDecimal("risk_score"),
                rs.getString("risk_level"), rs.getString("model_code"),
                rs.getString("recommendation"), AiSupport.iso(rs.getTimestamp("submitted_at")),
                AiSupport.iso(rs.getTimestamp("reviewed_at")), rs.getString("reviewer_id"),
                rs.getString("reviewer_name"), rs.getString("decision"),
                rs.getString("review_comment"), AiSupport.iso(rs.getTimestamp("created_at")),
                AiSupport.iso(rs.getTimestamp("updated_at")));
    }

    /**
     * 写入相关数据，入参依次为租户标识、caseId 入参、finding 入参。
     *
     * @param tenantId 租户标识
     *
     * @param caseId caseId 入参
     *
     * @param finding finding 入参
     */
    public void insertFinding(String tenantId, String caseId, ReviewFinding finding) {
        jdbc.update("""
                        INSERT INTO ai_review_finding (id, tenant_id, case_id, rule_code,
                            finding_type, severity, message, suggestion, evidence_json, source,
                            created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                finding.id(), tenantId, caseId, finding.ruleCode(), finding.findingType(),
                finding.severity(), finding.message(), finding.suggestion(), finding.evidence(),
                finding.source(), Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、caseId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param caseId caseId 入参
     *
     * @return 相关数据
     */
    public List<ReviewFinding> findFindings(String tenantId, String caseId) {
        return jdbc.query("""
                        SELECT id, tenant_id, case_id, rule_code, finding_type, severity, message, suggestion,
                               evidence_json, source,
                               created_at FROM ai_review_finding WHERE tenant_id = ? AND case_id = ?
                        ORDER BY created_at, rule_code
                        """,
                (rs, i) -> new ReviewFinding(rs.getString("id"), rs.getString("rule_code"),
                        rs.getString("finding_type"), rs.getString("severity"),
                        rs.getString("message"), rs.getString("suggestion"),
                        rs.getString("evidence_json"), rs.getString("source"),
                        AiSupport.iso(rs.getTimestamp("created_at"))),
                tenantId, caseId);
    }


    // ---------------------------------------------------------------- 问答口径目录

    /**
     * 查询目录，入参依次为租户标识、分类、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param category 分类
     *
     * @param keyword 检索关键字
     *
     * @return 目录
     */
    public List<CatalogEntry> findCatalog(String tenantId, String category, String keyword) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND status = 'ACTIVE'");
        params.add(tenantId);
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)) {
            where.append(" AND category = ?");
            params.add(category.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ? OR LOWER(keywords) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        where.append(" ORDER BY category, code");
        return jdbc.query("SELECT id, tenant_id, code, name, category, source_type, source_domain, metric_code, "
                + "caliber, unit, keywords, source_version, status, created_at, "
                + "updated_at FROM ai_assistant_catalog" + where,
                (rs, i) -> mapCatalog(rs), params.toArray());
    }


    /**
     * 查询目录编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 目录编码
     */
    public Optional<CatalogEntry> findCatalogByCode(String tenantId, String code) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, category, source_type, source_domain, metric_code, caliber,
                               unit, keywords, source_version, status, created_at,
                               updated_at FROM ai_assistant_catalog WHERE tenant_id = ? AND code = ?
                        """,
                (rs, i) -> mapCatalog(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 统计目录，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 目录
     */
    public int countCatalog(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_assistant_catalog WHERE tenant_id = ?", Integer.class,
                tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 更新目录，入参依次为租户标识、编码、版本号。
     *
     * @param tenantId 租户标识
     *
     * @param metricCode 编码
     *
     * @param version 版本号
     *
     * @return 目录
     */
    public int updateCatalogVersion(String tenantId, String metricCode, int version) {
        return jdbc.update("""
                        UPDATE ai_assistant_catalog SET source_version = ?, updated_at = ?
                        WHERE tenant_id = ? AND metric_code = ?
                        """, version, Timestamp.from(Instant.now()), tenantId, metricCode);
    }

    private CatalogEntry mapCatalog(ResultSet rs) throws SQLException {
        return new CatalogEntry(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("category"), rs.getString("source_type"),
                rs.getString("source_domain"), rs.getString("metric_code"),
                rs.getString("caliber"), rs.getString("unit"), rs.getString("keywords"),
                rs.getInt("source_version"), rs.getString("status"),
                AiSupport.iso(rs.getTimestamp("updated_at")));
    }

    // ---------------------------------------------------------------- 指标变更投影

    /**
     * 处理投影，入参依次为事件。
     *
     * @param eventId 事件
     *
     * @return 投影
     */
    public boolean projectionExists(String eventId) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_metric_projection WHERE event_id = ?
                        """, Integer.class, eventId);
        return count != null && count > 0;
    }

    public void insertProjection(String eventId, String tenantId, String metricId,
                                 String metricCode, int version, Timestamp occurredAt) {
        jdbc.update("""
                        INSERT INTO ai_metric_projection (event_id, tenant_id, metric_id,
                            metric_code, version, occurred_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, eventId, tenantId, metricId, metricCode, version, occurredAt,
                Timestamp.from(Instant.now()));
    }


    // ---------------------------------------------------------------- 问答记录

    public void insertQuestion(String tenantId, String id, String questionNo, String question,
                               String category, String intent, String status, String askedBy,
                               String askedByName, Timestamp askedAt) {
        jdbc.update("""
                        INSERT INTO ai_assistant_question (id, tenant_id, question_no,
                            question_text, category, intent, status, asked_by, asked_by_name,
                            asked_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, id, tenantId, questionNo, question, category, intent, status,
                askedBy, askedByName, askedAt, Timestamp.from(Instant.now()));
    }

    public void insertAnswer(String tenantId, String id, String questionId, String answer,
                             BigDecimal confidence, String sourcesJson, String calibersJson,
                             String queryJson) {
        jdbc.update("""
                        INSERT INTO ai_assistant_answer (id, tenant_id, question_id, answer_text,
                            confidence, sources_json, calibers_json, query_json, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, id, tenantId, questionId, answer, confidence, sourcesJson,
                calibersJson, queryJson, Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、questionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param questionId questionId 入参
     *
     * @return 相关数据
     */
    public Optional<AssistantAnswer> findAnswerByQuestion(String tenantId, String questionId) {
        return jdbc.query("""
                        SELECT q.*, a.answer_text, a.confidence, a.sources_json,
                               a.calibers_json, a.query_json
                        FROM ai_assistant_question q
                        JOIN ai_assistant_answer a
                          ON a.tenant_id = q.tenant_id AND a.question_id = q.id
                        WHERE q.tenant_id = ? AND q.id = ?
                        """,
                (rs, i) -> mapAnswer(rs), tenantId, questionId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、limit 入参、offset 入参。
     *
     * @param tenantId 租户标识
     *
     * @param limit limit 入参
     *
     * @param offset offset 入参
     *
     * @return 相关数据
     */
    public List<AssistantAnswer> findAnswers(String tenantId, int limit, int offset) {
        return jdbc.query("""
                        SELECT q.*, a.answer_text, a.confidence, a.sources_json,
                               a.calibers_json, a.query_json
                        FROM ai_assistant_question q
                        JOIN ai_assistant_answer a
                          ON a.tenant_id = q.tenant_id AND a.question_id = q.id
                        WHERE q.tenant_id = ?
                        ORDER BY q.asked_at DESC, q.question_no DESC LIMIT ? OFFSET ?
                        """,
                (rs, i) -> mapAnswer(rs), tenantId, limit, offset);
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countAnswers(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_assistant_question WHERE tenant_id = ?", Integer.class,
                tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 统计相关数据，入参依次为租户标识、prefix 入参。
     *
     * @param tenantId 租户标识
     *
     * @param prefix prefix 入参
     *
     * @return 相关数据
     */
    public int countQuestionsWithPrefix(String tenantId, String prefix) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM ai_assistant_question
                        WHERE tenant_id = ? AND question_no LIKE ?
                        """, Integer.class, tenantId, prefix + "%");
        return count == null ? 0 : count;
    }


    private AssistantAnswer mapAnswer(ResultSet rs) throws SQLException {
        return new AssistantAnswer(rs.getString("id"), rs.getString("question_no"),
                rs.getString("question_text"), rs.getString("category"),
                rs.getString("intent"), rs.getString("status"), rs.getString("answer_text"),
                rs.getBigDecimal("confidence"), readSources(rs.getString("sources_json")),
                readCalibers(rs.getString("calibers_json")),
                readMap(rs.getString("query_json")), rs.getString("asked_by"),
                rs.getString("asked_by_name"), AiSupport.iso(rs.getTimestamp("asked_at")));
    }

    private List<AnswerSource> readSources(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, SOURCE_LIST);
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private List<AnswerCaliber> readCalibers(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, CALIBER_LIST);
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    // ---------------------------------------------------------------- 通用

    /**
     * 处理JSON，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return JSON
     */
    public String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException ex) {
            return new LinkedHashMap<>();
        }
    }

    /**
     * 处理相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public JsonNode readTree(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            return objectMapper.createObjectNode();
        }
    }

    private Timestamp timestamp(String iso, Timestamp fallback) {
        if (iso == null || iso.isBlank()) {
            return fallback;
        }
        try {
            return Timestamp.from(Instant.parse(iso));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
