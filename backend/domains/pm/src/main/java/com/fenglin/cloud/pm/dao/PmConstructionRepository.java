package com.fenglin.cloud.pm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 施工进度计量行模型与结果集映射：字段与 V5__construction_progress.sql 一一对应。
 * 业务 SQL 保留在各自服务中，此处只维护跨服务复用的行记录与映射器。
 */
public final class PmConstructionRepository {

    private PmConstructionRepository() {
    }

    /**
     * BoqRow 行模型。
     */
    public record BoqRow(String id, String projectId, String wbsId, String itemCode, String name,
                  String unit, BigDecimal contractQuantity, BigDecimal unitPrice, BigDecimal amount,
                  BigDecimal changeQuantity, BigDecimal measuredQuantity, String status,
                  String remark, String createdBy, Timestamp createdAt,
                  Timestamp updatedAt) {
    }

    /**
     * WbsProgressRow 行模型。
     */
    public record WbsProgressRow(String id, String projectId, String wbsId, String wbsCode,
                          String wbsName, String period, BigDecimal reportedPercent,
                          BigDecimal cumulativePercent, String description, String status,
                          String reporterId, String reporterName, String approver,
                          Timestamp submittedAt, Timestamp approvedAt,
                          String rejectReason, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * VisualProgressRow 行模型。
     */
    public record VisualProgressRow(String id, String projectId, String period, String milestoneId,
                             String nodeName, BigDecimal plannedPercent, BigDecimal actualPercent,
                             String description, String status, String reporterId,
                             String reporterName, String confirmedBy,
                             Timestamp confirmedAt, Timestamp createdAt,
                             Timestamp updatedAt) {
    }

    /**
     * ChangeOrderRow 行模型。
     */
    public record ChangeOrderRow(String id, String projectId, String changeNo, String changeType,
                          String title, String reason, String boqItemId, String boqItemName,
                          BigDecimal quantityDelta, BigDecimal amount,
                          BigDecimal measuredQuantity, String status, String requesterId,
                          String requesterName, String approver,
                          Timestamp decidedAt, String decisionNote,
                          Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MeasurementSheetRow 行模型。
     */
    public record MeasurementSheetRow(String id, String projectId, String projectNo, String contractId,
                               String sheetNo, String period, LocalDate measurementDate,
                               BigDecimal boqAmount, BigDecimal changeAmount,
                               BigDecimal grossAmount, BigDecimal retentionRate,
                               BigDecimal retentionAmount, BigDecimal payableAmount, String status,
                               String submittedBy, Timestamp submittedAt,
                               String approvedBy, Timestamp approvedAt,
                               String rejectReason, String remark, String createdBy,
                               Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MeasurementLineRow 行模型。
     */
    public record MeasurementLineRow(String id, String sheetId, String projectId, String boqItemId,
                              String boqItemCode, String boqItemName, String changeOrderId,
                              String sourceType, String lineKey, BigDecimal currentQuantity,
                              BigDecimal cumulativeQuantity, BigDecimal unitPrice,
                              BigDecimal amount, String remark) {
    }

    /**
     * SubcontractRow 行模型。
     */
    public record SubcontractRow(String id, String projectId, String subcontractNo, String contractId,
                          String supplierId, String supplierName, String name,
                          BigDecimal contractAmount, BigDecimal retentionRate,
                          BigDecimal measuredAmount, BigDecimal settledAmount, LocalDate signedOn,
                          String status, String remark, String createdBy,
                          Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * SubcontractMeasurementRow 行模型。
     */
    public record SubcontractMeasurementRow(String id, String projectId, String subcontractId,
                                     String measureNo, String period, BigDecimal quantity,
                                     BigDecimal amount, BigDecimal retentionAmount,
                                     BigDecimal payableAmount, String status, LocalDate measuredOn,
                                     String remark, String createdBy,
                                     Timestamp createdAt,
                                     Timestamp updatedAt) {
    }

    /**
     * SubcontractSettlementRow 行模型。
     */
    public record SubcontractSettlementRow(String id, String projectId, String subcontractId,
                                    String settlementNo, String period, BigDecimal amount,
                                    BigDecimal deductionAmount, BigDecimal retentionRate,
                                    BigDecimal retentionAmount, BigDecimal payableAmount,
                                    String status, String confirmedBy,
                                    Timestamp confirmedAt, String remark,
                                    String createdBy, Timestamp createdAt,
                                    Timestamp updatedAt) {
    }

    public static final RowMapper<BoqRow> BOQ_MAPPER = (rs, i) -> new BoqRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("wbs_id"),
            rs.getString("item_code"), rs.getString("name"), rs.getString("unit"),
            rs.getBigDecimal("contract_quantity"), rs.getBigDecimal("unit_price"),
            rs.getBigDecimal("amount"), rs.getBigDecimal("change_quantity"),
            rs.getBigDecimal("measured_quantity"), rs.getString("status"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<WbsProgressRow> WBS_PROGRESS_MAPPER = (rs, i) -> new WbsProgressRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("wbs_id"),
            rs.getString("wbs_code"), rs.getString("wbs_name"), rs.getString("period_no"),
            rs.getBigDecimal("reported_percent"), rs.getBigDecimal("cumulative_percent"),
            rs.getString("description"), rs.getString("status"), rs.getString("reporter_id"),
            rs.getString("reporter_name"), rs.getString("approver"),
            rs.getTimestamp("submitted_at"), rs.getTimestamp("approved_at"),
            rs.getString("reject_reason"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<VisualProgressRow> VISUAL_PROGRESS_MAPPER = (rs, i) ->
            new VisualProgressRow(rs.getString("id"), rs.getString("project_id"),
                    rs.getString("period_no"), rs.getString("milestone_id"),
                    rs.getString("node_name"), rs.getBigDecimal("planned_percent"),
                    rs.getBigDecimal("actual_percent"), rs.getString("description"),
                    rs.getString("status"), rs.getString("reporter_id"),
                    rs.getString("reporter_name"), rs.getString("confirmed_by"),
                    rs.getTimestamp("confirmed_at"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<ChangeOrderRow> CHANGE_ORDER_MAPPER = (rs, i) -> new ChangeOrderRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("change_no"),
            rs.getString("change_type"), rs.getString("title"), rs.getString("reason"),
            rs.getString("boq_item_id"), rs.getString("boq_item_name"),
            rs.getBigDecimal("quantity_delta"), rs.getBigDecimal("amount"),
            rs.getBigDecimal("measured_quantity"), rs.getString("status"),
            rs.getString("requester_id"), rs.getString("requester_name"),
            rs.getString("approver"), rs.getTimestamp("decided_at"),
            rs.getString("decision_note"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<MeasurementSheetRow> MEASUREMENT_SHEET_MAPPER = (rs, i) ->
            new MeasurementSheetRow(rs.getString("id"), rs.getString("project_id"),
                    rs.getString("project_no"), rs.getString("contract_id"),
                    rs.getString("sheet_no"), rs.getString("period_no"),
                    localDate(rs, "measurement_date"), rs.getBigDecimal("boq_amount"),
                    rs.getBigDecimal("change_amount"), rs.getBigDecimal("gross_amount"),
                    rs.getBigDecimal("retention_rate"), rs.getBigDecimal("retention_amount"),
                    rs.getBigDecimal("payable_amount"), rs.getString("status"),
                    rs.getString("submitted_by"), rs.getTimestamp("submitted_at"),
                    rs.getString("approved_by"), rs.getTimestamp("approved_at"),
                    rs.getString("reject_reason"), rs.getString("remark"),
                    rs.getString("created_by"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<MeasurementLineRow> MEASUREMENT_LINE_MAPPER = (rs, i) ->
            new MeasurementLineRow(rs.getString("id"), rs.getString("sheet_id"),
                    rs.getString("project_id"), rs.getString("boq_item_id"),
                    rs.getString("boq_item_code"), rs.getString("boq_item_name"),
                    rs.getString("change_order_id"), rs.getString("source_type"),
                    rs.getString("line_key"), rs.getBigDecimal("current_quantity"),
                    rs.getBigDecimal("cumulative_quantity"), rs.getBigDecimal("unit_price"),
                    rs.getBigDecimal("amount"), rs.getString("remark"));

    public static final RowMapper<SubcontractRow> SUBCONTRACT_MAPPER = (rs, i) -> new SubcontractRow(
            rs.getString("id"), rs.getString("project_id"), rs.getString("subcontract_no"),
            rs.getString("contract_id"), rs.getString("supplier_id"),
            rs.getString("supplier_name"), rs.getString("name"),
            rs.getBigDecimal("contract_amount"), rs.getBigDecimal("retention_rate"),
            rs.getBigDecimal("measured_amount"), rs.getBigDecimal("settled_amount"),
            localDate(rs, "signed_on"), rs.getString("status"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<SubcontractMeasurementRow> SUBCONTRACT_MEASUREMENT_MAPPER = (rs, i) ->
            new SubcontractMeasurementRow(rs.getString("id"), rs.getString("project_id"),
                    rs.getString("subcontract_id"), rs.getString("measure_no"),
                    rs.getString("period_no"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("amount"), rs.getBigDecimal("retention_amount"),
                    rs.getBigDecimal("payable_amount"), rs.getString("status"),
                    localDate(rs, "measured_on"), rs.getString("remark"),
                    rs.getString("created_by"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<SubcontractSettlementRow> SUBCONTRACT_SETTLEMENT_MAPPER = (rs, i) ->
            new SubcontractSettlementRow(rs.getString("id"), rs.getString("project_id"),
                    rs.getString("subcontract_id"), rs.getString("settlement_no"),
                    rs.getString("period_no"), rs.getBigDecimal("amount"),
                    rs.getBigDecimal("deduction_amount"), rs.getBigDecimal("retention_rate"),
                    rs.getBigDecimal("retention_amount"), rs.getBigDecimal("payable_amount"),
                    rs.getString("status"), rs.getString("confirmed_by"),
                    rs.getTimestamp("confirmed_at"), rs.getString("remark"),
                    rs.getString("created_by"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
