package com.fenglin.cloud.cln.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

/**
 * 数据行与 RowMapper：集中映射，避免各服务重复解析 ResultSet。
 */
public final class ClnRows {

    private ClnRows() {
    }

    // ---------------------------------------------------------------- 患者

    /**
     * PatientRow 行模型。
     */
    public record PatientRow(String id, String patientNo, String name, String gender,
                      LocalDate birthDate, String idType, String idNoEncrypted,
                      String idNoHash, String phoneEncrypted, String phoneHash,
                      String insuranceType, String campusId, String status, String mergedInto,
                      int version, Timestamp createdAt, Timestamp privacyConsentAt) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static PatientRow patient(ResultSet rs, int index) throws SQLException {
        return new PatientRow(rs.getString("id"), rs.getString("patient_no"),
                rs.getString("name"), rs.getString("gender"),
                rs.getDate("birth_date") == null ? null : rs.getDate("birth_date").toLocalDate(),
                rs.getString("id_type"), rs.getString("id_no_encrypted"),
                rs.getString("id_no_hash"), rs.getString("phone_encrypted"),
                rs.getString("phone_hash"), rs.getString("insurance_type"),
                rs.getString("primary_campus_id"), rs.getString("status"),
                rs.getString("merged_into"), rs.getInt("version"),
                rs.getTimestamp("created_at"), rs.getTimestamp("privacy_consent_at"));
    }

    // ---------------------------------------------------------------- 号源

    /**
     * SlotRow 行模型。
     */
    public record SlotRow(String id, String campusId, String departmentId, String doctorId,
                   String doctorName, LocalDate slotDate, String period, String startTime,
                   String endTime, String regType, BigDecimal feeAmount, int capacity,
                   int bookedCount, int heldCount, String status, int version) {
        public int available() {
            return capacity - bookedCount - heldCount;
        }
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static SlotRow slot(ResultSet rs, int index) throws SQLException {
        return new SlotRow(rs.getString("id"), rs.getString("campus_id"),
                rs.getString("department_id"), rs.getString("doctor_id"),
                rs.getString("doctor_name"),
                rs.getDate("slot_date") == null ? null : rs.getDate("slot_date").toLocalDate(),
                rs.getString("period"), rs.getString("start_time"), rs.getString("end_time"),
                rs.getString("reg_type"), rs.getBigDecimal("fee_amount"), rs.getInt("capacity"),
                rs.getInt("booked_count"), rs.getInt("held_count"), rs.getString("status"),
                rs.getInt("version"));
    }

    // ---------------------------------------------------------------- 挂号单

    /**
     * RegistrationRow 行模型。
     */
    public record RegistrationRow(String id, String registrationNo, String patientId, String slotId,
                           String campusId, String departmentId, String doctorId,
                           LocalDate visitDate, String period, String regType, String channel,
                           String queueNo, BigDecimal feeAmount, String chargeId,
                           String insuranceType, String status, String paymentStatus,
                           Timestamp holdExpiresAt, String cancelReason, int version) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static RegistrationRow registration(ResultSet rs, int index) throws SQLException {
        return new RegistrationRow(rs.getString("id"), rs.getString("registration_no"),
                rs.getString("patient_id"), rs.getString("slot_id"), rs.getString("campus_id"),
                rs.getString("department_id"), rs.getString("doctor_id"),
                rs.getDate("visit_date") == null ? null : rs.getDate("visit_date").toLocalDate(),
                rs.getString("period"), rs.getString("reg_type"), rs.getString("channel"),
                rs.getString("queue_no"), rs.getBigDecimal("fee_amount"),
                rs.getString("charge_id"), rs.getString("insurance_type"),
                rs.getString("status"), rs.getString("payment_status"),
                rs.getTimestamp("hold_expires_at"), rs.getString("cancel_reason"),
                rs.getInt("version"));
    }

    // ---------------------------------------------------------------- 就诊

    /**
     * VisitRow 行模型。
     */
    public record VisitRow(String id, String visitNo, String patientId, String registrationId,
                    String campusId, String departmentId, String doctorId, String parentVisitId,
                    String visitType, String status, String triageLevel, Timestamp startedAt,
                    Timestamp finishedAt, String chiefComplaint, int version) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static VisitRow visit(ResultSet rs, int index) throws SQLException {
        return new VisitRow(rs.getString("id"), rs.getString("visit_no"),
                rs.getString("patient_id"), rs.getString("registration_id"),
                rs.getString("campus_id"), rs.getString("department_id"),
                rs.getString("doctor_id"), rs.getString("parent_visit_id"),
                rs.getString("visit_type"), rs.getString("status"), rs.getString("triage_level"),
                rs.getTimestamp("started_at"), rs.getTimestamp("finished_at"),
                rs.getString("chief_complaint"), rs.getInt("version"));
    }

    // ---------------------------------------------------------------- 医嘱

    /**
     * OrderRow 行模型。
     */
    public record OrderRow(String id, String orderNo, String visitId, String patientId, String doctorId,
                    String orderType, String priority, String chargeItemId, String itemName,
                    String spec, String unit, BigDecimal quantity, BigDecimal dosage,
                    String dosageUnit, String frequency, String route, Integer days,
                    BigDecimal amount, String status, String clinicalNote, Timestamp executedAt,
                    int revision) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static OrderRow order(ResultSet rs, int index) throws SQLException {
        return new OrderRow(rs.getString("id"), rs.getString("order_no"),
                rs.getString("visit_id"), rs.getString("patient_id"), rs.getString("doctor_id"),
                rs.getString("order_type"), rs.getString("priority"),
                rs.getString("charge_item_id"), rs.getString("item_name"),
                rs.getString("spec"), rs.getString("unit"), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("dosage"), rs.getString("dosage_unit"),
                rs.getString("frequency"), rs.getString("route"),
                rs.getObject("days") == null ? null : rs.getInt("days"),
                rs.getBigDecimal("amount"), rs.getString("status"),
                rs.getString("clinical_note"), rs.getTimestamp("executed_at"),
                rs.getInt("revision"));
    }

    // ---------------------------------------------------------------- 收费单

    /**
     * ChargeRow 行模型。
     */
    public record ChargeRow(String id, String chargeNo, String visitId, String registrationId,
                     String patientId, String campusId, String source, BigDecimal totalAmount,
                     BigDecimal discountAmount, BigDecimal insuranceAmount,
                     BigDecimal selfPayAmount, BigDecimal paidAmount, BigDecimal refundedAmount,
                     String status, String paymentMethod, String invoiceStatus, String invoiceNo,
                     Timestamp paidAt, String dayCloseId, int version) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static ChargeRow charge(ResultSet rs, int index) throws SQLException {
        return new ChargeRow(rs.getString("id"), rs.getString("charge_no"),
                rs.getString("visit_id"), rs.getString("registration_id"),
                rs.getString("patient_id"), rs.getString("campus_id"), rs.getString("source"),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("discount_amount"),
                rs.getBigDecimal("insurance_amount"), rs.getBigDecimal("self_pay_amount"),
                rs.getBigDecimal("paid_amount"), rs.getBigDecimal("refunded_amount"),
                rs.getString("status"), rs.getString("payment_method"),
                rs.getString("invoice_status"), rs.getString("invoice_no"),
                rs.getTimestamp("paid_at"), rs.getString("day_close_id"), rs.getInt("version"));
    }

    /**
     * ChargeLineRow 行模型。
     */
    public record ChargeLineRow(String id, String chargeId, String sourceOrderId, String itemId,
                         String itemCode, String itemName, BigDecimal quantity,
                         BigDecimal unitPrice, BigDecimal amount, String insuranceCategory,
                         BigDecimal selfPayRatio, String status) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static ChargeLineRow chargeLine(ResultSet rs, int index) throws SQLException {
        return new ChargeLineRow(rs.getString("id"), rs.getString("charge_id"),
                rs.getString("source_order_id"), rs.getString("item_id"),
                rs.getString("item_code"), rs.getString("item_name"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount"), rs.getString("insurance_category"),
                rs.getBigDecimal("self_pay_ratio"), rs.getString("status"));
    }

    /**
     * SettlementRow 行模型。
     */
    public record SettlementRow(String id, String settlementNo, String visitId, String chargeId,
                         String patientId, String regionCode, String policyVersion,
                         String insuranceType, BigDecimal totalAmount, BigDecimal fundAmount,
                         BigDecimal accountAmount, BigDecimal selfPayAmount,
                         BigDecimal selfFundAmount, BigDecimal deductibleAmount,
                         BigDecimal reimburseRatio, String platformSerial, String status,
                         Timestamp settledAt, String voidReason, int revision) {
    }

    /**
     * 处理相关数据。
     *
     * @param rs rs 入参
     * @param index index 入参
     * @return 处理结果
     */
    public static SettlementRow settlement(ResultSet rs, int index) throws SQLException {
        return new SettlementRow(rs.getString("id"), rs.getString("settlement_no"),
                rs.getString("visit_id"), rs.getString("charge_id"),
                rs.getString("patient_id"), rs.getString("region_code"),
                rs.getString("policy_version"), rs.getString("insurance_type"),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("fund_amount"),
                rs.getBigDecimal("account_amount"), rs.getBigDecimal("self_pay_amount"),
                rs.getBigDecimal("self_fund_amount"), rs.getBigDecimal("deductible_amount"),
                rs.getBigDecimal("reimburse_ratio"), rs.getString("platform_serial"),
                rs.getString("status"), rs.getTimestamp("settled_at"),
                rs.getString("void_reason"), rs.getInt("revision"));
    }
}
