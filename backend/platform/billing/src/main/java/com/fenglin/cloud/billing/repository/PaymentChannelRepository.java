package com.fenglin.cloud.billing.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 在线支付单、回调日志与对账结果。
 */
@Repository
public class PaymentChannelRepository {

    private final JdbcTemplate jdbc;

    public PaymentChannelRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 订单记录，作为计费域内部传递的数据载体。
     */
    public record OrderRow(String orderId, String tenantId, String billId, String channel,
                           String mode, BigDecimal amount, String currency, String status,
                           String payUrl, String prepayRef, String instruction,
                           String idempotencyKey, Instant expireAt, String createdBy,
                           Instant createdAt, Instant updatedAt) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record CallbackRow(String callbackId, String channel, String channelCallbackId,
                              String orderId, String tenantId, boolean verified, boolean processed,
                              BigDecimal amount, String transactionId, String result,
                              String payload, Instant createdAt) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record ReconciliationRow(String reconciliationId, String channel, String billDate,
                                    int statementCount, int matchedCount, int onlyLocalCount,
                                    int onlyChannelCount, int mismatchCount, String status,
                                    String detailJson, Instant createdAt) {
    }

    /**
     * 查询相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public Optional<OrderRow> find(String orderId) {
        return jdbc.query("SELECT order_id, tenant_id, bill_id, channel, mode, amount, currency, status, pay_url, "
                + "prepay_ref, instruction, idempotency_key, expire_at, created_by, created_at, "
                + "updated_at FROM payment_order WHERE order_id = ?",
                (rs, i) -> mapOrder(rs), orderId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为billId 入参、幂等密钥。
     *
     * @param billId billId 入参
     *
     * @param idempotencyKey 幂等密钥
     *
     * @return 相关数据
     */
    public Optional<OrderRow> findByIdem(String billId, String idempotencyKey) {
        return jdbc.query("""
                        SELECT order_id, tenant_id, bill_id, channel, mode, amount, currency, status, pay_url,
                               prepay_ref, instruction, idempotency_key, expire_at, created_by, created_at,
                               updated_at FROM payment_order WHERE bill_id = ? AND idempotency_key = ?
                        """, (rs, i) -> mapOrder(rs), billId, idempotencyKey).stream().findFirst();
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
    public List<OrderRow> list(String tenantId, int offset, int limit) {
        return jdbc.query("""
                SELECT order_id, tenant_id, bill_id, channel, mode, amount, currency, status, pay_url, prepay_ref,
                       instruction, idempotency_key, expire_at, created_by, created_at,
                       updated_at FROM payment_order WHERE tenant_id = ?
                ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, (rs, i) -> mapOrder(rs), tenantId, limit, offset);
    }

    /**
     * 处理相关数据，入参依次为渠道、起始时间、截止时间。
     *
     * @param channel 渠道
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<OrderRow> paid(String channel, Instant from, Instant to) {
        return jdbc.query("""
                SELECT order_id, tenant_id, bill_id, channel, mode, amount, currency, status, pay_url, prepay_ref,
                       instruction, idempotency_key, expire_at, created_by, created_at, updated_at FROM payment_order
                WHERE channel = ? AND status = 'PAID' AND updated_at >= ? AND updated_at < ?
                ORDER BY updated_at
                """, (rs, i) -> mapOrder(rs), channel, Timestamp.from(from), Timestamp.from(to));
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(OrderRow row) {
        jdbc.update("""
                INSERT INTO payment_order (order_id, tenant_id, bill_id, channel, mode, amount,
                    currency, status, pay_url, prepay_ref, instruction, idempotency_key, expire_at,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.orderId(), row.tenantId(), row.billId(), row.channel(), row.mode(),
                row.amount(), row.currency(), row.status(), row.payUrl(), row.prepayRef(),
                row.instruction(), row.idempotencyKey(), row.expireAt() == null ? null
                        : Timestamp.from(row.expireAt()), row.createdBy(),
                Timestamp.from(row.createdAt()), Timestamp.from(row.updatedAt()));
    }

    /**
     * 更新相关数据，入参依次为订单标识、状态、prepayRef 入参、now 入参。
     *
     * @param orderId 订单标识
     *
     * @param status 状态
     *
     * @param prepayRef prepayRef 入参
     *
     * @param now now 入参
     */
    public void updateStatus(String orderId, String status, String prepayRef, Instant now) {
        jdbc.update("""
                UPDATE payment_order SET status = ?, prepay_ref = COALESCE(?, prepay_ref),
                    updated_at = ? WHERE order_id = ?
                """, status, prepayRef, Timestamp.from(now), orderId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 相关数据
     */
    public boolean insertCallback(CallbackRow row) {
        try {
            jdbc.update("""
                    INSERT INTO payment_callback_log (callback_id, channel, channel_callback_id,
                        order_id, tenant_id, verified, processed, amount, transaction_id, result,
                        payload, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.callbackId(), row.channel(), row.channelCallbackId(), row.orderId(),
                    row.tenantId(), row.verified(), row.processed(), row.amount(),
                    row.transactionId(), row.result(), row.payload(),
                    Timestamp.from(row.createdAt()));
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    /**
     * 查询相关数据，入参依次为渠道、渠道。
     *
     * @param channel 渠道
     *
     * @param channelCallbackId 渠道
     *
     * @return 相关数据
     */
    public Optional<CallbackRow> findCallback(String channel, String channelCallbackId) {
        return jdbc.query("""
                        SELECT callback_id, channel, channel_callback_id, order_id, tenant_id, verified, processed,
                               amount, transaction_id, result, payload, created_at FROM payment_callback_log
                        WHERE channel = ? AND channel_callback_id = ?
                        """, (rs, i) -> mapCallback(rs), channel, channelCallbackId).stream().findFirst();
    }

    public void finishCallback(String channel, String channelCallbackId, boolean processed,
                               String result) {
        jdbc.update("""
                UPDATE payment_callback_log SET processed = ?, result = ?
                WHERE channel = ? AND channel_callback_id = ?
                """, processed, result, channel, channelCallbackId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertReconciliation(ReconciliationRow row) {
        jdbc.update("""
                INSERT INTO payment_reconciliation (reconciliation_id, channel, bill_date,
                    statement_count, matched_count, only_local_count, only_channel_count,
                    mismatch_count, status, detail_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.reconciliationId(), row.channel(), row.billDate(), row.statementCount(),
                row.matchedCount(), row.onlyLocalCount(), row.onlyChannelCount(),
                row.mismatchCount(), row.status(), row.detailJson(),
                Timestamp.from(row.createdAt()));
    }

    /**
     * 查询相关数据，入参依次为渠道、billDate 入参。
     *
     * @param channel 渠道
     *
     * @param billDate billDate 入参
     *
     * @return 相关数据
     */
    public Optional<ReconciliationRow> findReconciliation(String channel, String billDate) {
        return jdbc.query("""
                        SELECT reconciliation_id, channel, bill_date, statement_count, matched_count,
                               only_local_count, only_channel_count, mismatch_count, status, detail_json,
                               created_at FROM payment_reconciliation WHERE channel = ? AND bill_date = ?
                        """, (rs, i) -> mapReconciliation(rs), channel, billDate).stream().findFirst();
    }

    private static OrderRow mapOrder(ResultSet rs) throws SQLException {
        return new OrderRow(rs.getString("order_id"), rs.getString("tenant_id"),
                rs.getString("bill_id"), rs.getString("channel"), rs.getString("mode"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("status"),
                rs.getString("pay_url"), rs.getString("prepay_ref"),
                rs.getString("instruction"), rs.getString("idempotency_key"),
                instant(rs, "expire_at"), rs.getString("created_by"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static CallbackRow mapCallback(ResultSet rs) throws SQLException {
        return new CallbackRow(rs.getString("callback_id"), rs.getString("channel"),
                rs.getString("channel_callback_id"), rs.getString("order_id"),
                rs.getString("tenant_id"), rs.getBoolean("verified"), rs.getBoolean("processed"),
                rs.getBigDecimal("amount"), rs.getString("transaction_id"), rs.getString("result"),
                rs.getString("payload"), instant(rs, "created_at"));
    }

    private static ReconciliationRow mapReconciliation(ResultSet rs) throws SQLException {
        return new ReconciliationRow(rs.getString("reconciliation_id"), rs.getString("channel"),
                rs.getString("bill_date"), rs.getInt("statement_count"),
                rs.getInt("matched_count"), rs.getInt("only_local_count"),
                rs.getInt("only_channel_count"), rs.getInt("mismatch_count"),
                rs.getString("status"), rs.getString("detail_json"), instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
