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
 * 订阅事实仓储：subscription / subscription_item / subscription_event / subscription_change。
 */
@Repository
public class SubscriptionRepository {

    private static final String ACTIVE_STATUSES = "'TRIAL','ACTIVE','PAST_DUE','SUSPENDED'";

    private final JdbcTemplate jdbc;

    public SubscriptionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 订阅记录，作为计费域内部传递的数据载体。
     */
    public record SubscriptionRow(String subscriptionId, String tenantId, String productCode,
                                  String planCode, int planVersion, String status, String billingCycle,
                                  Instant startAt, Instant currentPeriodStart, Instant currentPeriodEnd,
                                  Instant trialEndAt, boolean cancelAtPeriodEnd, int seats,
                                  boolean autoRenew, String source, int revision,
                                  Instant createdAt, Instant updatedAt) {
    }

    /**
     * 项目记录，作为计费域内部传递的数据载体。
     */
    public record ItemRow(String itemId, String subscriptionId, String tenantId, String itemType,
                          String itemCode, BigDecimal quantity, BigDecimal unitPrice, String currency,
                          Instant effectiveFrom, Instant effectiveTo, String status) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record ChangeRow(String changeId, String subscriptionId, String tenantId, String changeType,
                            String targetJson, Instant effectiveAt, String status, String reason,
                            Instant createdAt, Instant appliedAt) {
    }

    /**
     * 查询相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    public Optional<SubscriptionRow> findById(String subscriptionId) {
        return jdbc.query("""
                        SELECT subscription_id, tenant_id, product_code, plan_code, plan_version, status,
                               billing_cycle, start_at, current_period_start, current_period_end, trial_end_at,
                               cancel_at_period_end, seats, auto_renew, source, revision, created_at,
                               updated_at FROM subscription WHERE subscription_id = ?
                        """, (rs, i) -> map(rs), subscriptionId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param productCode 编码
     *
     * @return 相关数据
     */
    public Optional<SubscriptionRow> findCurrent(String tenantId, String productCode) {
        return jdbc.query("""
                        SELECT subscription_id, tenant_id, product_code, plan_code, plan_version, status,
                               billing_cycle, start_at, current_period_start, current_period_end, trial_end_at,
                               cancel_at_period_end, seats, auto_renew, source, revision, created_at,
                               updated_at FROM subscription
                        WHERE tenant_id = ? AND product_code = ? AND status IN (%s)
                        ORDER BY created_at DESC
                        """.formatted(ACTIVE_STATUSES),
                (rs, i) -> map(rs), tenantId, productCode).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<SubscriptionRow> findByStatus(String status) {
        return jdbc.query("SELECT subscription_id, tenant_id, product_code, plan_code, plan_version, status, "
                + "billing_cycle, start_at, current_period_start, current_period_end, trial_end_at, "
                + "cancel_at_period_end, seats, auto_renew, source, revision, created_at, "
                + "updated_at FROM subscription WHERE status = ? ORDER BY created_at",
                (rs, i) -> map(rs), status);
    }

    /**
     * 查询相关数据，入参依次为until 入参。
     *
     * @param until until 入参
     *
     * @return 相关数据
     */
    public List<SubscriptionRow> findRenewalDue(Instant until) {
        return jdbc.query("""
                SELECT subscription_id, tenant_id, product_code, plan_code, plan_version, status, billing_cycle,
                       start_at, current_period_start, current_period_end, trial_end_at, cancel_at_period_end, seats,
                       auto_renew, source, revision, created_at, updated_at FROM subscription
                WHERE status = 'ACTIVE' AND auto_renew = TRUE AND current_period_end <= ?
                ORDER BY current_period_end
                """, (rs, i) -> map(rs), Timestamp.from(until));
    }

    /**
     * 查询相关数据，入参依次为状态、before 入参。
     *
     * @param status 状态
     *
     * @param before before 入参
     *
     * @return 相关数据
     */
    public List<SubscriptionRow> findPeriodEndingBefore(String status, Instant before) {
        return jdbc.query("""
                SELECT subscription_id, tenant_id, product_code, plan_code, plan_version, status, billing_cycle,
                       start_at, current_period_start, current_period_end, trial_end_at, cancel_at_period_end, seats,
                       auto_renew, source, revision, created_at,
                       updated_at FROM subscription WHERE status = ? AND current_period_end <= ?
                ORDER BY current_period_end
                """, (rs, i) -> map(rs), status, Timestamp.from(before));
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(SubscriptionRow row) {
        jdbc.update("""
                INSERT INTO subscription (subscription_id, tenant_id, product_code, plan_code, plan_version,
                    status, billing_cycle, start_at, current_period_start, current_period_end, trial_end_at,
                    cancel_at_period_end, seats, auto_renew, source, revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.subscriptionId(), row.tenantId(), row.productCode(), row.planCode(),
                row.planVersion(), row.status(), row.billingCycle(), ts(row.startAt()),
                ts(row.currentPeriodStart()), ts(row.currentPeriodEnd()), ts(row.trialEndAt()),
                row.cancelAtPeriodEnd(), row.seats(), row.autoRenew(), row.source(), row.revision(),
                ts(row.createdAt()), ts(row.updatedAt()));
    }

    public void updateStatus(String subscriptionId, String status, Instant trialEndAt,
                             boolean cancelAtPeriodEnd, Instant updatedAt) {
        jdbc.update("""
                UPDATE subscription SET status = ?, trial_end_at = ?, cancel_at_period_end = ?,
                    revision = revision + 1, updated_at = ?
                WHERE subscription_id = ?
                """, status, ts(trialEndAt), cancelAtPeriodEnd, ts(updatedAt), subscriptionId);
    }

    public void updatePlan(String subscriptionId, String planCode, int planVersion, int seats,
                           String billingCycle, Instant updatedAt) {
        jdbc.update("""
                UPDATE subscription SET plan_code = ?, plan_version = ?, seats = ?, billing_cycle = ?,
                    revision = revision + 1, updated_at = ?
                WHERE subscription_id = ?
                """, planCode, planVersion, seats, billingCycle, ts(updatedAt), subscriptionId);
    }

    /**
     * 更新相关数据，入参依次为订阅、seats 入参、updatedAt 入参。
     *
     * @param subscriptionId 订阅
     *
     * @param seats seats 入参
     *
     * @param updatedAt updatedAt 入参
     */
    public void updateSeats(String subscriptionId, int seats, Instant updatedAt) {
        jdbc.update("""
                UPDATE subscription SET seats = ?, revision = revision + 1, updated_at = ?
                WHERE subscription_id = ?
                """, seats, ts(updatedAt), subscriptionId);
    }

    public void updatePeriod(String subscriptionId, Instant periodStart, Instant periodEnd,
                             Instant trialEndAt, String status, Instant updatedAt) {
        jdbc.update("""
                UPDATE subscription SET current_period_start = ?, current_period_end = ?,
                    trial_end_at = ?, status = ?, cancel_at_period_end = FALSE,
                    revision = revision + 1, updated_at = ?
                WHERE subscription_id = ?
                """, ts(periodStart), ts(periodEnd), ts(trialEndAt), status, ts(updatedAt),
                subscriptionId);
    }

    /**
     * 写入项目，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertItem(ItemRow row) {
        jdbc.update("""
                INSERT INTO subscription_item (item_id, subscription_id, tenant_id, item_type, item_code,
                    quantity, unit_price, currency, effective_from, effective_to, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.itemId(), row.subscriptionId(), row.tenantId(), row.itemType(),
                row.itemCode(), row.quantity(), row.unitPrice(), row.currency(),
                ts(row.effectiveFrom()), ts(row.effectiveTo()), row.status());
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    public List<ItemRow> items(String subscriptionId) {
        return jdbc.query("""
                SELECT item_id, subscription_id, tenant_id, item_type, item_code, quantity, unit_price, currency,
                       effective_from, effective_to, status FROM subscription_item WHERE subscription_id = ?
                ORDER BY item_type, item_code
                """, (rs, i) -> mapItem(rs), subscriptionId);
    }

    /**
     * 查询项目，入参依次为订阅、项目、项目编码。
     *
     * @param subscriptionId 订阅
     *
     * @param itemType 项目
     *
     * @param itemCode 项目编码
     *
     * @return 项目
     */
    public Optional<ItemRow> findActiveItem(String subscriptionId, String itemType, String itemCode) {
        return jdbc.query("""
                        SELECT item_id, subscription_id, tenant_id, item_type, item_code, quantity, unit_price,
                               currency, effective_from, effective_to, status FROM subscription_item
                        WHERE subscription_id = ? AND item_type = ? AND item_code = ? AND status = 'ACTIVE'
                        """, (rs, i) -> mapItem(rs), subscriptionId, itemType, itemCode)
                .stream().findFirst();
    }

    /**
     * 关闭项目，入参依次为项目、effectiveTo 入参。
     *
     * @param itemId 项目
     *
     * @param effectiveTo effectiveTo 入参
     */
    public void closeItem(String itemId, Instant effectiveTo) {
        jdbc.update("""
                UPDATE subscription_item SET status = 'CLOSED', effective_to = ?
                WHERE item_id = ? AND status = 'ACTIVE'
                """, ts(effectiveTo), itemId);
    }

    /**
     * 更新项目，入参依次为项目、quantity 入参。
     *
     * @param itemId 项目
     *
     * @param quantity quantity 入参
     */
    public void updateItemQuantity(String itemId, BigDecimal quantity) {
        jdbc.update("UPDATE subscription_item SET quantity = ? WHERE item_id = ?", quantity, itemId);
    }

    /**
     * 更新项目，入参依次为项目、unitPrice 入参。
     *
     * @param itemId 项目
     *
     * @param unitPrice unitPrice 入参
     */
    public void updateItemPrice(String itemId, BigDecimal unitPrice) {
        jdbc.update("UPDATE subscription_item SET unit_price = ? WHERE item_id = ?", unitPrice, itemId);
    }

    public void insertEvent(String eventId, String subscriptionId, String tenantId, String eventType,
                            String fromStatus, String toStatus, Instant effectiveAt, String payloadJson,
                            String operatorId, String operatorName, String reason, Instant now) {
        jdbc.update("""
                INSERT INTO subscription_event (id, subscription_id, tenant_id, event_type, from_status,
                    to_status, effective_at, payload_json, operator_id, operator_name, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, eventId, subscriptionId, tenantId, eventType, fromStatus, toStatus,
                ts(effectiveAt), payloadJson, operatorId, operatorName, reason, ts(now));
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertChange(ChangeRow row) {
        jdbc.update("""
                INSERT INTO subscription_change (change_id, subscription_id, tenant_id, change_type,
                    target_json, effective_at, status, reason, created_at, applied_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.changeId(), row.subscriptionId(), row.tenantId(), row.changeType(),
                row.targetJson(), ts(row.effectiveAt()), row.status(), row.reason(),
                ts(row.createdAt()), ts(row.appliedAt()));
    }

    /**
     * 处理相关数据，入参依次为now 入参。
     *
     * @param now now 入参
     *
     * @return 相关数据
     */
    public List<ChangeRow> dueChanges(Instant now) {
        return jdbc.query("""
                SELECT change_id, subscription_id, tenant_id, change_type, target_json, effective_at, status, reason,
                       created_at, applied_at FROM subscription_change
                WHERE status = 'PENDING' AND effective_at <= ?
                ORDER BY effective_at
                """, (rs, i) -> mapChange(rs), Timestamp.from(now));
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    public List<ChangeRow> pendingChanges(String subscriptionId) {
        return jdbc.query("""
                SELECT change_id, subscription_id, tenant_id, change_type, target_json, effective_at, status, reason,
                       created_at, applied_at FROM subscription_change WHERE subscription_id = ? AND status = 'PENDING'
                ORDER BY created_at
                """, (rs, i) -> mapChange(rs), subscriptionId);
    }

    /**
     * 提交相关数据，入参依次为changeId 入参、now 入参。
     *
     * @param changeId changeId 入参
     *
     * @param now now 入参
     */
    public void applyChange(String changeId, Instant now) {
        jdbc.update("""
                UPDATE subscription_change SET status = 'APPLIED', applied_at = ?
                WHERE change_id = ? AND status = 'PENDING'
                """, Timestamp.from(now), changeId);
    }

    /**
     * 取消相关数据，入参依次为changeId 入参、now 入参。
     *
     * @param changeId changeId 入参
     *
     * @param now now 入参
     */
    public void cancelChange(String changeId, Instant now) {
        jdbc.update("""
                UPDATE subscription_change SET status = 'CANCELLED', applied_at = ?
                WHERE change_id = ? AND status = 'PENDING'
                """, Timestamp.from(now), changeId);
    }

    private static SubscriptionRow map(ResultSet rs) throws SQLException {
        return new SubscriptionRow(rs.getString("subscription_id"), rs.getString("tenant_id"),
                rs.getString("product_code"), rs.getString("plan_code"), rs.getInt("plan_version"),
                rs.getString("status"), rs.getString("billing_cycle"), instant(rs, "start_at"),
                instant(rs, "current_period_start"), instant(rs, "current_period_end"),
                instant(rs, "trial_end_at"), rs.getBoolean("cancel_at_period_end"),
                rs.getInt("seats"), rs.getBoolean("auto_renew"), rs.getString("source"),
                rs.getInt("revision"), instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static ItemRow mapItem(ResultSet rs) throws SQLException {
        return new ItemRow(rs.getString("item_id"), rs.getString("subscription_id"),
                rs.getString("tenant_id"), rs.getString("item_type"), rs.getString("item_code"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"), rs.getString("currency"),
                instant(rs, "effective_from"), instant(rs, "effective_to"), rs.getString("status"));
    }

    private static ChangeRow mapChange(ResultSet rs) throws SQLException {
        return new ChangeRow(rs.getString("change_id"), rs.getString("subscription_id"),
                rs.getString("tenant_id"), rs.getString("change_type"), rs.getString("target_json"),
                instant(rs, "effective_at"), rs.getString("status"), rs.getString("reason"),
                instant(rs, "created_at"), instant(rs, "applied_at"));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
