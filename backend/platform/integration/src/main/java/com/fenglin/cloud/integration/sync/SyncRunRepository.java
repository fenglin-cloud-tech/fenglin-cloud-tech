package com.fenglin.cloud.integration.sync;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Json;

/**
 * 同步执行记录（只读历史，保留 180 天，设计 02 §2）。
 */
@Repository
public class SyncRunRepository {

    private final JdbcTemplate jdbc;
    private final Json json;

    public SyncRunRepository(JdbcTemplate jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record Counters(int read, int written, int skipped, int failed, int conflicts) {
        public Counters plus(int readDelta, int writtenDelta, int skippedDelta, int failedDelta,
                             int conflictDelta) {
            return new Counters(read + readDelta, written + writtenDelta, skipped + skippedDelta,
                    failed + failedDelta, conflicts + conflictDelta);
        }
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record RunRow(String runId, String tenantId, String jobId, String instanceId,
                         String objectCode, String mode, String status, Counters counters,
                         Instant startedAt, Instant finishedAt, String errorCode,
                         String errorMessage) {
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(RunRow row) {
        jdbc.update("""
                        INSERT INTO sync_run (run_id, tenant_id, job_id, instance_id, object_code,
                            mode, status, counters_json, started_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.runId(), row.tenantId(), row.jobId(), row.instanceId(), row.objectCode(),
                row.mode(), row.status(), json.write(row.counters()),
                Timestamp.from(row.startedAt()));
    }

    public void finish(String tenantId, String runId, String status, Counters counters,
                       Instant finishedAt, String errorCode, String errorMessage) {
        jdbc.update("""
                        UPDATE sync_run SET status = ?, counters_json = ?, finished_at = ?,
                               error_code = ?, error_message = ?
                         WHERE tenant_id = ? AND run_id = ?
                        """,
                status, json.write(counters), Timestamp.from(finishedAt), errorCode,
                errorMessage == null ? null
                        : errorMessage.substring(0, Math.min(1000, errorMessage.length())),
                tenantId, runId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、runId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    public Optional<RunRow> find(String tenantId, String runId) {
        return jdbc.query("SELECT run_id, tenant_id, job_id, instance_id, object_code, mode, status, counters_json, "
                + "started_at, finished_at, error_code, "
                + "error_message FROM sync_run WHERE tenant_id = ? AND run_id = ?",
                this::map, tenantId, runId).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、jobId 入参、状态、offset 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param status 状态
     *
     * @param offset offset 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<RunRow> list(String tenantId, String jobId, String status, int offset, int limit) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(jobId);
        StringBuilder where = new StringBuilder();
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT run_id, tenant_id, job_id, instance_id, object_code, mode, status, counters_json, "
                + "started_at, finished_at, error_code, "
                + "error_message FROM sync_run WHERE tenant_id = ? AND job_id = ? " + where
                + " ORDER BY started_at DESC LIMIT ? OFFSET ?", this::map, args.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、jobId 入参、状态。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long count(String tenantId, String jobId, String status) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(jobId);
        StringBuilder where = new StringBuilder();
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM sync_run"
                + " WHERE tenant_id = ? AND job_id = ? " + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    /**
     * 判断是否存在相关数据，入参依次为租户标识、jobId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @return 相关数据
     */
    public boolean existsRunning(String tenantId, String jobId) {
        Long total = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sync_run
                         WHERE tenant_id = ? AND job_id = ? AND status = 'RUNNING'
                        """, Long.class, tenantId, jobId);
        return total != null && total > 0;
    }

    /**
     * 处理相关数据，入参依次为租户标识、jobId 入参、since 入参。
     *
     * @param tenantId 租户标识
     *
     * @param jobId jobId 入参
     *
     * @param since since 入参
     *
     * @return 相关数据
     */
    public double successRate24h(String tenantId, String jobId, Instant since) {
        Long total = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sync_run
                         WHERE tenant_id = ? AND job_id = ? AND started_at >= ?
                           AND status <> 'RUNNING'
                        """, Long.class, tenantId, jobId, Timestamp.from(since));
        Long succeeded = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sync_run
                         WHERE tenant_id = ? AND job_id = ? AND started_at >= ?
                           AND status = 'SUCCEEDED'
                        """, Long.class, tenantId, jobId, Timestamp.from(since));
        if (total == null || total == 0) {
            return 100.0;
        }
        return (succeeded == null ? 0 : succeeded) * 100.0 / total;
    }

    private RunRow map(ResultSet rs, int rowNum) throws SQLException {
        Counters counters = json.mapper().convertValue(json.read(rs.getString("counters_json")),
                Counters.class);
        return new RunRow(rs.getString("run_id"), rs.getString("tenant_id"),
                rs.getString("job_id"), rs.getString("instance_id"),
                rs.getString("object_code"), rs.getString("mode"), rs.getString("status"),
                counters, toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("finished_at")), rs.getString("error_code"),
                rs.getString("error_message"));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
