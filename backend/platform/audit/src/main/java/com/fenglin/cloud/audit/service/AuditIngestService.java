package com.fenglin.cloud.audit.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fenglin.cloud.common.audit.AuditEvent;

/**
 * 审计事件写入：在只追加表基础上追加哈希链。
 *
 * <p>每个租户（chain_scope）一条链，写入按作用域串行：PostgreSQL 使用事务级
 * advisory lock（跨实例有效），H2/单实例使用 JVM 分段锁。链序号从 1 递增，
 * 首条记录 prev_hash 为 64 个 0。Outbox 重复投递按事件 id 幂等吸收。</p>
 */
@Service
public class AuditIngestService {

    private final JdbcTemplate jdbc;
    private final String hashAlgorithm;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();
    private volatile Boolean postgres;

    public AuditIngestService(JdbcTemplate jdbc) {
        this(jdbc, AuditDigest.SHA256);
    }

    @Autowired
    public AuditIngestService(JdbcTemplate jdbc,
                              @Value(
                                      "${fl.audit.hash-algorithm:SHA-256}") String hashAlgorithm) {
        this.jdbc = jdbc;
        this.hashAlgorithm = AuditDigest.normalize(hashAlgorithm);
    }

    /**
     * 处理采集，入参依次为事件。
     *
     * @param event 事件
     *
     * @return 采集
     */
    @Transactional
    public IngestOutcome ingest(AuditEvent event) {
        String id = event.id() == null || event.id().isBlank()
                ? "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20)
                : event.id();
        Instant occurredAt = event.occurredAt() == null ? Instant.now() : event.occurredAt();
        // 时间列在 PostgreSQL/H2 均按微秒存储，写链前先归一到微秒：
        // 否则 Instant.now() 的纳秒部分落库被截断，回读重算必然不匹配（误判为篡改）。
        occurredAt = occurredAt.truncatedTo(ChronoUnit.MICROS);
        if (exists(id)) {
            return new IngestOutcome(id, true);
        }
        String scope = AuditHashChain.scopeOf(event.tenantId());
        lockScopeJvm(scope);
        lockScope(scope);
        ChainTip tip = chainTip(scope);
        long seq = tip == null ? 1 : tip.seq() + 1;
        String prevHash = tip == null ? AuditHashChain.GENESIS_HASH : tip.recordHash();
        String recordHash = AuditHashChain.compute(prevHash, seq, id, event.tenantId(),
                event.actorId(), event.actorName(), event.clientId(), event.action(),
                event.objectType(), event.objectId(), event.result(), event.detail(),
                event.requestId(), event.ip(), occurredAt, hashAlgorithm);
        try {
            jdbc.update("""
                            INSERT INTO audit_event (id, tenant_id, actor_id, actor_name, client_id,
                                action, object_type, object_id, result, detail, request_id, ip,
                                occurred_at, chain_scope, chain_seq, prev_hash, record_hash, hash_algo)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    id, event.tenantId(), event.actorId(), event.actorName(),
                    event.clientId(), event.action(), event.objectType(), event.objectId(),
                    event.result(), event.detail(), event.requestId(), event.ip(),
                    Timestamp.from(occurredAt), scope, seq, prevHash, recordHash, hashAlgorithm);
        } catch (DuplicateKeyException duplicate) {
            // 同一事件 id 的并发重投；事务可能已不可继续，直接按幂等返回。
            return new IngestOutcome(id, true);
        }
        return new IngestOutcome(id, false);
    }

    private boolean exists(String id) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE id = ?", Long.class, id);
        return count != null && count > 0;
    }

    private ChainTip chainTip(String scope) {
        return jdbc.query("""
                        SELECT chain_seq, record_hash FROM audit_event
                        WHERE chain_scope = ? AND chain_seq IS NOT NULL
                        ORDER BY chain_seq DESC LIMIT 1
                        """,
                rs -> rs.next() ? new ChainTip(rs.getLong("chain_seq"),
                        rs.getString("record_hash")) : null,
                scope);
    }

    /**
     * H2/单实例作用域锁：必须持有到事务提交后释放，否则并发请求可能读到旧链尾并撞唯一索引。
     * PostgreSQL 由 advisory 事务锁保证，本锁作为同实例并发的补充。
     */
    private void lockScopeJvm(String scope) {
        ReentrantLock lock = localLocks.computeIfAbsent(scope, key -> new ReentrantLock());
        lock.lock();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            lock.unlock();
            throw new IllegalStateException("审计写入必须在事务中执行（缺少事务同步）");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                lock.unlock();
            }
        });
    }

    /** PostgreSQL 事务级咨询锁；H2 已由 JVM 锁保证串行。 */
    private void lockScope(String scope) {
        if (!isPostgres()) {
            return;
        }
        long lockKey = Integer.toUnsignedLong(scope.hashCode());
        jdbc.execute((Connection connection) -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT pg_advisory_xact_lock(?)")) {
                statement.setLong(1, lockKey);
                statement.execute();
            }
            return null;
        });
    }

    private boolean isPostgres() {
        Boolean cached = postgres;
        if (cached == null) {
            String product = jdbc.execute((Connection connection) -> {
                try {
                    return connection.getMetaData().getDatabaseProductName();
                } catch (RuntimeException ex) {
                    throw new IllegalStateException("读取数据库类型失败", ex);
                }
            });
            cached = product != null && product.toLowerCase().contains("postgres");
            postgres = cached;
        }
        return cached;
    }

    /**
     * 采集记录，作为审计域内部传递的数据载体。
     */
    public record IngestOutcome(String id, boolean duplicate) {
    }

    private record ChainTip(long seq, String recordHash) {
    }
}
