package com.fenglin.cloud.eam.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 固定资产持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 * 业务读写 SQL 位于各领域服务，此处只保留跨服务复用的行记录与映射器。
 */
public final class EamRepository {

    private EamRepository() {
    }

    /**
     * CategoryRow 行模型。
     */
    public record CategoryRow(String id, String code, String name, String parentId, String method,
                       int usefulLifeMonths, BigDecimal residualRate, String expenseAccountCode,
                       String accumulatedAccountCode, String status, int sortOrder,
                       int assetCount) {
    }

    /**
     * LocationRow 行模型。
     */
    public record LocationRow(String id, String code, String name, String address, String manager,
                       String status, int assetCount) {
    }

    /**
     * SourceRow 行模型。
     */
    public record SourceRow(String id, String code, String name, String sourceType, String status) {
    }

    /**
     * AssetRow 行模型。
     */
    public record AssetRow(String id, String assetNo, String name, String categoryId, String categoryCode,
                    String categoryName, String spec, LocalDate purchaseDate,
                    BigDecimal originalCost, BigDecimal residualRate, int usefulLifeMonths,
                    String method, String departmentId, String departmentName, String custodianId,
                    String custodianName, String locationId, String locationName, String sourceId,
                    String sourceName, String status, BigDecimal accumulatedDepreciation,
                    BigDecimal netValue, int depreciatedMonths, String lastDepreciationPeriod,
                    LocalDate disposedAt, String disposeType, String remark, Timestamp createdAt,
                    Timestamp updatedAt) {
    }

    /**
     * AccessoryRow 行模型。
     */
    public record AccessoryRow(String id, String name, String spec, int quantity, String unit,
                        BigDecimal amount, String remark) {
    }

    /**
     * EventRow 行模型。
     */
    public record EventRow(String id, String eventType, LocalDate eventDate, String fromStatus,
                    String toStatus, String departmentName, String custodianName,
                    String locationName, String counterpart, BigDecimal amount, String operator,
                    String remark, Timestamp createdAt) {
    }

    /**
     * RunRow 行模型。
     */
    public record RunRow(String id, String periodNo, Timestamp runAt, String status, int assetCount,
                  BigDecimal totalAmount, String eventId, String operator, String remark) {
    }

    /**
     * DetailRow 行模型。
     */
    public record DetailRow(String id, String runId, String assetId, String assetNo, String assetName,
                     String categoryCode, String periodNo, String method, BigDecimal originalCost,
                     BigDecimal netBefore, BigDecimal amount, BigDecimal accumulatedAfter,
                     BigDecimal netAfter) {
    }

    /**
     * PlanRow 行模型。
     */
    public record PlanRow(String id, String planNo, String name, LocalDate startDate, LocalDate endDate,
                   String scopeDepartmentId, String scopeDepartmentName, String owner, String status,
                   int taskCount, int checkedCount, int gainCount, int lossCount,
                   Timestamp closedAt, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TaskRow 行模型。
     */
    public record TaskRow(String id, String planId, String assetId, String assetNo, String assetName,
                   String departmentName, String expectedLocationId, String expectedLocationName,
                   String actualLocationId, String actualLocationName, String result,
                   String surplusName, String surplusSpec, String surplusCategoryId,
                   BigDecimal surplusOriginalCost, String differenceType, boolean handled,
                   String handler, Timestamp handledAt, String remark, Timestamp checkedAt) {
    }

    public static final RowMapper<CategoryRow> CATEGORY_MAPPER = (rs, index) -> new CategoryRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("parent_id"), rs.getString("depreciation_method"),
            rs.getInt("useful_life_months"), rs.getBigDecimal("residual_rate"),
            rs.getString("expense_account_code"), rs.getString("accumulated_account_code"),
            rs.getString("status"), rs.getInt("sort_order"), rs.getInt("asset_count"));

    public static final RowMapper<LocationRow> LOCATION_MAPPER = (rs, index) -> new LocationRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("address"), rs.getString("manager"), rs.getString("status"),
            rs.getInt("asset_count"));

    public static final RowMapper<SourceRow> SOURCE_MAPPER = (rs, index) -> new SourceRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("source_type"), rs.getString("status"));

    public static final RowMapper<AssetRow> ASSET_MAPPER = (rs, index) -> new AssetRow(
            rs.getString("id"), rs.getString("asset_no"), rs.getString("name"),
            rs.getString("category_id"), rs.getString("category_code"),
            rs.getString("category_name"), rs.getString("spec"),
            localDate(rs.getDate("purchase_date")), rs.getBigDecimal("original_cost"),
            rs.getBigDecimal("residual_rate"), rs.getInt("useful_life_months"),
            rs.getString("depreciation_method"), rs.getString("department_id"),
            rs.getString("department_name"), rs.getString("custodian_id"),
            rs.getString("custodian_name"), rs.getString("location_id"),
            rs.getString("location_name"), rs.getString("source_id"), rs.getString("source_name"),
            rs.getString("status"), rs.getBigDecimal("accumulated_depreciation"),
            rs.getBigDecimal("net_value"), rs.getInt("depreciated_months"),
            rs.getString("last_depreciation_period"), localDate(rs.getDate("disposed_at")),
            rs.getString("dispose_type"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<AccessoryRow> ACCESSORY_MAPPER = (rs, index) -> new AccessoryRow(
            rs.getString("id"), rs.getString("name"), rs.getString("spec"),
            rs.getInt("quantity"), rs.getString("unit"), rs.getBigDecimal("amount"),
            rs.getString("remark"));

    public static final RowMapper<EventRow> EVENT_MAPPER = (rs, index) -> new EventRow(
            rs.getString("id"), rs.getString("event_type"), localDate(rs.getDate("event_date")),
            rs.getString("from_status"), rs.getString("to_status"),
            rs.getString("department_name"), rs.getString("custodian_name"),
            rs.getString("location_name"), rs.getString("counterpart"),
            rs.getBigDecimal("amount"), rs.getString("operator"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<RunRow> RUN_MAPPER = (rs, index) -> new RunRow(
            rs.getString("id"), rs.getString("period_no"), rs.getTimestamp("run_at"),
            rs.getString("status"), rs.getInt("asset_count"), rs.getBigDecimal("total_amount"),
            rs.getString("event_id"), rs.getString("operator"), rs.getString("remark"));

    public static final RowMapper<DetailRow> DETAIL_MAPPER = (rs, index) -> new DetailRow(
            rs.getString("id"), rs.getString("run_id"), rs.getString("asset_id"),
            rs.getString("asset_no"), rs.getString("asset_name"), rs.getString("category_code"),
            rs.getString("period_no"), rs.getString("method"), rs.getBigDecimal("original_cost"),
            rs.getBigDecimal("net_before"), rs.getBigDecimal("amount"),
            rs.getBigDecimal("accumulated_after"), rs.getBigDecimal("net_after"));

    public static final RowMapper<PlanRow> PLAN_MAPPER = (rs, index) -> new PlanRow(
            rs.getString("id"), rs.getString("plan_no"), rs.getString("name"),
            localDate(rs.getDate("start_date")), localDate(rs.getDate("end_date")),
            rs.getString("scope_department_id"), rs.getString("scope_department_name"),
            rs.getString("owner"), rs.getString("status"), rs.getInt("task_count"),
            rs.getInt("checked_count"), rs.getInt("gain_count"), rs.getInt("loss_count"),
            rs.getTimestamp("closed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<TaskRow> TASK_MAPPER = (rs, index) -> new TaskRow(
            rs.getString("id"), rs.getString("plan_id"), rs.getString("asset_id"),
            rs.getString("asset_no"), rs.getString("asset_name"), rs.getString("department_name"),
            rs.getString("expected_location_id"), rs.getString("expected_location_name"),
            rs.getString("actual_location_id"), rs.getString("actual_location_name"),
            rs.getString("result"), rs.getString("surplus_name"), rs.getString("surplus_spec"),
            rs.getString("surplus_category_id"), rs.getBigDecimal("surplus_original_cost"),
            rs.getString("difference_type"), rs.getBoolean("handled"), rs.getString("handler"),
            rs.getTimestamp("handled_at"), rs.getString("remark"), rs.getTimestamp("checked_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    public static String localDateText(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
