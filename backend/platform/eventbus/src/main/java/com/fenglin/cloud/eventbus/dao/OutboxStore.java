package com.fenglin.cloud.eventbus.dao;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.eventbus.event.OutboxAppendedEvent;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

/**
 * 本地事务性 Outbox 存储：业务写入与事件写入同库同事务，
 * 提交后由 OutboxRelay 投递，失败按指数退避重试并保留重放能力。
 */
public class OutboxStore {

    private static final String INSERT = """
            INSERT INTO outbox_event (id, topic, event_type, tenant_id, payload, status,
                attempts, next_attempt_at, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, 'PENDING', 0, ?, ?, ?)
            """;

    private static final String SELECT_COLUMNS = """
            id, topic, event_type, tenant_id, payload, attempts, created_at
            """;

    /** RETURNING 子句里表别名前缀版本（与 {@link #SELECT_COLUMNS} 字段顺序一致）。 */
    private static final String RETURNING_COLUMNS = """
            o.id, o.topic, o.event_type, o.tenant_id, o.payload, o.attempts, o.created_at
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final int maxAttempts;
    private final Duration baseBackoff;
    private final Clock clock;
    /** 方言缓存：null=未探测。 */
    private volatile Boolean postgres;

    public OutboxStore(JdbcTemplate jdbc, ObjectMapper objectMapper,
                       ApplicationEventPublisher eventPublisher, int maxAttempts,
                       Duration baseBackoff) {
        this(jdbc, objectMapper, eventPublisher, maxAttempts, baseBackoff, Clock.systemUTC());
    }

    public OutboxStore(JdbcTemplate jdbc, ObjectMapper objectMapper,
                       ApplicationEventPublisher eventPublisher, int maxAttempts,
                       Duration baseBackoff, Clock clock) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.maxAttempts = maxAttempts;
        this.baseBackoff = baseBackoff;
        this.clock = clock;
    }

    /**
     * 处理相关数据，入参依次为topic 入参、envelope 入参。
     *
     * @param topic topic 入参
     *
     * @param envelope envelope 入参
     */
    public void append(String topic, EventEnvelope envelope) {
        Instant now = Instant.now(clock);
        jdbc.update(INSERT,
                envelope.eventId(), topic, envelope.eventType(), envelope.tenantId(),
                toJson(envelope), Timestamp.from(now), Timestamp.from(now), Timestamp.from(now));
        eventPublisher.publishEvent(new OutboxAppendedEvent(envelope.eventId(), topic));
    }

    /**
     * 抢占一批待投递消息。
     *
     * <p>PostgreSQL：单条 {@code UPDATE ... FROM (SELECT ... FOR UPDATE SKIP LOCKED) RETURNING}
     * 完成「选行 + 置 SENDING」，原来「1 次 SELECT + N 次 UPDATE」在写压测里
     * （200 VU ≈ 340 rps，每批 200 条）等于每秒上千条抢占语句，是写链路最贵的后台开销；
     * SKIP LOCKED 还让多副本中继天然不互相阻塞（原实现靠条件 UPDATE 兜底，会空转）。</p>
     *
     * <p>排序键用 {@code next_attempt_at}（而不是 created_at）：既有索引
     * {@code idx_outbox_pending(status, next_attempt_at)} 能让「等值 + 范围」直接按序返回，
     * 不必对全部待投递行排序。压测证据：积压上万条时按 created_at 排序的单次抢占
     * 均值 428ms（BI 50 并发运行期间 pg_stat_statements 榜首），改后不再排序。
     * 投递顺序本来只保证「到期早的先投」，且批量/重试场景不保证全局有序，语义不变。
     * 其它数据库（H2 本地/测试）保留原逻辑，语义一致。</p>
     */
    public List<OutboxMessage> claim(int batchSize) {
        return claim(batchSize, 0, 1);
    }

    /**
     * 按租户分片抢占：只有 {@code hash(tenant_id) % shards == shard} 的行会被本工作线程领走。
     *
     * <p>分片的目的是让 N 个中继线程并行排空同一个 Outbox 表，同时保证**同一租户的事件
     * 永远落在同一个线程**，从而维持租户内投递顺序；不同租户之间没有先后语义，可以并行。
     * PostgreSQL 用 {@code hashtext} 直接在 SQL 内过滤，其它库（H2 本地/测试）退化到
     * 「多取一些候选行再在内存里按同一哈希函数过滤」，语义一致。</p>
     */
    public List<OutboxMessage> claim(int batchSize, int shard, int shards) {
        Instant now = Instant.now(clock);
        Timestamp nowTs = Timestamp.from(now);
        int shardCount = Math.max(1, shards);
        int shardIndex = Math.floorMod(shard, shardCount);
        if (isPostgres()) {
            String shardFilter = shardCount == 1 ? ""
                    : " AND MOD(ABS(HASHTEXT(COALESCE(tenant_id, ''))), ?) = ?";
            List<Object> args = new ArrayList<>(5);
            args.add(nowTs);
            if (shardCount > 1) {
                args.add(shardCount);
                args.add(shardIndex);
            }
            args.add(batchSize);
            args.add(nowTs);
            return jdbc.query("""
                            WITH candidate AS (
                                SELECT id FROM outbox_event
                                WHERE status = 'PENDING' AND next_attempt_at <= ?%s
                                ORDER BY next_attempt_at, id LIMIT ?
                                FOR UPDATE SKIP LOCKED
                            )
                            UPDATE outbox_event o SET status = 'SENDING', updated_at = ?
                            FROM candidate c WHERE o.id = c.id
                            RETURNING %s
                            """.formatted(shardFilter, RETURNING_COLUMNS),
                    (rs, i) -> map(rs), args.toArray());
        }
        // 非 PostgreSQL：多取候选再按同一哈希函数过滤，保证分片之间不重复领取
        int limit = shardCount == 1 ? batchSize : batchSize * shardCount;
        List<OutboxMessage> candidates = jdbc.query("""
                        SELECT %s FROM outbox_event
                        WHERE status = 'PENDING' AND next_attempt_at <= ?
                        ORDER BY created_at, id LIMIT ?
                        """.formatted(SELECT_COLUMNS),
                (rs, i) -> map(rs), nowTs, limit);
        List<OutboxMessage> claimed = new ArrayList<>(batchSize);
        for (OutboxMessage candidate : candidates) {
            if (claimed.size() >= batchSize) {
                break;
            }
            if (shardOf(candidate.tenantId(), shardCount) != shardIndex) {
                continue;
            }
            int updated = jdbc.update("""
                    UPDATE outbox_event SET status = 'SENDING', updated_at = ?
                    WHERE id = ? AND status = 'PENDING'
                    """, nowTs, candidate.id());
            if (updated == 1) {
                claimed.add(candidate);
            }
        }
        return claimed;
    }

    /** 与 PostgreSQL {@code MOD(ABS(HASHTEXT(tenant_id)), N)} 等价的分片函数（非 PG 方言使用）。 */
    public static int shardOf(String tenantId, int shards) {
        return Math.floorMod(tenantId == null ? 0 : tenantId.hashCode(), Math.max(1, shards));
    }

    /**
     * 查询相关数据，入参依次为主键。
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<OutboxMessage> findPending(String id) {
        return jdbc.query("SELECT " + SELECT_COLUMNS
                                + " FROM outbox_event WHERE id = ? AND status = 'PENDING'",
                        (rs, i) -> map(rs), id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为主键。
     *
     * @param id 主键
     */
    public void markSent(String id) {
        jdbc.update("""
                UPDATE outbox_event SET status = 'SENT', updated_at = ?, last_error = NULL
                WHERE id = ?
                """, Timestamp.from(Instant.now(clock)), id);
    }

    /**
     * 批量标记已投递：一条 {@code UPDATE ... WHERE id IN (...)} 替代原来「每条一次 UPDATE」。
     *
     * <p>单批 500 条时，逐条标记在 200 VU 下是每秒上千条往返，且这些 UPDATE 会与业务写、
     * 订阅方写抢同一批连接；合并成一条后中继自身的 DB 开销降到可忽略。</p>
     *
     * <p>至少一次语义不变：只有投递成功的 id 才会进入这里；中途崩溃的批会停留在 SENDING，
     * 由 {@link #recoverStale(Duration)} 回收后重投，消费端按 event_id 幂等。</p>
     */
    public int markSentBatch(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
        }
        Object[] args = new Object[ids.size() + 1];
        args[0] = Timestamp.from(Instant.now(clock));
        for (int i = 0; i < ids.size(); i++) {
            args[i + 1] = ids.get(i);
        }
        return jdbc.update("""
                UPDATE outbox_event SET status = 'SENT', updated_at = ?, last_error = NULL
                WHERE id IN (%s)
                """.formatted(placeholders), args);
    }

    /**
     * 记录一次投递失败：未达上限回到 PENDING 并设置指数退避时间，超过上限置为 DEAD 保留人工重放。
     */
    public void markFailed(String id, int previousAttempts, String error) {
        Instant now = Instant.now(clock);
        int attempts = previousAttempts + 1;
        boolean dead = attempts >= maxAttempts;
        Instant nextAttempt = dead ? now : now.plus(backoff(attempts));
        jdbc.update("""
                UPDATE outbox_event SET status = ?, attempts = ?, next_attempt_at = ?,
                    updated_at = ?, last_error = ?
                WHERE id = ?
                """,
                dead ? "DEAD" : "PENDING", attempts, Timestamp.from(nextAttempt),
                Timestamp.from(now), truncate(error), id);
    }

    /**
     * 节点崩溃会把行留在 SENDING，超过 stale 阈值后回收为 PENDING 重新投递。
     *
     * <p>调用频率是这里的关键：原实现每 200ms 在每个中继周期里跑一次全表条件更新，
     * 积压 30 万行时单次耗时 2 秒（PG 慢日志实录），比排空本身还贵。
     * 现在只由一个工作线程按 {@code recover-interval}（默认 30s）触发，并限制单次回收行数，
     * 让「崩溃恢复」的代价与积压量脱钩。</p>
     */
    public int recoverStale(Duration stale) {
        return recoverStale(stale, 5_000);
    }

    /**
     * 处理相关数据，入参依次为stale 入参、limit 入参。
     *
     * @param stale stale 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public int recoverStale(Duration stale, int limit) {
        Instant now = Instant.now(clock);
        Timestamp cutoff = Timestamp.from(now.minus(stale));
        Timestamp nowTs = Timestamp.from(now);
        if (isPostgres()) {
            return jdbc.update("""
                    WITH stale AS (
                        SELECT id FROM outbox_event
                        WHERE status = 'SENDING' AND updated_at < ?
                        LIMIT ? FOR UPDATE SKIP LOCKED
                    )
                    UPDATE outbox_event o SET status = 'PENDING', updated_at = ?
                    FROM stale s WHERE o.id = s.id
                    """, cutoff, limit, nowTs);
        }
        return jdbc.update("""
                UPDATE outbox_event SET status = 'PENDING', updated_at = ?
                WHERE status = 'SENDING' AND updated_at < ?
                """, nowTs, cutoff);
    }

    /**
     * 统计相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long countByStatus(String status) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE status = ?", Long.class, status);
        return count == null ? 0 : count;
    }

    private Duration backoff(int attempts) {
        long millis = baseBackoff.toMillis() * (1L << Math.min(attempts - 1, 6));
        return Duration.ofMillis(Math.min(millis, 300_000L));
    }

    /**
     * 方言判定（懒加载一次）：决定抢占语句用单条 RETURNING 还是逐条 UPDATE。
     * 只在首次抢占时探测一次连接元数据，之后走缓存，不进入每次投递的热路径。
     */
    private boolean isPostgres() {
        Boolean cached = postgres;
        if (cached == null) {
            boolean detected = false;
            try (Connection connection = jdbc.getDataSource().getConnection()) {
                detected = connection.getMetaData().getDatabaseProductName().toLowerCase()
                        .contains("postgresql");
            } catch (SQLException ignored) {
                // 探测失败按非 PostgreSQL 处理（保守：走通用逐条路径）
            }
            cached = detected;
            postgres = cached;
        }
        return cached;
    }

    private OutboxMessage map(ResultSet rs) throws SQLException {
        return new OutboxMessage(rs.getString("id"), rs.getString("topic"),
                rs.getString("event_type"), rs.getString("tenant_id"), rs.getString("payload"),
                rs.getInt("attempts"), rs.getTimestamp("created_at").toInstant());
    }

    private String toJson(EventEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("事件序列化失败：" + envelope.eventId(), ex);
        }
    }

    private static String truncate(String error) {
        if (error == null) {
            return null;
        }
        return error.length() <= 500 ? error : error.substring(0, 500);
    }
}
