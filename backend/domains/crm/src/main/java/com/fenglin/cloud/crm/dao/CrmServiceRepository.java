package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.crm.service.CrmServiceService;

/**
 * 售后服务与工单行模型与结果集映射：字段与 V6__service_channel.sql 一一对应。
 * 业务读写 SQL 位于 {@link CrmServiceService}。
 */
public final class CrmServiceRepository {

    private CrmServiceRepository() {
    }

    /**
     * EngineerRow 行模型。
     */
    public record EngineerRow(String id, String engineerNo, String name, String phone, String email,
                              String skillTags, String region, String level, String status,
                              int openRequests, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ServiceContractRow 行模型。
     */
    public record ServiceContractRow(String id, String contractNo, String name, String accountId,
                                     String accountName, String salesContractId, String serviceLevel,
                                     LocalDate startDate, LocalDate endDate, BigDecimal amount,
                                     String currency, int responseMinutes, int resolveMinutes,
                                     String status, Timestamp signedAt, String ownerId, String ownerName,
                                     String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MaintenancePlanRow 行模型。
     */
    public record MaintenancePlanRow(String id, String planNo, String name, String serviceContractId,
                                     String accountId, String accountName, String equipmentName,
                                     String equipmentCode, String cycleType, int cycleDays,
                                     LocalDate lastServiceDate, LocalDate nextServiceDate, String status,
                                     String ownerId, String ownerName, String remark,
                                     Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ServiceRequestRow 行模型。
     */
    public record ServiceRequestRow(String id, String requestNo, String title, String description,
                                    String accountId, String accountName, String contactName,
                                    String contactPhone, String serviceType, String priority,
                                    String status, String serviceContractId, String maintenancePlanId,
                                    String engineerId, String engineerName, Timestamp reportedAt,
                                    Timestamp assignedAt, Timestamp startedAt, Timestamp completedAt,
                                    Timestamp followUpAt, Timestamp closedAt, int responseMinutes,
                                    int resolveMinutes, Timestamp responseDueAt, Timestamp resolveDueAt,
                                    boolean responseBreached, boolean resolveBreached,
                                    int escalationLevel, Timestamp escalatedAt, Integer satisfactionScore,
                                    String satisfactionComment, String completionSummary,
                                    String closeRemark, String cancelReason, String createdBy,
                                    Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PartUsageRow 行模型。
     */
    public record PartUsageRow(String id, String requestId, String materialCode, String materialName,
                               BigDecimal quantity, String unit, String warehouseId, String stockRef,
                               BigDecimal unitPrice, BigDecimal amount, String status, Timestamp issuedAt,
                               String remark, String createdBy, Timestamp createdAt) {
    }

    /**
     * FollowUpRow 行模型。
     */
    public record FollowUpRow(String id, String requestId, String method, String contactedName,
                              String result, int satisfactionScore, String comment, Timestamp followedAt,
                              String operator, Timestamp createdAt) {
    }

    /**
     * LogRow 行模型。
     */
    public record LogRow(String id, String requestId, String action, String detail, String operator,
                         Timestamp occurredAt, Timestamp createdAt) {
    }

    public static final RowMapper<EngineerRow> ENGINEER_MAPPER = (rs, i) -> new EngineerRow(
            rs.getString("id"), rs.getString("engineer_no"), rs.getString("name"),
            rs.getString("phone"), rs.getString("email"), rs.getString("skill_tags"),
            rs.getString("region"), rs.getString("level"), rs.getString("status"),
            rs.getInt("open_requests"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<ServiceContractRow> SERVICE_CONTRACT_MAPPER = (rs, i) ->
            new ServiceContractRow(rs.getString("id"), rs.getString("contract_no"),
                    rs.getString("name"), rs.getString("account_id"),
                    rs.getString("account_name"), rs.getString("sales_contract_id"),
                    rs.getString("service_level"), localDate(rs, "start_date"),
                    localDate(rs, "end_date"), rs.getBigDecimal("amount"),
                    rs.getString("currency"), rs.getInt("response_minutes"),
                    rs.getInt("resolve_minutes"), rs.getString("status"),
                    rs.getTimestamp("signed_at"), rs.getString("owner_id"),
                    rs.getString("owner_name"), rs.getString("remark"),
                    rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<MaintenancePlanRow> MAINTENANCE_PLAN_MAPPER = (rs, i) ->
            new MaintenancePlanRow(rs.getString("id"), rs.getString("plan_no"),
                    rs.getString("name"), rs.getString("service_contract_id"),
                    rs.getString("account_id"), rs.getString("account_name"),
                    rs.getString("equipment_name"), rs.getString("equipment_code"),
                    rs.getString("cycle_type"), rs.getInt("cycle_days"),
                    localDate(rs, "last_service_date"), localDate(rs, "next_service_date"),
                    rs.getString("status"), rs.getString("owner_id"), rs.getString("owner_name"),
                    rs.getString("remark"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<ServiceRequestRow> SERVICE_REQUEST_MAPPER = (rs, i) ->
            new ServiceRequestRow(rs.getString("id"), rs.getString("request_no"),
                    rs.getString("title"), rs.getString("description"),
                    rs.getString("account_id"), rs.getString("account_name"),
                    rs.getString("contact_name"), rs.getString("contact_phone"),
                    rs.getString("service_type"), rs.getString("priority"),
                    rs.getString("status"), rs.getString("service_contract_id"),
                    rs.getString("maintenance_plan_id"), rs.getString("engineer_id"),
                    rs.getString("engineer_name"), rs.getTimestamp("reported_at"),
                    rs.getTimestamp("assigned_at"), rs.getTimestamp("started_at"),
                    rs.getTimestamp("completed_at"), rs.getTimestamp("follow_up_at"),
                    rs.getTimestamp("closed_at"), rs.getInt("response_minutes"),
                    rs.getInt("resolve_minutes"), rs.getTimestamp("response_due_at"),
                    rs.getTimestamp("resolve_due_at"), rs.getBoolean("response_breached"),
                    rs.getBoolean("resolve_breached"), rs.getInt("escalation_level"),
                    rs.getTimestamp("escalated_at"), intOrNull(rs, "satisfaction_score"),
                    rs.getString("satisfaction_comment"), rs.getString("completion_summary"),
                    rs.getString("close_remark"), rs.getString("cancel_reason"),
                    rs.getString("created_by"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<PartUsageRow> PART_USAGE_MAPPER = (rs, i) -> new PartUsageRow(
            rs.getString("id"), rs.getString("request_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getBigDecimal("quantity"), rs.getString("unit"),
            rs.getString("warehouse_id"), rs.getString("stock_ref"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"), rs.getString("status"),
            rs.getTimestamp("issued_at"), rs.getString("remark"), rs.getString("created_by"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<FollowUpRow> FOLLOW_UP_MAPPER = (rs, i) -> new FollowUpRow(
            rs.getString("id"), rs.getString("request_id"), rs.getString("method"),
            rs.getString("contacted_name"), rs.getString("result"),
            rs.getInt("satisfaction_score"), rs.getString("comment"),
            rs.getTimestamp("followed_at"), rs.getString("operator"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<LogRow> LOG_MAPPER = (rs, i) -> new LogRow(
            rs.getString("id"), rs.getString("request_id"), rs.getString("action"),
            rs.getString("detail"), rs.getString("operator"), rs.getTimestamp("occurred_at"),
            rs.getTimestamp("created_at"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    private static Integer intOrNull(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
