package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 需求计划与补货（SCM-05）接口数据传输对象：
 * 字段与 ecosystem/contracts/openapi/scm.yaml 需求计划与补货部分一一对应。
 */
public final class ScmReplenishmentDtos {

    private ScmReplenishmentDtos() {
    }

    // ---------------------------------------------------------------- 需求历史与预测

    public record DemandHistory(String id, String materialId, String materialCode,
                                String materialName, String unit, String warehouseId,
                                String warehouseName, String periodNo, BigDecimal demandQty,
                                String sourceType, String updatedAt) {
    }

    public record ForecastRunRequest(String periodNo, @NotBlank String warehouseId, String method,
                                     Integer windowPeriods, BigDecimal smoothingAlpha,
                                     String remark) {
    }

    public record ForecastLine(String id, int lineNo, String materialId, String materialCode,
                               String materialName, String unit, String warehouseId,
                               BigDecimal historyAvg, BigDecimal forecastQty, BigDecimal actualQty,
                               BigDecimal absoluteError, BigDecimal accuracyRate,
                               BigDecimal biasRate, String recalculatedAt) {
    }

    public record DemandForecast(String id, String forecastNo, String periodNo, String warehouseId,
                                 String warehouseName, String scope, String method,
                                 String methodLabel, int windowPeriods, BigDecimal smoothingAlpha,
                                 String status, String statusLabel, int itemCount,
                                 BigDecimal totalForecastQty, BigDecimal avgAccuracy,
                                 String runBy, String runAt, String confirmedBy,
                                 String confirmedAt, String remark, String createdAt,
                                 String updatedAt) {
    }

    public record DemandForecastDetail(DemandForecast forecast, List<ForecastLine> lines) {
    }

    public record DemandForecastPage(List<DemandForecast> items, int total, int page, int size,
                                     Map<String, Integer> statusCounts) {
    }

    // ---------------------------------------------------------------- 安全库存与服务水平

    public record SafetyStockPolicy(String id, String materialId, String materialCode,
                                    String materialName, String unit, String warehouseId,
                                    String warehouseName, BigDecimal serviceLevel,
                                    BigDecimal serviceLevelPercent, BigDecimal zScore,
                                    BigDecimal demandStdDev, BigDecimal leadTimeDays,
                                    BigDecimal safetyStock, BigDecimal reorderPoint,
                                    String calcBasis, String status, String updatedBy,
                                    String createdAt, String updatedAt) {
    }

    public record SafetyStockPolicyRequest(String materialId, @NotBlank String warehouseId,
                                           BigDecimal serviceLevel, BigDecimal leadTimeDays,
                                           String status) {
    }

    // ---------------------------------------------------------------- 补货策略

    public record ReplenishmentPolicy(String id, String policyNo, String materialId,
                                      String materialCode, String materialName, String unit,
                                      String warehouseId, String warehouseName, String policyType,
                                      String policyTypeLabel, BigDecimal minQty,
                                      BigDecimal maxQty, BigDecimal reorderPoint,
                                      BigDecimal orderQty, int leadTimeDays,
                                      BigDecimal safetyStock, String status, String remark,
                                      String createdAt, String updatedAt) {
    }

    public record ReplenishmentPolicyRequest(String materialId, @NotBlank String warehouseId,
                                             String policyType, BigDecimal minQty,
                                             BigDecimal maxQty, BigDecimal reorderPoint,
                                             BigDecimal orderQty, Integer leadTimeDays,
                                             BigDecimal safetyStock, String status,
                                             String remark) {
    }

    // ---------------------------------------------------------------- 补货与调拨建议

    public record ReplenishmentRunRequest(String periodNo, String warehouseId) {
    }

    public record ReplenishmentSuggestion(String id, String suggestionNo, String periodNo,
                                          String suggestionType, String suggestionTypeLabel,
                                          String materialId, String materialCode,
                                          String materialName, String unit, String warehouseId,
                                          String warehouseName, String sourceWarehouseId,
                                          String sourceWarehouseName, String policyId,
                                          String policyType, String forecastId,
                                          BigDecimal currentQty, BigDecimal availableQty,
                                          BigDecimal safetyStock, BigDecimal reorderPoint,
                                          BigDecimal suggestedQty, String suggestedDate,
                                          String priority, String priorityLabel, String status,
                                          String statusLabel, String reason, String eventId,
                                          String createdAt, String updatedAt) {
    }

    public record ReplenishmentRunResult(String periodNo, int suggestionCount, int createdCount,
                                         int updatedCount, int skippedCount, int eventCount,
                                         List<ReplenishmentSuggestion> items) {
    }

    // ---------------------------------------------------------------- 缺料与齐套预警

    public record ShortageScanRequest(String periodNo, String warehouseId) {
    }

    public record ShortageAlert(String id, String alertNo, String alertType,
                                String alertTypeLabel, String materialId, String materialCode,
                                String materialName, String unit, String warehouseId,
                                String warehouseName, String sourceType, String sourceRef,
                                BigDecimal requiredQty, BigDecimal availableQty,
                                BigDecimal shortageQty, String requiredDate,
                                BigDecimal kittingRate, String status, String statusLabel,
                                String detectedAt, String closedAt) {
    }

    public record ShortageScanResult(String periodNo, int alertCount, int createdCount,
                                     int updatedCount, int resolvedCount,
                                     List<ShortageAlert> items) {
    }
}
