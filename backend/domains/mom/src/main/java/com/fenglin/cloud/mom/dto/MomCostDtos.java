package com.fenglin.cloud.mom.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * MOM-V01 制造成本核算接口 DTO：标准成本、成本归集、结算、差异、在制与成本还原。
 */
public final class MomCostDtos {

    private MomCostDtos() {
    }

    // ---------------------------------------------------------------- 标准成本

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostStandardLineRequest(String element, String componentMaterialId,
                                          Integer operationSeq, String operationCode,
                                          BigDecimal quantity, BigDecimal rate, BigDecimal amount,
                                          String unit, String remark) {
    }

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostStandardRequest(@NotBlank String materialId, @NotBlank String plantId, String period,
                                      String currency, String description,
                                      List<CostStandardLineRequest> lines) {
    }

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostRollupRequest(@NotBlank String materialId, @NotBlank String plantId, String period,
                                    String currency, BigDecimal laborRate, BigDecimal overheadRate,
                                    String description) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostStandardLine(String id, int lineNo, String element, String costObject,
                                   String componentMaterialId, String componentMaterialCode,
                                   Integer operationSeq, String operationCode,
                                   String workCenterId, BigDecimal quantity, BigDecimal rate,
                                   BigDecimal amount, String unit, String remark) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostStandard(String id, String standardNo, String materialId, String materialCode,
                               String materialName, String plantId, String period, int version,
                               String status, String statusLabel, String source,
                               BigDecimal baseQty, BigDecimal materialCost, BigDecimal laborCost,
                               BigDecimal overheadCost, BigDecimal totalCost, String currency,
                               String description, String createdBy, String releasedBy,
                               String releasedAt, String createdAt,
                               List<CostStandardLine> lines) {
    }

    // ---------------------------------------------------------------- 实际成本归集

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostCollectRequest(@NotBlank String orderId, String element, String sourceType,
                                     @NotBlank String sourceRef, String componentMaterialId,
                                     BigDecimal quantity, String unit, BigDecimal rate,
                                     BigDecimal amount, String period, String currency,
                                     String remark) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostCollection(String id, String collectNo, String orderId, String orderNo,
                                 String materialId, String materialCode, String plantId,
                                 String period, String element, String sourceType,
                                 String sourceRef, String componentMaterialId,
                                 String componentMaterialCode, BigDecimal quantity, String unit,
                                 BigDecimal rate, BigDecimal amount, String currency,
                                 String collectedBy, String collectedAt, String remark) {
    }

    // ---------------------------------------------------------------- 成本结算 / 差异

    /**
     * 成本订单记录，作为生产制造域内部传递的数据载体。
     */
    public record CostRunOrder(String orderId, BigDecimal completedQty) {
    }

    /**
     * 成本请求体，字段与契约 schema 一一对应。
     */
    public record CostRunRequest(String period, String plantId, List<CostRunOrder> orders,
                                 String remark) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostVariance(String id, String settlementId, String orderId, String orderNo,
                               String period, String element, String varianceType,
                               String varianceTypeLabel, BigDecimal actualQty,
                               BigDecimal standardQty, BigDecimal actualRate,
                               BigDecimal standardRate, BigDecimal amount, boolean favorable,
                               String remark) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostSettlement(String id, String runId, String orderId, String orderNo,
                                 String materialId, String materialCode, String plantId,
                                 String period, BigDecimal orderQty, BigDecimal completedQty,
                                 BigDecimal openingWip, BigDecimal openingMaterial,
                                 BigDecimal openingLabor, BigDecimal openingOverhead,
                                 BigDecimal actualMaterial, BigDecimal actualLabor,
                                 BigDecimal actualOverhead, BigDecimal actualTotal,
                                 BigDecimal standardMaterial, BigDecimal standardLabor,
                                 BigDecimal standardOverhead, BigDecimal standardTotal,
                                 BigDecimal transferredMaterial, BigDecimal transferredLabor,
                                 BigDecimal transferredOverhead, BigDecimal transferredCost,
                                 BigDecimal closingWip, BigDecimal closingMaterial,
                                 BigDecimal closingLabor, BigDecimal closingOverhead,
                                 BigDecimal unitCost, BigDecimal varianceTotal, String standardId,
                                 String status, String statusLabel, String createdAt,
                                 List<CostVariance> variances) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostRun(String id, String runNo, String period, String plantId, String status,
                          String statusLabel, int orderCount, BigDecimal totalActual,
                          BigDecimal totalStandard, BigDecimal totalVariance,
                          BigDecimal totalTransferred, BigDecimal totalClosingWip,
                          String currency, String runBy, String runAt, String remark,
                          List<CostSettlement> settlements) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostVarianceReport(String orderId, String orderNo, String period,
                                     BigDecimal actualTotal, BigDecimal standardTotal,
                                     BigDecimal varianceTotal, List<CostVariance> variances) {
    }

    // ---------------------------------------------------------------- 在制品 / 成本还原

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record WipBalance(String id, String orderId, String orderNo, String materialId,
                             String materialCode, String plantId, String period,
                             BigDecimal openingWip, BigDecimal openingMaterial,
                             BigDecimal openingLabor, BigDecimal openingOverhead,
                             BigDecimal currentMaterial, BigDecimal currentLabor,
                             BigDecimal currentOverhead, BigDecimal currentTotal,
                             BigDecimal transferredMaterial, BigDecimal transferredLabor,
                             BigDecimal transferredOverhead, BigDecimal transferredCost,
                             BigDecimal closingWip, BigDecimal closingMaterial,
                             BigDecimal closingLabor, BigDecimal closingOverhead, String status,
                             String statusLabel, String runId, String updatedAt) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostRestorationLine(int level, String materialId, String materialCode,
                                      String materialName, String element, String elementLabel,
                                      BigDecimal quantity, BigDecimal unitCost,
                                      BigDecimal amount, String remark) {
    }

    /**
     * 成本记录，作为生产制造域内部传递的数据载体。
     */
    public record CostRestoration(String orderId, String orderNo, String materialId,
                                  String materialCode, String period, BigDecimal quantity,
                                  BigDecimal unitCost, BigDecimal totalCost,
                                  BigDecimal materialCost, BigDecimal laborCost,
                                  BigDecimal overheadCost, String standardId,
                                  List<CostRestorationLine> lines) {
    }
}
