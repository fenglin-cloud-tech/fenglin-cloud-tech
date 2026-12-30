package com.fenglin.cloud.pm.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 施工进度计量接口对象：工程量清单、进度填报、形象进度、变更签证、月度计量与分包结算。
 * 金额 DECIMAL(20,2)，工程量 DECIMAL(18,4)，比例为小数口径（0.05 = 5%），计量期 yyyy-MM。
 */
public final class PmConstructionDtos {

    private PmConstructionDtos() {
    }

    // ---------------------------------------------------------------- 工程量清单

    /**
     * 项目记录，作为项目管理域内部传递的数据载体。
     */
    public record BoqItem(String id, String projectId, String wbsId, String itemCode, String name,
                          String unit, BigDecimal contractQuantity, BigDecimal unitPrice,
                          BigDecimal amount, BigDecimal changeQuantity,
                          BigDecimal measuredQuantity, BigDecimal remainingQuantity,
                          BigDecimal measuredPercent, String status, String remark,
                          String createdAt, String updatedAt) {
    }

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record BoqItemRequest(String wbsId, @NotBlank String itemCode, @NotBlank String name, @NotBlank String unit,
                                 BigDecimal quantity, BigDecimal unitPrice, String remark) {
    }

    // ---------------------------------------------------------------- 进度填报

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record WbsProgress(String id, String projectId, String wbsId, String wbsCode,
                              String wbsName, String period, BigDecimal reportedPercent,
                              BigDecimal cumulativePercent, String description, String status,
                              String statusLabel, String reporterId, String reporterName,
                              String approver, String submittedAt, String approvedAt,
                              String rejectReason, String createdAt, String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record WbsProgressRequest(@NotBlank String wbsId, String period, BigDecimal reportedPercent,
                                     String description) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record VisualProgress(String id, String projectId, String period, String milestoneId,
                                 String nodeName, BigDecimal plannedPercent,
                                 BigDecimal actualPercent, String description, String status,
                                 String statusLabel, String reporterName, String confirmedBy,
                                 String confirmedAt, String createdAt, String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record VisualProgressRequest(String period, String milestoneId, @NotBlank String nodeName,
                                        BigDecimal plannedPercent, BigDecimal actualPercent,
                                        String description) {
    }

    // ---------------------------------------------------------------- 变更签证

    /**
     * 订单记录，作为项目管理域内部传递的数据载体。
     */
    public record ChangeOrder(String id, String projectId, String changeNo, String changeType,
                              String changeTypeLabel, String title, String reason,
                              String boqItemId, String boqItemName, BigDecimal quantityDelta,
                              BigDecimal amount, BigDecimal measuredQuantity, String status,
                              String statusLabel, String requesterId, String requesterName,
                              String approver, String decidedAt, String decisionNote,
                              String createdAt, String updatedAt) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record ChangeOrderRequest(String changeType, @NotBlank String title, String reason,
                                     String boqItemId, BigDecimal quantityDelta,
                                     BigDecimal amount) {
    }

    // ---------------------------------------------------------------- 月度计量

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record MeasurementLineInput(String boqItemId, String changeOrderId,
                                       BigDecimal currentQuantity, String remark) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record MeasurementLine(String id, String boqItemId, String boqItemCode,
                                  String boqItemName, String changeOrderId, String sourceType,
                                  BigDecimal currentQuantity, BigDecimal cumulativeQuantity,
                                  BigDecimal unitPrice, BigDecimal amount, String remark) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record MeasurementSheetRequest(@NotBlank String projectId, String contractId, String period,
                                          String measurementDate, BigDecimal retentionRate,
                                          String remark, List<MeasurementLineInput> lines) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record MeasurementSheet(String id, String projectId, String projectNo,
                                   String contractId, String sheetNo, String period,
                                   String measurementDate, BigDecimal boqAmount,
                                   BigDecimal changeAmount, BigDecimal grossAmount,
                                   BigDecimal retentionRate, BigDecimal retentionAmount,
                                   BigDecimal payableAmount, String status, String statusLabel,
                                   String submittedBy, String submittedAt, String approvedBy,
                                   String approvedAt, String rejectReason, String remark,
                                   List<MeasurementLine> lines, String createdAt,
                                   String updatedAt) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record OutputValue(String projectId, String projectNo, String contractId,
                              BigDecimal contractAmount, BigDecimal budgetAmount,
                              BigDecimal approvedChangeAmount, BigDecimal boqAmount,
                              BigDecimal measuredBoqAmount, BigDecimal measuredChangeAmount,
                              BigDecimal cumulativeMeasuredAmount,
                              BigDecimal retentionAmount, BigDecimal payableAmount,
                              BigDecimal measuredPercent, BigDecimal wbsProgress,
                              BigDecimal visualProgress, BigDecimal subcontractAmount,
                              BigDecimal subcontractMeasuredAmount,
                              BigDecimal subcontractSettledAmount,
                              BigDecimal subcontractPayableAmount, List<BoqItem> boqItems) {
    }

    // ---------------------------------------------------------------- 分包

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record SubcontractRequest(String subcontractNo, String contractId, String supplierId,
                                     @NotBlank String supplierName, @NotBlank String name, BigDecimal contractAmount,
                                     BigDecimal retentionRate, String signedOn, String remark) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record Subcontract(String id, String projectId, String subcontractNo, String contractId,
                              String supplierId, String supplierName, String name,
                              BigDecimal contractAmount, BigDecimal retentionRate,
                              BigDecimal measuredAmount, BigDecimal settledAmount,
                              BigDecimal remainingAmount, String signedOn, String status,
                              String statusLabel, String remark, String createdAt,
                              String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record SubcontractMeasurementRequest(String period, BigDecimal quantity,
                                                BigDecimal amount, String measuredOn,
                                                String remark) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record SubcontractMeasurement(String id, String projectId, String subcontractId,
                                         String measureNo, String period, BigDecimal quantity,
                                         BigDecimal amount, BigDecimal retentionAmount,
                                         BigDecimal payableAmount, String status,
                                         String statusLabel, String measuredOn, String remark,
                                         String createdAt, String updatedAt) {
    }

    /**
     * 项目管理请求体，字段与契约 schema 一一对应。
     */
    public record SubcontractSettlementRequest(String subcontractId, String period,
                                               BigDecimal amount, BigDecimal deductionAmount,
                                               BigDecimal retentionRate, String remark) {
    }

    /**
     * 项目管理记录，作为项目管理域内部传递的数据载体。
     */
    public record SubcontractSettlement(String id, String projectId, String subcontractId,
                                        String settlementNo, String period, BigDecimal amount,
                                        BigDecimal deductionAmount, BigDecimal retentionAmount,
                                        BigDecimal payableAmount, String status,
                                        String statusLabel, String confirmedBy,
                                        String confirmedAt, String remark, String createdAt,
                                        String updatedAt) {
    }
}
