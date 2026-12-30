package com.fenglin.cloud.scm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 需求计划与补货行模型与结果集映射：字段与 V5__replenishment.sql 一一对应。
 */
public final class ScmReplenishmentRepository {

    private ScmReplenishmentRepository() {
    }

    /**
     * DemandHistoryRow 行模型。
     */
    public record DemandHistoryRow(String id, String materialId, String materialCode, String materialName,
                            String unit, String warehouseId, String warehouseName, String periodNo,
                            BigDecimal demandQty, String sourceType, Timestamp updatedAt) {
    }

    /**
     * ForecastRow 行模型。
     */
    public record ForecastRow(String id, String forecastNo, String periodNo, String warehouseId,
                       String warehouseName, String scope, String method, int windowPeriods,
                       BigDecimal smoothingAlpha, String status, int itemCount,
                       BigDecimal totalForecastQty, BigDecimal avgAccuracy, String runBy,
                       Timestamp runAt, String confirmedBy, Timestamp confirmedAt, String remark,
                       Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ForecastLineRow 行模型。
     */
    public record ForecastLineRow(String id, String forecastId, int lineNo, String materialId,
                           String materialCode, String materialName, String unit,
                           String warehouseId, BigDecimal historyAvg, BigDecimal forecastQty,
                           BigDecimal actualQty, BigDecimal absoluteError,
                           BigDecimal accuracyRate, Timestamp recalculatedAt) {
    }

    /**
     * SafetyStockRow 行模型。
     */
    public record SafetyStockRow(String id, String materialId, String materialCode, String materialName,
                          String unit, String warehouseId, String warehouseName,
                          BigDecimal serviceLevel, BigDecimal zScore, BigDecimal demandStdDev,
                          BigDecimal leadTimeDays, BigDecimal safetyStock,
                          BigDecimal reorderPoint, String calcBasis, String status,
                          String updatedBy, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PolicyRow 行模型。
     */
    public record PolicyRow(String id, String policyNo, String materialId, String materialCode,
                     String materialName, String unit, String warehouseId, String warehouseName,
                     String policyType, BigDecimal minQty, BigDecimal maxQty,
                     BigDecimal reorderPoint, BigDecimal orderQty, int leadTimeDays,
                     BigDecimal safetyStock, String status, String remark, Timestamp createdAt,
                     Timestamp updatedAt) {
    }

    /**
     * SuggestionRow 行模型。
     */
    public record SuggestionRow(String id, String suggestionNo, String periodNo, String suggestionType,
                         String materialId, String materialCode, String materialName, String unit,
                         String warehouseId, String warehouseName, String sourceWarehouseId,
                         String sourceWarehouseName, String policyId, String policyType,
                         String forecastId, BigDecimal currentQty, BigDecimal availableQty,
                         BigDecimal safetyStock, BigDecimal reorderPoint,
                         BigDecimal suggestedQty, LocalDate suggestedDate, String priority,
                         String status, String reason, String eventId, Timestamp createdAt,
                         Timestamp updatedAt) {
    }

    /**
     * AlertRow 行模型。
     */
    public record AlertRow(String id, String alertNo, String alertType, String materialId,
                    String materialCode, String materialName, String unit, String warehouseId,
                    String warehouseName, String sourceType, String sourceRef,
                    BigDecimal requiredQty, BigDecimal availableQty, BigDecimal shortageQty,
                    LocalDate requiredDate, BigDecimal kittingRate, String status,
                    Timestamp detectedAt, Timestamp closedAt) {
    }

    public static final RowMapper<DemandHistoryRow> HISTORY_MAPPER = (rs, i) -> new DemandHistoryRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getString("period_no"),
            rs.getBigDecimal("demand_qty"), rs.getString("source_type"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<ForecastRow> FORECAST_MAPPER = (rs, i) -> new ForecastRow(
            rs.getString("id"), rs.getString("forecast_no"), rs.getString("period_no"),
            rs.getString("warehouse_id"), rs.getString("warehouse_name"), rs.getString("scope"),
            rs.getString("method"), rs.getInt("window_periods"),
            rs.getBigDecimal("smoothing_alpha"), rs.getString("status"), rs.getInt("item_count"),
            rs.getBigDecimal("total_forecast_qty"), rs.getBigDecimal("avg_accuracy"),
            rs.getString("run_by"), rs.getTimestamp("run_at"), rs.getString("confirmed_by"),
            rs.getTimestamp("confirmed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ForecastLineRow> FORECAST_LINE_MAPPER = (rs, i) -> new ForecastLineRow(
            rs.getString("id"), rs.getString("forecast_id"), rs.getInt("line_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("warehouse_id"),
            rs.getBigDecimal("history_avg"), rs.getBigDecimal("forecast_qty"),
            rs.getBigDecimal("actual_qty"), rs.getBigDecimal("absolute_error"),
            rs.getBigDecimal("accuracy_rate"), rs.getTimestamp("recalculated_at"));

    public static final RowMapper<SafetyStockRow> SAFETY_STOCK_MAPPER = (rs, i) -> new SafetyStockRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getBigDecimal("service_level"),
            rs.getBigDecimal("z_score"), rs.getBigDecimal("demand_std_dev"),
            rs.getBigDecimal("lead_time_days"), rs.getBigDecimal("safety_stock"),
            rs.getBigDecimal("reorder_point"), rs.getString("calc_basis"),
            rs.getString("status"), rs.getString("updated_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PolicyRow> POLICY_MAPPER = (rs, i) -> new PolicyRow(
            rs.getString("id"), rs.getString("policy_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getString("warehouse_id"), rs.getString("warehouse_name"),
            rs.getString("policy_type"), rs.getBigDecimal("min_qty"), rs.getBigDecimal("max_qty"),
            rs.getBigDecimal("reorder_point"), rs.getBigDecimal("order_qty"),
            rs.getInt("lead_time_days"), rs.getBigDecimal("safety_stock"),
            rs.getString("status"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<SuggestionRow> SUGGESTION_MAPPER = (rs, i) -> new SuggestionRow(
            rs.getString("id"), rs.getString("suggestion_no"), rs.getString("period_no"),
            rs.getString("suggestion_type"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getString("warehouse_id"), rs.getString("warehouse_name"),
            rs.getString("source_warehouse_id"), rs.getString("source_warehouse_name"),
            rs.getString("policy_id"), rs.getString("policy_type"), rs.getString("forecast_id"),
            rs.getBigDecimal("current_qty"), rs.getBigDecimal("available_qty"),
            rs.getBigDecimal("safety_stock"), rs.getBigDecimal("reorder_point"),
            rs.getBigDecimal("suggested_qty"), localDate(rs.getDate("suggested_date")),
            rs.getString("priority"), rs.getString("status"), rs.getString("reason"),
            rs.getString("event_id"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<AlertRow> ALERT_MAPPER = (rs, i) -> new AlertRow(
            rs.getString("id"), rs.getString("alert_no"), rs.getString("alert_type"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getString("source_type"),
            rs.getString("source_ref"), rs.getBigDecimal("required_qty"),
            rs.getBigDecimal("available_qty"), rs.getBigDecimal("shortage_qty"),
            localDate(rs.getDate("required_date")), rs.getBigDecimal("kitting_rate"),
            rs.getString("status"), rs.getTimestamp("detected_at"),
            rs.getTimestamp("closed_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
