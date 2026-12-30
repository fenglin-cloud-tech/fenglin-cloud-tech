package com.fenglin.cloud.grc.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 合同持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 */
public final class GrcRepository {

    private GrcRepository() {
    }

    /**
     * ContractTypeRow 行模型。
     */
    public record ContractTypeRow(String id, String code, String name, String category,
                           int defaultTermMonths, String description, String status,
                           int sortOrder) {
    }

    /**
     * TemplateRow 行模型。
     */
    public record TemplateRow(String id, String code, String name, String typeId, String typeCode,
                       String typeName, String version, String status, String content,
                       String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ClauseRow 行模型。
     */
    public record ClauseRow(String id, String code, String name, String category, String riskLevel,
                     String content, String status) {
    }

    /**
     * CounterpartyRow 行模型。
     */
    public record CounterpartyRow(String id, String code, String name, String type, String creditCode,
                           String contact, String phone, String email, String address,
                           String status, String remark, int contractCount) {
    }

    /**
     * ContractRow 行模型。
     */
    public record ContractRow(String id, String contractNo, String name, String typeId, String typeCode,
                       String typeName, String counterpartyId, String counterpartyName,
                       String counterpartyType, BigDecimal amount, String currency,
                       LocalDate startDate, LocalDate endDate, String ownerId, String ownerName,
                       String departmentId, String departmentName, String status,
                       String previousContractId, Timestamp signedAt, Timestamp terminatedAt,
                       Timestamp archivedAt, String remark, Timestamp createdAt,
                       Timestamp updatedAt) {
    }

    /**
     * ApprovalRow 行模型。
     */
    public record ApprovalRow(String id, String contractId, String action, String decision,
                       String approverId, String approverName, String comment,
                       Timestamp createdAt) {
    }

    /**
     * SignatureRow 行模型。
     */
    public record SignatureRow(String id, String contractId, String signType, String signerId,
                        String signerName, Timestamp signedAt, String fileName, String fileRef,
                        String fileHash, String remark, Timestamp createdAt) {
    }

    /**
     * ChangeRow 行模型。
     */
    public record ChangeRow(String id, String contractId, String changeNo, String changeType,
                     String title, String description, BigDecimal amountDelta,
                     LocalDate effectiveDate, String status, String operator,
                     Timestamp createdAt) {
    }

    /**
     * RenewalRow 行模型。
     */
    public record RenewalRow(String id, String contractId, String newContractId, String renewalNo,
                      LocalDate oldEndDate, LocalDate newStartDate, LocalDate newEndDate,
                      BigDecimal amount, String remark, String operator, Timestamp createdAt) {
    }

    /**
     * MilestoneRow 行模型。
     */
    public record MilestoneRow(String id, String contractId, String name, int sequence, LocalDate dueDate,
                        String status, String owner, BigDecimal amount, Timestamp completedAt,
                        String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ReminderRow 行模型。
     */
    public record ReminderRow(String id, String contractId, String contractNo, String contractName,
                       String counterpartyName, String ownerName, BigDecimal amount,
                       String reminderType, LocalDate dueDate, LocalDate remindAt, String status,
                       String message, String eventId, Timestamp createdAt) {
    }

    public static final RowMapper<ContractTypeRow> TYPE_MAPPER = (rs, index) -> new ContractTypeRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("category"), rs.getInt("default_term_months"),
            rs.getString("description"), rs.getString("status"), rs.getInt("sort_order"));

    public static final RowMapper<TemplateRow> TEMPLATE_MAPPER = (rs, index) -> new TemplateRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("type_id"), rs.getString("type_code"), rs.getString("type_name"),
            rs.getString("version"), rs.getString("status"), rs.getString("content"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ClauseRow> CLAUSE_MAPPER = (rs, index) -> new ClauseRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("category"), rs.getString("risk_level"), rs.getString("content"),
            rs.getString("status"));

    public static final RowMapper<CounterpartyRow> COUNTERPARTY_MAPPER = (rs, index) ->
            new CounterpartyRow(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                    rs.getString("type"), rs.getString("credit_code"), rs.getString("contact"),
                    rs.getString("phone"), rs.getString("email"), rs.getString("address"),
                    rs.getString("status"), rs.getString("remark"),
                    rs.getInt("contract_count"));

    public static final RowMapper<ContractRow> CONTRACT_MAPPER = (rs, index) -> new ContractRow(
            rs.getString("id"), rs.getString("contract_no"), rs.getString("name"),
            rs.getString("type_id"), rs.getString("type_code"), rs.getString("type_name"),
            rs.getString("counterparty_id"), rs.getString("counterparty_name"),
            rs.getString("counterparty_type"), rs.getBigDecimal("amount"),
            rs.getString("currency"), localDate(rs.getDate("start_date")),
            localDate(rs.getDate("end_date")), rs.getString("owner_id"),
            rs.getString("owner_name"), rs.getString("department_id"),
            rs.getString("department_name"), rs.getString("status"),
            rs.getString("previous_contract_id"), rs.getTimestamp("signed_at"),
            rs.getTimestamp("terminated_at"), rs.getTimestamp("archived_at"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ApprovalRow> APPROVAL_MAPPER = (rs, index) -> new ApprovalRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("action"),
            rs.getString("decision"), rs.getString("approver_id"), rs.getString("approver_name"),
            rs.getString("comment"), rs.getTimestamp("created_at"));

    public static final RowMapper<SignatureRow> SIGNATURE_MAPPER = (rs, index) -> new SignatureRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("sign_type"),
            rs.getString("signer_id"), rs.getString("signer_name"), rs.getTimestamp("signed_at"),
            rs.getString("file_name"), rs.getString("file_ref"), rs.getString("file_hash"),
            rs.getString("remark"), rs.getTimestamp("created_at"));

    public static final RowMapper<ChangeRow> CHANGE_MAPPER = (rs, index) -> new ChangeRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("change_no"),
            rs.getString("change_type"), rs.getString("title"), rs.getString("description"),
            rs.getBigDecimal("amount_delta"), localDate(rs.getDate("effective_date")),
            rs.getString("status"), rs.getString("operator"), rs.getTimestamp("created_at"));

    public static final RowMapper<RenewalRow> RENEWAL_MAPPER = (rs, index) -> new RenewalRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("new_contract_id"),
            rs.getString("renewal_no"), localDate(rs.getDate("old_end_date")),
            localDate(rs.getDate("new_start_date")), localDate(rs.getDate("new_end_date")),
            rs.getBigDecimal("amount"), rs.getString("remark"), rs.getString("operator"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<MilestoneRow> MILESTONE_MAPPER = (rs, index) -> new MilestoneRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("name"),
            rs.getInt("sequence"), localDate(rs.getDate("due_date")), rs.getString("status"),
            rs.getString("owner"), rs.getBigDecimal("amount"), rs.getTimestamp("completed_at"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ReminderRow> REMINDER_MAPPER = (rs, index) -> new ReminderRow(
            rs.getString("id"), rs.getString("contract_id"), rs.getString("contract_no"),
            rs.getString("contract_name"), rs.getString("counterparty_name"),
            rs.getString("owner_name"), rs.getBigDecimal("amount"),
            rs.getString("reminder_type"), localDate(rs.getDate("due_date")),
            localDate(rs.getDate("remind_at")), rs.getString("status"), rs.getString("message"),
            rs.getString("event_id"), rs.getTimestamp("created_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
