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

    public record Counters(int read, int written, int skipped, int failed, int conflicts) {
        public Counters plus(int readDelta, int writtenDelta, int skippedDelta, int failedDelta,
                             int conflictDelta) {
            return new Counters(read + readDelta, written + writtenDelta, skipped + skippedDelta,
                    failed + failedDelta, conflicts + conflictDelta);
        }
    }

    public record RunRow(String runId, String tenantId, String jobId, String instanceId,
                         String objectCode, String mode, String status, Counters counters,
                         Instant startedAt, Instant finishedAt, String errorCode,
                         String errorMessage) {
    }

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

    public Optional<RunRow> find(String tenantId, String runId) {
        return jdbc.query("SELECT run_id, tenant_id, job_id, instance_id, object_code, mode, status, counters_json, "
                + "started_at, finished_at, error_code, error_message WHERE tenant_id = ? AND run_id = ?",
                this::map, tenantId, runId).stream().findFirst();
    }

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
                + "started_at, finished_at, error_code, error_message WHERE tenant_id = ? AND job_id = ? " + where
                + " ORDER BY started_at DESC LIMIT ? OFFSET ?", this::map, args.toArray());
    }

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

    public boolean existsRunning(String tenantId, String jobId) {
        Long total = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM sync_run
                         WHERE tenant_id = ? AND job_id = ? AND status = 'RUNNING'
                        """, Long.class, tenantId, jobId);
        return total != null && total > 0;
    }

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
