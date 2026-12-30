package com.fenglin.cloud.integration.webhook;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Json;

/**
 * Webhook 订阅与投递存储（设计 02 §7、§10）。
 */
@Repository
public class WebhookRepository {

    private final JdbcTemplate jdbc;
    private final Json json;

    public WebhookRepository(JdbcTemplate jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * 订阅记录，作为集成平台域内部传递的数据载体。
     */
    public record SubscriptionRow(String subscriptionId, String tenantId, String instanceId,
                                  String objectCode, List<String> events, String url,
                                  String secretCipher, String secretLast4, String headersJson,
                                  String orderingMode, int maxAttempts, int timeoutMs,
                                  String status, int consecutiveFailures, Instant pausedUntil,
                                  Instant createdAt, Instant updatedAt) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record DeliveryRow(String deliveryId, String tenantId, String subscriptionId,
                              String instanceId, String objectCode, String eventId,
                              String eventType, String status, int attempts,
                              Instant nextAttemptAt, Integer lastHttpStatus, String lastError,
                              String payloadCipher, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 写入订阅，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertSubscription(SubscriptionRow row) {
        jdbc.update("""
                        INSERT INTO webhook_subscription (subscription_id, tenant_id, instance_id,
                            object_code, events, url, secret_cipher, secret_last4, headers_json,
                            ordering_mode, max_attempts, timeout_ms, status,
                            consecutive_failures, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.subscriptionId(), row.tenantId(), row.instanceId(), row.objectCode(),
                String.join(",", row.events()), row.url(), row.secretCipher(),
                row.secretLast4(), row.headersJson(), row.orderingMode(), row.maxAttempts(),
                row.timeoutMs(), row.status(), row.consecutiveFailures(),
                Timestamp.from(row.createdAt()), Timestamp.from(row.updatedAt()));
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、实例。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public List<SubscriptionRow> listSubscriptions(String tenantId, String instanceId) {
        return jdbc.query("""
                        SELECT subscription_id, tenant_id, instance_id, object_code, events, url, secret_cipher,
                               secret_last4, headers_json, ordering_mode, max_attempts, timeout_ms, status,
                               consecutive_failures, paused_until, created_at, updated_at FROM webhook_subscription
                         WHERE tenant_id = ? AND instance_id = ? ORDER BY created_at DESC
                        """, this::mapSubscription, tenantId, instanceId);
    }

    /**
     * 查询订阅，入参依次为租户标识、订阅。
     *
     * @param tenantId 租户标识
     *
     * @param subscriptionId 订阅
     *
     * @return 订阅
     */
    public Optional<SubscriptionRow> findSubscription(String tenantId, String subscriptionId) {
        return jdbc.query("""
                        SELECT subscription_id, tenant_id, instance_id, object_code, events, url, secret_cipher,
                               secret_last4, headers_json, ordering_mode, max_attempts, timeout_ms, status,
                               consecutive_failures, paused_until, created_at, updated_at FROM webhook_subscription
                         WHERE tenant_id = ? AND subscription_id = ?
                        """, this::mapSubscription, tenantId, subscriptionId).stream().findFirst();
    }

    /**
     * 查询订阅，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 订阅
     */
    public Optional<SubscriptionRow> findSubscriptionById(String subscriptionId) {
        return jdbc.query("SELECT subscription_id, tenant_id, instance_id, object_code, events, url, secret_cipher, "
                + "secret_last4, headers_json, ordering_mode, max_attempts, timeout_ms, status, "
                + "consecutive_failures, paused_until, created_at, "
                + "updated_at FROM webhook_subscription WHERE subscription_id = ?",
                this::mapSubscription, subscriptionId).stream().findFirst();
    }

    public List<SubscriptionRow> activeSubscriptions(String tenantId, String instanceId,
                                                     String objectCode, String eventType) {
        return jdbc.query("""
                        SELECT subscription_id, tenant_id, instance_id, object_code, events, url, secret_cipher,
                               secret_last4, headers_json, ordering_mode, max_attempts, timeout_ms, status,
                               consecutive_failures, paused_until, created_at, updated_at FROM webhook_subscription
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND status = 'ACTIVE'
                        """, this::mapSubscription, tenantId, instanceId, objectCode)
                .stream().filter(row -> row.events().contains(eventType)).toList();
    }

    public void updateSubscriptionStatus(String tenantId, String subscriptionId, String status,
                                         Instant pausedUntil) {
        jdbc.update("""
                        UPDATE webhook_subscription SET status = ?, paused_until = ?, updated_at = ?
                         WHERE tenant_id = ? AND subscription_id = ?
                        """,
                status, pausedUntil == null ? null : Timestamp.from(pausedUntil),
                Timestamp.from(Instant.now()), tenantId, subscriptionId);
    }

    public void updateBreaker(String subscriptionId, int consecutiveFailures, String status,
                              Instant pausedUntil) {
        jdbc.update("""
                        UPDATE webhook_subscription SET consecutive_failures = ?, status = ?,
                               paused_until = ?, updated_at = ?
                         WHERE subscription_id = ?
                        """,
                consecutiveFailures, status,
                pausedUntil == null ? null : Timestamp.from(pausedUntil),
                Timestamp.from(Instant.now()), subscriptionId);
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     */
    public void resetFailures(String subscriptionId) {
        jdbc.update("""
                        UPDATE webhook_subscription SET consecutive_failures = 0
                         WHERE subscription_id = ?
                        """, subscriptionId);
    }

    /**
     * 按 (subscription, event) 幂等写入投递记录。
     *
     * @return true 表示新建；false 表示 (subscription, event) 已存在（幂等）
     */
    public boolean insertDelivery(DeliveryRow row) {
        try {
            jdbc.update("""
                            INSERT INTO webhook_delivery (delivery_id, tenant_id, subscription_id,
                                instance_id, object_code, event_id, event_type, status, attempts,
                                next_attempt_at, payload_cipher, created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    row.deliveryId(), row.tenantId(), row.subscriptionId(), row.instanceId(),
                    row.objectCode(), row.eventId(), row.eventType(), row.status(),
                    row.attempts(),
                    row.nextAttemptAt() == null ? null : Timestamp.from(row.nextAttemptAt()),
                    row.payloadCipher(), Timestamp.from(row.createdAt()),
                    Timestamp.from(row.updatedAt()));
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    /**
     * 查询相关数据，入参依次为租户标识、deliveryId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param deliveryId deliveryId 入参
     *
     * @return 相关数据
     */
    public Optional<DeliveryRow> findDelivery(String tenantId, String deliveryId) {
        return jdbc.query("""
                        SELECT delivery_id, tenant_id, subscription_id, instance_id, object_code, event_id,
                               event_type, status, attempts, next_attempt_at, last_http_status, last_error,
                               payload_cipher, created_at,
                               updated_at FROM webhook_delivery WHERE tenant_id = ? AND delivery_id = ?
                        """, this::mapDelivery, tenantId, deliveryId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为deliveryId 入参。
     *
     * @param deliveryId deliveryId 入参
     *
     * @return 相关数据
     */
    public Optional<DeliveryRow> findDeliveryById(String deliveryId) {
        return jdbc.query("SELECT delivery_id, tenant_id, subscription_id, instance_id, object_code, event_id, "
                + "event_type, status, attempts, next_attempt_at, last_http_status, last_error, payload_cipher, "
                + "created_at, updated_at FROM webhook_delivery WHERE delivery_id = ?",
                this::mapDelivery, deliveryId).stream().findFirst();
    }

    public List<DeliveryRow> listDeliveries(String tenantId, String subscriptionId, String status,
                                            int offset, int limit) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        StringBuilder where = new StringBuilder();
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            where.append(" AND subscription_id = ?");
            args.add(subscriptionId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT delivery_id, tenant_id, subscription_id, instance_id, object_code, event_id, "
                + "event_type, status, attempts, next_attempt_at, last_http_status, last_error, payload_cipher, "
                + "created_at, updated_at FROM webhook_delivery WHERE tenant_id = ? " + where
                + " ORDER BY created_at DESC LIMIT ? OFFSET ?", this::mapDelivery, args.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、订阅、状态。
     *
     * @param tenantId 租户标识
     *
     * @param subscriptionId 订阅
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long countDeliveries(String tenantId, String subscriptionId, String status) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        StringBuilder where = new StringBuilder();
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            where.append(" AND subscription_id = ?");
            args.add(subscriptionId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM webhook_delivery"
                + " WHERE tenant_id = ? " + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    /** 投递工作线程跨租户抢占到期投递（next_attempt_at <= now）。 */
    public List<DeliveryRow> claimDue(Instant now, int limit) {
        return jdbc.query("""
                        SELECT delivery_id, tenant_id, subscription_id, instance_id, object_code, event_id,
                               event_type, status, attempts, next_attempt_at, last_http_status, last_error,
                               payload_cipher, created_at, updated_at FROM webhook_delivery
                         WHERE status IN ('PENDING', 'RETRYING') AND next_attempt_at <= ?
                         ORDER BY next_attempt_at ASC LIMIT ?
                        """, this::mapDelivery, Timestamp.from(now), limit);
    }

    /**
     * 处理相关数据，入参依次为租户标识、deliveryId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param deliveryId deliveryId 入参
     *
     * @return 相关数据
     */
    public boolean markDelivering(String tenantId, String deliveryId) {
        return jdbc.update("""
                        UPDATE webhook_delivery SET status = 'DELIVERING', updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                           AND status IN ('PENDING', 'RETRYING')
                        """, Timestamp.from(Instant.now()), tenantId, deliveryId) > 0;
    }

    /**
     * 处理相关数据，入参依次为租户标识、deliveryId 入参、attempts 入参。
     *
     * @param tenantId 租户标识
     *
     * @param deliveryId deliveryId 入参
     *
     * @param attempts attempts 入参
     */
    public void markSuccess(String tenantId, String deliveryId, int attempts) {
        jdbc.update("""
                        UPDATE webhook_delivery SET status = 'SUCCEEDED', attempts = ?,
                               next_attempt_at = NULL, last_error = NULL, updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                        """, attempts, Timestamp.from(Instant.now()), tenantId, deliveryId);
    }

    public void markRetry(String tenantId, String deliveryId, int attempts, Instant nextAttemptAt,
                          Integer httpStatus, String error) {
        jdbc.update("""
                        UPDATE webhook_delivery SET status = 'RETRYING', attempts = ?,
                               next_attempt_at = ?, last_http_status = ?, last_error = ?,
                               updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                        """,
                attempts, Timestamp.from(nextAttemptAt), httpStatus,
                error == null ? null : error.substring(0, Math.min(1000, error.length())),
                Timestamp.from(Instant.now()), tenantId, deliveryId);
    }

    public void markDead(String tenantId, String deliveryId, int attempts, Integer httpStatus,
                         String error) {
        jdbc.update("""
                        UPDATE webhook_delivery SET status = 'DEAD', attempts = ?,
                               next_attempt_at = NULL, last_http_status = ?, last_error = ?,
                               updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                        """,
                attempts, httpStatus,
                error == null ? null : error.substring(0, Math.min(1000, error.length())),
                Timestamp.from(Instant.now()), tenantId, deliveryId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、deliveryId 入参、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param deliveryId deliveryId 入参
     *
     * @param reason 变更原因
     */
    public void markDropped(String tenantId, String deliveryId, String reason) {
        jdbc.update("""
                        UPDATE webhook_delivery SET status = 'DROPPED', last_error = ?,
                               next_attempt_at = NULL, updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                        """,
                reason, Timestamp.from(Instant.now()), tenantId, deliveryId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、deliveryId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param deliveryId deliveryId 入参
     */
    public void resetForReplay(String tenantId, String deliveryId) {
        jdbc.update("""
                        UPDATE webhook_delivery SET status = 'PENDING', attempts = 0,
                               next_attempt_at = ?, last_error = NULL, updated_at = ?
                         WHERE tenant_id = ? AND delivery_id = ?
                        """,
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()), tenantId,
                deliveryId);
    }

    private SubscriptionRow mapSubscription(ResultSet rs, int rowNum) throws SQLException {
        String events = rs.getString("events");
        return new SubscriptionRow(rs.getString("subscription_id"), rs.getString("tenant_id"),
                rs.getString("instance_id"), rs.getString("object_code"),
                events == null ? List.of() : Arrays.asList(events.split(",")),
                rs.getString("url"), rs.getString("secret_cipher"),
                rs.getString("secret_last4"), rs.getString("headers_json"),
                rs.getString("ordering_mode"), rs.getInt("max_attempts"),
                rs.getInt("timeout_ms"), rs.getString("status"),
                rs.getInt("consecutive_failures"), toInstant(rs.getTimestamp("paused_until")),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private DeliveryRow mapDelivery(ResultSet rs, int rowNum) throws SQLException {
        int rawStatus = rs.getInt("last_http_status");
        Integer httpStatus = rs.wasNull() ? null : rawStatus;
        return new DeliveryRow(rs.getString("delivery_id"), rs.getString("tenant_id"),
                rs.getString("subscription_id"), rs.getString("instance_id"),
                rs.getString("object_code"), rs.getString("event_id"),
                rs.getString("event_type"), rs.getString("status"), rs.getInt("attempts"),
                toInstant(rs.getTimestamp("next_attempt_at")), httpStatus,
                rs.getString("last_error"),
                rs.getString("payload_cipher"), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
