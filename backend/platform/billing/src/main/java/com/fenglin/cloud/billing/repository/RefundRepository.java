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
 * 退款单读写：状态机 REQUESTED → APPROVED → PAID；REQUESTED/APPROVED → REJECTED/CANCELLED。
 */
@Repository
public class RefundRepository {

    private final JdbcTemplate jdbc;

    public RefundRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record RefundRow(String refundId, String tenantId, String subscriptionId,
                            String adjustmentId, String billId, String refundNo, String channel,
                            BigDecimal amount, String currency, String status, String reason,
                            String referenceNo, String requestedBy, String idempotencyKey,
                            Instant requestedAt, Instant approvedAt, Instant paidAt,
                            Instant updatedAt) {
    }

    /**
     * 查询相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    public Optional<RefundRow> find(String refundId) {
        return jdbc.query("SELECT refund_id, tenant_id, subscription_id, adjustment_id, bill_id, refund_no, channel, "
                + "amount, currency, status, reason, reference_no, requested_by, idempotency_key, requested_at, "
                + "approved_at, paid_at, updated_at FROM billing_refund WHERE refund_id = ?",
                (rs, i) -> map(rs), refundId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为订阅、幂等密钥。
     *
     * @param subscriptionId 订阅
     *
     * @param idempotencyKey 幂等密钥
     *
     * @return 相关数据
     */
    public Optional<RefundRow> findByIdem(String subscriptionId, String idempotencyKey) {
        return jdbc.query("""
                        SELECT refund_id, tenant_id, subscription_id, adjustment_id, bill_id, refund_no, channel,
                               amount, currency, status, reason, reference_no, requested_by, idempotency_key,
                               requested_at, approved_at, paid_at, updated_at FROM billing_refund
                        WHERE subscription_id = ? AND idempotency_key = ?
                        """, (rs, i) -> map(rs), subscriptionId, idempotencyKey).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    public Optional<RefundRow> findByAdjustment(String adjustmentId) {
        return jdbc.query("""
                        SELECT refund_id, tenant_id, subscription_id, adjustment_id, bill_id, refund_no, channel,
                               amount, currency, status, reason, reference_no, requested_by, idempotency_key,
                               requested_at, approved_at, paid_at, updated_at FROM billing_refund
                        WHERE adjustment_id = ? AND status <> 'CANCELLED'
                        ORDER BY requested_at DESC
                        """, (rs, i) -> map(rs), adjustmentId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public List<RefundRow> byBill(String billId) {
        return jdbc.query("SELECT refund_id, tenant_id, subscription_id, adjustment_id, bill_id, refund_no, channel, "
                + "amount, currency, status, reason, reference_no, requested_by, idempotency_key, requested_at, "
                + "approved_at, paid_at, updated_at FROM billing_refund WHERE bill_id = ? ORDER BY requested_at DESC",
                (rs, i) -> map(rs), billId);
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、offset 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param offset offset 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<RefundRow> list(String tenantId, int offset, int limit) {
        return jdbc.query("""
                SELECT refund_id, tenant_id, subscription_id, adjustment_id, bill_id, refund_no, channel, amount,
                       currency, status, reason, reference_no, requested_by, idempotency_key, requested_at,
                       approved_at, paid_at, updated_at FROM billing_refund WHERE tenant_id = ?
                ORDER BY requested_at DESC LIMIT ? OFFSET ?
                """, (rs, i) -> map(rs), tenantId, limit, offset);
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public long count(String tenantId) {
        Long value = jdbc.queryForObject(
                "SELECT COUNT(*) FROM billing_refund WHERE tenant_id = ?", Long.class, tenantId);
        return value == null ? 0 : value;
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public BigDecimal refundedAmountByBill(String billId) {
        BigDecimal sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM billing_refund
                WHERE bill_id = ? AND status IN ('REQUESTED','APPROVED','PAID')
                """, BigDecimal.class, billId);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(RefundRow row) {
        jdbc.update("""
                INSERT INTO billing_refund (refund_id, tenant_id, subscription_id, adjustment_id,
                    bill_id, refund_no, channel, amount, currency, status, reason, reference_no,
                    requested_by, idempotency_key, requested_at, approved_at, paid_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.refundId(), row.tenantId(), row.subscriptionId(), row.adjustmentId(),
                row.billId(), row.refundNo(), row.channel(), row.amount(), row.currency(),
                row.status(), row.reason(), row.referenceNo(), row.requestedBy(),
                row.idempotencyKey(), ts(row.requestedAt()), ts(row.approvedAt()), ts(row.paidAt()),
                ts(row.updatedAt()));
    }

    /**
     * 审批通过相关数据，入参依次为refundId 入参、now 入参。
     *
     * @param refundId refundId 入参
     *
     * @param now now 入参
     *
     * @return 相关数据
     */
    public int approve(String refundId, Instant now) {
        return jdbc.update("""
                UPDATE billing_refund SET status = 'APPROVED', approved_at = ?, updated_at = ?
                WHERE refund_id = ? AND status = 'REQUESTED'
                """, ts(now), ts(now), refundId);
    }

    /**
     * 驳回相关数据，入参依次为refundId 入参、变更原因、now 入参。
     *
     * @param refundId refundId 入参
     *
     * @param reason 变更原因
     *
     * @param now now 入参
     *
     * @return 相关数据
     */
    public int reject(String refundId, String reason, Instant now) {
        return jdbc.update("""
                UPDATE billing_refund SET status = 'REJECTED', reason = COALESCE(?, reason),
                    updated_at = ?
                WHERE refund_id = ? AND status IN ('REQUESTED','APPROVED')
                """, reason, ts(now), refundId);
    }

    /**
     * 取消相关数据，入参依次为refundId 入参、now 入参。
     *
     * @param refundId refundId 入参
     *
     * @param now now 入参
     *
     * @return 相关数据
     */
    public int cancel(String refundId, Instant now) {
        return jdbc.update("""
                UPDATE billing_refund SET status = 'CANCELLED', updated_at = ?
                WHERE refund_id = ? AND status IN ('REQUESTED','APPROVED')
                """, ts(now), refundId);
    }

    /**
     * 处理薪酬，入参依次为refundId 入参、referenceNo 入参、paidAt 入参。
     *
     * @param refundId refundId 入参
     *
     * @param referenceNo referenceNo 入参
     *
     * @param paidAt paidAt 入参
     *
     * @return 薪酬
     */
    public int pay(String refundId, String referenceNo, Instant paidAt) {
        return jdbc.update("""
                UPDATE billing_refund SET status = 'PAID', reference_no = ?, paid_at = ?,
                    approved_at = COALESCE(approved_at, ?), updated_at = ?
                WHERE refund_id = ? AND status IN ('REQUESTED','APPROVED')
                """, referenceNo, ts(paidAt), ts(paidAt), ts(paidAt), refundId);
    }

    private static RefundRow map(ResultSet rs) throws SQLException {
        return new RefundRow(rs.getString("refund_id"), rs.getString("tenant_id"),
                rs.getString("subscription_id"), rs.getString("adjustment_id"),
                rs.getString("bill_id"), rs.getString("refund_no"), rs.getString("channel"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("status"),
                rs.getString("reason"), rs.getString("reference_no"),
                rs.getString("requested_by"), rs.getString("idempotency_key"),
                instant(rs, "requested_at"), instant(rs, "approved_at"), instant(rs, "paid_at"),
                instant(rs, "updated_at"));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
