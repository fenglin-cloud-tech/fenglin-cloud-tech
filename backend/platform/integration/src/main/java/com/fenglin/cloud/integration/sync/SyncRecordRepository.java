package com.fenglin.cloud.integration.sync;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 同步目标投影（本地记录）与出站待发送记录。
 * 幂等键：(tenant_id, instance_id, object_code, external_id)。
 */
@Repository
public class SyncRecordRepository {

    private final JdbcTemplate jdbc;

    public SyncRecordRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record RecordRow(String externalId, int version, String contentHash,
                            String payloadJson, boolean deleted, Instant remoteUpdatedAt,
                            Instant updatedAt) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record OutboundRow(String outboundId, String externalId, int version,
                              String payloadJson, String status) {
    }

    public Optional<RecordRow> find(String tenantId, String instanceId, String objectCode,
                                    String externalId) {
        return jdbc.query("""
                        SELECT tenant_id, instance_id, object_code, external_id, version, content_hash, payload_json,
                               deleted, source_system, remote_updated_at, last_run_id, created_at,
                               updated_at FROM sync_record
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND external_id = ?
                        """,
                this::mapRecord, tenantId, instanceId, objectCode, externalId)
                .stream().findFirst();
    }

    public void upsert(String tenantId, String instanceId, String objectCode, String externalId,
                       int version, String contentHash, String payloadJson, boolean deleted,
                       String sourceSystem, Instant remoteUpdatedAt, String lastRunId) {
        Instant now = Instant.now();
        int updated = jdbc.update("""
                        UPDATE sync_record
                           SET version = ?, content_hash = ?, payload_json = ?, deleted = ?,
                               source_system = ?, remote_updated_at = ?, last_run_id = ?,
                               updated_at = ?
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND external_id = ?
                        """,
                version, contentHash, payloadJson, deleted, sourceSystem,
                remoteUpdatedAt == null ? null : Timestamp.from(remoteUpdatedAt), lastRunId,
                Timestamp.from(now), tenantId, instanceId, objectCode, externalId);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO sync_record (tenant_id, instance_id, object_code,
                                external_id, version, content_hash, payload_json, deleted,
                                source_system, remote_updated_at, last_run_id, created_at,
                                updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    tenantId, instanceId, objectCode, externalId, version, contentHash,
                    payloadJson, deleted, sourceSystem,
                    remoteUpdatedAt == null ? null : Timestamp.from(remoteUpdatedAt), lastRunId,
                    Timestamp.from(now), Timestamp.from(now));
        }
    }

    public List<OutboundRow> pendingOutbound(String tenantId, String instanceId,
                                             String objectCode, int limit) {
        return jdbc.query("""
                        SELECT outbound_id, tenant_id, instance_id, object_code, external_id, version, payload_json,
                               status, last_error, created_at, updated_at FROM sync_outbound_record
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND status = 'PENDING'
                         ORDER BY created_at ASC LIMIT ?
                        """,
                (rs, i) -> new OutboundRow(rs.getString("outbound_id"),
                        rs.getString("external_id"), rs.getInt("version"),
                        rs.getString("payload_json"), rs.getString("status")),
                tenantId, instanceId, objectCode, limit);
    }

    public void insertOutbound(String outboundId, String tenantId, String instanceId,
                               String objectCode, String externalId, int version,
                               String payloadJson) {
        Instant now = Instant.now();
        jdbc.update("""
                        INSERT INTO sync_outbound_record (outbound_id, tenant_id, instance_id,
                            object_code, external_id, version, payload_json, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                        """,
                outboundId, tenantId, instanceId, objectCode, externalId, version, payloadJson,
                Timestamp.from(now), Timestamp.from(now));
    }

    /**
     * 处理相关数据，入参依次为租户标识、outboundId 入参、状态、错误。
     *
     * @param tenantId 租户标识
     *
     * @param outboundId outboundId 入参
     *
     * @param status 状态
     *
     * @param error 错误
     */
    public void markOutbound(String tenantId, String outboundId, String status, String error) {
        jdbc.update("""
                        UPDATE sync_outbound_record SET status = ?, last_error = ?, updated_at = ?
                         WHERE tenant_id = ? AND outbound_id = ?
                        """,
                status, error == null ? null : error.substring(0, Math.min(1000, error.length())),
                Timestamp.from(Instant.now()), tenantId, outboundId);
    }

    /**
     * 统计相关数据，入参依次为租户标识、实例、编码。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @return 相关数据
     */
    public long countByObject(String tenantId, String instanceId, String objectCode) {
        Long total = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sync_record
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                        """, Long.class, tenantId, instanceId, objectCode);
        return total == null ? 0 : total;
    }

    private RecordRow mapRecord(ResultSet rs, int rowNum) throws SQLException {
        return new RecordRow(rs.getString("external_id"), rs.getInt("version"),
                rs.getString("content_hash"), rs.getString("payload_json"),
                rs.getBoolean("deleted"), toInstant(rs.getTimestamp("remote_updated_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
