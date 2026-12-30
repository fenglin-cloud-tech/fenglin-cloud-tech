package com.fenglin.cloud.integration.sync;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Ids;

/**
 * 冲突裁决表（MANUAL 策略）：同一 (job, externalId, field) 只保留一条待裁决记录。
 */
@Repository
public class SyncConflictRepository {

    private final JdbcTemplate jdbc;

    public SyncConflictRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record ConflictRow(String conflictId, String jobId, String objectCode,
                              String externalId, String fieldCode, String localValue,
                              String remoteValue, String status, Instant createdAt) {
    }

    public void insert(String tenantId, String jobId, String objectCode, String externalId,
                       String localValue, String remoteValue) {
        try {
            jdbc.update("""
                            INSERT INTO sync_conflict (conflict_id, tenant_id, job_id, object_code,
                                external_id, field_code, local_value, remote_value, status,
                                created_at)
                            VALUES (?, ?, ?, ?, ?, '', ?, ?, 'OPEN', ?)
                            """,
                    Ids.newId("cf_"), tenantId, jobId, objectCode, externalId,
                    trim(localValue), trim(remoteValue), Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 同一外部主键的待裁决冲突已存在，保留最早一条
        }
    }

    /**
     * 查询列表开放，入参依次为租户标识、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param limit limit 入参
     *
     * @return 开放
     */
    public List<ConflictRow> listOpen(String tenantId, int limit) {
        return jdbc.query("""
                        SELECT conflict_id, tenant_id, job_id, object_code, external_id, field_code, local_value,
                               remote_value, status, resolution, resolved_by, resolved_at,
                               created_at FROM sync_conflict WHERE tenant_id = ? AND status = 'OPEN'
                         ORDER BY created_at ASC LIMIT ?
                        """, this::map, tenantId, limit);
    }

    /**
     * 查询相关数据，入参依次为租户标识、conflictId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param conflictId conflictId 入参
     *
     * @return 相关数据
     */
    public Optional<ConflictRow> find(String tenantId, String conflictId) {
        return jdbc.query("""
                        SELECT conflict_id, tenant_id, job_id, object_code, external_id, field_code, local_value,
                               remote_value, status, resolution, resolved_by, resolved_at,
                               created_at FROM sync_conflict WHERE tenant_id = ? AND conflict_id = ?
                        """, this::map, tenantId, conflictId).stream().findFirst();
    }

    /**
     * 解析相关数据，入参依次为租户标识、conflictId 入参、resolution 入参、resolvedBy 入参。
     *
     * @param tenantId 租户标识
     *
     * @param conflictId conflictId 入参
     *
     * @param resolution resolution 入参
     *
     * @param resolvedBy resolvedBy 入参
     */
    public void resolve(String tenantId, String conflictId, String resolution, String resolvedBy) {
        jdbc.update("""
                        UPDATE sync_conflict SET status = 'RESOLVED', resolution = ?,
                               resolved_by = ?, resolved_at = ?
                         WHERE tenant_id = ? AND conflict_id = ?
                        """,
                resolution, resolvedBy, Timestamp.from(Instant.now()), tenantId, conflictId);
    }

    private ConflictRow map(ResultSet rs, int rowNum) throws SQLException {
        return new ConflictRow(rs.getString("conflict_id"), rs.getString("job_id"),
                rs.getString("object_code"), rs.getString("external_id"),
                rs.getString("field_code"), rs.getString("local_value"),
                rs.getString("remote_value"), rs.getString("status"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static String trim(String value) {
        return value == null ? null : value.substring(0, Math.min(1000, value.length()));
    }
}
