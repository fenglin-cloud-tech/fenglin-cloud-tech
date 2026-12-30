package com.fenglin.cloud.integration.instance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 连接器实例存储。所有租户级查询必须带 tenant_id（RLS 为纵深防御）。
 */
@Repository
public class InstanceRepository {

    private final JdbcTemplate jdbc;

    public InstanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 实例记录，作为集成平台域内部传递的数据载体。
     */
    public record InstanceRow(String instanceId, String tenantId, String connectorCode,
                              String name, String endpoint, String authType,
                              String credentialCipher, String credentialFp,
                              String prevCredentialCipher, String prevCredentialFp,
                              Instant prevCredentialExpiresAt, Instant credentialRotatedAt,
                              String networkProfile, String rateLimitJson, String timezone,
                              String tagsJson, String status, String healthStatus,
                              String healthMessage, Instant lastCheckAt,
                              Instant createdAt, Instant updatedAt) {
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(InstanceRow row) {
        jdbc.update("""
                        INSERT INTO connector_instance (instance_id, tenant_id, connector_code, name,
                            endpoint, auth_type, credential_cipher, credential_fp, network_profile,
                            rate_limit_json, timezone, tags_json, status, health_status,
                            health_message, created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.instanceId(), row.tenantId(), row.connectorCode(), row.name(), row.endpoint(),
                row.authType(), row.credentialCipher(), row.credentialFp(), row.networkProfile(),
                row.rateLimitJson(), row.timezone(), row.tagsJson(), row.status(),
                row.healthStatus(), row.healthMessage(), "admin",
                Timestamp.from(row.createdAt()), Timestamp.from(row.updatedAt()));
    }

    public void updateConfig(String tenantId, String instanceId, String name, String endpoint,
                             String networkProfile, String rateLimitJson, String timezone,
                             String tagsJson, String status, Instant now) {
        jdbc.update("""
                        UPDATE connector_instance
                           SET name = ?, endpoint = ?, network_profile = ?, rate_limit_json = ?,
                               timezone = ?, tags_json = ?, status = ?, updated_at = ?
                         WHERE tenant_id = ? AND instance_id = ?
                        """,
                name, endpoint, networkProfile, rateLimitJson, timezone, tagsJson, status,
                Timestamp.from(now), tenantId, instanceId);
    }

    /**
     * 更新相关数据，入参依次为租户标识、实例、状态、now 入参。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @param status 状态
     *
     * @param now now 入参
     */
    public void updateStatus(String tenantId, String instanceId, String status, Instant now) {
        jdbc.update("""
                        UPDATE connector_instance SET status = ?, updated_at = ?
                         WHERE tenant_id = ? AND instance_id = ?
                        """, status, Timestamp.from(now), tenantId, instanceId);
    }

    public void updateHealth(String tenantId, String instanceId, String healthStatus,
                             String message, Instant checkedAt) {
        jdbc.update("""
                        UPDATE connector_instance
                           SET health_status = ?, health_message = ?, last_check_at = ?
                         WHERE tenant_id = ? AND instance_id = ?
                        """,
                healthStatus, message == null ? null
                        : message.substring(0, Math.min(500, message.length())),
                Timestamp.from(checkedAt), tenantId, instanceId);
    }

    public void updateCredential(String tenantId, String instanceId, String authType,
                                 String newCipher, String newFp, String prevCipher,
                                 String prevFp, Instant prevExpiresAt, Instant rotatedAt) {
        jdbc.update("""
                        UPDATE connector_instance
                           SET auth_type = ?, credential_cipher = ?, credential_fp = ?,
                               prev_credential_cipher = ?, prev_credential_fp = ?,
                               prev_credential_expires_at = ?, credential_rotated_at = ?,
                               updated_at = ?
                         WHERE tenant_id = ? AND instance_id = ?
                        """,
                authType, newCipher, newFp, prevCipher, prevFp,
                prevExpiresAt == null ? null : Timestamp.from(prevExpiresAt),
                Timestamp.from(rotatedAt), Timestamp.from(rotatedAt), tenantId, instanceId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、实例。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public Optional<InstanceRow> find(String tenantId, String instanceId) {
        return jdbc.query("""
                        SELECT instance_id, tenant_id, connector_code, name, endpoint, auth_type, credential_cipher,
                               credential_fp, prev_credential_cipher, prev_credential_fp, prev_credential_expires_at,
                               credential_rotated_at, network_profile, rate_limit_json, timezone, tags_json, status,
                               health_status, health_message, last_check_at, created_by, created_at,
                               updated_at FROM connector_instance
                         WHERE tenant_id = ? AND instance_id = ?
                        """, this::map, tenantId, instanceId).stream().findFirst();
    }

    /** 开放入站端点按 instanceId 定位（HMAC 校验后由实例自身确定租户）。 */
    public Optional<InstanceRow> findById(String instanceId) {
        return jdbc.query("SELECT instance_id, tenant_id, connector_code, name, endpoint, auth_type, "
                + "credential_cipher, credential_fp, prev_credential_cipher, prev_credential_fp, "
                + "prev_credential_expires_at, credential_rotated_at, network_profile, rate_limit_json, timezone, "
                + "tags_json, status, health_status, health_message, last_check_at, created_by, created_at, "
                + "updated_at FROM connector_instance WHERE instance_id = ?",
                this::map, instanceId).stream().findFirst();
    }

    public List<InstanceRow> list(String tenantId, String status, String connectorCode,
                                  int offset, int limit) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        String where = where(status, connectorCode, args);
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT instance_id, tenant_id, connector_code, name, endpoint, auth_type, "
                + "credential_cipher, credential_fp, prev_credential_cipher, prev_credential_fp, "
                + "prev_credential_expires_at, credential_rotated_at, network_profile, rate_limit_json, timezone, "
                + "tags_json, status, health_status, health_message, last_check_at, created_by, created_at, "
                + "updated_at FROM connector_instance WHERE tenant_id = ? " + where
                + " ORDER BY created_at DESC LIMIT ? OFFSET ?", this::map, args.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、状态、连接器编码。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param connectorCode 连接器编码
     *
     * @return 相关数据
     */
    public long count(String tenantId, String status, String connectorCode) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        String where = where(status, connectorCode, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM connector_instance"
                + " WHERE tenant_id = ? " + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public long countActive(String tenantId) {
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM connector_instance
                 WHERE tenant_id = ? AND status <> 'DISABLED'
                """, Long.class, tenantId);
        return total == null ? 0 : total;
    }

    /**
     * 查询列表相关数据，入参依次为limit 入参。
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<InstanceRow> listForHealthCheck(int limit) {
        return jdbc.query("""
                        SELECT instance_id, tenant_id, connector_code, name, endpoint, auth_type, credential_cipher,
                               credential_fp, prev_credential_cipher, prev_credential_fp, prev_credential_expires_at,
                               credential_rotated_at, network_profile, rate_limit_json, timezone, tags_json, status,
                               health_status, health_message, last_check_at, created_by, created_at,
                               updated_at FROM connector_instance
                         WHERE status = 'ACTIVE'
                         ORDER BY COALESCE(last_check_at, created_at) ASC
                         LIMIT ?
                        """, this::map, limit);
    }

    private String where(String status, String connectorCode, List<Object> args) {
        StringBuilder where = new StringBuilder();
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (connectorCode != null && !connectorCode.isBlank()) {
            where.append(" AND connector_code = ?");
            args.add(connectorCode.trim());
        }
        return where.toString();
    }

    private InstanceRow map(ResultSet rs, int rowNum) throws SQLException {
        return new InstanceRow(
                rs.getString("instance_id"), rs.getString("tenant_id"),
                rs.getString("connector_code"), rs.getString("name"), rs.getString("endpoint"),
                rs.getString("auth_type"), rs.getString("credential_cipher"),
                rs.getString("credential_fp"), rs.getString("prev_credential_cipher"),
                rs.getString("prev_credential_fp"),
                toInstant(rs.getTimestamp("prev_credential_expires_at")),
                toInstant(rs.getTimestamp("credential_rotated_at")),
                rs.getString("network_profile"), rs.getString("rate_limit_json"),
                rs.getString("timezone"), rs.getString("tags_json"), rs.getString("status"),
                rs.getString("health_status"), rs.getString("health_message"),
                toInstant(rs.getTimestamp("last_check_at")),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
