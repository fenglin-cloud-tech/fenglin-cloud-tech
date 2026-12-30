package com.fenglin.cloud.scm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;


/**
 * 物流运输闭环（TMS）行模型与结果集映射，字段与 V8__tms_freight.sql 一一对应。
 * 业务 SQL 位于 ScmTms*Service / ScmFreightService，此处只保留行记录与映射器。
 */
public final class ScmTmsRepository {

    private ScmTmsRepository() {
    }

    /**
     * TmsOrderRow 行模型。
     */
    public record TmsOrderRow(String id, String orderNo, String sourceType, String sourceRef,
                       String sourceUniqueKey, String legalEntityId, String regionId, String siteId,
                       String customerId, String customerName, String contractId,
                       String customerContactName, String customerContactPhone,
                       String originSiteId, String originAddress, String originCity,
                       BigDecimal originLat, BigDecimal originLng, String originContact,
                       String originPhone, String destSiteId, String destAddress, String destCity,
                       BigDecimal destLat, BigDecimal destLng, String destContact, String destPhone,
                       Timestamp requiredPickupAt, Timestamp requiredDeliveryAt,
                       boolean isTimeoutAccepted, boolean isTempControlled, BigDecimal tempMinC,
                       BigDecimal tempMaxC, String freightMode, String freightRuleId,
                       String carrierId, String carrierName, String laneId, boolean podRequired,
                       BigDecimal totalQuantity, BigDecimal totalWeight, BigDecimal totalVolume,
                       int packageCount, BigDecimal chargeableWeight, BigDecimal freightEstimateAmount,
                       String planId, String planNo, String shipmentId, String shipmentNo,
                       String parentOrderId, String status, Timestamp submittedAt,
                       Timestamp confirmedAt, String confirmedBy, Timestamp dispatchedAt,
                       Timestamp deliveredAt, String receiver, Timestamp cancelledAt,
                       String cancelReason, String remark, int version, Timestamp createdAt,
                       String createdBy, Timestamp updatedAt) {
    }

    /**
     * TmsOrderLineRow 行模型。
     */
    public record TmsOrderLineRow(String id, String orderId, int lineNo, String sourceType,
                           String sourceRef, String materialId, String materialCode,
                           String materialName, String unit, BigDecimal quantity,
                           BigDecimal unitWeight, BigDecimal unitVolume, int packageCount,
                           BigDecimal weight, BigDecimal volume, String goodsNote,
                           boolean tempRequired, boolean isSplitOut) {
    }

    /**
     * TmsVehicleRow 行模型。
     */
    public record TmsVehicleRow(String id, String vehicleNo, String assetId, String vehicleType,
                         boolean isRefrigerated, BigDecimal tempMinC, BigDecimal tempMaxC,
                         BigDecimal ratedWeightKg, BigDecimal ratedVolumeM3,
                         BigDecimal maxLoadRate, String ownerType, String carrierId,
                         String deviceId, String siteId, String status,
                         LocalDate nextMaintenanceAt, int version, Timestamp createdAt,
                         Timestamp updatedAt) {
    }

    /**
     * TmsShiftRow 行模型。
     */
    public record TmsShiftRow(String id, String driverId, String driverName, LocalDate shiftDate,
                       Timestamp startAt, Timestamp endAt, String shiftType, String vehicleId,
                       String driverLicenseType, LocalDate qualificationValidTo,
                       int maxDrivingMinutes, int maxContinuousMinutes, String status, int version,
                       Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TmsDispatchRow 行模型。
     */
    public record TmsDispatchRow(String id, String dispatchNo, String legalEntityId, String regionId,
                          String siteId, String fleetId, LocalDate dispatchDate, String routeMode,
                          String vehicleId, String vehicleNo, String driverId, String driverName,
                          String driverShiftId, String carrierId, boolean isOutsourced,
                          Timestamp windowStart, Timestamp windowEnd,
                          BigDecimal plannedDistanceKm,
                          BigDecimal actualDistanceKm, Integer plannedMinutes,
                          Integer drivingMinutes, Integer idleMinutes, Integer waitingMinutes,
                          BigDecimal loadWeight, BigDecimal loadVolume, BigDecimal loadRate,
                          Timestamp tripStartedAt, Timestamp tripCompletedAt,
                          BigDecimal startOdometerKm, BigDecimal endOdometerKm, String status,
                          int reassignCount, String reassignLog, String adjustLog,
                          String overrideBy, String overrideReason, Timestamp cancelledAt,
                          String cancelReason, String remark, int version, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * TmsDispatchLineRow 行模型。
     */
    public record TmsDispatchLineRow(String id, String dispatchId, String orderId, String orderNo,
                              String activeOrderKey, int lineNo, String planId, String shipmentId,
                              String shipmentNo, int pickupSeq, int deliverySeq,
                              BigDecimal weight, BigDecimal volume, int packageCount,
                              String status) {
    }

    /**
     * TmsRouteRow 行模型。
     */
    public record TmsRouteRow(String id, String dispatchId, String routeMode,
                       BigDecimal totalDistanceKm, int totalDurationMin, String optimizeStrategy,
                       BigDecimal optimizeScore, BigDecimal thresholdDeviationKm) {
    }

    /**
     * TmsRouteStopRow 行模型。
     */
    public record TmsRouteStopRow(String id, String routeId, int seq, String stopType, String orderId,
                           String address, String city, BigDecimal lat, BigDecimal lng,
                           Timestamp plannedArriveAt, Timestamp plannedLeaveAt,
                           Timestamp actualArriveAt, Timestamp actualLeaveAt, String geofenceId) {
    }

    /**
     * TmsSegmentRow 行模型。
     */
    public record TmsSegmentRow(String id, String dispatchId, int seq, String segmentType,
                         String transportMode, String carrierId, String vehicleId, String driverId,
                         int fromStopSeq, int toStopSeq, BigDecimal distanceKm, String status) {
    }

    /**
     * TmsPositionRow 行模型。
     */
    public record TmsPositionRow(String id, String shipmentId, String dispatchId, String vehicleId,
                          String vehicleNo, String deviceId, Long seqNo, String source,
                          Timestamp eventTime, Timestamp receivedAt, BigDecimal lat,
                          BigDecimal lng, BigDecimal speedKph, Integer direction,
                          BigDecimal mileageKm, Boolean accOn, boolean isBackfill,
                          boolean isPostDelivery, String idempotencyKey) {
    }

    /**
     * TmsGeofenceRow 行模型。
     */
    public record TmsGeofenceRow(String id, String code, String name, String siteId, String fenceType,
                          String purpose, BigDecimal centerLat, BigDecimal centerLng,
                          Integer radiusM, String polygon, int priority, boolean alertOnEnter,
                          boolean alertOnExit, int debounceMinutes, String status, int version,
                          Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TmsAlertRow 行模型。
     */
    public record TmsAlertRow(String id, String shipmentId, String dispatchId, String vehicleId,
                       String driverId, String alertType, String severity, String geofenceId,
                       Timestamp occurredAt, BigDecimal lat, BigDecimal lng,
                       BigDecimal thresholdValue, BigDecimal actualValue, String status,
                       String ackedBy, Timestamp ackedAt, String exceptionId,
                       Timestamp closedAt, String dedupKey, String remark, int version,
                       Timestamp createdAt) {
    }

    /**
     * TmsTemperatureRow 行模型。
     */
    public record TmsTemperatureRow(String id, String shipmentId, String deviceId, String positionId,
                             Timestamp eventTime, BigDecimal temperatureC, BigDecimal humidityPct,
                             BigDecimal tempMinC, BigDecimal tempMaxC, boolean isExcursion,
                             boolean isSampled) {
    }

    /**
     * FreightRuleRow 行模型。
     */
    public record FreightRuleRow(String id, String ruleCode, String ruleName, int ruleVersion,
                          String direction, String partyId, String partyName, String contractId,
                          String legalEntityId, String laneId, String transportMode,
                          String vehicleType, String goodsCategory, String freightMode,
                          String stairMode, BigDecimal volumeWeightRatio, BigDecimal minCharge,
                          String currency, String taxCode, BigDecimal taxRate,
                          LocalDate effectiveFrom, LocalDate effectiveTo, int priority,
                          String status, Timestamp publishedAt, String publishedBy,
                          String replacedByRuleId, int version, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * FreightRateRow 行模型。
     */
    public record FreightRateRow(String id, String ruleId, int seq, BigDecimal lowerBound,
                          BigDecimal upperBound, BigDecimal unitPrice, BigDecimal baseCharge,
                          String rateUnit) {
    }

    /**
     * FreightSurchargeRow 行模型。
     */
    public record FreightSurchargeRow(String id, String ruleId, int seq, String surchargeType,
                               String calcMethod, BigDecimal rate, Integer freeMinutes,
                               Integer freeStops, BigDecimal minAmount, BigDecimal maxAmount,
                               boolean isTaxable) {
    }

    /**
     * FreightCalcRow 行模型。
     */
    public record FreightCalcRow(String id, String calcNo, String calcUniqueKey, String direction,
                          String orderId, String shipmentId, String dispatchId, String partyId,
                          String partyName, String contractId, String legalEntityId,
                          String ruleId, int ruleVersion, String rateSnapshot,
                          String inputSnapshot, LocalDate billDate, BigDecimal actualWeightKg,
                          BigDecimal volumeM3, BigDecimal chargeableWeightKg,
                          BigDecimal distanceKm, BigDecimal baseAmount, BigDecimal minChargeAdjust,
                          BigDecimal surchargeAmount, BigDecimal discountAmount,
                          BigDecimal untaxedAmount, BigDecimal taxRate, BigDecimal taxAmount,
                          BigDecimal totalAmount, String currency, String status,
                          String calcSource, Timestamp confirmedAt, String confirmedBy,
                          String voidReason, int version, Timestamp createdAt) {
    }

    /**
     * FreightCalcLineRow 行模型。
     */
    public record FreightCalcLineRow(String id, String calcId, int seq, String lineType,
                              String description, BigDecimal quantity, String unit,
                              BigDecimal unitPrice, BigDecimal rate, BigDecimal amount,
                              String formula, boolean isTaxable) {
    }

    /**
     * FreightReconRow 行模型。
     */
    public record FreightReconRow(String id, String reconNo, String direction, String partyId,
                           String partyName, String legalEntityId, LocalDate periodStart,
                           LocalDate periodEnd, String currency, int lineCount, int matchedCount,
                           int diffCount, BigDecimal ourAmount, BigDecimal partyAmount,
                           BigDecimal varianceAmount, BigDecimal varianceRate,
                           BigDecimal writeOffAmount, String status, String postStatus,
                           String arRef, String apRef, String settlementId, String importBatchId,
                           Timestamp confirmedAt, String confirmedBy, int version,
                           Timestamp createdAt) {
    }

    /**
     * FreightReconLineRow 行模型。
     */
    public record FreightReconLineRow(String id, String reconId, String lineKey, String calcId,
                               String shipmentId, String shipmentNo, String externalWaybillNo,
                               LocalDate shipDate, BigDecimal ourAmount, BigDecimal partyAmount,
                               BigDecimal diffAmount, String diffType, String resolution,
                               String resolutionNote, String resolvedBy, Timestamp resolvedAt) {
    }

    public static final RowMapper<TmsOrderRow> ORDER_MAPPER = (rs, i) -> new TmsOrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("source_type"),
            rs.getString("source_ref"), rs.getString("source_unique_key"),
            rs.getString("legal_entity_id"), rs.getString("region_id"), rs.getString("site_id"),
            rs.getString("customer_id"), rs.getString("customer_name"), rs.getString("contract_id"),
            rs.getString("customer_contact_name"), rs.getString("customer_contact_phone"),
            rs.getString("origin_site_id"), rs.getString("origin_address"),
            rs.getString("origin_city"), rs.getBigDecimal("origin_lat"),
            rs.getBigDecimal("origin_lng"), rs.getString("origin_contact"),
            rs.getString("origin_phone"), rs.getString("dest_site_id"),
            rs.getString("dest_address"), rs.getString("dest_city"),
            rs.getBigDecimal("dest_lat"), rs.getBigDecimal("dest_lng"),
            rs.getString("dest_contact"), rs.getString("dest_phone"),
            rs.getTimestamp("required_pickup_at"), rs.getTimestamp("required_delivery_at"),
            rs.getBoolean("is_timeout_accepted"), rs.getBoolean("is_temp_controlled"),
            rs.getBigDecimal("temp_min_c"), rs.getBigDecimal("temp_max_c"),
            rs.getString("freight_mode"), rs.getString("freight_rule_id"),
            rs.getString("carrier_id"), rs.getString("carrier_name"), rs.getString("lane_id"),
            rs.getBoolean("pod_required"), rs.getBigDecimal("total_quantity"),
            rs.getBigDecimal("total_weight"), rs.getBigDecimal("total_volume"),
            rs.getInt("package_count"), rs.getBigDecimal("chargeable_weight"),
            rs.getBigDecimal("freight_estimate_amount"), rs.getString("plan_id"),
            rs.getString("plan_no"), rs.getString("shipment_id"), rs.getString("shipment_no"),
            rs.getString("parent_order_id"), rs.getString("status"), rs.getTimestamp("submitted_at"),
            rs.getTimestamp("confirmed_at"), rs.getString("confirmed_by"),
            rs.getTimestamp("dispatched_at"), rs.getTimestamp("delivered_at"),
            rs.getString("receiver"), rs.getTimestamp("cancelled_at"),
            rs.getString("cancel_reason"), rs.getString("remark"), rs.getInt("version"),
            rs.getTimestamp("created_at"), rs.getString("created_by"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<TmsOrderLineRow> ORDER_LINE_MAPPER = (rs, i) -> new TmsOrderLineRow(
            rs.getString("id"), rs.getString("order_id"), rs.getInt("line_no"),
            rs.getString("source_type"), rs.getString("source_ref"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_weight"),
            rs.getBigDecimal("unit_volume"), rs.getInt("package_count"),
            rs.getBigDecimal("weight"), rs.getBigDecimal("volume"), rs.getString("goods_note"),
            rs.getBoolean("temp_required"), rs.getBoolean("is_split_out"));

    public static final RowMapper<TmsVehicleRow> VEHICLE_MAPPER = (rs, i) -> new TmsVehicleRow(
            rs.getString("id"), rs.getString("vehicle_no"), rs.getString("asset_id"),
            rs.getString("vehicle_type"), rs.getBoolean("is_refrigerated"),
            rs.getBigDecimal("temp_min_c"), rs.getBigDecimal("temp_max_c"),
            rs.getBigDecimal("rated_weight_kg"), rs.getBigDecimal("rated_volume_m3"),
            rs.getBigDecimal("max_load_rate"), rs.getString("owner_type"),
            rs.getString("carrier_id"), rs.getString("device_id"), rs.getString("site_id"),
            rs.getString("status"), localDate(rs.getDate("next_maintenance_at")),
            rs.getInt("version"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<TmsShiftRow> SHIFT_MAPPER = (rs, i) -> new TmsShiftRow(
            rs.getString("id"), rs.getString("driver_id"), rs.getString("driver_name"),
            localDate(rs.getDate("shift_date")), rs.getTimestamp("start_at"),
            rs.getTimestamp("end_at"), rs.getString("shift_type"), rs.getString("vehicle_id"),
            rs.getString("driver_license_type"), localDate(rs.getDate("qualification_valid_to")),
            rs.getInt("max_driving_minutes"), rs.getInt("max_continuous_minutes"),
            rs.getString("status"), rs.getInt("version"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<TmsDispatchRow> DISPATCH_MAPPER = (rs, i) -> new TmsDispatchRow(
            rs.getString("id"), rs.getString("dispatch_no"), rs.getString("legal_entity_id"),
            rs.getString("region_id"), rs.getString("site_id"), rs.getString("fleet_id"),
            localDate(rs.getDate("dispatch_date")), rs.getString("route_mode"),
            rs.getString("vehicle_id"), rs.getString("vehicle_no"), rs.getString("driver_id"),
            rs.getString("driver_name"), rs.getString("driver_shift_id"),
            rs.getString("carrier_id"), rs.getBoolean("is_outsourced"),
            rs.getTimestamp("window_start"), rs.getTimestamp("window_end"),
            rs.getBigDecimal("planned_distance_km"), rs.getBigDecimal("actual_distance_km"),
            (Integer) rs.getObject("planned_minutes"),
            (Integer) rs.getObject("driving_minutes"),
            (Integer) rs.getObject("idle_minutes"), (Integer) rs.getObject("waiting_minutes"),
            rs.getBigDecimal("load_weight"), rs.getBigDecimal("load_volume"),
            rs.getBigDecimal("load_rate"), rs.getTimestamp("trip_started_at"),
            rs.getTimestamp("trip_completed_at"), rs.getBigDecimal("start_odometer_km"),
            rs.getBigDecimal("end_odometer_km"), rs.getString("status"),
            rs.getInt("reassign_count"), rs.getString("reassign_log"),
            rs.getString("adjust_log"), rs.getString("override_by"),
            rs.getString("override_reason"), rs.getTimestamp("cancelled_at"),
            rs.getString("cancel_reason"), rs.getString("remark"), rs.getInt("version"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<TmsDispatchLineRow> DISPATCH_LINE_MAPPER =
            (rs, i) -> new TmsDispatchLineRow(rs.getString("id"), rs.getString("dispatch_id"),
                    rs.getString("order_id"), rs.getString("order_no"),
                    rs.getString("active_order_key"), rs.getInt("line_no"),
                    rs.getString("plan_id"), rs.getString("shipment_id"),
                    rs.getString("shipment_no"), rs.getInt("pickup_seq"),
                    rs.getInt("delivery_seq"), rs.getBigDecimal("weight"),
                    rs.getBigDecimal("volume"), rs.getInt("package_count"), rs.getString("status"));

    public static final RowMapper<TmsRouteRow> ROUTE_MAPPER = (rs, i) -> new TmsRouteRow(
            rs.getString("id"), rs.getString("dispatch_id"), rs.getString("route_mode"),
            rs.getBigDecimal("total_distance_km"), rs.getInt("total_duration_min"),
            rs.getString("optimize_strategy"), rs.getBigDecimal("optimize_score"),
            rs.getBigDecimal("threshold_deviation_km"));

    public static final RowMapper<TmsRouteStopRow> ROUTE_STOP_MAPPER = (rs, i) -> new TmsRouteStopRow(
            rs.getString("id"), rs.getString("route_id"), rs.getInt("seq"),
            rs.getString("stop_type"), rs.getString("order_id"), rs.getString("address"),
            rs.getString("city"), rs.getBigDecimal("lat"), rs.getBigDecimal("lng"),
            rs.getTimestamp("planned_arrive_at"), rs.getTimestamp("planned_leave_at"),
            rs.getTimestamp("actual_arrive_at"), rs.getTimestamp("actual_leave_at"),
            rs.getString("geofence_id"));

    public static final RowMapper<TmsSegmentRow> SEGMENT_MAPPER = (rs, i) -> new TmsSegmentRow(
            rs.getString("id"), rs.getString("dispatch_id"), rs.getInt("seq"),
            rs.getString("segment_type"), rs.getString("transport_mode"),
            rs.getString("carrier_id"), rs.getString("vehicle_id"), rs.getString("driver_id"),
            rs.getInt("from_stop_seq"), rs.getInt("to_stop_seq"),
            rs.getBigDecimal("distance_km"), rs.getString("status"));

    public static final RowMapper<TmsPositionRow> POSITION_MAPPER = (rs, i) -> new TmsPositionRow(
            rs.getString("id"), rs.getString("shipment_id"), rs.getString("dispatch_id"),
            rs.getString("vehicle_id"), rs.getString("vehicle_no"), rs.getString("device_id"),
            (Long) rs.getObject("seq_no"), rs.getString("source"), rs.getTimestamp("event_time"),
            rs.getTimestamp("received_at"), rs.getBigDecimal("lat"), rs.getBigDecimal("lng"),
            rs.getBigDecimal("speed_kph"), (Integer) rs.getObject("direction"),
            rs.getBigDecimal("mileage_km"), (Boolean) rs.getObject("acc_on"),
            rs.getBoolean("is_backfill"), rs.getBoolean("is_post_delivery"),
            rs.getString("idempotency_key"));

    public static final RowMapper<TmsGeofenceRow> GEOFENCE_MAPPER = (rs, i) -> new TmsGeofenceRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("site_id"), rs.getString("fence_type"), rs.getString("purpose"),
            rs.getBigDecimal("center_lat"), rs.getBigDecimal("center_lng"),
            (Integer) rs.getObject("radius_m"), rs.getString("polygon"), rs.getInt("priority"),
            rs.getBoolean("alert_on_enter"), rs.getBoolean("alert_on_exit"),
            rs.getInt("debounce_minutes"), rs.getString("status"), rs.getInt("version"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<TmsAlertRow> ALERT_MAPPER = (rs, i) -> new TmsAlertRow(
            rs.getString("id"), rs.getString("shipment_id"), rs.getString("dispatch_id"),
            rs.getString("vehicle_id"), rs.getString("driver_id"), rs.getString("alert_type"),
            rs.getString("severity"), rs.getString("geofence_id"), rs.getTimestamp("occurred_at"),
            rs.getBigDecimal("lat"), rs.getBigDecimal("lng"),
            rs.getBigDecimal("threshold_value"), rs.getBigDecimal("actual_value"),
            rs.getString("status"), rs.getString("acked_by"), rs.getTimestamp("acked_at"),
            rs.getString("exception_id"), rs.getTimestamp("closed_at"), rs.getString("dedup_key"),
            rs.getString("remark"), rs.getInt("version"), rs.getTimestamp("created_at"));

    public static final RowMapper<TmsTemperatureRow> TEMPERATURE_MAPPER = (rs, i) ->
            new TmsTemperatureRow(rs.getString("id"), rs.getString("shipment_id"),
                    rs.getString("device_id"), rs.getString("position_id"),
                    rs.getTimestamp("event_time"), rs.getBigDecimal("temperature_c"),
                    rs.getBigDecimal("humidity_pct"), rs.getBigDecimal("temp_min_c"),
                    rs.getBigDecimal("temp_max_c"), rs.getBoolean("is_excursion"),
                    rs.getBoolean("is_sampled"));

    public static final RowMapper<FreightRuleRow> RULE_MAPPER = (rs, i) -> new FreightRuleRow(
            rs.getString("id"), rs.getString("rule_code"), rs.getString("rule_name"),
            rs.getInt("rule_version"), rs.getString("direction"), rs.getString("party_id"),
            rs.getString("party_name"), rs.getString("contract_id"),
            rs.getString("legal_entity_id"), rs.getString("lane_id"),
            rs.getString("transport_mode"), rs.getString("vehicle_type"),
            rs.getString("goods_category"), rs.getString("freight_mode"),
            rs.getString("stair_mode"), rs.getBigDecimal("volume_weight_ratio"),
            rs.getBigDecimal("min_charge"), rs.getString("currency"), rs.getString("tax_code"),
            rs.getBigDecimal("tax_rate"), localDate(rs.getDate("effective_from")),
            localDate(rs.getDate("effective_to")), rs.getInt("priority"),
            rs.getString("status"), rs.getTimestamp("published_at"),
            rs.getString("published_by"), rs.getString("replaced_by_rule_id"),
            rs.getInt("version"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<FreightRateRow> RATE_MAPPER = (rs, i) -> new FreightRateRow(
            rs.getString("id"), rs.getString("rule_id"), rs.getInt("seq"),
            rs.getBigDecimal("lower_bound"), rs.getBigDecimal("upper_bound"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("base_charge"),
            rs.getString("rate_unit"));

    public static final RowMapper<FreightSurchargeRow> SURCHARGE_MAPPER = (rs, i) ->
            new FreightSurchargeRow(rs.getString("id"), rs.getString("rule_id"),
                    rs.getInt("seq"), rs.getString("surcharge_type"),
                    rs.getString("calc_method"), rs.getBigDecimal("rate"),
                    (Integer) rs.getObject("free_minutes"),
                    (Integer) rs.getObject("free_stops"), rs.getBigDecimal("min_amount"),
                    rs.getBigDecimal("max_amount"), rs.getBoolean("is_taxable"));

    public static final RowMapper<FreightCalcRow> CALC_MAPPER = (rs, i) -> new FreightCalcRow(
            rs.getString("id"), rs.getString("calc_no"), rs.getString("calc_unique_key"),
            rs.getString("direction"), rs.getString("order_id"), rs.getString("shipment_id"),
            rs.getString("dispatch_id"), rs.getString("party_id"), rs.getString("party_name"),
            rs.getString("contract_id"), rs.getString("legal_entity_id"), rs.getString("rule_id"),
            rs.getInt("rule_version"), rs.getString("rate_snapshot"),
            rs.getString("input_snapshot"), localDate(rs.getDate("bill_date")),
            rs.getBigDecimal("actual_weight_kg"), rs.getBigDecimal("volume_m3"),
            rs.getBigDecimal("chargeable_weight_kg"), rs.getBigDecimal("distance_km"),
            rs.getBigDecimal("base_amount"), rs.getBigDecimal("min_charge_adjust"),
            rs.getBigDecimal("surcharge_amount"), rs.getBigDecimal("discount_amount"),
            rs.getBigDecimal("untaxed_amount"), rs.getBigDecimal("tax_rate"),
            rs.getBigDecimal("tax_amount"), rs.getBigDecimal("total_amount"),
            rs.getString("currency"), rs.getString("status"), rs.getString("calc_source"),
            rs.getTimestamp("confirmed_at"), rs.getString("confirmed_by"),
            rs.getString("void_reason"), rs.getInt("version"), rs.getTimestamp("created_at"));

    public static final RowMapper<FreightCalcLineRow> CALC_LINE_MAPPER = (rs, i) ->
            new FreightCalcLineRow(rs.getString("id"), rs.getString("calc_id"),
                    rs.getInt("seq"), rs.getString("line_type"), rs.getString("description"),
                    rs.getBigDecimal("quantity"), rs.getString("unit"),
                    rs.getBigDecimal("unit_price"), rs.getBigDecimal("rate"),
                    rs.getBigDecimal("amount"), rs.getString("formula"),
                    rs.getBoolean("is_taxable"));

    public static final RowMapper<FreightReconRow> RECON_MAPPER = (rs, i) -> new FreightReconRow(
            rs.getString("id"), rs.getString("recon_no"), rs.getString("direction"),
            rs.getString("party_id"), rs.getString("party_name"),
            rs.getString("legal_entity_id"), localDate(rs.getDate("period_start")),
            localDate(rs.getDate("period_end")), rs.getString("currency"),
            rs.getInt("line_count"), rs.getInt("matched_count"), rs.getInt("diff_count"),
            rs.getBigDecimal("our_amount"), rs.getBigDecimal("party_amount"),
            rs.getBigDecimal("variance_amount"), rs.getBigDecimal("variance_rate"),
            rs.getBigDecimal("write_off_amount"), rs.getString("status"),
            rs.getString("post_status"), rs.getString("ar_ref"), rs.getString("ap_ref"),
            rs.getString("settlement_id"), rs.getString("import_batch_id"),
            rs.getTimestamp("confirmed_at"), rs.getString("confirmed_by"),
            rs.getInt("version"), rs.getTimestamp("created_at"));

    public static final RowMapper<FreightReconLineRow> RECON_LINE_MAPPER = (rs, i) ->
            new FreightReconLineRow(rs.getString("id"), rs.getString("recon_id"),
                    rs.getString("line_key"), rs.getString("calc_id"),
                    rs.getString("shipment_id"), rs.getString("shipment_no"),
                    rs.getString("external_waybill_no"), localDate(rs.getDate("ship_date")),
                    rs.getBigDecimal("our_amount"), rs.getBigDecimal("party_amount"),
                    rs.getBigDecimal("diff_amount"), rs.getString("diff_type"),
                    rs.getString("resolution"), rs.getString("resolution_note"),
                    rs.getString("resolved_by"), rs.getTimestamp("resolved_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
