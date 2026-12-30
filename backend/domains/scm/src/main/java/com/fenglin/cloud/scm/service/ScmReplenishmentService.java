package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.AlertRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.DemandHistoryRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.ForecastLineRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.ForecastRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.PolicyRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.SafetyStockRow;
import com.fenglin.cloud.scm.dao.ScmReplenishmentRepository.SuggestionRow;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecast;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecastDetail;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandForecastPage;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.DemandHistory;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ForecastLine;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ForecastRunRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentPolicy;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentPolicyRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentRunRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentRunResult;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ReplenishmentSuggestion;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.SafetyStockPolicy;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.SafetyStockPolicyRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageAlert;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageScanRequest;
import com.fenglin.cloud.scm.dto.ScmReplenishmentDtos.ShortageScanResult;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * 需求计划与补货（SCM-05）：需求预测（移动平均 / 指数平滑，含准确率回算）、
 * 安全库存与服务水平、补货策略（最小最大 / 再订货点）、补货建议与调拨建议、
 * 缺料与齐套预警。面向分销与多仓补货，不涉及 MOM 的 MRP 生产排程。
 *
 * <p>算法口径：
 * 移动平均取目标期之前最近 N 期需求均值；指数平滑自首个历史期起迭代
 * {@code f = α·x + (1-α)·f}；准确率 {@code = max(0, 1 - |预测-实际| / 实际) × 100}。
 * 安全库存 {@code = z × 日需求标准差 × √提前期}，再订货点
 * {@code = 日均需求 × 提前期 + 安全库存}，z 值由服务水平查表得到。</p>
 *
 * <p>补货建议按账期与物料去重，同一账期同一物料同一仓库只投递一次
 * {@code fl.scm.replenishment.suggested.v1}；调拨建议额外带调出仓与富余量校验。</p>
 */
@Service
public class ScmReplenishmentService {

    private static final Set<String> FORECAST_METHODS = Set.of("MOVING_AVERAGE", "EXP_SMOOTHING");
    private static final Set<String> FORECAST_STATUSES = Set.of("DRAFT", "CONFIRMED", "ARCHIVED");
    private static final Set<String> POLICY_TYPES = Set.of("MIN_MAX", "REORDER_POINT");
    private static final Set<String> POLICY_STATUSES = Set.of("ACTIVE", "INACTIVE");
    private static final Set<String> SUGGESTION_TYPES = Set.of("REPLENISH", "TRANSFER");
    private static final Set<String> SUGGESTION_STATUSES =
            Set.of("OPEN", "ACCEPTED", "REJECTED", "EXECUTED", "CLOSED");
    private static final Set<String> ALERT_STATUSES = Set.of("OPEN", "CLOSED");
    private static final Set<String> ALERT_TYPES = Set.of("MATERIAL_SHORTAGE", "KITTING");
    private static final BigDecimal DAYS_PER_MONTH = new BigDecimal("30");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public ScmReplenishmentService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                   AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 需求历史

    /**
     * 处理相关数据，入参依次为materialId 入参、仓库标识、periodNo 入参。
     *
     * @param materialId materialId 入参
     *
     * @param warehouseId 仓库标识
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public List<DemandHistory> history(String materialId, String warehouseId, String periodNo) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, material_id, material_code, material_name, "
                + "unit, warehouse_id, warehouse_name, period_no, demand_qty, source_type, created_at, "
                + "updated_at FROM scm_demand_history WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        if (periodNo != null && !periodNo.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        sql.append(" ORDER BY period_no DESC, material_code");
        return jdbc.query(sql.toString(), ScmReplenishmentRepository.HISTORY_MAPPER, args.toArray())
                .stream().map(row -> new DemandHistory(row.id(), row.materialId(), row.materialCode(),
                        row.materialName(), row.unit(), row.warehouseId(), row.warehouseName(),
                        row.periodNo(), ScmSupport.qty(row.demandQty()), row.sourceType(),
                        ScmSupport.iso(row.updatedAt()))).toList();
    }

    // ---------------------------------------------------------------- 需求预测

    public DemandForecastPage forecasts(String periodNo, String status, String warehouseId,
                                        String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (warehouseId != null && !warehouseId.isBlank()) {
            where.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_demand_forecast" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<DemandForecast> items = jdbc.query("SELECT id, tenant_id, forecast_no, period_no, warehouse_id, "
                + "warehouse_name, scope, method, window_periods, smoothing_alpha, status, item_count, "
                + "total_forecast_qty, avg_accuracy, run_by, run_at, confirmed_by, confirmed_at, remark, created_at, "
                + "updated_at FROM scm_demand_forecast" + where
                        + " ORDER BY period_no DESC, forecast_no DESC LIMIT ? OFFSET ?",
                ScmReplenishmentRepository.FORECAST_MAPPER, pageArgs.toArray()).stream()
                .map(this::toForecast).toList();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String value : List.of("DRAFT", "CONFIRMED", "ARCHIVED")) {
            counts.put(value, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM scm_demand_forecast WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return new DemandForecastPage(items, total == null ? 0 : total, currentPage, pageSize,
                counts);
    }

    /**
     * 处理预测明细，入参依次为预测。
     *
     * @param forecastId 预测
     *
     * @return 预测明细
     */
    public DemandForecastDetail forecastDetail(String forecastId) {
        String tenantId = ScmSupport.requireTenant();
        ForecastRow row = requireForecast(tenantId, forecastId);
        return new DemandForecastDetail(toForecast(row), forecastLines(tenantId, forecastId));
    }

    /**
     * 生成需求预测：按目标期之前的最近 N 期需求历史计算移动平均或指数平滑。
     */
    @Transactional
    public DemandForecastDetail runForecast(ForecastRunRequest request) {
        String tenantId = ScmSupport.requireTenant();
        YearMonth period = parsePeriod(request.periodNo());
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "预测仓库");
        String warehouseName = warehouseName(tenantId, warehouseId);
        String method = ScmSupport.enumValue(request.method(), FORECAST_METHODS, "预测方法",
                "MOVING_AVERAGE");
        int window = ScmSupport.intValue(request.windowPeriods(), 3, "历史期数", 2, 12);
        BigDecimal alpha = ScmSupport.price(request.smoothingAlpha() == null
                ? new BigDecimal("0.3") : request.smoothingAlpha());
        if (alpha.signum() <= 0 || alpha.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest("指数平滑系数 α 取值范围为 0-1");
        }
        List<DemandHistoryRow> rows = jdbc.query("""
                        SELECT id, tenant_id, material_id, material_code, material_name, unit, warehouse_id,
                               warehouse_name, period_no, demand_qty, source_type, created_at,
                               updated_at FROM scm_demand_history
                        WHERE tenant_id = ? AND warehouse_id = ? AND period_no < ?
                        ORDER BY material_code, period_no
                        """, ScmReplenishmentRepository.HISTORY_MAPPER, tenantId, warehouseId,
                period.toString());
        Map<String, List<DemandHistoryRow>> grouped = new TreeMap<>();
        for (DemandHistoryRow row : rows) {
            grouped.computeIfAbsent(row.materialId(), key -> new ArrayList<>()).add(row);
        }
        if (grouped.isEmpty()) {
            throw ApiException.badRequest("该仓库无需求历史，无法生成预测：" + warehouseId);
        }
        String id = ScmSupport.id("fc");
        String forecastNo = nextNo(tenantId, "scm_demand_forecast", "forecast_no", "FC");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_demand_forecast (id, tenant_id, forecast_no, period_no, warehouse_id,
                    warehouse_name, scope, method, window_periods, smoothing_alpha, status,
                    item_count, total_forecast_qty, avg_accuracy, run_by, run_at, confirmed_by,
                    confirmed_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'WAREHOUSE', ?, ?, ?, 'DRAFT', 0, 0.0000, NULL, ?, ?, NULL,
                    NULL, ?, ?, ?)
                """, id, tenantId, forecastNo, period.toString(), warehouseId, warehouseName, method,
                window, alpha, ScmSupport.operatorName(), now,
                ScmSupport.trimToNull(request.remark()), now, now);
        int lineNo = 1;
        BigDecimal totalForecast = BigDecimal.ZERO;
        for (List<DemandHistoryRow> series : grouped.values()) {
            if (series.size() < 2) {
                continue;
            }
            List<DemandHistoryRow> used = series.size() <= window ? series
                    : series.subList(series.size() - window, series.size());
            BigDecimal forecast = "MOVING_AVERAGE".equals(method)
                    ? movingAverage(used) : expSmoothing(used, alpha);
            BigDecimal historyAvg = mean(used);
            DemandHistoryRow first = used.get(0);
            jdbc.update("""
                    INSERT INTO scm_demand_forecast_line (id, tenant_id, forecast_id, line_no,
                        material_id, material_code, material_name, unit, warehouse_id, history_avg,
                        forecast_qty, actual_qty, absolute_error, accuracy_rate, recalculated_at,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, NULL, ?)
                    """, ScmSupport.id("fcl"), tenantId, id, lineNo++, first.materialId(),
                    first.materialCode(), first.materialName(), first.unit(), warehouseId,
                    historyAvg, forecast, now);
            totalForecast = totalForecast.add(forecast);
        }
        if (lineNo == 1) {
            throw ApiException.badRequest("该仓库需求历史不足两期，无法生成预测");
        }
        jdbc.update("""
                UPDATE scm_demand_forecast SET item_count = ?, total_forecast_qty = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, lineNo - 1, ScmSupport.qty(totalForecast), now, tenantId, id);
        audit(tenantId, "SCM_REPLENISH_FORECAST_RUN", id,
                "生成需求预测 " + forecastNo + "，" + method + " 期数 " + window);
        return forecastDetail(id);
    }

    /**
     * 准确率回算：以目标期实际需求为基准回算各物料预测误差与准确率。
     */
    @Transactional
    public DemandForecastDetail recalculateAccuracy(String forecastId) {
        String tenantId = ScmSupport.requireTenant();
        ForecastRow forecast = requireForecast(tenantId, forecastId);
        Timestamp now = Timestamp.from(Instant.now());
        List<ForecastLineRow> lines = forecastLineRows(tenantId, forecastId);
        BigDecimal accuracySum = BigDecimal.ZERO;
        int counted = 0;
        for (ForecastLineRow line : lines) {
            BigDecimal actual = jdbc.query("""
                            SELECT demand_qty FROM scm_demand_history
                            WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?
                              AND period_no = ?
                            """, (rs, i) -> rs.getBigDecimal(1), tenantId, line.materialId(),
                    line.warehouseId(), forecast.periodNo()).stream().findFirst().orElse(null);
            if (actual == null) {
                continue;
            }
            BigDecimal error = line.forecastQty().subtract(actual).abs();
            BigDecimal accuracy = accuracy(line.forecastQty(), actual);
            jdbc.update("""
                    UPDATE scm_demand_forecast_line SET actual_qty = ?, absolute_error = ?,
                        accuracy_rate = ?, recalculated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, ScmSupport.qty(actual), ScmSupport.qty(error), accuracy, now, tenantId,
                    line.id());
            accuracySum = accuracySum.add(accuracy);
            counted++;
        }
        BigDecimal avgAccuracy = counted == 0 ? null
                : accuracySum.divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP);
        jdbc.update("""
                UPDATE scm_demand_forecast SET avg_accuracy = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, avgAccuracy, now, tenantId, forecastId);
        audit(tenantId, "SCM_REPLENISH_FORECAST_ACCURACY", forecastId,
                "预测准确率回算，" + counted + " 个物料，平均准确率 " + avgAccuracy);
        return new DemandForecastDetail(toForecast(requireForecast(tenantId, forecastId)),
                forecastLines(tenantId, forecastId));
    }

    /**
     * 确认预测，入参依次为预测。
     *
     * @param forecastId 预测
     *
     * @return 预测
     */
    @Transactional
    public DemandForecast confirmForecast(String forecastId) {
        String tenantId = ScmSupport.requireTenant();
        ForecastRow forecast = requireForecast(tenantId, forecastId);
        if ("CONFIRMED".equals(forecast.status())) {
            throw ScmSupport.conflict("需求预测已确认，不能重复确认");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_demand_forecast SET status = 'CONFIRMED', confirmed_by = ?,
                    confirmed_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, ScmSupport.operatorName(), now, now, tenantId, forecastId);
        audit(tenantId, "SCM_REPLENISH_FORECAST_CONFIRM", forecastId,
                "需求预测确认 " + forecast.forecastNo());
        return toForecast(requireForecast(tenantId, forecastId));
    }

    // ---------------------------------------------------------------- 安全库存与服务水平

    /**
     * 处理相关数据，入参依次为materialId 入参、仓库标识。
     *
     * @param materialId materialId 入参
     *
     * @param warehouseId 仓库标识
     *
     * @return 相关数据
     */
    public List<SafetyStockPolicy> safetyStocks(String materialId, String warehouseId) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, material_id, material_code, material_name, "
                + "unit, warehouse_id, warehouse_name, service_level, z_score, demand_std_dev, lead_time_days, "
                + "safety_stock, reorder_point, calc_basis, status, updated_by, created_at, "
                + "updated_at FROM scm_safety_stock_policy"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (materialId != null && !materialId.isBlank()) {
            sql.append(" AND material_id = ?");
            args.add(materialId.trim());
        }
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        sql.append(" ORDER BY material_code, warehouse_id");
        return jdbc.query(sql.toString(), ScmReplenishmentRepository.SAFETY_STOCK_MAPPER,
                args.toArray()).stream().map(this::toSafetyStock).toList();
    }

    /**
     * 按服务水平与提前期计算安全库存与再订货点，并落库。
     */
    @Transactional
    public SafetyStockPolicy upsertSafetyStock(SafetyStockPolicyRequest request) {
        String tenantId = ScmSupport.requireTenant();
        MaterialRef material = requireMaterial(tenantId, request.materialId());
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "仓库");
        BigDecimal serviceLevel = request.serviceLevel() == null
                ? new BigDecimal("0.9500") : ScmSupport.price(request.serviceLevel());
        if (serviceLevel.signum() <= 0 || serviceLevel.compareTo(BigDecimal.ONE) >= 0) {
            throw ApiException.badRequest("服务水平取值范围为 0-1（不含 1）");
        }
        BigDecimal leadDays = request.leadTimeDays() == null ? new BigDecimal("7")
                : ScmSupport.qty(request.leadTimeDays());
        if (leadDays.signum() <= 0) {
            throw ApiException.badRequest("提前期必须大于 0");
        }
        String status = ScmSupport.enumValue(request.status(), POLICY_STATUSES, "策略状态", "ACTIVE");
        Calculated calculated = calculate(tenantId, material.id(), warehouseId, serviceLevel,
                leadDays);
        Timestamp now = Timestamp.from(Instant.now());
        Optional<SafetyStockRow> existing = jdbc.query("""
                        SELECT id, tenant_id, material_id, material_code, material_name, unit, warehouse_id,
                               warehouse_name, service_level, z_score, demand_std_dev, lead_time_days, safety_stock,
                               reorder_point, calc_basis, status, updated_by, created_at,
                               updated_at FROM scm_safety_stock_policy
                        WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?
                        """, ScmReplenishmentRepository.SAFETY_STOCK_MAPPER, tenantId, material.id(),
                warehouseId).stream().findFirst();
        String id;
        if (existing.isPresent()) {
            id = existing.get().id();
            jdbc.update("""
                    UPDATE scm_safety_stock_policy SET service_level = ?, z_score = ?,
                        demand_std_dev = ?, lead_time_days = ?, safety_stock = ?, reorder_point = ?,
                        calc_basis = 'SERVICE_LEVEL', status = ?, updated_by = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, serviceLevel, calculated.zScore(), calculated.dailyStdDev(), leadDays,
                    calculated.safetyStock(), calculated.reorderPoint(), status,
                    ScmSupport.operatorName(), now, tenantId, id);
        } else {
            id = ScmSupport.id("ssp");
            jdbc.update("""
                    INSERT INTO scm_safety_stock_policy (id, tenant_id, material_id, material_code,
                        material_name, unit, warehouse_id, warehouse_name, service_level, z_score,
                        demand_std_dev, lead_time_days, safety_stock, reorder_point, calc_basis,
                        status, updated_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SERVICE_LEVEL', ?, ?, ?, ?)
                    """, id, tenantId, material.id(), material.code(), material.name(),
                    material.unit(), warehouseId, warehouseName(tenantId, warehouseId),
                    serviceLevel, calculated.zScore(), calculated.dailyStdDev(), leadDays,
                    calculated.safetyStock(), calculated.reorderPoint(), status,
                    ScmSupport.operatorName(), now, now);
        }
        audit(tenantId, "SCM_REPLENISH_SAFETY_STOCK", id,
                "安全库存计算 " + material.code() + "，服务水平 " + serviceLevel);
        return toSafetyStock(requireSafetyStock(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为策略。
     *
     * @param policyId 策略
     *
     * @return 相关数据
     */
    @Transactional
    public SafetyStockPolicy recalculateSafetyStock(String policyId) {
        String tenantId = ScmSupport.requireTenant();
        SafetyStockRow row = requireSafetyStock(tenantId, policyId);
        Calculated calculated = calculate(tenantId, row.materialId(), row.warehouseId(),
                row.serviceLevel(), row.leadTimeDays());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_safety_stock_policy SET z_score = ?, demand_std_dev = ?,
                    safety_stock = ?, reorder_point = ?, updated_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, calculated.zScore(), calculated.dailyStdDev(), calculated.safetyStock(),
                calculated.reorderPoint(), ScmSupport.operatorName(), now, tenantId, policyId);
        audit(tenantId, "SCM_REPLENISH_SAFETY_STOCK_CALCULATE", policyId,
                "安全库存重算 " + row.materialCode());
        return toSafetyStock(requireSafetyStock(tenantId, policyId));
    }

    // ---------------------------------------------------------------- 补货策略

    /**
     * 处理相关数据，入参依次为仓库标识、状态、类型。
     *
     * @param warehouseId 仓库标识
     *
     * @param status 状态
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    public List<ReplenishmentPolicy> policies(String warehouseId, String status, String type) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, policy_no, material_id, material_code, "
                + "material_name, unit, warehouse_id, warehouse_name, policy_type, min_qty, max_qty, reorder_point, "
                + "order_qty, lead_time_days, safety_stock, status, remark, created_at, "
                + "updated_at FROM scm_replenishment_policy"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND policy_type = ?");
            args.add(type.trim().toUpperCase());
        }
        sql.append(" ORDER BY material_code, warehouse_id");
        return jdbc.query(sql.toString(), ScmReplenishmentRepository.POLICY_MAPPER, args.toArray())
                .stream().map(this::toPolicy).toList();
    }

    /**
     * 创建策略，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 策略
     */
    @Transactional
    public ReplenishmentPolicy createPolicy(ReplenishmentPolicyRequest request) {
        String tenantId = ScmSupport.requireTenant();
        MaterialRef material = requireMaterial(tenantId, request.materialId());
        String warehouseId = ScmSupport.requireText(request.warehouseId(), "仓库");
        String type = ScmSupport.enumValue(request.policyType(), POLICY_TYPES, "补货策略类型",
                "MIN_MAX");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_replenishment_policy"
                        + " WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?",
                Integer.class, tenantId, material.id(), warehouseId);
        if (exists != null && exists > 0) {
            throw ScmSupport.conflict("该物料在该仓库已存在补货策略");
        }
        BigDecimal minQty = ScmSupport.qty(request.minQty());
        BigDecimal maxQty = ScmSupport.qty(request.maxQty());
        if ("MIN_MAX".equals(type) && maxQty.compareTo(minQty) < 0) {
            throw ApiException.badRequest("最大库存不能小于最小库存");
        }
        BigDecimal reorderPoint = request.reorderPoint() == null
                ? safetyStockOf(tenantId, material.id(), warehouseId) : ScmSupport.qty(
                request.reorderPoint());
        BigDecimal orderQty = ScmSupport.qty(request.orderQty());
        if ("REORDER_POINT".equals(type) && orderQty.signum() <= 0) {
            throw ApiException.badRequest("再订货点策略的固定订货量必须大于 0");
        }
        int leadTime = ScmSupport.intValue(request.leadTimeDays(), 7, "提前期天数", 1, 365);
        BigDecimal safety = request.safetyStock() == null
                ? safetyStockOf(tenantId, material.id(), warehouseId)
                : ScmSupport.qty(request.safetyStock());
        String status = ScmSupport.enumValue(request.status(), POLICY_STATUSES, "策略状态", "ACTIVE");
        String id = ScmSupport.id("rp");
        String policyNo = nextNo(tenantId, "scm_replenishment_policy", "policy_no", "RP");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_replenishment_policy (id, tenant_id, policy_no, material_id,
                    material_code, material_name, unit, warehouse_id, warehouse_name, policy_type,
                    min_qty, max_qty, reorder_point, order_qty, lead_time_days, safety_stock,
                    status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, policyNo, material.id(), material.code(), material.name(),
                material.unit(), warehouseId, warehouseName(tenantId, warehouseId), type, minQty,
                maxQty, reorderPoint, orderQty, leadTime, safety, status,
                ScmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "SCM_REPLENISH_POLICY_CREATE", id,
                "新增补货策略 " + policyNo + "，" + type);
        return toPolicy(requirePolicy(tenantId, id));
    }

    /**
     * 更新策略，入参依次为策略、请求体。
     *
     * @param policyId 策略
     *
     * @param request 请求体
     *
     * @return 策略
     */
    @Transactional
    public ReplenishmentPolicy updatePolicy(String policyId, ReplenishmentPolicyRequest request) {
        String tenantId = ScmSupport.requireTenant();
        PolicyRow existing = requirePolicy(tenantId, policyId);
        String type = ScmSupport.enumValue(request.policyType(), POLICY_TYPES, "补货策略类型",
                existing.policyType());
        BigDecimal minQty = request.minQty() == null ? existing.minQty()
                : ScmSupport.qty(request.minQty());
        BigDecimal maxQty = request.maxQty() == null ? existing.maxQty()
                : ScmSupport.qty(request.maxQty());
        if ("MIN_MAX".equals(type) && maxQty.compareTo(minQty) < 0) {
            throw ApiException.badRequest("最大库存不能小于最小库存");
        }
        BigDecimal reorderPoint = request.reorderPoint() == null ? existing.reorderPoint()
                : ScmSupport.qty(request.reorderPoint());
        BigDecimal orderQty = request.orderQty() == null ? existing.orderQty()
                : ScmSupport.qty(request.orderQty());
        int leadTime = request.leadTimeDays() == null ? existing.leadTimeDays()
                : ScmSupport.intValue(request.leadTimeDays(), existing.leadTimeDays(), "提前期天数",
                1, 365);
        BigDecimal safety = request.safetyStock() == null ? existing.safetyStock()
                : ScmSupport.qty(request.safetyStock());
        String status = ScmSupport.enumValue(request.status(), POLICY_STATUSES, "策略状态",
                existing.status());
        jdbc.update("""
                UPDATE scm_replenishment_policy SET policy_type = ?, min_qty = ?, max_qty = ?,
                    reorder_point = ?, order_qty = ?, lead_time_days = ?, safety_stock = ?,
                    status = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, type, minQty, maxQty, reorderPoint, orderQty, leadTime, safety, status,
                request.remark() == null ? existing.remark() : request.remark(),
                Timestamp.from(Instant.now()), tenantId, policyId);
        audit(tenantId, "SCM_REPLENISH_POLICY_UPDATE", policyId,
                "更新补货策略 " + existing.policyNo());
        return toPolicy(requirePolicy(tenantId, policyId));
    }

    // ---------------------------------------------------------------- 补货与调拨建议

    public List<ReplenishmentSuggestion> suggestions(String periodNo, String type, String status,
                                                     String warehouseId) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, suggestion_no, period_no, suggestion_type, "
                + "material_id, material_code, material_name, unit, warehouse_id, warehouse_name, "
                + "source_warehouse_id, source_warehouse_name, policy_id, policy_type, forecast_id, current_qty, "
                + "available_qty, safety_stock, reorder_point, suggested_qty, suggested_date, priority, status, "
                + "reason, event_id, created_at, updated_at FROM scm_replenishment_suggestion"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND suggestion_type = ?");
            args.add(type.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        sql.append(" ORDER BY priority, suggestion_no");
        return jdbc.query(sql.toString(), ScmReplenishmentRepository.SUGGESTION_MAPPER,
                args.toArray()).stream().map(this::toSuggestion).toList();
    }

    /**
     * 生成补货与调拨建议：按补货策略判定触发条件，缺口优先由其他仓库富余量调拨补足。
     * 同一账期同一物料同一仓库复用既有建议，不重复投递事件。
     */
    @Transactional
    public ReplenishmentRunResult runReplenishment(ReplenishmentRunRequest request) {
        String tenantId = ScmSupport.requireTenant();
        YearMonth period = parsePeriod(request == null ? null : request.periodNo());
        String periodNo = period.toString();
        String warehouseFilter = request == null ? null : ScmSupport.trimToNull(request.warehouseId());
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, policy_no, material_id, material_code, "
                + "material_name, unit, warehouse_id, warehouse_name, policy_type, min_qty, max_qty, reorder_point, "
                + "order_qty, lead_time_days, safety_stock, status, remark, created_at, "
                + "updated_at FROM scm_replenishment_policy"
                + " WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (warehouseFilter != null) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseFilter);
        }
        sql.append(" ORDER BY material_code");
        List<PolicyRow> policies = jdbc.query(sql.toString(),
                ScmReplenishmentRepository.POLICY_MAPPER, args.toArray());
        Counter counter = new Counter();
        for (PolicyRow policy : policies) {
            StockQty stock = stockOf(tenantId, policy.warehouseId(), policy.materialId());
            Optional<ForecastRef> forecast = confirmedForecast(tenantId, periodNo,
                    policy.warehouseId(), policy.materialId());
            BigDecimal suggested = suggestedQty(policy, stock.available());
            if (suggested.signum() <= 0) {
                counter.skipped++;
                continue;
            }
            BigDecimal trigger = "MIN_MAX".equals(policy.policyType())
                    ? policy.minQty() : policy.reorderPoint();
            String priority = priority(stock.available(), policy.safetyStock(), trigger);
            LocalDate suggestedDate = LocalDate.now().plusDays(policy.leadTimeDays());
            String reason = "MIN_MAX".equals(policy.policyType())
                    ? "最小最大策略：可用量 " + stock.available() + " 低于最小库存 "
                    + policy.minQty() + "，建议补至最大库存 " + policy.maxQty()
                    : "再订货点策略：可用量 " + stock.available() + " 触及再订货点 "
                    + policy.reorderPoint() + "，按固定批量 " + policy.orderQty() + " 补货";
            upsertSuggestion(tenantId, period, "REPLENISH", policy, null, null, forecast,
                    stock, suggested, suggestedDate, priority, reason, counter);
            upsertTransferSuggestion(tenantId, period, policy, forecast, stock, suggested,
                    suggestedDate, priority, counter);
        }
        List<ReplenishmentSuggestion> items = suggestions(periodNo, null, null, warehouseFilter);
        audit(tenantId, "SCM_REPLENISH_RUN", periodNo,
                "补货建议生成：新建 " + counter.created + "，更新 " + counter.updated + "，事件 "
                        + counter.events);
        return new ReplenishmentRunResult(periodNo, items.size(), counter.created, counter.updated,
                counter.skipped, counter.events, items);
    }

    /**
     * 处理相关数据，入参依次为suggestionId 入参。
     *
     * @param suggestionId suggestionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ReplenishmentSuggestion acceptSuggestion(String suggestionId) {
        return changeSuggestionStatus(suggestionId, Set.of("OPEN"), "ACCEPTED");
    }

    /**
     * 驳回相关数据，入参依次为suggestionId 入参。
     *
     * @param suggestionId suggestionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ReplenishmentSuggestion rejectSuggestion(String suggestionId) {
        return changeSuggestionStatus(suggestionId, Set.of("OPEN", "ACCEPTED"), "REJECTED");
    }

    /**
     * 执行相关数据，入参依次为suggestionId 入参。
     *
     * @param suggestionId suggestionId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ReplenishmentSuggestion executeSuggestion(String suggestionId) {
        return changeSuggestionStatus(suggestionId, Set.of("ACCEPTED"), "EXECUTED");
    }

    private ReplenishmentSuggestion changeSuggestionStatus(String suggestionId,
                                                           Set<String> allowed, String target) {
        String tenantId = ScmSupport.requireTenant();
        SuggestionRow row = requireSuggestion(tenantId, suggestionId);
        if (!allowed.contains(row.status())) {
            throw ScmSupport.conflict("建议当前状态为 " + row.status() + "，不能变更为 " + target);
        }
        jdbc.update("""
                UPDATE scm_replenishment_suggestion SET status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, target, Timestamp.from(Instant.now()), tenantId, suggestionId);
        audit(tenantId, "SCM_REPLENISH_SUGGESTION_" + target, suggestionId,
                "补货建议 " + row.suggestionNo() + " 变更为 " + target);
        return toSuggestion(requireSuggestion(tenantId, suggestionId));
    }

    // ---------------------------------------------------------------- 缺料与齐套预警

    /**
     * 处理相关数据，入参依次为状态、类型、仓库标识。
     *
     * @param status 状态
     *
     * @param type 类型
     *
     * @param warehouseId 仓库标识
     *
     * @return 相关数据
     */
    public List<ShortageAlert> shortageAlerts(String status, String type, String warehouseId) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, alert_no, alert_type, material_id, "
                + "material_code, material_name, unit, warehouse_id, warehouse_name, source_type, source_ref, "
                + "required_qty, available_qty, shortage_qty, required_date, kitting_rate, status, event_id, "
                + "detected_at, closed_at, created_at, updated_at FROM scm_shortage_alert"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND alert_type = ?");
            args.add(type.trim().toUpperCase());
        }
        if (warehouseId != null && !warehouseId.isBlank()) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseId.trim());
        }
        sql.append(" ORDER BY shortage_qty DESC, alert_no");
        return jdbc.query(sql.toString(), ScmReplenishmentRepository.ALERT_MAPPER, args.toArray())
                .stream().map(this::toAlert).toList();
    }

    /**
     * 缺料与齐套扫描：按补货策略口径计算需求量、缺口与齐套率；
     * 有已确认预测时按预测+安全库存判定齐套，否则按最小库存/安全库存水位判定缺料。
     */
    @Transactional
    public ShortageScanResult scanShortage(ShortageScanRequest request) {
        String tenantId = ScmSupport.requireTenant();
        YearMonth period = parsePeriod(request == null ? null : request.periodNo());
        String periodNo = period.toString();
        String warehouseFilter = request == null ? null : ScmSupport.trimToNull(request.warehouseId());
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, policy_no, material_id, material_code, "
                + "material_name, unit, warehouse_id, warehouse_name, policy_type, min_qty, max_qty, reorder_point, "
                + "order_qty, lead_time_days, safety_stock, status, remark, created_at, "
                + "updated_at FROM scm_replenishment_policy"
                + " WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (warehouseFilter != null) {
            sql.append(" AND warehouse_id = ?");
            args.add(warehouseFilter);
        }
        List<PolicyRow> policies = jdbc.query(sql.toString(),
                ScmReplenishmentRepository.POLICY_MAPPER, args.toArray());
        Counter counter = new Counter();
        for (PolicyRow policy : policies) {
            StockQty stock = stockOf(tenantId, policy.warehouseId(), policy.materialId());
            Optional<ForecastRef> forecast = confirmedForecast(tenantId, periodNo,
                    policy.warehouseId(), policy.materialId());
            BigDecimal required = forecast.map(ref -> ref.quantity().add(policy.safetyStock()))
                    .orElse(policy.minQty().max(policy.safetyStock()));
            BigDecimal shortage = required.subtract(stock.available());
            String alertType = forecast.isPresent() ? "KITTING" : "MATERIAL_SHORTAGE";
            String sourceType = forecast.isPresent() ? "FORECAST" : "STOCK";
            String sourceRef = forecast.map(ForecastRef::forecastId).orElse(periodNo);
            Optional<AlertRow> existing = jdbc.query("""
                            SELECT id, tenant_id, alert_no, alert_type, material_id, material_code, material_name,
                                   unit, warehouse_id, warehouse_name, source_type, source_ref, required_qty,
                                   available_qty, shortage_qty, required_date, kitting_rate, status, event_id,
                                   detected_at, closed_at, created_at, updated_at FROM scm_shortage_alert
                            WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?
                              AND alert_type = ? AND status = 'OPEN'
                            """, ScmReplenishmentRepository.ALERT_MAPPER, tenantId,
                    policy.materialId(), policy.warehouseId(), alertType).stream().findFirst();
            Timestamp now = Timestamp.from(Instant.now());
            if (shortage.signum() <= 0) {
                if (existing.isPresent()) {
                    jdbc.update("""
                            UPDATE scm_shortage_alert SET status = 'CLOSED', closed_at = ?,
                                updated_at = ? WHERE tenant_id = ? AND id = ?
                            """, now, now, tenantId, existing.get().id());
                    counter.resolved++;
                }
                continue;
            }
            BigDecimal kittingRate = required.signum() <= 0 ? ScmSupport.amount(HUNDRED)
                    : ScmSupport.amount(stock.available().multiply(HUNDRED)
                    .divide(required, 4, RoundingMode.HALF_UP).min(HUNDRED));
            if (existing.isPresent()) {
                jdbc.update("""
                        UPDATE scm_shortage_alert SET required_qty = ?, available_qty = ?,
                            shortage_qty = ?, kitting_rate = ?, source_type = ?, source_ref = ?,
                            detected_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, ScmSupport.qty(required), ScmSupport.qty(stock.available()),
                        ScmSupport.qty(shortage), kittingRate, sourceType, sourceRef, now, now,
                        tenantId, existing.get().id());
                counter.updated++;
            } else {
                jdbc.update("""
                        INSERT INTO scm_shortage_alert (id, tenant_id, alert_no, alert_type,
                            material_id, material_code, material_name, unit, warehouse_id,
                            warehouse_name, source_type, source_ref, required_qty, available_qty,
                            shortage_qty, required_date, kitting_rate, status, event_id,
                            detected_at, closed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', NULL,
                            ?, NULL, ?, ?)
                        """, ScmSupport.id("sha"), tenantId,
                        nextNo(tenantId, "scm_shortage_alert", "alert_no", "SA"), alertType,
                        policy.materialId(), policy.materialCode(), policy.materialName(),
                        policy.unit(), policy.warehouseId(), policy.warehouseName(), sourceType,
                        sourceRef, ScmSupport.qty(required), ScmSupport.qty(stock.available()),
                        ScmSupport.qty(shortage), Date.valueOf(period.atEndOfMonth()),
                        kittingRate, now, now, now);
                counter.created++;
            }
        }
        List<ShortageAlert> items = shortageAlerts("OPEN", null, warehouseFilter);
        audit(tenantId, "SCM_REPLENISH_SHORTAGE_SCAN", periodNo,
                "缺料与齐套扫描：新建 " + counter.created + "，更新 " + counter.updated + "，解除 "
                        + counter.resolved);
        return new ShortageScanResult(periodNo, items.size(), counter.created, counter.updated,
                counter.resolved, items);
    }

    /**
     * 关闭相关数据，入参依次为alertId 入参。
     *
     * @param alertId alertId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ShortageAlert closeShortageAlert(String alertId) {
        String tenantId = ScmSupport.requireTenant();
        AlertRow row = requireAlert(tenantId, alertId);
        if ("CLOSED".equals(row.status())) {
            throw ScmSupport.conflict("预警已关闭，不能重复关闭");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_shortage_alert SET status = 'CLOSED', closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, alertId);
        audit(tenantId, "SCM_REPLENISH_SHORTAGE_CLOSE", alertId,
                "关闭缺料预警 " + row.alertNo());
        return toAlert(requireAlert(tenantId, alertId));
    }

    // ---------------------------------------------------------------- 内部计算

    private BigDecimal suggestedQty(PolicyRow policy, BigDecimal available) {
        if ("MIN_MAX".equals(policy.policyType())) {
            if (available.compareTo(policy.minQty()) >= 0) {
                return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            }
            return ScmSupport.qty(policy.maxQty().subtract(available).max(BigDecimal.ZERO));
        }
        if (available.compareTo(policy.reorderPoint()) > 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        BigDecimal orderQty = policy.orderQty().signum() > 0 ? policy.orderQty()
                : policy.maxQty().subtract(available);
        return ScmSupport.qty(orderQty.max(BigDecimal.ZERO));
    }

    private String priority(BigDecimal available, BigDecimal safetyStock, BigDecimal trigger) {
        if (available.compareTo(safetyStock) < 0) {
            return "HIGH";
        }
        if (available.compareTo(trigger) < 0) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private void upsertTransferSuggestion(String tenantId, YearMonth period, PolicyRow policy,
                                          Optional<ForecastRef> forecast, StockQty targetStock,
                                          BigDecimal suggested, LocalDate suggestedDate,
                                          String priority, Counter counter) {
        List<TransferSource> sources = new ArrayList<>();
        jdbc.query("""
                SELECT warehouse_id, SUM(quantity) AS quantity, SUM(reserved_quantity) AS reserved
                FROM scm_stock
                WHERE tenant_id = ? AND material_id = ? AND warehouse_id <> ?
                GROUP BY warehouse_id ORDER BY warehouse_id
                """, rs -> {
                    String warehouseId = rs.getString("warehouse_id");
                    BigDecimal quantity = rs.getBigDecimal("quantity");
                    BigDecimal reserved = rs.getBigDecimal("reserved");
                    BigDecimal safety = safetyStockOf(tenantId, policy.materialId(), warehouseId);
                    BigDecimal surplus = quantity.subtract(reserved == null ? BigDecimal.ZERO
                            : reserved).subtract(safety);
                    if (surplus.signum() > 0) {
                        sources.add(new TransferSource(warehouseId, quantity, surplus, safety));
                    }
                }, tenantId, policy.materialId(), policy.warehouseId());
        if (sources.isEmpty()) {
            counter.skipped++;
            return;
        }
        sources.sort((left, right) -> right.surplus().compareTo(left.surplus()));
        TransferSource source = sources.get(0);
        BigDecimal transferQty = ScmSupport.qty(suggested.min(source.surplus()));
        if (transferQty.signum() <= 0) {
            counter.skipped++;
            return;
        }
        String reason = "调拨建议：" + policy.warehouseName() + "缺口由"
                + warehouseName(tenantId, source.warehouseId()) + "富余量补足（可用 "
                + ScmSupport.qty(source.quantity()) + "，安全库存 " + source.safety() + "）";
        upsertSuggestion(tenantId, period, "TRANSFER", policy, source.warehouseId(),
                warehouseName(tenantId, source.warehouseId()), forecast, targetStock, transferQty,
                suggestedDate, priority, reason, counter);
    }

    private void upsertSuggestion(String tenantId, YearMonth period, String type, PolicyRow policy,
                                  String sourceWarehouseId, String sourceWarehouseName,
                                  Optional<ForecastRef> forecast, StockQty stock,
                                  BigDecimal suggestedQty, LocalDate suggestedDate, String priority,
                                  String reason, Counter counter) {
        String periodNo = period.toString();
        Optional<SuggestionRow> existing = jdbc.query("""
                        SELECT id, tenant_id, suggestion_no, period_no, suggestion_type, material_id, material_code,
                               material_name, unit, warehouse_id, warehouse_name, source_warehouse_id,
                               source_warehouse_name, policy_id, policy_type, forecast_id, current_qty,
                               available_qty, safety_stock, reorder_point, suggested_qty, suggested_date, priority,
                               status, reason, event_id, created_at, updated_at FROM scm_replenishment_suggestion
                        WHERE tenant_id = ? AND period_no = ? AND suggestion_type = ?
                          AND material_id = ? AND warehouse_id = ?
                        """, ScmReplenishmentRepository.SUGGESTION_MAPPER, tenantId, periodNo, type,
                policy.materialId(), policy.warehouseId()).stream().findFirst();
        Timestamp now = Timestamp.from(Instant.now());
        if (existing.isPresent()) {
            SuggestionRow row = existing.get();
            if (!"OPEN".equals(row.status())) {
                counter.skipped++;
                return;
            }
            jdbc.update("""
                    UPDATE scm_replenishment_suggestion SET current_qty = ?, available_qty = ?,
                        safety_stock = ?, reorder_point = ?, suggested_qty = ?, suggested_date = ?,
                        priority = ?, reason = ?, forecast_id = ?, source_warehouse_id = ?,
                        source_warehouse_name = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, ScmSupport.qty(stock.quantity()), ScmSupport.qty(stock.available()),
                    ScmSupport.qty(policy.safetyStock()), ScmSupport.qty(policy.reorderPoint()),
                    ScmSupport.qty(suggestedQty), Date.valueOf(suggestedDate), priority,
                    reason, forecast.map(ForecastRef::forecastId).orElse(null), sourceWarehouseId,
                    sourceWarehouseName, now, tenantId, row.id());
            counter.updated++;
            return;
        }
        String id = ScmSupport.id("sug");
        String suggestionNo = nextNo(tenantId, "scm_replenishment_suggestion", "suggestion_no",
                "SG");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("suggestionId", id);
        payload.put("suggestionNo", suggestionNo);
        payload.put("tenantId", tenantId);
        payload.put("periodNo", periodNo);
        payload.put("suggestionType", type);
        payload.put("materialId", policy.materialId());
        payload.put("materialCode", policy.materialCode());
        payload.put("materialName", policy.materialName());
        payload.put("unit", policy.unit());
        payload.put("warehouseId", policy.warehouseId());
        payload.put("warehouseName", policy.warehouseName());
        payload.put("sourceWarehouseId", sourceWarehouseId);
        payload.put("sourceWarehouseName", sourceWarehouseName);
        payload.put("policyId", policy.id());
        payload.put("policyType", policy.policyType());
        payload.put("forecastId", forecast.map(ForecastRef::forecastId).orElse(null));
        payload.put("currentQty", ScmSupport.qty(stock.quantity()));
        payload.put("availableQty", ScmSupport.qty(stock.available()));
        payload.put("safetyStock", ScmSupport.qty(policy.safetyStock()));
        payload.put("reorderPoint", ScmSupport.qty(policy.reorderPoint()));
        payload.put("suggestedQty", ScmSupport.qty(suggestedQty));
        payload.put("suggestedDate", ScmSupport.dateText(suggestedDate));
        payload.put("priority", priority);
        payload.put("reason", reason);
        payload.put("createdAt", ScmSupport.iso(now));
        String eventId = eventPublisher.publish(ScmTopics.REPLENISHMENT_SUGGESTED,
                ScmTopics.REPLENISHMENT_SUGGESTED, payload);
        jdbc.update("""
                INSERT INTO scm_replenishment_suggestion (id, tenant_id, suggestion_no, period_no,
                    suggestion_type, material_id, material_code, material_name, unit, warehouse_id,
                    warehouse_name, source_warehouse_id, source_warehouse_name, policy_id,
                    policy_type, forecast_id, current_qty, available_qty, safety_stock,
                    reorder_point, suggested_qty, suggested_date, priority, status, reason, event_id,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN',
                    ?, ?, ?, ?)
                """, id, tenantId, suggestionNo, periodNo, type, policy.materialId(),
                policy.materialCode(), policy.materialName(), policy.unit(), policy.warehouseId(),
                policy.warehouseName(), sourceWarehouseId, sourceWarehouseName, policy.id(),
                policy.policyType(), forecast.map(ForecastRef::forecastId).orElse(null),
                ScmSupport.qty(stock.quantity()), ScmSupport.qty(stock.available()),
                ScmSupport.qty(policy.safetyStock()), ScmSupport.qty(policy.reorderPoint()),
                ScmSupport.qty(suggestedQty), Date.valueOf(suggestedDate), priority,
                reason, eventId, now, now);
        counter.created++;
        counter.events++;
    }

    private Calculated calculate(String tenantId, String materialId, String warehouseId,
                                 BigDecimal serviceLevel, BigDecimal leadTimeDays) {
        List<BigDecimal> series = jdbc.query("""
                        SELECT demand_qty FROM scm_demand_history
                        WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?
                        ORDER BY period_no
                        """, (rs, i) -> rs.getBigDecimal(1), tenantId, materialId, warehouseId);
        BigDecimal zScore = zScore(serviceLevel);
        BigDecimal dailyStdDev = BigDecimal.ZERO;
        BigDecimal dailyMean = BigDecimal.ZERO;
        if (series.size() >= 2) {
            BigDecimal mean = meanOfValues(series);
            BigDecimal variance = BigDecimal.ZERO;
            for (BigDecimal value : series) {
                BigDecimal diff = value.subtract(mean);
                variance = variance.add(diff.multiply(diff));
            }
            BigDecimal monthlyStdDev = variance.divide(BigDecimal.valueOf(series.size() - 1), 6,
                    RoundingMode.HALF_UP).sqrt(new MathContext(10));
            dailyStdDev = monthlyStdDev.divide(new BigDecimal("5.4772"), 6,
                    RoundingMode.HALF_UP);
            dailyMean = mean.divide(DAYS_PER_MONTH, 6, RoundingMode.HALF_UP);
        }
        BigDecimal leadFactor = leadTimeDays.sqrt(new MathContext(10));
        BigDecimal safetyStock = zScore.multiply(dailyStdDev).multiply(leadFactor);
        BigDecimal reorderPoint = dailyMean.multiply(leadTimeDays).add(safetyStock);
        return new Calculated(zScore, ScmSupport.price(dailyStdDev), ScmSupport.qty(safetyStock),
                ScmSupport.qty(reorderPoint));
    }

    /**
     * 服务水平 → 正态分布 z 值查表（常用分位，未命中按 95% 处理）。
     */
    static BigDecimal zScore(BigDecimal serviceLevel) {
        double level = serviceLevel.doubleValue();
        if (level >= 0.99) {
            return new BigDecimal("2.3300");
        }
        if (level >= 0.98) {
            return new BigDecimal("2.0500");
        }
        if (level >= 0.95) {
            return new BigDecimal("1.6500");
        }
        if (level >= 0.90) {
            return new BigDecimal("1.2800");
        }
        if (level >= 0.85) {
            return new BigDecimal("1.0400");
        }
        return new BigDecimal("1.6500");
    }

    private static BigDecimal movingAverage(List<DemandHistoryRow> series) {
        return meanOfValues(series.stream().map(DemandHistoryRow::demandQty).toList());
    }

    private static BigDecimal expSmoothing(List<DemandHistoryRow> series, BigDecimal alpha) {
        BigDecimal forecast = series.get(0).demandQty();
        for (int index = 1; index < series.size(); index++) {
            forecast = alpha.multiply(series.get(index).demandQty())
                    .add(BigDecimal.ONE.subtract(alpha).multiply(forecast));
        }
        return ScmSupport.qty(forecast);
    }

    private static BigDecimal mean(List<DemandHistoryRow> series) {
        return meanOfValues(series.stream().map(DemandHistoryRow::demandQty).toList());
    }

    private static BigDecimal meanOfValues(List<BigDecimal> values) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            sum = sum.add(value);
        }
        return sum.divide(BigDecimal.valueOf(values.size()), 4, RoundingMode.HALF_UP);
    }

    /**
     * 准确率 = max(0, 1 − |预测 − 实际| ÷ 实际) × 100。
     */
    private static BigDecimal accuracy(BigDecimal forecast, BigDecimal actual) {
        if (actual.signum() == 0) {
            return forecast.signum() == 0 ? new BigDecimal("100.00") : BigDecimal.ZERO.setScale(2,
                    RoundingMode.HALF_UP);
        }
        BigDecimal ratio = forecast.subtract(actual).abs()
                .divide(actual, 6, RoundingMode.HALF_UP);
        BigDecimal value = BigDecimal.ONE.subtract(ratio).max(BigDecimal.ZERO)
                .multiply(HUNDRED);
        return ScmSupport.amount(value);
    }

    private StockQty stockOf(String tenantId, String warehouseId, String materialId) {
        return jdbc.query("""
                SELECT COALESCE(SUM(quantity), 0) AS quantity,
                       COALESCE(SUM(reserved_quantity), 0) AS reserved
                FROM scm_stock WHERE tenant_id = ? AND warehouse_id = ? AND material_id = ?
                """, rs -> {
                    if (!rs.next()) {
                        return new StockQty(BigDecimal.ZERO, BigDecimal.ZERO);
                    }
                    BigDecimal quantity = rs.getBigDecimal("quantity");
                    BigDecimal reserved = rs.getBigDecimal("reserved");
                    return new StockQty(quantity, quantity.subtract(reserved));
                }, tenantId, warehouseId, materialId);
    }

    private Optional<ForecastRef> confirmedForecast(String tenantId, String periodNo,
                                                    String warehouseId, String materialId) {
        return jdbc.query("""
                        SELECT line.forecast_id, line.forecast_qty
                        FROM scm_demand_forecast_line line
                        JOIN scm_demand_forecast forecast
                          ON forecast.tenant_id = line.tenant_id AND forecast.id = line.forecast_id
                        WHERE line.tenant_id = ? AND line.warehouse_id = ? AND line.material_id = ?
                          AND forecast.period_no = ? AND forecast.status = 'CONFIRMED'
                        ORDER BY forecast.confirmed_at DESC, forecast.forecast_no DESC LIMIT 1
                        """, (rs, i) -> new ForecastRef(rs.getString("forecast_id"),
                        rs.getBigDecimal("forecast_qty")), tenantId, warehouseId, materialId,
                periodNo).stream().findFirst();
    }

    private BigDecimal safetyStockOf(String tenantId, String materialId, String warehouseId) {
        BigDecimal fromPolicy = jdbc.query("""
                        SELECT safety_stock FROM scm_safety_stock_policy
                        WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?
                        """, (rs, i) -> rs.getBigDecimal(1), tenantId, materialId, warehouseId)
                .stream().findFirst().orElse(null);
        if (fromPolicy != null) {
            return ScmSupport.qty(fromPolicy);
        }
        BigDecimal materialSafety = jdbc.query("""
                        SELECT safety_stock FROM scm_material WHERE tenant_id = ? AND id = ?
                        """, (rs, i) -> rs.getBigDecimal(1), tenantId, materialId).stream()
                .findFirst().orElse(null);
        return ScmSupport.qty(materialSafety);
    }

    private MaterialRef requireMaterial(String tenantId, String materialId) {
        String resolved = ScmSupport.requireText(materialId, "物料");
        return jdbc.query("SELECT id, sku, name, unit, safety_stock FROM scm_material"
                                + " WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> new MaterialRef(rs.getString("id"), rs.getString("sku"),
                                rs.getString("name"), rs.getString("unit"),
                                ScmSupport.qty(rs.getBigDecimal("safety_stock"))), tenantId, resolved)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("物料不存在：" + materialId));
    }

    private ForecastRow requireForecast(String tenantId, String forecastId) {
        String resolved = ScmSupport.requireText(forecastId, "需求预测");
        return jdbc.query("SELECT id, tenant_id, forecast_no, period_no, warehouse_id, warehouse_name, scope, "
                + "method, window_periods, smoothing_alpha, status, item_count, total_forecast_qty, avg_accuracy, "
                + "run_by, run_at, confirmed_by, confirmed_at, remark, created_at, "
                + "updated_at FROM scm_demand_forecast WHERE tenant_id = ? AND id = ?",
                        ScmReplenishmentRepository.FORECAST_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("需求预测不存在：" + forecastId));
    }

    private SafetyStockRow requireSafetyStock(String tenantId, String policyId) {
        String resolved = ScmSupport.requireText(policyId, "安全库存策略");
        return jdbc.query("SELECT id, tenant_id, material_id, material_code, material_name, unit, warehouse_id, "
                + "warehouse_name, service_level, z_score, demand_std_dev, lead_time_days, safety_stock, "
                + "reorder_point, calc_basis, status, updated_by, created_at, "
                + "updated_at FROM scm_safety_stock_policy WHERE tenant_id = ? AND id = ?",
                        ScmReplenishmentRepository.SAFETY_STOCK_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("安全库存策略不存在：" + policyId));
    }

    private PolicyRow requirePolicy(String tenantId, String policyId) {
        String resolved = ScmSupport.requireText(policyId, "补货策略");
        return jdbc.query("SELECT id, tenant_id, policy_no, material_id, material_code, material_name, unit, "
                + "warehouse_id, warehouse_name, policy_type, min_qty, max_qty, reorder_point, order_qty, "
                + "lead_time_days, safety_stock, status, remark, created_at, "
                + "updated_at FROM scm_replenishment_policy WHERE tenant_id = ? AND id = ?",
                        ScmReplenishmentRepository.POLICY_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("补货策略不存在：" + policyId));
    }

    private SuggestionRow requireSuggestion(String tenantId, String suggestionId) {
        String resolved = ScmSupport.requireText(suggestionId, "补货建议");
        return jdbc.query("SELECT id, tenant_id, suggestion_no, period_no, suggestion_type, material_id, "
                + "material_code, material_name, unit, warehouse_id, warehouse_name, source_warehouse_id, "
                + "source_warehouse_name, policy_id, policy_type, forecast_id, current_qty, available_qty, "
                + "safety_stock, reorder_point, suggested_qty, suggested_date, priority, status, reason, event_id, "
                + "created_at, updated_at FROM scm_replenishment_suggestion"
                                + " WHERE tenant_id = ? AND id = ?",
                        ScmReplenishmentRepository.SUGGESTION_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("补货建议不存在：" + suggestionId));
    }

    private AlertRow requireAlert(String tenantId, String alertId) {
        String resolved = ScmSupport.requireText(alertId, "缺料预警");
        return jdbc.query("SELECT id, tenant_id, alert_no, alert_type, material_id, material_code, material_name, "
                + "unit, warehouse_id, warehouse_name, source_type, source_ref, required_qty, available_qty, "
                + "shortage_qty, required_date, kitting_rate, status, event_id, detected_at, closed_at, created_at, "
                + "updated_at FROM scm_shortage_alert WHERE tenant_id = ? AND id = ?",
                        ScmReplenishmentRepository.ALERT_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("缺料预警不存在：" + alertId));
    }

    private List<ForecastLineRow> forecastLineRows(String tenantId, String forecastId) {
        return jdbc.query("SELECT id, tenant_id, forecast_id, line_no, material_id, material_code, material_name, "
                + "unit, warehouse_id, history_avg, forecast_qty, actual_qty, absolute_error, accuracy_rate, "
                + "recalculated_at, created_at FROM scm_demand_forecast_line WHERE tenant_id = ?"
                        + " AND forecast_id = ? ORDER BY line_no",
                ScmReplenishmentRepository.FORECAST_LINE_MAPPER, tenantId, forecastId);
    }

    private List<ForecastLine> forecastLines(String tenantId, String forecastId) {
        return forecastLineRows(tenantId, forecastId).stream()
                .map(row -> new ForecastLine(row.id(), row.lineNo(), row.materialId(),
                        row.materialCode(), row.materialName(), row.unit(), row.warehouseId(),
                        ScmSupport.qty(row.historyAvg()), ScmSupport.qty(row.forecastQty()),
                        row.actualQty() == null ? null : ScmSupport.qty(row.actualQty()),
                        row.absoluteError() == null ? null : ScmSupport.qty(row.absoluteError()),
                        row.accuracyRate() == null ? null : ScmSupport.amount(row.accuracyRate()),
                        biasRate(row.forecastQty(), row.actualQty()),
                        ScmSupport.iso(row.recalculatedAt()))).toList();
    }

    private static BigDecimal biasRate(BigDecimal forecast, BigDecimal actual) {
        if (actual == null || actual.signum() == 0) {
            return null;
        }
        return ScmSupport.amount(forecast.subtract(actual)
                .divide(actual, 6, RoundingMode.HALF_UP).multiply(HUNDRED));
    }

    private String warehouseName(String tenantId, String warehouseId) {
        return jdbc.query("SELECT name FROM scm_warehouse WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, warehouseId).stream().findFirst()
                .orElse(warehouseId);
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String period = YearMonth.now().toString().replace("-", "");
        String candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private static YearMonth parsePeriod(String value) {
        String text = ScmSupport.trimToNull(value);
        if (text == null) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(text);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("账期必须为 yyyy-MM 格式：" + value);
        }
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "scm_replenishment",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    // ---------------------------------------------------------------- DTO 转换与标签

    private DemandForecast toForecast(ForecastRow row) {
        return new DemandForecast(row.id(), row.forecastNo(), row.periodNo(), row.warehouseId(),
                row.warehouseName(), row.scope(), row.method(), methodLabel(row.method()),
                row.windowPeriods(), ScmSupport.price(row.smoothingAlpha()), row.status(),
                forecastStatusLabel(row.status()), row.itemCount(),
                ScmSupport.qty(row.totalForecastQty()),
                row.avgAccuracy() == null ? null : ScmSupport.amount(row.avgAccuracy()),
                row.runBy(), ScmSupport.iso(row.runAt()), row.confirmedBy(),
                ScmSupport.iso(row.confirmedAt()), row.remark(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private SafetyStockPolicy toSafetyStock(SafetyStockRow row) {
        return new SafetyStockPolicy(row.id(), row.materialId(), row.materialCode(),
                row.materialName(), row.unit(), row.warehouseId(), row.warehouseName(),
                ScmSupport.price(row.serviceLevel()),
                ScmSupport.amount(row.serviceLevel().multiply(HUNDRED)), row.zScore(),
                row.demandStdDev(), ScmSupport.qty(row.leadTimeDays()),
                ScmSupport.qty(row.safetyStock()), ScmSupport.qty(row.reorderPoint()),
                row.calcBasis(), row.status(), row.updatedBy(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private ReplenishmentPolicy toPolicy(PolicyRow row) {
        return new ReplenishmentPolicy(row.id(), row.policyNo(), row.materialId(),
                row.materialCode(), row.materialName(), row.unit(), row.warehouseId(),
                row.warehouseName(), row.policyType(), policyTypeLabel(row.policyType()),
                ScmSupport.qty(row.minQty()), ScmSupport.qty(row.maxQty()),
                ScmSupport.qty(row.reorderPoint()), ScmSupport.qty(row.orderQty()),
                row.leadTimeDays(), ScmSupport.qty(row.safetyStock()), row.status(), row.remark(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private ReplenishmentSuggestion toSuggestion(SuggestionRow row) {
        return new ReplenishmentSuggestion(row.id(), row.suggestionNo(), row.periodNo(),
                row.suggestionType(), suggestionTypeLabel(row.suggestionType()), row.materialId(),
                row.materialCode(), row.materialName(), row.unit(), row.warehouseId(),
                row.warehouseName(), row.sourceWarehouseId(), row.sourceWarehouseName(),
                row.policyId(), row.policyType(), row.forecastId(),
                ScmSupport.qty(row.currentQty()), ScmSupport.qty(row.availableQty()),
                ScmSupport.qty(row.safetyStock()), ScmSupport.qty(row.reorderPoint()),
                ScmSupport.qty(row.suggestedQty()), ScmSupport.dateText(row.suggestedDate()),
                row.priority(), priorityLabel(row.priority()), row.status(),
                suggestionStatusLabel(row.status()), row.reason(), row.eventId(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private ShortageAlert toAlert(AlertRow row) {
        return new ShortageAlert(row.id(), row.alertNo(), row.alertType(),
                alertTypeLabel(row.alertType()), row.materialId(), row.materialCode(),
                row.materialName(), row.unit(), row.warehouseId(), row.warehouseName(),
                row.sourceType(), row.sourceRef(), ScmSupport.qty(row.requiredQty()),
                ScmSupport.qty(row.availableQty()), ScmSupport.qty(row.shortageQty()),
                ScmSupport.dateText(row.requiredDate()), ScmSupport.amount(row.kittingRate()),
                row.status(), alertStatusLabel(row.status()), ScmSupport.iso(row.detectedAt()),
                ScmSupport.iso(row.closedAt()));
    }

    private static String methodLabel(String method) {
        return switch (method == null ? "" : method) {
            case "MOVING_AVERAGE" -> "移动平均";
            case "EXP_SMOOTHING" -> "指数平滑";
            default -> method;
        };
    }

    private static String forecastStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            case "ARCHIVED" -> "已归档";
            default -> status;
        };
    }

    private static String policyTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "MIN_MAX" -> "最小最大";
            case "REORDER_POINT" -> "再订货点";
            default -> type;
        };
    }

    private static String suggestionTypeLabel(String type) {
        return "TRANSFER".equals(type) ? "调拨建议" : "补货建议";
    }

    private static String suggestionStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处理";
            case "ACCEPTED" -> "已采纳";
            case "REJECTED" -> "已驳回";
            case "EXECUTED" -> "已执行";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    private static String priorityLabel(String priority) {
        return switch (priority == null ? "" : priority) {
            case "HIGH" -> "高";
            case "MEDIUM" -> "中";
            case "LOW" -> "低";
            default -> priority;
        };
    }

    private static String alertTypeLabel(String type) {
        return "KITTING".equals(type) ? "齐套不足" : "缺料预警";
    }

    private static String alertStatusLabel(String status) {
        return "CLOSED".equals(status) ? "已关闭" : "待处理";
    }

    // ---------------------------------------------------------------- 内部记录

    private record MaterialRef(String id, String code, String name, String unit,
                               BigDecimal safetyStock) {
    }

    private record StockQty(BigDecimal quantity, BigDecimal available) {
    }

    private record ForecastRef(String forecastId, BigDecimal quantity) {
    }

    private record TransferSource(String warehouseId, BigDecimal quantity, BigDecimal surplus,
                                  BigDecimal safety) {
    }

    private record Calculated(BigDecimal zScore, BigDecimal dailyStdDev, BigDecimal safetyStock,
                              BigDecimal reorderPoint) {
    }

    private static final class Counter {
        private int created;
        private int updated;
        private int skipped;
        private int events;
        private int resolved;
    }
}
