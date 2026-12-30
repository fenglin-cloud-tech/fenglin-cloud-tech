package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 物流运输闭环 MVP 接口对象：SCM-V01a 运输订单、SCM-V01b 调度派车、
 * SCM-V02 轨迹围栏温控、SCM-V03 运费计费对账。
 * 字段与 docs/vertical-prd/contracts/logistics.openapi.yaml 对齐（camelCase）。
 */
public final class ScmTmsDtos {

    private ScmTmsDtos() {
    }

    // ---------------------------------------------------------------- SCM-V01a 运输订单

    public record TmsAddress(String siteId, String address, String city, BigDecimal lat,
                             BigDecimal lng, String contact, String phone) {
    }

    public record TmsOrderLineInput(String sourceType, String sourceRef, String materialId,
                                    String materialCode, String materialName, String unit,
                                    BigDecimal quantity, BigDecimal unitWeight,
                                    BigDecimal unitVolume, Integer packageCount, BigDecimal weight,
                                    BigDecimal volume, String goodsNote, Boolean tempRequired) {
    }

    public record TmsOrderRequest(String sourceType, String sourceRef, String legalEntityId,
                                  String regionId, @NotBlank String siteId, @NotBlank String customerId,
                                  String customerName, String contractId,
                                  String customerContactName, String customerContactPhone,
                                  TmsAddress origin, TmsAddress destination,
                                  String requiredPickupAt, String requiredDeliveryAt,
                                  Boolean isTimeoutAccepted, Boolean isTempControlled,
                                  BigDecimal tempMinC, BigDecimal tempMaxC, String freightMode,
                                  String carrierId, Boolean podRequired, String remark,
                                  List<TmsOrderLineInput> lines) {
    }

    public record TmsOrderLine(String id, int lineNo, String sourceType, String sourceRef,
                               String materialId, String materialCode, String materialName,
                               String unit, BigDecimal quantity, BigDecimal unitWeight,
                               BigDecimal unitVolume, int packageCount, BigDecimal weight,
                               BigDecimal volume, String goodsNote, boolean tempRequired,
                               boolean isSplitOut) {
    }

    public record TmsOrder(String id, String orderNo, String sourceType, String sourceRef,
                           String legalEntityId, String regionId, String siteId, String customerId,
                           String customerName, String contractId, String customerContactName,
                           String customerContactPhone, String originAddress, String originCity,
                           String destAddress, String destCity, String requiredPickupAt,
                           String requiredDeliveryAt, boolean isTimeoutAccepted,
                           boolean isTempControlled, BigDecimal tempMinC, BigDecimal tempMaxC,
                           String freightMode, String freightRuleId, String carrierId,
                           String carrierName, String laneId, boolean podRequired,
                           BigDecimal totalQuantity, BigDecimal totalWeight, BigDecimal totalVolume,
                           int packageCount, BigDecimal chargeableWeight,
                           BigDecimal freightEstimateAmount, String planId, String planNo,
                           String shipmentId, String shipmentNo, String parentOrderId,
                           String status, String statusLabel, String submittedAt,
                           String confirmedAt, String dispatchedAt, String deliveredAt,
                           String receiver, String cancelledAt, String cancelReason,
                           String remark, int version, String createdAt, String updatedAt) {
    }

    public record TmsOrderDetail(TmsOrder order, List<TmsOrderLine> lines,
                                 ScmLogisticsDtos.Shipment shipment) {
    }

    public record TmsOrderPage(List<TmsOrder> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    public record TmsConfirmRequest(String carrierId, String laneId, String planDate,
                                    String expectedArrival, BigDecimal vehicleCapacity,
                                    Integer version) {
    }

    public record TmsCancelRequest(String reason, Boolean cancelPlan, Integer version) {
    }

    public record TmsSplitRequest(List<String> lineIds, String splitReason, Integer version) {
    }

    public record TmsVersionRequest(Integer version) {
    }

    // ---------------------------------------------------------------- SCM-V01b 调度与派车

    public record TmsDispatchLine(String id, String orderId, String orderNo, int lineNo,
                                  String planId, String shipmentId, String shipmentNo,
                                  int pickupSeq, int deliverySeq, BigDecimal weight,
                                  BigDecimal volume, int packageCount, String status,
                                  boolean assignmentSynced) {
    }

    public record TmsRouteStop(String id, int seq, String stopType, String orderId,
                               String address, String city, BigDecimal lat, BigDecimal lng,
                               String plannedArriveAt, String plannedLeaveAt,
                               String actualArriveAt, String actualLeaveAt) {
    }

    public record TmsSegment(String id, int seq, String segmentType, String transportMode,
                             String carrierId, String vehicleId, String driverId,
                             int fromStopSeq, int toStopSeq, BigDecimal distanceKm,
                             String status) {
    }

    public record TmsRoute(String id, String dispatchId, String routeMode,
                           BigDecimal totalDistanceKm, int totalDurationMin,
                           String optimizeStrategy, BigDecimal optimizeScore,
                           BigDecimal thresholdDeviationKm) {
    }

    public record TmsDispatch(String id, String dispatchNo, String legalEntityId, String regionId,
                              String siteId, String fleetId, String dispatchDate, String routeMode,
                              String vehicleId, String vehicleNo, String driverId,
                              String driverName, String driverShiftId, String carrierId,
                              boolean isOutsourced, String windowStart, String windowEnd,
                              BigDecimal plannedDistanceKm, BigDecimal actualDistanceKm,
                              Integer plannedMinutes, Integer drivingMinutes, Integer idleMinutes,
                              Integer waitingMinutes, BigDecimal loadWeight, BigDecimal loadVolume,
                              BigDecimal loadRate, String tripStartedAt, String tripCompletedAt,
                              String status, String statusLabel, int reassignCount,
                              String overrideBy, String overrideReason, String cancelledAt,
                              String cancelReason, String remark, int version, String createdAt,
                              String updatedAt) {
    }

    public record TmsDispatchDetail(TmsDispatch dispatch, List<TmsDispatchLine> lines,
                                    TmsRoute route, List<TmsRouteStop> stops,
                                    List<TmsSegment> segments) {
    }

    public record TmsDispatchPage(List<TmsDispatch> items, int total, int page, int size) {
    }

    public record TmsDispatchRequest(List<String> orderIds, String dispatchDate, String vehicleId,
                                     String driverId, String routeMode, String windowStart,
                                     String windowEnd, String remark) {
    }

    public record TmsAssignRequest(@NotBlank String vehicleId, @NotBlank String driverId, String driverShiftId,
                                   String windowStart, String windowEnd, Boolean override,
                                   Integer version) {
    }

    public record TmsReassignRequest(String newVehicleId, String newDriverId, @NotBlank String reason,
                                     Integer version) {
    }

    public record TmsStartRequest(BigDecimal startOdometerKm, String startedAt, Integer version) {
    }

    public record TmsCompleteRequest(BigDecimal endOdometerKm, String completedAt,
                                     Integer waitingMinutes, Integer idleMinutes,
                                     Boolean goodsDamage, Integer version) {
    }

    public record TmsAdjustRequest(BigDecimal actualDistanceKm, Integer drivingMinutes,
                                    @NotBlank String reason, Integer version) {
    }

    public record TmsVehicle(String id, String vehicleNo, String assetId, String vehicleType,
                             boolean isRefrigerated, BigDecimal tempMinC, BigDecimal tempMaxC,
                             BigDecimal ratedWeightKg, BigDecimal ratedVolumeM3,
                             BigDecimal maxLoadRate, String ownerType, String carrierId,
                             String deviceId, String siteId, String status,
                             String nextMaintenanceAt, int version, String createdAt,
                             String updatedAt) {
    }

    public record TmsVehicleRequest(@NotBlank String vehicleNo, String assetId, String vehicleType,
                                    Boolean isRefrigerated, BigDecimal tempMinC,
                                    BigDecimal tempMaxC, BigDecimal ratedWeightKg,
                                    BigDecimal ratedVolumeM3, BigDecimal maxLoadRate,
                                    String ownerType, String carrierId, String deviceId,
                                    @NotBlank String siteId, String status, String nextMaintenanceAt,
                                    Integer version) {
    }

    public record TmsDriverShift(String id, String driverId, String driverName, String shiftDate,
                                 String startAt, String endAt, String shiftType, String vehicleId,
                                 String driverLicenseType, String qualificationValidTo,
                                 int maxDrivingMinutes, int maxContinuousMinutes, String status,
                                 int version, String createdAt, String updatedAt) {
    }

    public record TmsDriverShiftRequest(@NotBlank String driverId, String driverName, String shiftDate,
                                        String startAt, String endAt, String shiftType,
                                        String vehicleId, String driverLicenseType,
                                        String qualificationValidTo, Integer maxDrivingMinutes,
                                        Integer maxContinuousMinutes) {
    }

    public record TmsOptimizeRequest(List<String> orderIds, String siteId, String planDate,
                                     Boolean preferSelfOwned, Integer maxCandidates) {
    }

    public record TmsCandidateStop(int seq, String stopType, String orderId, String city) {
    }

    public record TmsCandidate(String vehicleId, String vehicleNo, String vehicleType,
                               String driverId, String driverName, String driverShiftId,
                               BigDecimal score, BigDecimal plannedDistanceKm, int plannedMinutes,
                               BigDecimal estimatedCost, BigDecimal loadRate,
                               List<String> warnings, List<TmsCandidateStop> stopSequence) {
    }

    public record TmsRejectedCandidate(String vehicleId, String vehicleNo, String reasonCode,
                                       String reason) {
    }

    public record TmsOptimizeResult(List<TmsCandidate> candidates,
                                    List<TmsRejectedCandidate> rejected, int cacheTtlSeconds) {
    }

    // ---------------------------------------------------------------- SCM-V02 轨迹、围栏、温控

    public record TmsTelemetryPoint(Long seqNo, String eventTime, BigDecimal lat, BigDecimal lng,
                                    BigDecimal speedKph, Integer direction, BigDecimal mileageKm,
                                    Boolean accOn, BigDecimal temperatureC, BigDecimal humidityPct,
                                    Boolean isBackfill, String shipmentId) {
    }

    public record TmsTelemetryRequest(String source, String deviceId, String batchId,
                                      List<TmsTelemetryPoint> points) {
    }

    public record TmsTelemetryPointResult(Long seqNo, boolean accepted, String shipmentId,
                                          List<String> alertIds, boolean backfill, String reason) {
    }

    public record TmsTelemetryResult(int accepted, int duplicated, int rejected,
                                     List<TmsTelemetryPointResult> results, boolean gapDetected,
                                     Long lastSeqNo) {
    }

    public record TmsTrackNode(String nodeType, String nodeTypeLabel, String location,
                               String description, String operator, String nodeTime) {
    }

    public record TmsTrackPoint(String eventTime, BigDecimal lat, BigDecimal lng,
                                BigDecimal speedKph, boolean isBackfill) {
    }

    public record TmsGpsLostWindow(String from, String to) {
    }

    public record TmsTrackSummary(BigDecimal distanceKm, int durationMinutes,
                                  BigDecimal maxSpeedKph, int stopCount, int stopMinutes,
                                  List<TmsGpsLostWindow> gpsLostWindows, int excursionCount) {
    }

    public record TmsTrackResponse(String shipmentId, String shipmentNo, String vehicleNo,
                                   List<TmsTrackNode> nodes, List<TmsTrackPoint> points,
                                   TmsTrackSummary summary, boolean truncated, String detailUrl) {
    }

    public record TmsTemperaturePoint(String eventTime, BigDecimal temperatureC,
                                      BigDecimal humidityPct, boolean isExcursion,
                                      boolean isSampled) {
    }

    public record TmsExcursionWindow(String from, String to, BigDecimal minC, BigDecimal maxC) {
    }

    public record TmsTemperatureResponse(String shipmentId, String shipmentNo, BigDecimal minC,
                                         BigDecimal maxC, BigDecimal avgC, int excursionCount,
                                         List<TmsExcursionWindow> excursionWindows,
                                         List<TmsTemperaturePoint> points) {
    }

    public record TmsGeofence(String id, String code, String name, String siteId,
                              String fenceType, String purpose, BigDecimal centerLat,
                              BigDecimal centerLng, Integer radiusM, List<List<BigDecimal>> polygon,
                              int priority, boolean alertOnEnter, boolean alertOnExit,
                              int debounceMinutes, String status, BigDecimal areaSqm, int version,
                              String createdAt, String updatedAt) {
    }

    public record TmsGeofenceRequest(@NotBlank String code, @NotBlank String name, @NotBlank String siteId,
                                     String fenceType, String purpose, BigDecimal centerLat, BigDecimal centerLng,
                                     Integer radiusM, List<List<BigDecimal>> polygon, Integer priority,
                                     Boolean alertOnEnter, Boolean alertOnExit, Integer debounceMinutes) {
    }

    public record TmsAlert(String id, String shipmentId, String dispatchId, String vehicleId,
                           String driverId, String alertType, String alertTypeLabel,
                           String severity, String geofenceId, String occurredAt,
                           BigDecimal lat, BigDecimal lng, BigDecimal thresholdValue,
                           BigDecimal actualValue, String status, String statusLabel,
                           String ackedBy, String ackedAt, String exceptionId, String closedAt,
                           String remark, String createdAt) {
    }

    public record TmsAlertPage(List<TmsAlert> items, int total, int page, int size) {
    }

    public record TmsAlertActionRequest(String remark, BigDecimal claimAmount) {
    }

    // ---------------------------------------------------------------- SCM-V03 计费与对账

    public record FreightRateInput(Integer seq, BigDecimal lowerBound, BigDecimal upperBound,
                                   BigDecimal unitPrice, BigDecimal baseCharge, String rateUnit) {
    }

    public record FreightSurchargeInput(Integer seq, String surchargeType, String calcMethod,
                                       BigDecimal rate, Integer freeMinutes, Integer freeStops,
                                       BigDecimal minAmount, BigDecimal maxAmount,
                                       Boolean isTaxable) {
    }

    public record FreightRuleRequest(@NotBlank String ruleCode, @NotBlank String ruleName, String direction,
                                     @NotBlank String partyId, String partyName, String contractId,
                                     String legalEntityId, String laneId, String transportMode,
                                     String vehicleType, String goodsCategory, String freightMode,
                                     String stairMode, BigDecimal volumeWeightRatio,
                                     BigDecimal minCharge, String currency, String taxCode,
                                     BigDecimal taxRate, String effectiveFrom, String effectiveTo,
                                     Integer priority, Integer version) {
    }

    public record FreightRate(String id, int seq, BigDecimal lowerBound, BigDecimal upperBound,
                              BigDecimal unitPrice, BigDecimal baseCharge, String rateUnit) {
    }

    public record FreightSurcharge(String id, int seq, String surchargeType, String calcMethod,
                                   BigDecimal rate, Integer freeMinutes, Integer freeStops,
                                   BigDecimal minAmount, BigDecimal maxAmount, boolean isTaxable) {
    }

    public record FreightRule(String id, String ruleCode, String ruleName, int ruleVersion,
                              String direction, String partyId, String partyName,
                              String contractId, String legalEntityId, String laneId,
                              String transportMode, String vehicleType, String goodsCategory,
                              String freightMode, String stairMode, BigDecimal volumeWeightRatio,
                              BigDecimal minCharge, String currency, String taxCode,
                              BigDecimal taxRate, String effectiveFrom, String effectiveTo,
                              int priority, String status, String publishedAt,
                              String publishedBy, String replacedByRuleId, int version,
                              String createdAt, String updatedAt) {
    }

    public record FreightRuleDetail(FreightRule rule, List<FreightRate> rates,
                                    List<FreightSurcharge> surcharges) {
    }

    public record FreightCalcRequest(String shipmentId, String orderId, String direction,
                                     String partyId, Boolean dryRun, String billDate,
                                     BigDecimal distanceKm, Integer waitingMinutes,
                                     Integer loadingStops, Boolean tempControlled,
                                     BigDecimal weightKg, BigDecimal volumeM3,
                                     BigDecimal tempMinC, BigDecimal tempMaxC) {
    }

    public record FreightCalcLine(String id, int seq, String lineType, String description,
                                  BigDecimal quantity, String unit, BigDecimal unitPrice,
                                  BigDecimal rate, BigDecimal amount, String formula,
                                  boolean isTaxable) {
    }

    public record FreightCalc(String id, String calcNo, String direction, String orderId,
                              String shipmentId, String dispatchId, String partyId,
                              String partyName, String legalEntityId, String ruleId,
                              int ruleVersion, String billDate, BigDecimal actualWeightKg,
                              BigDecimal volumeM3, BigDecimal chargeableWeightKg,
                              BigDecimal distanceKm, BigDecimal baseAmount,
                              BigDecimal minChargeAdjust, BigDecimal surchargeAmount,
                              BigDecimal discountAmount, BigDecimal untaxedAmount,
                              BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount,
                              String currency, String status, String calcSource,
                              String confirmedAt, String confirmedBy, String voidReason,
                              int version, String createdAt) {
    }

    public record FreightCalcDetail(FreightCalc calc, List<FreightCalcLine> lines,
                                    boolean balanced, BigDecimal linesSum) {
    }

    public record FreightCalcPage(List<FreightCalc> items, int total, int page, int size) {
    }

    public record FreightAdjustRequest(BigDecimal adjustAmount, String reason) {
    }

    public record FreightVoidRequest(String reason) {
    }

    public record FreightReconImportLine(String shipmentNo, String externalWaybillNo,
                                         BigDecimal partyAmount) {
    }

    public record FreightReconRequest(String direction, @NotBlank String partyId, String partyName,
                                      String legalEntityId, String periodStart, String periodEnd,
                                      String currency, String importBatchId,
                                      List<FreightReconImportLine> lines) {
    }

    public record FreightReconLine(String id, String calcId, String shipmentId, String shipmentNo,
                                   String externalWaybillNo, String shipDate, BigDecimal ourAmount,
                                   BigDecimal partyAmount, BigDecimal diffAmount, String diffType,
                                   String resolution, String resolutionNote, String resolvedBy,
                                   String resolvedAt) {
    }

    public record FreightRecon(String id, String reconNo, String direction, String partyId,
                               String partyName, String legalEntityId, String periodStart,
                               String periodEnd, String currency, int lineCount, int matchedCount,
                               int diffCount, BigDecimal ourAmount, BigDecimal partyAmount,
                               BigDecimal varianceAmount, BigDecimal varianceRate,
                               BigDecimal writeOffAmount, String status, String postStatus,
                               String arRef, String apRef, String settlementId,
                               String confirmedAt, String confirmedBy, int version,
                               String createdAt) {
    }

    public record FreightReconDetail(FreightRecon recon, List<FreightReconLine> lines) {
    }

    public record FreightReconPage(List<FreightRecon> items, int total, int page, int size) {
    }

    public record FreightResolveRequest(String resolution, String note,
                                        List<String> attachmentRefs) {
    }

    public record FreightConfirmRequest(String confirmNote, Boolean postToFinance, Integer version) {
    }
}
