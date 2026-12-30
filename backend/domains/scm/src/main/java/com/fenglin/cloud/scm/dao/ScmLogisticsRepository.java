package com.fenglin.cloud.scm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;


/**
 * 物流与运输行模型与结果集映射：字段与 V4__logistics.sql 一一对应。
 * 业务读写 SQL 位于 ScmLogisticsService，此处只保留行记录与映射器。
 */
public final class ScmLogisticsRepository {

    private ScmLogisticsRepository() {
    }

    /**
     * CarrierRow 行模型。
     */
    public record CarrierRow(String id, String code, String name, String carrierType, String serviceLevel,
                      String contactName, String contactPhone, String settlementCycle,
                      String currency, String status, String remark, Timestamp createdAt,
                      Timestamp updatedAt, int laneCount) {
    }

    /**
     * LaneRow 行模型。
     */
    public record LaneRow(String id, String carrierId, String laneCode, String originCity,
                   String destinationCity, String transportMode, BigDecimal distanceKm,
                   BigDecimal transitHours, BigDecimal baseFreight, BigDecimal pricePerKg,
                   BigDecimal pricePerKm, BigDecimal minCharge, String status,
                   Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PlanRow 行模型。
     */
    public record PlanRow(String id, String planNo, String carrierId, String carrierName, String laneId,
                   String laneCode, String originWarehouseId, String originName,
                   String destinationWarehouseId, String destinationName, LocalDate planDate,
                   LocalDate expectedArrival, String transportMode, String status,
                   BigDecimal totalQuantity, BigDecimal totalWeight, BigDecimal totalVolume,
                   BigDecimal vehicleCapacity, BigDecimal loadRate, BigDecimal estimatedFreight,
                   String remark, String createdBy, Timestamp dispatchedAt, Timestamp createdAt,
                   Timestamp updatedAt) {
    }

    /**
     * PlanLineRow 行模型。
     */
    public record PlanLineRow(String id, String planId, int lineNo, String sourceType, String sourceRef,
                       String materialId, String materialCode, String materialName, String unit,
                       BigDecimal quantity, BigDecimal weight, BigDecimal volume) {
    }

    /**
     * ShipmentRow 行模型。
     */
    public record ShipmentRow(String id, String shipmentNo, String planId, String planNo,
                       String carrierId, String carrierName, String laneId, String laneCode,
                       String originName, String destinationName, String transportMode,
                       String status, LocalDate shipDate, LocalDate expectedArrival,
                       Timestamp departedAt, Timestamp deliveredAt, String receiver,
                       String driver, String vehicleNo, BigDecimal totalQuantity,
                       BigDecimal totalWeight, BigDecimal totalVolume, BigDecimal freightAmount,
                       BigDecimal deductionAmount, BigDecimal payableAmount, String settlementId,
                       boolean settled, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ShipmentLineRow 行模型。
     */
    public record ShipmentLineRow(String id, String shipmentId, int lineNo, String sourceType,
                           String sourceRef, String materialId, String materialCode,
                           String materialName, String unit, BigDecimal quantity,
                           BigDecimal weight, BigDecimal volume) {
    }

    /**
     * TrackRow 行模型。
     */
    public record TrackRow(String id, String shipmentId, String nodeType, String location,
                    String description, String operator, Timestamp nodeTime) {
    }

    /**
     * SettlementRow 行模型。
     */
    public record SettlementRow(String id, String settlementNo, String carrierId, String carrierName,
                         String periodNo, String status, String currency, int shipmentCount,
                         int matchedCount, int mismatchCount, BigDecimal totalFreight,
                         BigDecimal totalDeduction, BigDecimal payableAmount,
                         BigDecimal varianceAmount, String preparedBy, Timestamp preparedAt,
                         Timestamp reconciledAt, Timestamp confirmedAt, String remark,
                         Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * SettlementLineRow 行模型。
     */
    public record SettlementLineRow(String id, String settlementId, String shipmentId,
                             String shipmentNo, LocalDate shipDate, BigDecimal freightAmount,
                             BigDecimal deductionAmount, BigDecimal carrierAmount,
                             BigDecimal varianceAmount, boolean matched, String remark) {
    }

    /**
     * ExceptionRow 行模型。
     */
    public record ExceptionRow(String id, String exceptionNo, String shipmentId, String shipmentNo,
                        String carrierId, String carrierName, String exceptionType,
                        String severity, String status, Timestamp occurredAt, String description,
                        BigDecimal claimAmount, BigDecimal compensationAmount,
                        String claimStatus, Timestamp claimedAt, Timestamp closedAt,
                        String handler, Timestamp createdAt, Timestamp updatedAt) {
    }

    public static final RowMapper<CarrierRow> CARRIER_MAPPER = (rs, i) -> new CarrierRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("carrier_type"), rs.getString("service_level"),
            rs.getString("contact_name"), rs.getString("contact_phone"),
            rs.getString("settlement_cycle"), rs.getString("currency"), rs.getString("status"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"),
            rs.getInt("lane_count"));

    public static final RowMapper<LaneRow> LANE_MAPPER = (rs, i) -> new LaneRow(
            rs.getString("id"), rs.getString("carrier_id"), rs.getString("lane_code"),
            rs.getString("origin_city"), rs.getString("destination_city"),
            rs.getString("transport_mode"), rs.getBigDecimal("distance_km"),
            rs.getBigDecimal("transit_hours"), rs.getBigDecimal("base_freight"),
            rs.getBigDecimal("price_per_kg"), rs.getBigDecimal("price_per_km"),
            rs.getBigDecimal("min_charge"), rs.getString("status"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PlanRow> PLAN_MAPPER = (rs, i) -> new PlanRow(
            rs.getString("id"), rs.getString("plan_no"), rs.getString("carrier_id"),
            rs.getString("carrier_name"), rs.getString("lane_id"), rs.getString("lane_code"),
            rs.getString("origin_warehouse_id"), rs.getString("origin_name"),
            rs.getString("destination_warehouse_id"), rs.getString("destination_name"),
            localDate(rs.getDate("plan_date")), localDate(rs.getDate("expected_arrival")),
            rs.getString("transport_mode"), rs.getString("status"),
            rs.getBigDecimal("total_quantity"), rs.getBigDecimal("total_weight"),
            rs.getBigDecimal("total_volume"), rs.getBigDecimal("vehicle_capacity"),
            rs.getBigDecimal("load_rate"), rs.getBigDecimal("estimated_freight"),
            rs.getString("remark"), rs.getString("created_by"),
            rs.getTimestamp("dispatched_at"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<PlanLineRow> PLAN_LINE_MAPPER = (rs, i) -> new PlanLineRow(
            rs.getString("id"), rs.getString("plan_id"), rs.getInt("line_no"),
            rs.getString("source_type"), rs.getString("source_ref"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("weight"),
            rs.getBigDecimal("volume"));

    public static final RowMapper<ShipmentRow> SHIPMENT_MAPPER = (rs, i) -> new ShipmentRow(
            rs.getString("id"), rs.getString("shipment_no"), rs.getString("plan_id"),
            rs.getString("plan_no"), rs.getString("carrier_id"), rs.getString("carrier_name"),
            rs.getString("lane_id"), rs.getString("lane_code"), rs.getString("origin_name"),
            rs.getString("destination_name"), rs.getString("transport_mode"),
            rs.getString("status"), localDate(rs.getDate("ship_date")),
            localDate(rs.getDate("expected_arrival")), rs.getTimestamp("departed_at"),
            rs.getTimestamp("delivered_at"), rs.getString("receiver"), rs.getString("driver"),
            rs.getString("vehicle_no"), rs.getBigDecimal("total_quantity"),
            rs.getBigDecimal("total_weight"), rs.getBigDecimal("total_volume"),
            rs.getBigDecimal("freight_amount"), rs.getBigDecimal("deduction_amount"),
            rs.getBigDecimal("payable_amount"), rs.getString("settlement_id"),
            rs.getBoolean("settled"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<ShipmentLineRow> SHIPMENT_LINE_MAPPER =
            (rs, i) -> new ShipmentLineRow(rs.getString("id"), rs.getString("shipment_id"),
                    rs.getInt("line_no"), rs.getString("source_type"),
                    rs.getString("source_ref"), rs.getString("material_id"),
                    rs.getString("material_code"), rs.getString("material_name"),
                    rs.getString("unit"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("weight"), rs.getBigDecimal("volume"));

    public static final RowMapper<TrackRow> TRACK_MAPPER = (rs, i) -> new TrackRow(
            rs.getString("id"), rs.getString("shipment_id"), rs.getString("node_type"),
            rs.getString("location"), rs.getString("description"), rs.getString("operator"),
            rs.getTimestamp("node_time"));

    public static final RowMapper<SettlementRow> SETTLEMENT_MAPPER = (rs, i) -> new SettlementRow(
            rs.getString("id"), rs.getString("settlement_no"), rs.getString("carrier_id"),
            rs.getString("carrier_name"), rs.getString("period_no"), rs.getString("status"),
            rs.getString("currency"), rs.getInt("shipment_count"), rs.getInt("matched_count"),
            rs.getInt("mismatch_count"), rs.getBigDecimal("total_freight"),
            rs.getBigDecimal("total_deduction"), rs.getBigDecimal("payable_amount"),
            rs.getBigDecimal("variance_amount"), rs.getString("prepared_by"),
            rs.getTimestamp("prepared_at"), rs.getTimestamp("reconciled_at"),
            rs.getTimestamp("confirmed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<SettlementLineRow> SETTLEMENT_LINE_MAPPER =
            (rs, i) -> new SettlementLineRow(rs.getString("id"), rs.getString("settlement_id"),
                    rs.getString("shipment_id"), rs.getString("shipment_no"),
                    localDate(rs.getDate("ship_date")), rs.getBigDecimal("freight_amount"),
                    rs.getBigDecimal("deduction_amount"), rs.getBigDecimal("carrier_amount"),
                    rs.getBigDecimal("variance_amount"), rs.getBoolean("matched"),
                    rs.getString("remark"));

    public static final RowMapper<ExceptionRow> EXCEPTION_MAPPER = (rs, i) -> new ExceptionRow(
            rs.getString("id"), rs.getString("exception_no"), rs.getString("shipment_id"),
            rs.getString("shipment_no"), rs.getString("carrier_id"),
            rs.getString("carrier_name"), rs.getString("exception_type"),
            rs.getString("severity"), rs.getString("status"), rs.getTimestamp("occurred_at"),
            rs.getString("description"), rs.getBigDecimal("claim_amount"),
            rs.getBigDecimal("compensation_amount"), rs.getString("claim_status"),
            rs.getTimestamp("claimed_at"), rs.getTimestamp("closed_at"),
            rs.getString("handler"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
