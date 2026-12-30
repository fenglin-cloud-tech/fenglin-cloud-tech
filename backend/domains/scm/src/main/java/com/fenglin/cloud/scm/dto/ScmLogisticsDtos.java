package com.fenglin.cloud.scm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 物流与运输（SCM-04）接口数据传输对象：
 * 字段与 ecosystem/contracts/openapi/scm.yaml 物流与运输部分一一对应。
 */
public final class ScmLogisticsDtos {

    private ScmLogisticsDtos() {
    }

    // ---------------------------------------------------------------- 承运商与线路

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Carrier(String id, String code, String name, String carrierType,
                          String carrierTypeLabel, String serviceLevel, String serviceLevelLabel,
                          String contactName, String contactPhone, String settlementCycle,
                          String currency, String status, String statusLabel, String remark,
                          int laneCount, String createdAt, String updatedAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record CarrierRequest(String code, @NotBlank String name, String carrierType, String serviceLevel,
                                 String contactName, String contactPhone, String settlementCycle,
                                 String status, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record CarrierLane(String id, String carrierId, String laneCode, String originCity,
                              String destinationCity, String transportMode, BigDecimal distanceKm,
                              BigDecimal transitHours, BigDecimal baseFreight,
                              BigDecimal pricePerKg, BigDecimal pricePerKm, BigDecimal minCharge,
                              String status, String createdAt, String updatedAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record CarrierLaneRequest(@NotBlank String laneCode, @NotBlank String originCity,
                                     @NotBlank String destinationCity, String transportMode, BigDecimal distanceKm,
                                     BigDecimal transitHours, BigDecimal baseFreight, BigDecimal pricePerKg,
                                     BigDecimal pricePerKm, BigDecimal minCharge, String status) {
    }

    // ---------------------------------------------------------------- 运输计划与配载

    /**
     * 传输记录，作为供应链域内部传递的数据载体。
     */
    public record TransportPlanLineInput(String sourceType, String sourceRef, String materialId,
                                         String materialCode, String materialName, String unit,
                                         BigDecimal quantity, BigDecimal weight,
                                         BigDecimal volume) {
    }

    /**
     * 传输请求体，字段与契约 schema 一一对应。
     */
    public record TransportPlanRequest(String carrierId, String laneId, @NotBlank String originWarehouseId,
                                       String originName, @NotBlank String destinationWarehouseId,
                                       String destinationName, String planDate,
                                       String expectedArrival, BigDecimal vehicleCapacity,
                                       String remark,
                                       List<TransportPlanLineInput> lines) {
    }

    /**
     * 传输记录，作为供应链域内部传递的数据载体。
     */
    public record TransportPlanLine(String id, int lineNo, String sourceType, String sourceRef,
                                    String materialId, String materialCode, String materialName,
                                    String unit, BigDecimal quantity, BigDecimal weight,
                                    BigDecimal volume) {
    }

    /**
     * 传输记录，作为供应链域内部传递的数据载体。
     */
    public record TransportPlan(String id, String planNo, String carrierId, String carrierName,
                                String laneId, String laneCode, String originWarehouseId,
                                String originName, String destinationWarehouseId,
                                String destinationName, String planDate, String expectedArrival,
                                String transportMode, String status, String statusLabel,
                                BigDecimal totalQuantity, BigDecimal totalWeight,
                                BigDecimal totalVolume, BigDecimal vehicleCapacity,
                                BigDecimal loadRate, BigDecimal estimatedFreight, String remark,
                                String createdBy, String dispatchedAt, String createdAt,
                                String updatedAt) {
    }

    /**
     * 传输明细记录，作为供应链域内部传递的数据载体。
     */
    public record TransportPlanDetail(TransportPlan plan, List<TransportPlanLine> lines,
                                      Shipment shipment) {
    }

    /**
     * 传输分页记录，作为供应链域内部传递的数据载体。
     */
    public record TransportPlanPage(List<TransportPlan> items, int total, int page, int size,
                                    Map<String, Integer> statusCounts) {
    }

    // ---------------------------------------------------------------- 运单与轨迹

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ShipmentLine(String id, int lineNo, String sourceType, String sourceRef,
                               String materialId, String materialCode, String materialName,
                               String unit, BigDecimal quantity, BigDecimal weight,
                               BigDecimal volume) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ShipmentTrack(String id, String nodeType, String nodeTypeLabel, String location,
                                String description, String operator, String nodeTime) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Shipment(String id, String shipmentNo, String planId, String planNo,
                           String carrierId, String carrierName, String laneId, String laneCode,
                           String originName, String destinationName, String transportMode,
                           String status, String statusLabel, String shipDate,
                           String expectedArrival, String departedAt, String deliveredAt,
                           String receiver, String driver, String vehicleNo,
                           BigDecimal totalQuantity, BigDecimal totalWeight, BigDecimal totalVolume,
                           BigDecimal freightAmount, BigDecimal deductionAmount,
                           BigDecimal payableAmount, String settlementId, boolean settled,
                           boolean onTime, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 明细记录，作为供应链域内部传递的数据载体。
     */
    public record ShipmentDetail(Shipment shipment, List<ShipmentLine> lines,
                                 List<ShipmentTrack> tracks,
                                 List<TransportException> exceptions) {
    }

    /**
     * 分页记录，作为供应链域内部传递的数据载体。
     */
    public record ShipmentPage(List<Shipment> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ShipmentTrackRequest(String nodeType, String location, String description,
                                       String nodeTime) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ShipmentDepartRequest(String driver, String vehicleNo, String location,
                                        String description) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ShipmentDeliverRequest(String receiver, String location, String description,
                                         String deliveredAt) {
    }

    /** 宿主契约增量：派车回写运单车辆/司机（SCM-V01b §11.3）。 */
    public record ShipmentAssignmentRequest(String driver, String vehicleNo, Integer version) {
    }

    // ---------------------------------------------------------------- 运费结算与对账

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record FreightSettlementLine(String id, String shipmentId, String shipmentNo,
                                        String shipDate, BigDecimal freightAmount,
                                        BigDecimal deductionAmount, BigDecimal carrierAmount,
                                        BigDecimal varianceAmount, boolean matched, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record FreightSettlement(String id, String settlementNo, String carrierId,
                                    String carrierName, String periodNo, String status,
                                    String statusLabel, String currency, int shipmentCount,
                                    int matchedCount, int mismatchCount, BigDecimal totalFreight,
                                    BigDecimal totalDeduction, BigDecimal payableAmount,
                                    BigDecimal varianceAmount, String preparedBy,
                                    String preparedAt, String reconciledAt, String confirmedAt,
                                    String remark, String createdAt, String updatedAt) {
    }

    /**
     * 明细记录，作为供应链域内部传递的数据载体。
     */
    public record FreightSettlementDetail(FreightSettlement settlement,
                                          List<FreightSettlementLine> lines) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record FreightSettlementRequest(String carrierId, String periodNo, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record FreightSettlementLineInput(String shipmentId, BigDecimal carrierAmount,
                                             String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record FreightReconcileRequest(List<FreightSettlementLineInput> lines,
                                          String remark) {
    }

    // ---------------------------------------------------------------- 运输异常与赔付

    /**
     * 传输记录，作为供应链域内部传递的数据载体。
     */
    public record TransportException(String id, String exceptionNo, String shipmentId,
                                     String shipmentNo, String carrierId, String carrierName,
                                     String exceptionType, String exceptionTypeLabel,
                                     String severity, String status, String statusLabel,
                                     String occurredAt, String description,
                                     BigDecimal claimAmount, BigDecimal compensationAmount,
                                     String claimStatus, String claimedAt, String closedAt,
                                     String handler, String createdAt, String updatedAt) {
    }

    /**
     * 传输请求体，字段与契约 schema 一一对应。
     */
    public record TransportExceptionRequest(String shipmentId, String exceptionType,
                                            String severity, String occurredAt,
                                            String description, BigDecimal claimAmount) {
    }

    /**
     * 传输请求体，字段与契约 schema 一一对应。
     */
    public record TransportClaimRequest(BigDecimal compensationAmount, String approvedReason,
                                        String decision) {
    }
}
