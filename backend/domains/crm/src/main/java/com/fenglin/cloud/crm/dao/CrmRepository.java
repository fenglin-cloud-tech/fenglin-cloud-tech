package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 客户域持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 * 业务读写 SQL 位于各领域服务，此处只保留跨服务复用的行记录与映射器。
 */
public final class CrmRepository {

    private CrmRepository() {
    }

    /**
     * AccountRow 行模型。
     */
    public record AccountRow(String id, String code, String name, String shortName, String industry,
                             String scale, String region, String level, String status, String ownerId,
                             String ownerName, String parentAccountId, String parentAccountName,
                             String tags, String phone, String website, String taxNo, String province,
                             String city, String address, String bankName, String bankAccount,
                             String bankBranch, String source, String remark, String createdBy,
                             Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ContactRow 行模型。
     */
    public record ContactRow(String id, String accountId, String name, String title, String department,
                             String phone, String mobile, String email, String wechat, boolean primary,
                             String status, String remark, Timestamp createdAt,
                             Timestamp updatedAt) {
    }

    /**
     * ActivityRow 行模型。
     */
    public record ActivityRow(String id, String accountId, String contactId, String contactName,
                              String opportunityId, String type, String subject, String content,
                              Timestamp occurredAt, String operator,
                              Timestamp createdAt) {
    }

    /**
     * InvoiceSnapshotRow 行模型。
     */
    public record InvoiceSnapshotRow(String id, String invoiceNo, LocalDate invoiceDate,
                                     BigDecimal amount, BigDecimal paidAmount, String currency,
                                     String status, String sourceSystem,
                                     Timestamp syncedAt) {
    }

    /**
     * OrderSnapshotRow 行模型。
     */
    public record OrderSnapshotRow(String id, String orderNo, LocalDate orderDate, BigDecimal amount,
                                   String currency, String status, String sourceSystem,
                                   Timestamp syncedAt) {
    }

    /**
     * LeadRow 行模型。
     */
    public record LeadRow(String id, String leadNo, String name, String contactName, String contactPhone,
                          String contactEmail, String source, String status, String ownerId,
                          String ownerName, String industry, String region, String scale,
                          BigDecimal estimatedAmount, String accountId, String opportunityId,
                          Timestamp convertedAt, String convertedBy, String invalidReason,
                          String remark, String createdBy, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * OpportunityRow 行模型。
     */
    public record OpportunityRow(String id, String opportunityNo, String name, String accountId,
                                 String accountName, String leadId, String stage, BigDecimal amount,
                                 int probability, BigDecimal forecastAmount, String currency,
                                 LocalDate expectedCloseDate, String ownerId, String ownerName,
                                 String competitor, String winReason, String lossReason,
                                 Timestamp closedAt, String remark, String createdBy,
                                 Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * QuoteRow 行模型。
     */
    public record QuoteRow(String id, String quoteNo, int quoteVersion, boolean latest, String name,
                           String accountId, String accountName, String opportunityId,
                           String opportunityName, String status, String currency,
                           BigDecimal subtotalAmount, BigDecimal discountRate, BigDecimal discountAmount,
                           BigDecimal totalAmount, LocalDate validUntil, String ownerId, String ownerName,
                           String approvalNote, String approvedBy, Timestamp approvedAt,
                           String rejectReason, String convertedContractId, String remark,
                           String createdBy, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * QuoteLineRow 行模型。
     */
    public record QuoteLineRow(String id, int lineNo, String productCode, String productName, String spec,
                               String unit, BigDecimal quantity, BigDecimal listPrice,
                               BigDecimal unitPrice, BigDecimal amount, String remark) {
    }

    /**
     * ContractRow 行模型。
     */
    public record ContractRow(String id, String contractNo, String name, String accountId,
                              String accountName, String opportunityId, String quoteId,
                              String grcContractId, BigDecimal amount, String currency, String status,
                              String ownerId, String ownerName, LocalDate signDate, LocalDate startDate,
                              LocalDate endDate, String signedBy, Timestamp signedAt,
                              String terminatedReason, String remark, String createdBy,
                              Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TermRow 行模型。
     */
    public record TermRow(String id, int termNo, String title, String content) {
    }

    /**
     * InstallmentRow 行模型。
     */
    public record InstallmentRow(String id, int seqNo, String name, BigDecimal amount, LocalDate dueDate,
                                 String status, Timestamp paidAt, String remark) {
    }

    public static final RowMapper<AccountRow> ACCOUNT_MAPPER = (rs, i) -> new AccountRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("short_name"), rs.getString("industry"), rs.getString("company_scale"),
            rs.getString("region"), rs.getString("level"), rs.getString("status"),
            rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getString("parent_account_id"), rs.getString("parent_account_name"),
            rs.getString("tags"), rs.getString("phone"), rs.getString("website"),
            rs.getString("tax_no"), rs.getString("province"), rs.getString("city"),
            rs.getString("address"), rs.getString("bank_name"), rs.getString("bank_account"),
            rs.getString("bank_branch"), rs.getString("source"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<ContactRow> CONTACT_MAPPER = (rs, i) -> new ContactRow(
            rs.getString("id"), rs.getString("account_id"), rs.getString("name"),
            rs.getString("title"), rs.getString("department"), rs.getString("phone"),
            rs.getString("mobile"), rs.getString("email"), rs.getString("wechat"),
            rs.getBoolean("primary_flag"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ActivityRow> ACTIVITY_MAPPER = (rs, i) -> new ActivityRow(
            rs.getString("id"), rs.getString("account_id"), rs.getString("contact_id"),
            rs.getString("contact_name"), rs.getString("opportunity_id"), rs.getString("type"),
            rs.getString("subject"), rs.getString("content"), rs.getTimestamp("occurred_at"),
            rs.getString("operator"), rs.getTimestamp("created_at"));

    public static final RowMapper<InvoiceSnapshotRow> INVOICE_MAPPER = (rs, i) -> new InvoiceSnapshotRow(
            rs.getString("id"), rs.getString("invoice_no"), localDate(rs, "invoice_date"),
            rs.getBigDecimal("amount"), rs.getBigDecimal("paid_amount"),
            rs.getString("currency"), rs.getString("status"), rs.getString("source_system"),
            rs.getTimestamp("synced_at"));

    static final RowMapper<OrderSnapshotRow> ORDER_MAPPER = (rs, i) -> new OrderSnapshotRow(
            rs.getString("id"), rs.getString("order_no"), localDate(rs, "order_date"),
            rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("status"),
            rs.getString("source_system"), rs.getTimestamp("synced_at"));

    public static final RowMapper<LeadRow> LEAD_MAPPER = (rs, i) -> new LeadRow(
            rs.getString("id"), rs.getString("lead_no"), rs.getString("name"),
            rs.getString("contact_name"), rs.getString("contact_phone"),
            rs.getString("contact_email"), rs.getString("source"), rs.getString("status"),
            rs.getString("owner_id"), rs.getString("owner_name"), rs.getString("industry"),
            rs.getString("region"), rs.getString("company_scale"),
            rs.getBigDecimal("estimated_amount"), rs.getString("account_id"),
            rs.getString("opportunity_id"), rs.getTimestamp("converted_at"),
            rs.getString("converted_by"), rs.getString("invalid_reason"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<OpportunityRow> OPPORTUNITY_MAPPER = (rs, i) -> new OpportunityRow(
            rs.getString("id"), rs.getString("opportunity_no"), rs.getString("name"),
            rs.getString("account_id"), rs.getString("account_name"), rs.getString("lead_id"),
            rs.getString("stage"), rs.getBigDecimal("amount"), rs.getInt("probability"),
            rs.getBigDecimal("forecast_amount"), rs.getString("currency"),
            localDate(rs, "expected_close_date"), rs.getString("owner_id"),
            rs.getString("owner_name"), rs.getString("competitor"), rs.getString("win_reason"),
            rs.getString("loss_reason"), rs.getTimestamp("closed_at"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<QuoteRow> QUOTE_MAPPER = (rs, i) -> new QuoteRow(
            rs.getString("id"), rs.getString("quote_no"), rs.getInt("quote_version"),
            rs.getBoolean("latest"), rs.getString("name"), rs.getString("account_id"),
            rs.getString("account_name"), rs.getString("opportunity_id"),
            rs.getString("opportunity_name"), rs.getString("status"), rs.getString("currency"),
            rs.getBigDecimal("subtotal_amount"), rs.getBigDecimal("discount_rate"),
            rs.getBigDecimal("discount_amount"), rs.getBigDecimal("total_amount"),
            localDate(rs, "valid_until"), rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getString("approval_note"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getString("converted_contract_id"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<QuoteLineRow> QUOTE_LINE_MAPPER = (rs, i) -> new QuoteLineRow(
            rs.getString("id"), rs.getInt("line_no"), rs.getString("product_code"),
            rs.getString("product_name"), rs.getString("spec"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("list_price"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"), rs.getString("remark"));

    public static final RowMapper<ContractRow> CONTRACT_MAPPER = (rs, i) -> new ContractRow(
            rs.getString("id"), rs.getString("contract_no"), rs.getString("name"),
            rs.getString("account_id"), rs.getString("account_name"),
            rs.getString("opportunity_id"), rs.getString("quote_id"),
            rs.getString("grc_contract_id"), rs.getBigDecimal("amount"), rs.getString("currency"),
            rs.getString("status"), rs.getString("owner_id"), rs.getString("owner_name"),
            localDate(rs, "sign_date"), localDate(rs, "start_date"), localDate(rs, "end_date"),
            rs.getString("signed_by"), rs.getTimestamp("signed_at"),
            rs.getString("terminated_reason"), rs.getString("remark"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<TermRow> TERM_MAPPER = (rs, i) -> new TermRow(
            rs.getString("id"), rs.getInt("term_no"), rs.getString("title"),
            rs.getString("content"));

    public static final RowMapper<InstallmentRow> INSTALLMENT_MAPPER = (rs, i) -> new InstallmentRow(
            rs.getString("id"), rs.getInt("seq_no"), rs.getString("name"),
            rs.getBigDecimal("amount"), localDate(rs, "due_date"), rs.getString("status"),
            rs.getTimestamp("paid_at"), rs.getString("remark"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
