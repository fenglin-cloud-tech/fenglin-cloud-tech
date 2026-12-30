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
 * 审计哈希链校验：重算每个作用域的链，检测内容篡改、序号断裂与前序哈希不一致。
 *
 * <p>说明：链尾整段删除无法仅凭库内数据发现，需配合归档/异地副本与日终锚定
 * （见 docs/compliance/05-技术加固/审计留存与归档手册.md）。</p>
 */
@Service
public class AuditChainVerifier {

    private final JdbcTemplate jdbc;

    public AuditChainVerifier(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<String> scopes() {
        return jdbc.queryForList(
                "SELECT DISTINCT chain_scope FROM audit_event WHERE chain_scope IS NOT NULL"
                        + " ORDER BY chain_scope", String.class);
    }

    /**
     * 核验相关数据，入参依次为scope 入参。
     *
     * @param scope scope 入参
     *
     * @return 相关数据
     */
    public ChainReport verify(String scope) {
        return verifyUpTo(scope, Long.MAX_VALUE);
    }

    /**
     * 校验到指定序号（含）为止的链，供日终锚定与按区间校验复用。
     */
    public ChainReport verifyUpTo(String scope, long maxSeq) {
        List<ChainRow> rows = jdbc.query("""
                        SELECT id, tenant_id, actor_id, actor_name, client_id, action,
                               object_type, object_id, result, detail, request_id, ip,
                               occurred_at, chain_seq, prev_hash, record_hash, hash_algo
                        FROM audit_event
                        WHERE chain_scope = ? AND chain_seq IS NOT NULL AND chain_seq <= ?
                        ORDER BY chain_seq
                        """,
                (rs, index) -> map(rs), scope, maxSeq);

        Long legacy = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM audit_event WHERE chain_scope = ? AND chain_seq IS NULL
                        """, Long.class, scope);

        long expectedSeq = 1;
        String previousHash = AuditHashChain.GENESIS_HASH;
        String lastHash = previousHash;
        for (ChainRow row : rows) {
            if (row.chainSeq() != expectedSeq) {
                return ChainReport.broken(scope, expectedSeq - 1, legacy == null ? 0 : legacy,
                        row.id(), "链序号断裂：期望 " + expectedSeq + "，实际 " + row.chainSeq(),
                        previousHash, row.recordHash(), lastHash);
            }
            if (!previousHash.equals(row.prevHash())) {
                return ChainReport.broken(scope, expectedSeq - 1, legacy == null ? 0 : legacy,
                        row.id(), "前序哈希不匹配：库中 " + row.prevHash() + "，期望 " + previousHash,
                        previousHash, row.recordHash(), lastHash);
            }
            String recomputed = AuditHashChain.compute(row.prevHash(), row.chainSeq(), row.id(),
                    row.tenantId(), row.actorId(), row.actorName(), row.clientId(), row.action(),
                    row.objectType(), row.objectId(), row.result(), row.detail(), row.requestId(),
                    row.ip(), row.occurredAt(), row.hashAlgo());
            if (!recomputed.equals(row.recordHash())) {
                return ChainReport.broken(scope, expectedSeq - 1, legacy == null ? 0 : legacy,
                        row.id(), "记录哈希不匹配：疑似内容被篡改", recomputed, row.recordHash(),
                        lastHash);
            }
            lastHash = row.recordHash();
            previousHash = row.recordHash();
            expectedSeq++;
        }
        return ChainReport.ok(scope, rows.size(), legacy == null ? 0 : legacy, lastHash);
    }

    /** 查询指定作用域在某一序号的记录哈希（锚定比对用）。 */
    public String recordHashAt(String scope, long seq) {
        return jdbc.query("""
                        SELECT record_hash FROM audit_event
                        WHERE chain_scope = ? AND chain_seq = ?
                        """,
                rs -> rs.next() ? rs.getString("record_hash") : null, scope, seq);
    }

    /** 查询指定作用域当前链尾（锚定任务用）。 */
    public ChainTip chainTip(String scope) {
        return jdbc.query("""
                        SELECT chain_seq, record_hash FROM audit_event
                        WHERE chain_scope = ? AND chain_seq IS NOT NULL
                        ORDER BY chain_seq DESC LIMIT 1
                        """,
                rs -> rs.next() ? new ChainTip(rs.getLong("chain_seq"),
                        rs.getString("record_hash")) : null, scope);
    }

    private static ChainRow map(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("occurred_at");
        return new ChainRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("actor_id"), rs.getString("actor_name"), rs.getString("client_id"),
                rs.getString("action"), rs.getString("object_type"), rs.getString("object_id"),
                rs.getString("result"), rs.getString("detail"), rs.getString("request_id"),
                rs.getString("ip"), ts == null ? null : ts.toInstant(),
                rs.getLong("chain_seq"), rs.getString("prev_hash"), rs.getString("record_hash"),
                AuditDigest.normalize(rs.getString("hash_algo")));
    }

    private record ChainRow(String id, String tenantId, String actorId, String actorName,
                            String clientId, String action, String objectType, String objectId,
                            String result, String detail, String requestId, String ip,
                            Instant occurredAt, long chainSeq, String prevHash,
                            String recordHash, String hashAlgo) {
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record ChainTip(long seq, String recordHash) {
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record ChainReport(String scope, boolean valid, long checked, long legacyRows,
                              String lastHash, String brokenId, String reason,
                              String expectedHash, String actualHash) {

        static ChainReport ok(String scope, long checked, long legacyRows, String lastHash) {
            return new ChainReport(scope, true, checked, legacyRows, lastHash,
                    null, null, null, null);
        }

        static ChainReport broken(String scope, long checked, long legacyRows, String brokenId,
                                  String reason, String expectedHash, String actualHash,
                                  String lastHash) {
            return new ChainReport(scope, false, checked, legacyRows, lastHash, brokenId,
                    reason, expectedHash, actualHash);
        }
    }

    /** 供运维脚本/测试复用：返回所有作用域的校验结果。 */
    public List<ChainReport> verifyAll() {
        List<ChainReport> reports = new ArrayList<>();
        for (String scope : scopes()) {
            reports.add(verify(scope));
        }
        return reports;
    }
}
