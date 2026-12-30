package com.fenglin.cloud.billing.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 账单、收款、发票与号段仓储。账单号使用独立号段表，禁止应用内 COUNT+1。
 */
@Repository
public class BillingDocumentRepository {

    private final JdbcTemplate jdbc;

    public BillingDocumentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record BillRow(String billId, String tenantId, String subscriptionId, String billNo,
                          Instant periodStart, Instant periodEnd, String currency,
                          BigDecimal subtotal, BigDecimal discount, BigDecimal taxRate,
                          BigDecimal taxAmount, BigDecimal totalAmount, BigDecimal paidAmount,
                          String status, Instant dueDate, Instant issuedAt, Instant paidAt,
                          boolean usageIncomplete, String remark, String createdBy) {
    }

    public record LineRow(String lineId, String lineType, String itemCode, String description,
                          BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                          BigDecimal taxRate, BigDecimal taxAmount, int sortOrder) {
    }

    public record PaymentRow(String paymentId, String billId, String tenantId, BigDecimal amount,
                             String currency, String method, String referenceNo, Instant paidAt,
                             String status, String idempotencyKey, String attachmentRef,
                             String remark, Instant createdAt) {
    }

    public record InvoiceRow(String invoiceId, String tenantId, String billId, String invoiceNo,
                             String invoiceCode, String invoiceType, String title, String taxNo,
                             BigDecimal amount, BigDecimal taxAmount, BigDecimal totalAmount,
                             String status, Instant appliedAt, Instant issuedAt, Instant sentAt,
                             String fileRef, String remark, String redFlushOf, String source,
                             String failureReason, Instant submittedAt) {
    }

    public Optional<BillRow> findBill(String billId) {
        return jdbc.query("SELECT bill_id, tenant_id, subscription_id, bill_no, period_start, period_end, currency, "
                + "subtotal, discount, tax_rate, tax_amount, total_amount, paid_amount, status, due_date, issued_at, "
                + "paid_at, usage_incomplete, remark, created_by, created_at, "
                + "updated_at WHERE bill_id = ?", (rs, i) -> mapBill(rs), billId)
                .stream().findFirst();
    }

    public Optional<BillRow> findBillByPeriod(String tenantId, String subscriptionId,
                                              Instant periodStart, Instant periodEnd) {
        return jdbc.query("""
                        SELECT bill_id, tenant_id, subscription_id, bill_no, period_start, period_end, currency,
                               subtotal, discount, tax_rate, tax_amount, total_amount, paid_amount, status, due_date,
                               issued_at, paid_at, usage_incomplete, remark, created_by, created_at,
                               updated_at WHERE tenant_id = ? AND subscription_id = ?
                        AND period_start = ? AND period_end = ?
                        """, (rs, i) -> mapBill(rs), tenantId, subscriptionId,
                Timestamp.from(periodStart), Timestamp.from(periodEnd)).stream().findFirst();
    }

    public List<BillRow> listBills(String tenantId, int offset, int limit) {
        return jdbc.query("""
                SELECT bill_id, tenant_id, subscription_id, bill_no, period_start, period_end, currency, subtotal,
                       discount, tax_rate, tax_amount, total_amount, paid_amount, status, due_date, issued_at,
                       paid_at, usage_incomplete, remark, created_by, created_at, updated_at WHERE tenant_id = ?
                ORDER BY period_start DESC, created_at DESC LIMIT ? OFFSET ?
                """, (rs, i) -> mapBill(rs), tenantId, limit, offset);
    }

    public long countBills(String tenantId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bill WHERE tenant_id = ?", Long.class, tenantId);
        return count == null ? 0 : count;
    }

    public long outstandingCount(String tenantId, Instant now) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM bill
                WHERE tenant_id = ?
                  AND status IN ('ISSUED','PARTIALLY_PAID','OVERDUE')
                  AND (due_date IS NULL OR due_date <= ?)
                """, Long.class, tenantId, Timestamp.from(now));
        return count == null ? 0 : count;
    }

    public void insertBill(BillRow row) {
        jdbc.update("""
                INSERT INTO bill (bill_id, tenant_id, subscription_id, bill_no, period_start, period_end,
                    currency, subtotal, discount, tax_rate, tax_amount, total_amount, paid_amount,
                    status, due_date, issued_at, paid_at, usage_incomplete, remark, created_by,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.billId(), row.tenantId(), row.subscriptionId(), row.billNo(),
                Timestamp.from(row.periodStart()), Timestamp.from(row.periodEnd()), row.currency(),
                row.subtotal(), row.discount(), row.taxRate(), row.taxAmount(), row.totalAmount(),
                row.paidAmount(), row.status(), ts(row.dueDate()), ts(row.issuedAt()), ts(row.paidAt()),
                row.usageIncomplete(), row.remark(), row.createdBy(),
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    public void updateBillAmounts(String billId, BigDecimal subtotal, BigDecimal discount,
                                  BigDecimal taxAmount, BigDecimal totalAmount, boolean usageIncomplete,
                                  Instant updatedAt) {
        jdbc.update("""
                UPDATE bill SET subtotal = ?, discount = ?, tax_amount = ?, total_amount = ?,
                    usage_incomplete = ?, updated_at = ?
                WHERE bill_id = ?
                """, subtotal, discount, taxAmount, totalAmount, usageIncomplete,
                Timestamp.from(updatedAt), billId);
    }

    public void updateBillStatus(String billId, String status, Instant dueDate, Instant issuedAt,
                                 Instant paidAt, BigDecimal paidAmount, Instant updatedAt) {
        jdbc.update("""
                UPDATE bill SET status = ?, due_date = ?, issued_at = ?, paid_at = ?,
                    paid_amount = ?, updated_at = ?
                WHERE bill_id = ?
                """, status, ts(dueDate), ts(issuedAt), ts(paidAt), paidAmount,
                Timestamp.from(updatedAt), billId);
    }

    public void deleteLines(String billId) {
        jdbc.update("DELETE FROM bill_line WHERE bill_id = ?", billId);
    }

    public void insertLine(String billId, LineRow line) {
        jdbc.update("""
                INSERT INTO bill_line (line_id, bill_id, line_type, item_code, description, quantity,
                    unit_price, amount, tax_rate, tax_amount, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, line.lineId(), billId, line.lineType(), line.itemCode(), line.description(),
                line.quantity(), line.unitPrice(), line.amount(), line.taxRate(), line.taxAmount(),
                line.sortOrder());
    }

    public List<LineRow> lines(String billId) {
        return jdbc.query("""
                SELECT line_id, bill_id, line_type, item_code, description, quantity, unit_price, amount, tax_rate,
                       tax_amount, sort_order WHERE bill_id = ? ORDER BY sort_order
                """, (rs, i) -> new LineRow(rs.getString("line_id"), rs.getString("line_type"),
                rs.getString("item_code"), rs.getString("description"), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
                rs.getBigDecimal("tax_rate"), rs.getBigDecimal("tax_amount"), rs.getInt("sort_order")),
                billId);
    }

    public long nextSequence(String name) {
        int updated = jdbc.update(
                "UPDATE billing_sequence SET seq_value = seq_value + 1 WHERE seq_name = ?", name);
        if (updated == 0) {
            jdbc.update("INSERT INTO billing_sequence (seq_name, seq_value) VALUES (?, 1)", name);
            return 1;
        }
        Long value = jdbc.queryForObject(
                "SELECT seq_value FROM billing_sequence WHERE seq_name = ?", Long.class, name);
        return value == null ? 1 : value;
    }

    public Optional<PaymentRow> findPaymentByReference(String tenantId, String referenceNo) {
        return jdbc.query("""
                        SELECT payment_id, bill_id, tenant_id, amount, currency, method, reference_no, paid_at,
                               status, idempotency_key, attachment_ref, remark,
                               created_at WHERE tenant_id = ? AND reference_no = ?
                        """, (rs, i) -> mapPayment(rs), tenantId, referenceNo).stream().findFirst();
    }

    public List<PaymentRow> payments(String billId) {
        return jdbc.query("""
                SELECT payment_id, bill_id, tenant_id, amount, currency, method, reference_no, paid_at, status,
                       idempotency_key, attachment_ref, remark, created_at WHERE bill_id = ? ORDER BY paid_at
                """, (rs, i) -> mapPayment(rs), billId);
    }

    /** 对账：按渠道与支付时间窗口扫描全平台收款（不按租户过滤）。 */
    public List<PaymentRow> paymentsByMethod(String method, Instant from, Instant to) {
        return jdbc.query("""
                SELECT payment_id, bill_id, tenant_id, amount, currency, method, reference_no, paid_at, status,
                       idempotency_key, attachment_ref, remark, created_at
                WHERE method = ? AND status = 'CONFIRMED' AND paid_at >= ? AND paid_at < ?
                ORDER BY paid_at
                """, (rs, i) -> mapPayment(rs), method, Timestamp.from(from), Timestamp.from(to));
    }

    public void insertPayment(PaymentRow row) {
        jdbc.update("""
                INSERT INTO payment_record (payment_id, bill_id, tenant_id, amount, currency, method,
                    reference_no, paid_at, status, idempotency_key, attachment_ref, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.paymentId(), row.billId(), row.tenantId(), row.amount(), row.currency(),
                row.method(), row.referenceNo(), ts(row.paidAt()), row.status(),
                row.idempotencyKey(), row.attachmentRef(), row.remark(), ts(row.createdAt()));
    }

    public Optional<InvoiceRow> findInvoice(String invoiceId) {
        return jdbc.query("SELECT invoice_id, tenant_id, bill_id, invoice_no, invoice_type, title, tax_no, amount, "
                + "tax_amount, total_amount, status, applied_at, issued_at, sent_at, file_ref, remark, invoice_code, "
                + "tax_control_no, red_flush_of, source, submitted_at, failure_reason WHERE invoice_id = ?",
                (rs, i) -> mapInvoice(rs), invoiceId).stream().findFirst();
    }

    public Optional<InvoiceRow> findInvoiceByNo(String tenantId, String invoiceNo) {
        return jdbc.query("""
                        SELECT invoice_id, tenant_id, bill_id, invoice_no, invoice_type, title, tax_no, amount,
                               tax_amount, total_amount, status, applied_at, issued_at, sent_at, file_ref, remark,
                               invoice_code, tax_control_no, red_flush_of, source, submitted_at,
                               failure_reason WHERE tenant_id = ? AND invoice_no = ?
                        """, (rs, i) -> mapInvoice(rs), tenantId, invoiceNo).stream().findFirst();
    }

    public List<InvoiceRow> invoicesByBill(String billId) {
        return jdbc.query("""
                SELECT invoice_id, tenant_id, bill_id, invoice_no, invoice_type, title, tax_no, amount, tax_amount,
                       total_amount, status, applied_at, issued_at, sent_at, file_ref, remark, invoice_code,
                       tax_control_no, red_flush_of, source, submitted_at,
                       failure_reason WHERE bill_id = ? ORDER BY applied_at
                """, (rs, i) -> mapInvoice(rs), billId);
    }

    public BigDecimal invoicedAmount(String billId) {
        BigDecimal sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM billing_invoice
                WHERE bill_id = ? AND status <> 'VOID'
                """, BigDecimal.class, billId);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    public void insertInvoice(InvoiceRow row) {
        jdbc.update("""
                INSERT INTO billing_invoice (invoice_id, tenant_id, bill_id, invoice_no, invoice_code,
                    invoice_type, title, tax_no, amount, tax_amount, total_amount, status, applied_at,
                    issued_at, sent_at, file_ref, remark, red_flush_of, source, failure_reason,
                    submitted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.invoiceId(), row.tenantId(), row.billId(), row.invoiceNo(),
                row.invoiceCode(), row.invoiceType(), row.title(), row.taxNo(), row.amount(),
                row.taxAmount(), row.totalAmount(), row.status(), ts(row.appliedAt()),
                ts(row.issuedAt()), ts(row.sentAt()), row.fileRef(), row.remark(),
                row.redFlushOf(), row.source(), row.failureReason(), ts(row.submittedAt()));
    }

    public void issueInvoice(String invoiceId, String invoiceNo, Instant issuedAt, String fileRef) {
        jdbc.update("""
                UPDATE billing_invoice SET invoice_no = ?, issued_at = ?, file_ref = ?, status = 'ISSUED'
                WHERE invoice_id = ? AND status = 'APPLIED'
                """, invoiceNo, ts(issuedAt), fileRef, invoiceId);
    }

    /** 税控开具成功：回填票号、发票代码与版式文件地址。 */
    public void completeInvoice(String invoiceId, String invoiceNo, String invoiceCode,
                                String taxControlNo, String fileRef, String source,
                                Instant issuedAt) {
        jdbc.update("""
                UPDATE billing_invoice SET invoice_no = ?, invoice_code = ?, tax_control_no = ?,
                    file_ref = ?, source = ?, issued_at = ?, submitted_at = COALESCE(submitted_at, ?),
                    status = 'ISSUED', failure_reason = NULL
                WHERE invoice_id = ? AND status IN ('APPLIED','SUBMITTING','FAILED')
                """, invoiceNo, invoiceCode, taxControlNo, fileRef, source, ts(issuedAt),
                ts(issuedAt), invoiceId);
    }

    public void markInvoiceSubmitting(String invoiceId, Instant now) {
        jdbc.update("""
                UPDATE billing_invoice SET status = 'SUBMITTING', submitted_at = ?, failure_reason = NULL
                WHERE invoice_id = ? AND status IN ('APPLIED','FAILED')
                """, ts(now), invoiceId);
    }

    public void markInvoiceFailed(String invoiceId, String reason) {
        jdbc.update("""
                UPDATE billing_invoice SET status = 'FAILED', failure_reason = ?
                WHERE invoice_id = ? AND status IN ('APPLIED','SUBMITTING','FAILED')
                """, reason, invoiceId);
    }

    public void markRedFlushed(String invoiceId) {
        jdbc.update("""
                UPDATE billing_invoice SET status = 'RED_FLUSHED'
                WHERE invoice_id = ? AND status IN ('ISSUED','SENT')
                """, invoiceId);
    }

    public void voidInvoice(String invoiceId) {
        jdbc.update("""
                UPDATE billing_invoice SET status = 'VOID'
                WHERE invoice_id = ? AND status IN ('APPLIED','ISSUED','SENT')
                """, invoiceId);
    }

    public List<InvoiceRow> listInvoices(String tenantId, int offset, int limit) {
        return jdbc.query("""
                SELECT invoice_id, tenant_id, bill_id, invoice_no, invoice_type, title, tax_no, amount, tax_amount,
                       total_amount, status, applied_at, issued_at, sent_at, file_ref, remark, invoice_code,
                       tax_control_no, red_flush_of, source, submitted_at, failure_reason WHERE tenant_id = ?
                ORDER BY applied_at DESC LIMIT ? OFFSET ?
                """, (rs, i) -> mapInvoice(rs), tenantId, limit, offset);
    }

    public long countInvoices(String tenantId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM billing_invoice WHERE tenant_id = ?", Long.class, tenantId);
        return count == null ? 0 : count;
    }

    public void ensureAccount(String tenantId, String currency, Instant now) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM billing_account WHERE tenant_id = ?", Integer.class, tenantId);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO billing_account (tenant_id, billing_mode, credit_limit, currency, status,
                    created_at, updated_at)
                VALUES (?, 'POSTPAID', 0, ?, 'ACTIVE', ?, ?)
                """, tenantId, currency, Timestamp.from(now), Timestamp.from(now));
    }

    private static BillRow mapBill(ResultSet rs) throws SQLException {
        return new BillRow(rs.getString("bill_id"), rs.getString("tenant_id"),
                rs.getString("subscription_id"), rs.getString("bill_no"),
                instant(rs, "period_start"), instant(rs, "period_end"), rs.getString("currency"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount"),
                rs.getBigDecimal("tax_rate"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("paid_amount"),
                rs.getString("status"), instant(rs, "due_date"), instant(rs, "issued_at"),
                instant(rs, "paid_at"), rs.getBoolean("usage_incomplete"),
                rs.getString("remark"), rs.getString("created_by"));
    }

    private static PaymentRow mapPayment(ResultSet rs) throws SQLException {
        return new PaymentRow(rs.getString("payment_id"), rs.getString("bill_id"),
                rs.getString("tenant_id"), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("method"), rs.getString("reference_no"), instant(rs, "paid_at"),
                rs.getString("status"), rs.getString("idempotency_key"),
                rs.getString("attachment_ref"), rs.getString("remark"), instant(rs, "created_at"));
    }

    private static InvoiceRow mapInvoice(ResultSet rs) throws SQLException {
        return new InvoiceRow(rs.getString("invoice_id"), rs.getString("tenant_id"),
                rs.getString("bill_id"), rs.getString("invoice_no"), rs.getString("invoice_code"),
                rs.getString("invoice_type"), rs.getString("title"), rs.getString("tax_no"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total_amount"), rs.getString("status"), instant(rs, "applied_at"),
                instant(rs, "issued_at"), instant(rs, "sent_at"), rs.getString("file_ref"),
                rs.getString("remark"), rs.getString("red_flush_of"), rs.getString("source"),
                rs.getString("failure_reason"), instant(rs, "submitted_at"));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
