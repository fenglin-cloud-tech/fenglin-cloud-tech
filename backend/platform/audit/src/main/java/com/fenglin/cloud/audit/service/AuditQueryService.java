package com.fenglin.cloud.audit.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 管理端审计检索与导出（只读）。支持按租户、操作人、动作、对象、结果、关键字与时间范围过滤。
 */
@Service
public class AuditQueryService {

    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_EXPORT_ROWS = 20000;

    private final JdbcTemplate jdbc;

    public AuditQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 检索相关数据，入参依次为过滤条件、页码、每页条数。
     *
     * @param filter 过滤条件
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public AuditPage search(Filter filter, int page, int size) {
        int currentPage = Math.max(page, 1);
        int pageSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        List<Object> args = new ArrayList<>();
        String where = where(filter, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_event" + where,
                Long.class, args.toArray());
        args.add(pageSize);
        args.add((long) (currentPage - 1) * pageSize);
        List<AuditRecord> items = jdbc.query("""
                        SELECT id, tenant_id, actor_id, actor_name, client_id, action,
                               object_type, object_id, result, detail, request_id, ip,
                               occurred_at, chain_seq, prev_hash, record_hash
                        FROM audit_event
                        """ + where + " ORDER BY occurred_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, index) -> map(rs), args.toArray());
        return new AuditPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 导出相关数据，入参依次为过滤条件。
     *
     * @param filter 过滤条件
     *
     * @return 相关数据
     */
    public List<AuditRecord> export(Filter filter) {
        List<Object> args = new ArrayList<>();
        String where = where(filter, args);
        args.add(MAX_EXPORT_ROWS);
        return jdbc.query("""
                        SELECT id, tenant_id, actor_id, actor_name, client_id, action,
                               object_type, object_id, result, detail, request_id, ip,
                               occurred_at, chain_seq, prev_hash, record_hash
                        FROM audit_event
                        """ + where + " ORDER BY occurred_at ASC, id ASC LIMIT ?",
                (rs, index) -> map(rs), args.toArray());
    }

    private static String where(Filter filter, List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (filter.tenantId() != null && !filter.tenantId().isBlank()) {
            where.append(" AND tenant_id = ?");
            args.add(filter.tenantId());
        }
        if (filter.actor() != null && !filter.actor().isBlank()) {
            where.append(" AND (actor_id = ? OR actor_name LIKE ?)");
            args.add(filter.actor());
            args.add("%" + filter.actor() + "%");
        }
        if (filter.action() != null && !filter.action().isBlank()) {
            where.append(" AND action = ?");
            args.add(filter.action());
        }
        if (filter.objectType() != null && !filter.objectType().isBlank()) {
            where.append(" AND object_type = ?");
            args.add(filter.objectType());
        }
        if (filter.objectId() != null && !filter.objectId().isBlank()) {
            where.append(" AND object_id = ?");
            args.add(filter.objectId());
        }
        if (filter.result() != null && !filter.result().isBlank()) {
            where.append(" AND result = ?");
            args.add(filter.result());
        }
        if (filter.from() != null) {
            where.append(" AND occurred_at >= ?");
            args.add(Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            where.append(" AND occurred_at <= ?");
            args.add(Timestamp.from(filter.to()));
        }
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            where.append(" AND (detail LIKE ? OR object_id LIKE ? OR request_id LIKE ?)");
            String like = "%" + filter.keyword() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        return where.toString();
    }

    private static AuditRecord map(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("occurred_at");
        Long seq = rs.getObject("chain_seq", Long.class);
        return new AuditRecord(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("actor_id"), rs.getString("actor_name"), rs.getString("client_id"),
                rs.getString("action"), rs.getString("object_type"), rs.getString("object_id"),
                rs.getString("result"), rs.getString("detail"), rs.getString("request_id"),
                rs.getString("ip"), ts == null ? null : ts.toInstant().toString(),
                seq, rs.getString("prev_hash"), rs.getString("record_hash"));
    }

    /**
     * 过滤器记录，作为审计域内部传递的数据载体。
     */
    public record Filter(String tenantId, String actor, String action, String objectType,
                         String objectId, String result, String keyword, Instant from, Instant to) {
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record AuditRecord(String id, String tenantId, String actorId, String actorName,
                              String clientId, String action, String objectType, String objectId,
                              String result, String detail, String requestId, String ip,
                              String occurredAt, Long chainSeq, String prevHash,
                              String recordHash) {
    }

    /**
     * 审计分页记录，作为审计域内部传递的数据载体。
     */
    public record AuditPage(List<AuditRecord> items, long total, int page, int size) {
    }
}
