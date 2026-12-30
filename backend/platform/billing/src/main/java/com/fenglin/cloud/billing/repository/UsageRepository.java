package com.fenglin.cloud.billing.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 用量明细与账期聚合。dedup_key 由采集方生成，重复上报不重复计量。
 */
@Repository
public class UsageRepository {

    private final JdbcTemplate jdbc;

    public UsageRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record RollupRow(String tenantId, String meterCode, Instant periodStart, BigDecimal quantity,
                            BigDecimal includedQty, BigDecimal overageQty, String status,
                            Instant closedAt) {
    }

    public boolean insert(String tenantId, String subscriptionId, String meterCode, BigDecimal quantity,
                          Instant measuredAt, Instant periodStart, String source, String dedupKey) {
        try {
            jdbc.update("""
                    INSERT INTO usage_meter (id, tenant_id, subscription_id, meter_code, quantity,
                        measured_at, period_start, source, dedup_key)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, "um_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                    tenantId, subscriptionId, meterCode, quantity, Timestamp.from(measuredAt),
                    Timestamp.from(periodStart), source, dedupKey);
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    public void rollup(String tenantId, String meterCode, Instant periodStart, BigDecimal quantity,
                       BigDecimal includedQty, String aggregation, Instant now) {
        List<RollupRow> existing = jdbc.query("""
                        SELECT tenant_id, meter_code, period_start, quantity, included_qty, overage_qty, status,
                               closed_at, updated_at FROM usage_rollup
                        WHERE tenant_id = ? AND meter_code = ? AND period_start = ?
                        """, (rs, i) -> map(rs), tenantId, meterCode, Timestamp.from(periodStart));
        BigDecimal merged = "MAX".equalsIgnoreCase(aggregation)
                ? (existing.isEmpty() ? quantity : existing.get(0).quantity().max(quantity))
                : (existing.isEmpty() ? quantity : existing.get(0).quantity().add(quantity));
        BigDecimal overage = merged.subtract(includedQty).max(BigDecimal.ZERO);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO usage_rollup (tenant_id, meter_code, period_start, quantity, included_qty,
                        overage_qty, status, closed_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'OPEN', NULL, ?)
                    """, tenantId, meterCode, Timestamp.from(periodStart), merged, includedQty,
                    overage, Timestamp.from(now));
        } else {
            jdbc.update("""
                    UPDATE usage_rollup SET quantity = ?, included_qty = ?, overage_qty = ?, updated_at = ?
                    WHERE tenant_id = ? AND meter_code = ? AND period_start = ?
                    """, merged, includedQty, overage, Timestamp.from(now), tenantId, meterCode,
                    Timestamp.from(periodStart));
        }
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<RollupRow> rollups(String tenantId) {
        return jdbc.query("""
                SELECT tenant_id, meter_code, period_start, quantity, included_qty, overage_qty, status, closed_at,
                       updated_at FROM usage_rollup WHERE tenant_id = ?
                ORDER BY period_start DESC, meter_code
                """, (rs, i) -> map(rs), tenantId);
    }

    /** 账期内的聚合行：按天/按期计量可能产生多行，由调用方按 aggregation 合并。 */
    public List<RollupRow> rollupsBetween(String tenantId, String meterCode, Instant from,
                                          Instant to) {
        return jdbc.query("""
                SELECT tenant_id, meter_code, period_start, quantity, included_qty, overage_qty, status, closed_at,
                       updated_at FROM usage_rollup
                WHERE tenant_id = ? AND meter_code = ? AND period_start >= ? AND period_start < ?
                ORDER BY period_start
                """, (rs, i) -> map(rs), tenantId, meterCode, Timestamp.from(from),
                Timestamp.from(to));
    }

    /**
     * 判断相关数据，入参依次为租户标识、编码、起始时间、截止时间。
     *
     * @param tenantId 租户标识
     *
     * @param meterCode 编码
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public boolean hasAnyRollup(String tenantId, String meterCode, Instant from, Instant to) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM usage_rollup
                WHERE tenant_id = ? AND meter_code = ? AND period_start >= ? AND period_start < ?
                """, Integer.class, tenantId, meterCode, Timestamp.from(from), Timestamp.from(to));
        return count != null && count > 0;
    }

    /**
     * 配额类用量累加（存储/导出/事件推送）：只累计数量，包含量由套餐配额表解释。
     */
    public void addQuantity(String tenantId, String meterCode, Instant periodStart, BigDecimal quantity,
                            Instant now) {
        int updated = jdbc.update("""
                UPDATE usage_rollup SET quantity = quantity + ?, updated_at = ?
                WHERE tenant_id = ? AND meter_code = ? AND period_start = ?
                """, quantity, Timestamp.from(now), tenantId, meterCode, Timestamp.from(periodStart));
        if (updated == 0) {
            try {
                jdbc.update("""
                        INSERT INTO usage_rollup (tenant_id, meter_code, period_start, quantity,
                            included_qty, overage_qty, status, closed_at, updated_at)
                        VALUES (?, ?, ?, ?, 0, 0, 'OPEN', NULL, ?)
                        """, tenantId, meterCode, Timestamp.from(periodStart), quantity,
                        Timestamp.from(now));
            } catch (DuplicateKeyException ex) {
                jdbc.update("""
                        UPDATE usage_rollup SET quantity = quantity + ?, updated_at = ?
                        WHERE tenant_id = ? AND meter_code = ? AND period_start = ?
                        """, quantity, Timestamp.from(now), tenantId, meterCode,
                        Timestamp.from(periodStart));
            }
        }
    }

    /** 账单出具后关闭账期聚合，避免后续采集改动已计费数据。 */
    public void close(String tenantId, String meterCode, Instant periodStart, Instant now) {
        jdbc.update("""
                UPDATE usage_rollup SET status = 'CLOSED', closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND meter_code = ? AND period_start = ? AND status = 'OPEN'
                """, Timestamp.from(now), Timestamp.from(now), tenantId, meterCode,
                Timestamp.from(periodStart));
    }

    /**
     * 处理相关数据，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param meterCode 编码
     *
     * @return 相关数据
     */
    public BigDecimal latestQuantity(String tenantId, String meterCode) {
        List<BigDecimal> values = jdbc.query("""
                        SELECT quantity FROM usage_rollup
                        WHERE tenant_id = ? AND meter_code = ?
                        ORDER BY period_start DESC LIMIT 1
                        """, (rs, i) -> rs.getBigDecimal("quantity"), tenantId, meterCode);
        return values.isEmpty() ? BigDecimal.ZERO : values.get(0);
    }

    /**
     * 判断相关数据，入参依次为租户标识、编码、periodStart 入参。
     *
     * @param tenantId 租户标识
     *
     * @param meterCode 编码
     *
     * @param periodStart periodStart 入参
     *
     * @return 相关数据
     */
    public boolean hasRollup(String tenantId, String meterCode, Instant periodStart) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM usage_rollup
                WHERE tenant_id = ? AND meter_code = ? AND period_start = ?
                """, Integer.class, tenantId, meterCode, Timestamp.from(periodStart));
        return count != null && count > 0;
    }

    private static RollupRow map(ResultSet rs) throws SQLException {
        Timestamp closed = rs.getTimestamp("closed_at");
        return new RollupRow(rs.getString("tenant_id"), rs.getString("meter_code"),
                rs.getTimestamp("period_start").toInstant(), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("included_qty"), rs.getBigDecimal("overage_qty"),
                rs.getString("status"), closed == null ? null : closed.toInstant());
    }
}
