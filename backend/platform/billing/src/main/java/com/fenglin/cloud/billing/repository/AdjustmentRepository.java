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
 * 调整账单（比例折算）读写。调整单一旦 ISSUED 金额不可改，仅可红冲/作废。
 */
@Repository
public class AdjustmentRepository {

    private final JdbcTemplate jdbc;

    public AdjustmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record AdjustmentRow(String adjustmentId, String tenantId, String subscriptionId,
                                String adjustmentNo, String adjustmentType, String reason,
                                String currency, BigDecimal creditAmount, BigDecimal chargeAmount,
                                BigDecimal taxAmount, BigDecimal netAmount, String status,
                                String billId, Instant effectiveAt, Instant periodStart,
                                Instant periodEnd, String idempotencyKey, String createdBy,
                                Instant createdAt, Instant updatedAt) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record AdjustmentLineRow(String lineId, String lineType, String description,
                                    BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                                    BigDecimal taxRate, BigDecimal taxAmount, int sortOrder) {
    }

    /**
     * 查询相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    public Optional<AdjustmentRow> find(String adjustmentId) {
        return jdbc.query("SELECT adjustment_id, tenant_id, subscription_id, adjustment_no, adjustment_type, reason, "
                + "currency, credit_amount, charge_amount, tax_amount, net_amount, status, bill_id, effective_at, "
                + "period_start, period_end, idempotency_key, created_by, created_at, "
                + "updated_at FROM billing_adjustment WHERE adjustment_id = ?",
                (rs, i) -> map(rs), adjustmentId).stream().findFirst();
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
    public Optional<AdjustmentRow> findByIdem(String subscriptionId, String idempotencyKey) {
        return jdbc.query("""
                        SELECT adjustment_id, tenant_id, subscription_id, adjustment_no, adjustment_type, reason,
                               currency, credit_amount, charge_amount, tax_amount, net_amount, status, bill_id,
                               effective_at, period_start, period_end, idempotency_key, created_by, created_at,
                               updated_at FROM billing_adjustment
                        WHERE subscription_id = ? AND idempotency_key = ?
                        """, (rs, i) -> map(rs), subscriptionId, idempotencyKey).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public List<AdjustmentRow> byBill(String billId) {
        return jdbc.query("SELECT adjustment_id, tenant_id, subscription_id, adjustment_no, adjustment_type, reason, "
                + "currency, credit_amount, charge_amount, tax_amount, net_amount, status, bill_id, effective_at, "
                + "period_start, period_end, idempotency_key, created_by, created_at, "
                + "updated_at FROM billing_adjustment WHERE bill_id = ? ORDER BY created_at",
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
    public List<AdjustmentRow> list(String tenantId, int offset, int limit) {
        return jdbc.query("""
                SELECT adjustment_id, tenant_id, subscription_id, adjustment_no, adjustment_type, reason, currency,
                       credit_amount, charge_amount, tax_amount, net_amount, status, bill_id, effective_at,
                       period_start, period_end, idempotency_key, created_by, created_at,
                       updated_at FROM billing_adjustment WHERE tenant_id = ?
                ORDER BY created_at DESC LIMIT ? OFFSET ?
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
                "SELECT COUNT(*) FROM billing_adjustment WHERE tenant_id = ?", Long.class, tenantId);
        return value == null ? 0 : value;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(AdjustmentRow row) {
        jdbc.update("""
                INSERT INTO billing_adjustment (adjustment_id, tenant_id, subscription_id,
                    adjustment_no, adjustment_type, reason, currency, credit_amount, charge_amount,
                    tax_amount, net_amount, status, bill_id, effective_at, period_start, period_end,
                    idempotency_key, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.adjustmentId(), row.tenantId(), row.subscriptionId(), row.adjustmentNo(),
                row.adjustmentType(), row.reason(), row.currency(), row.creditAmount(),
                row.chargeAmount(), row.taxAmount(), row.netAmount(), row.status(), row.billId(),
                ts(row.effectiveAt()), ts(row.periodStart()), ts(row.periodEnd()),
                row.idempotencyKey(), row.createdBy(), ts(row.createdAt()), ts(row.updatedAt()));
    }

    /**
     * 写入相关数据，入参依次为adjustmentId 入参、line 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @param line line 入参
     */
    public void insertLine(String adjustmentId, AdjustmentLineRow line) {
        jdbc.update("""
                INSERT INTO billing_adjustment_line (line_id, adjustment_id, line_type, description,
                    quantity, unit_price, amount, tax_rate, tax_amount, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, line.lineId(), adjustmentId, line.lineType(), line.description(),
                line.quantity(), line.unitPrice(), line.amount(), line.taxRate(), line.taxAmount(),
                line.sortOrder());
    }

    /**
     * 处理相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    public List<AdjustmentLineRow> lines(String adjustmentId) {
        return jdbc.query("""
                SELECT line_id, adjustment_id, line_type, description, quantity, unit_price, amount, tax_rate,
                       tax_amount, sort_order FROM billing_adjustment_line WHERE adjustment_id = ? ORDER BY sort_order
                """, (rs, i) -> new AdjustmentLineRow(rs.getString("line_id"),
                rs.getString("line_type"), rs.getString("description"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("tax_rate"),
                rs.getBigDecimal("tax_amount"), rs.getInt("sort_order")), adjustmentId);
    }

    /**
     * 更新相关数据，入参依次为adjustmentId 入参、状态、billId 入参、now 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @param status 状态
     *
     * @param billId billId 入参
     *
     * @param now now 入参
     */
    public void updateStatus(String adjustmentId, String status, String billId, Instant now) {
        jdbc.update("""
                UPDATE billing_adjustment SET status = ?, bill_id = COALESCE(?, bill_id),
                    updated_at = ? WHERE adjustment_id = ?
                """, status, billId, ts(now), adjustmentId);
    }

    /** 账单支付完成时联动结算对应的调整单（正数调整）。 */
    public int settleByBill(String billId, Instant now) {
        return jdbc.update("""
                UPDATE billing_adjustment SET status = 'SETTLED', updated_at = ?
                WHERE bill_id = ? AND status IN ('DRAFT','ISSUED')
                """, ts(now), billId);
    }

    private static AdjustmentRow map(ResultSet rs) throws SQLException {
        return new AdjustmentRow(rs.getString("adjustment_id"), rs.getString("tenant_id"),
                rs.getString("subscription_id"), rs.getString("adjustment_no"),
                rs.getString("adjustment_type"), rs.getString("reason"), rs.getString("currency"),
                rs.getBigDecimal("credit_amount"), rs.getBigDecimal("charge_amount"),
                rs.getBigDecimal("tax_amount"), rs.getBigDecimal("net_amount"),
                rs.getString("status"), rs.getString("bill_id"), instant(rs, "effective_at"),
                instant(rs, "period_start"), instant(rs, "period_end"),
                rs.getString("idempotency_key"), rs.getString("created_by"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
