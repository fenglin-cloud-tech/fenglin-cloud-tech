package com.fenglin.cloud.integration.sync;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Json;

/**
 * 同步任务与游标存储（设计 02 §6.2）。
 */
@Repository
public class SyncJobRepository {

    private final JdbcTemplate jdbc;
    private final Json jsons;

    public SyncJobRepository(JdbcTemplate jdbc, Json jsons) {
        this.jdbc = jdbc;
        this.jsons = jsons;
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record JobRow(String jobId, String tenantId, String instanceId, String objectCode,
                         String direction, String scheduleJson, String conflictPolicy,
                         String deletePolicy, String loopPreventionJson, int mappingVersion,
                         int lookbackMinutes, int pageSize, String status, Instant lastRunAt,
                         Instant lastSuccessAt, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record CursorRow(String watermark, String lastExternalId) {
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(JobRow row) {
        jdbc.update("""
                        INSERT INTO sync_job (job_id, tenant_id, instance_id, object_code,
                            direction, schedule_json, conflict_policy, delete_policy,
                            loop_prevention_json, mapping_version, lookback_minutes, page_size,
                            status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.jobId(), row.tenantId(), row.instanceId(), row.objectCode(),
                row.direction(), row.scheduleJson(), row.conflictPolicy(), row.deletePolicy(),
                row.loopPreventionJson(), row.mappingVersion(), row.lookbackMinutes(),
                row.pageSize(), row.status(), Timestamp.from(row.createdAt()),
                Timestamp.from(row.updatedAt()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、jobId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @return 相关数据
     */
    public Optional<JobRow> find(String tenantId, String jobId) {
        return jdbc.query("SELECT job_id, tenant_id, instance_id, object_code, direction, schedule_json, "
                + "conflict_policy, delete_policy, loop_prevention_json, mapping_version, lookback_minutes, "
                + "page_size, status, last_run_at, last_success_at, created_at, "
                + "updated_at FROM sync_job WHERE tenant_id = ? AND job_id = ?",
                this::map, tenantId, jobId).stream().findFirst();
    }

    /**
     * 查询列表实例，入参依次为租户标识、实例。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @return 实例
     */
    public List<JobRow> listByInstance(String tenantId, String instanceId) {
        return jdbc.query("""
                        SELECT job_id, tenant_id, instance_id, object_code, direction, schedule_json,
                               conflict_policy, delete_policy, loop_prevention_json, mapping_version,
                               lookback_minutes, page_size, status, last_run_at, last_success_at, created_at,
                               updated_at FROM sync_job WHERE tenant_id = ? AND instance_id = ?
                         ORDER BY created_at DESC
                        """, this::map, tenantId, instanceId);
    }

    /** 调度器跨租户扫描到期任务；返回结果带 tenantId，调用方负责建立租户上下文。 */
    public List<JobRow> listDueCandidates(Instant now, int limit) {
        List<JobRow> candidates = jdbc.query("""
                        SELECT job_id, tenant_id, instance_id, object_code, direction, schedule_json,
                               conflict_policy, delete_policy, loop_prevention_json, mapping_version,
                               lookback_minutes, page_size, status, last_run_at, last_success_at, created_at,
                               updated_at FROM sync_job WHERE status = 'ACTIVE'
                         ORDER BY COALESCE(last_run_at, created_at) ASC LIMIT ?
                        """, this::map, limit);
        List<JobRow> due = new ArrayList<>();
        for (JobRow row : candidates) {
            if (isDue(row, now)) {
                due.add(row);
            }
        }
        return due;
    }

    private boolean isDue(JobRow row, Instant now) {
        JsonNode schedule = jsons.read(row.scheduleJson());
        if (schedule == null) {
            return false;
        }
        String type = schedule.path("type").asText("MANUAL");
        Instant last = row.lastRunAt() == null ? row.createdAt() : row.lastRunAt();
        if ("INTERVAL".equalsIgnoreCase(type)) {
            int seconds = schedule.path("intervalSeconds").asInt(60);
            return !now.isBefore(last.plusSeconds(Math.max(60, seconds)));
        }
        if ("CRON".equalsIgnoreCase(type)) {
            String cron = schedule.path("cron").asText("");
            if (cron.isBlank()) {
                return false;
            }
            try {
                CronExpression expression = CronExpression.parse(cron);
                ZonedDateTime base = ZonedDateTime.ofInstant(last, ZoneId.of("Asia/Shanghai"));
                ZonedDateTime next = expression.next(base);
                return next != null && !now.isBefore(next.toInstant());
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        return false;
    }

    /**
     * 更新相关数据，入参依次为租户标识、jobId 入参、状态、now 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param status 状态
     *
     * @param now now 入参
     */
    public void updateStatus(String tenantId, String jobId, String status, Instant now) {
        jdbc.update("""
                        UPDATE sync_job SET status = ?, updated_at = ?
                         WHERE tenant_id = ? AND job_id = ?
                        """, status, Timestamp.from(now), tenantId, jobId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、jobId 入参、startedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param startedAt startedAt 入参
     */
    public void markStart(String tenantId, String jobId, Instant startedAt) {
        jdbc.update("""
                        UPDATE sync_job SET last_run_at = ?, updated_at = ?
                         WHERE tenant_id = ? AND job_id = ?
                        """, Timestamp.from(startedAt), Timestamp.from(startedAt), tenantId, jobId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、jobId 入参、finishedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param finishedAt finishedAt 入参
     */
    public void markSuccess(String tenantId, String jobId, Instant finishedAt) {
        jdbc.update("""
                        UPDATE sync_job SET last_success_at = ?, updated_at = ?
                         WHERE tenant_id = ? AND job_id = ?
                        """, Timestamp.from(finishedAt), Timestamp.from(finishedAt), tenantId, jobId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、jobId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @return 相关数据
     */
    public Optional<CursorRow> cursor(String tenantId, String jobId) {
        return jdbc.query("""
                        SELECT watermark, last_external_id FROM sync_cursor
                         WHERE tenant_id = ? AND job_id = ?
                        """,
                (rs, i) -> new CursorRow(rs.getString("watermark"),
                        rs.getString("last_external_id")),
                tenantId, jobId).stream().findFirst();
    }

    /** 先写业务、后推进游标：由调用方在批次提交后调用（设计 02 §6.2）。 */
    public void saveCursor(String tenantId, String jobId, String watermark,
                           String lastExternalId) {
        Instant now = Instant.now();
        int updated = jdbc.update("""
                        UPDATE sync_cursor SET watermark = ?, last_external_id = ?, updated_at = ?
                         WHERE tenant_id = ? AND job_id = ?
                        """, watermark, lastExternalId, Timestamp.from(now), tenantId, jobId);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO sync_cursor (job_id, tenant_id, watermark,
                                last_external_id, updated_at)
                            VALUES (?, ?, ?, ?, ?)
                            """, jobId, tenantId, watermark, lastExternalId, Timestamp.from(now));
        }
    }

    private JobRow map(ResultSet rs, int rowNum) throws SQLException {
        return new JobRow(rs.getString("job_id"), rs.getString("tenant_id"),
                rs.getString("instance_id"), rs.getString("object_code"),
                rs.getString("direction"), rs.getString("schedule_json"),
                rs.getString("conflict_policy"), rs.getString("delete_policy"),
                rs.getString("loop_prevention_json"), rs.getInt("mapping_version"),
                rs.getInt("lookback_minutes"), rs.getInt("page_size"), rs.getString("status"),
                toInstant(rs.getTimestamp("last_run_at")),
                toInstant(rs.getTimestamp("last_success_at")),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
