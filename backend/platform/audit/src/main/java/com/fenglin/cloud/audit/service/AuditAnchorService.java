package com.fenglin.cloud.audit.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 审计日终锚定：把每个租户链尾哈希签名后写入只追加的 audit_anchor，
 * 并可选追加到锚定文件（供对象存储 WORM/合规保留策略归档）。
 *
 * <p>为什么需要锚定：仅靠库内哈希链无法发现"链尾整段删除/截断"，
 * 日终锚定把链尾摘要与签名外置，形成跨时间点的对照基准。</p>
 */
@Service
public class AuditAnchorService {

    private static final Logger log = LoggerFactory.getLogger(AuditAnchorService.class);

    private final JdbcTemplate jdbc;
    private final AuditChainVerifier chainVerifier;
    private final AuditSigner signer;
    private final String anchorDir;

    public AuditAnchorService(JdbcTemplate jdbc, AuditChainVerifier chainVerifier,
                              AuditSigner signer,
                              @Value("${fl.audit.anchor.dir:}") String anchorDir) {
        this.jdbc = jdbc;
        this.chainVerifier = chainVerifier;
        this.signer = signer;
        this.anchorDir = anchorDir;
    }

    /**
     * 对指定自然日执行锚定（幂等：同一作用域同一日期的同一链尾不会重复写入）。
     */
    @Transactional
    public List<AnchorRow> anchor(LocalDate date, String triggeredBy) {
        Instant endExclusive = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<AnchorRow> created = new ArrayList<>();
        for (String scope : chainVerifier.scopes()) {
            AuditChainVerifier.ChainTip tip = jdbc.query("""
                            SELECT chain_seq, record_hash FROM audit_event
                            WHERE chain_scope = ? AND chain_seq IS NOT NULL AND occurred_at < ?
                            ORDER BY chain_seq DESC LIMIT 1
                            """,
                    rs -> rs.next() ? new AuditChainVerifier.ChainTip(rs.getLong("chain_seq"),
                            rs.getString("record_hash")) : null, scope, Timestamp.from(endExclusive));
            if (tip == null) {
                continue;
            }
            AnchorRow previous = latestAnchor(scope);
            long fromSeq = previous == null ? 1 : previous.toSeq() + 1;
            if (tip.seq() < fromSeq) {
                continue;
            }
            String id = "anc_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
            String canonical = canonical(scope, fromSeq, tip.seq(), tip.recordHash(), date);
            String signature = signer.sign(canonical.getBytes(StandardCharsets.UTF_8));
            jdbc.update("""
                            INSERT INTO audit_anchor (id, scope, from_seq, to_seq, last_hash,
                                anchor_date, algorithm, signature, key_id, created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """, id, scope, fromSeq, tip.seq(), tip.recordHash(), Date.valueOf(date),
                    signer.algorithm(), signature, signer.keyId(), Timestamp.from(Instant.now()));
            AnchorRow row = new AnchorRow(id, scope, fromSeq, tip.seq(), tip.recordHash(),
                    date.toString(), signer.algorithm(), signature, signer.keyId(),
                    Instant.now().toString());
            created.add(row);
            appendToFile(row, triggeredBy);
        }
        log.info("审计锚定完成：date={}，作用域数={}，触发人={}", date, created.size(), triggeredBy);
        return created;
    }

    /**
     * 处理相关数据，入参依次为scope 入参。
     *
     * @param scope scope 入参
     *
     * @return 相关数据
     */
    public List<AnchorRow> anchors(String scope) {
        if (scope == null || scope.isBlank()) {
            return jdbc.query("""
                            SELECT id, scope, from_seq, to_seq, last_hash, anchor_date, algorithm,
                                   signature, key_id, created_at
                            FROM audit_anchor ORDER BY anchor_date, scope, to_seq
                            """,
                    (rs, i) -> map(rs));
        }
        return jdbc.query("""
                        SELECT id, scope, from_seq, to_seq, last_hash, anchor_date, algorithm,
                               signature, key_id, created_at
                        FROM audit_anchor WHERE scope = ? ORDER BY anchor_date, to_seq
                        """,
                (rs, i) -> map(rs), scope);
    }

    /**
     * 按区间校验：先重算到区间右端的链，再与覆盖该区间的锚定比对签名与链尾哈希。
     */
    public RangeReport verifyRange(String scope, long fromSeq, long toSeq) {
        AuditChainVerifier.ChainReport chain = chainVerifier.verifyUpTo(scope, toSeq);
        if (!chain.valid()) {
            return new RangeReport(scope, fromSeq, toSeq, false, false,
                    "链校验失败：" + chain.reason(), chain.lastHash(), null);
        }
        AnchorRow anchor = jdbc.query("""
                        SELECT id, scope, from_seq, to_seq, last_hash, anchor_date, algorithm,
                               signature, key_id, created_at
                        FROM audit_anchor
                        WHERE scope = ? AND from_seq <= ? AND to_seq >= ?
                        ORDER BY to_seq ASC LIMIT 1
                        """,
                (rs, i) -> map(rs), scope, fromSeq, toSeq).stream().findFirst().orElse(null);
        if (anchor == null) {
            return new RangeReport(scope, fromSeq, toSeq, true, false,
                    "链完整，但区间 [" + fromSeq + "," + toSeq + "] 尚无锚定记录", chain.lastHash(),
                    null);
        }
        boolean hashMatched = anchor.lastHash().equals(chainVerifier.recordHashAt(scope,
                anchor.toSeq()));
        boolean signatureMatched = signer.verify(canonical(anchor).getBytes(StandardCharsets.UTF_8),
                anchor.signature());
        boolean continuity = anchorContinuityOk(anchor);
        boolean ok = hashMatched && signatureMatched && continuity;
        String reason = ok ? null : "锚定比对失败：hashMatched=" + hashMatched
                + "，signatureMatched=" + signatureMatched + "，continuity=" + continuity;
        return new RangeReport(scope, fromSeq, toSeq, true, ok, reason, chain.lastHash(),
                anchor.id());
    }

    /** 校验单条锚定（供定时任务/运维脚本使用）。 */
    public RangeReport verifyAnchor(AnchorRow anchor) {
        return verifyRange(anchor.scope(), anchor.fromSeq(), anchor.toSeq());
    }

    private boolean anchorContinuityOk(AnchorRow anchor) {
        if (anchor.fromSeq() <= 1) {
            return true;
        }
        AnchorRow previous = latestAnchorBefore(anchor.scope(), anchor.toSeq());
        return previous != null && previous.toSeq() + 1 == anchor.fromSeq();
    }

    private AnchorRow latestAnchor(String scope) {
        return jdbc.query("""
                        SELECT id, scope, from_seq, to_seq, last_hash, anchor_date, algorithm,
                               signature, key_id, created_at
                        FROM audit_anchor WHERE scope = ? ORDER BY to_seq DESC LIMIT 1
                        """,
                (rs, i) -> map(rs), scope).stream().findFirst().orElse(null);
    }

    private AnchorRow latestAnchorBefore(String scope, long toSeq) {
        return jdbc.query("""
                        SELECT id, scope, from_seq, to_seq, last_hash, anchor_date, algorithm,
                               signature, key_id, created_at
                        FROM audit_anchor WHERE scope = ? AND to_seq < ?
                        ORDER BY to_seq DESC LIMIT 1
                        """,
                (rs, i) -> map(rs), scope, toSeq).stream().findFirst().orElse(null);
    }

    static String canonical(AnchorRow anchor) {
        return canonical(anchor.scope(), anchor.fromSeq(), anchor.toSeq(), anchor.lastHash(),
                LocalDate.parse(anchor.anchorDate()));
    }

    static String canonical(String scope, long fromSeq, long toSeq, String lastHash,
                            LocalDate date) {
        return "audit-anchor|v1|" + scope + "|" + fromSeq + "|" + toSeq + "|" + lastHash
                + "|" + date;
    }

    private void appendToFile(AnchorRow row, String triggeredBy) {
        if (anchorDir == null || anchorDir.isBlank()) {
            return;
        }
        try {
            Path dir = Path.of(anchorDir.trim());
            Files.createDirectories(dir);
            Path file = dir.resolve("audit-anchor-" + row.anchorDate() + ".jsonl");
            String line = "{\"id\":\"" + row.id() + "\",\"scope\":\"" + row.scope()
                    + "\",\"fromSeq\":" + row.fromSeq() + ",\"toSeq\":" + row.toSeq()
                    + ",\"lastHash\":\"" + row.lastHash() + "\",\"anchorDate\":\""
                    + row.anchorDate() + "\",\"algorithm\":\"" + row.algorithm()
                    + "\",\"signature\":\"" + row.signature() + "\",\"keyId\":\""
                    + row.keyId() + "\",\"createdAt\":\"" + row.createdAt()
                    + "\",\"triggeredBy\":\"" + (triggeredBy == null ? "scheduler" : triggeredBy)
                    + "\"}\n";
            Files.writeString(file, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            // 文件归档失败不回滚数据库锚定，但必须告警，交由运维补采
            log.error("审计锚定文件写入失败（数据库锚定已生效）：dir={}，原因={}", anchorDir,
                    ex.getMessage());
        }
    }

    private static AnchorRow map(ResultSet rs) throws SQLException {
        return new AnchorRow(rs.getString("id"), rs.getString("scope"), rs.getLong("from_seq"),
                rs.getLong("to_seq"), rs.getString("last_hash"),
                rs.getDate("anchor_date") == null ? null : rs.getDate("anchor_date").toString(),
                rs.getString("algorithm"), rs.getString("signature"), rs.getString("key_id"),
                rs.getTimestamp("created_at") == null ? null
                        : rs.getTimestamp("created_at").toInstant().toString());
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record AnchorRow(String id, String scope, long fromSeq, long toSeq, String lastHash,
                            String anchorDate, String algorithm, String signature, String keyId,
                            String createdAt) {
    }

    /**
     * 审计记录，作为审计域内部传递的数据载体。
     */
    public record RangeReport(String scope, long fromSeq, long toSeq, boolean chainValid,
                              boolean anchorMatched, String reason, String chainTipHash,
                              String anchorId) {
    }
}
