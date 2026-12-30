package com.fenglin.cloud.eventbus.event;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.fenglin.cloud.eventbus.dao.OutboxStore;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

/**
 * Outbox 中继：**单个领取线程 + N 个按租户分片的投递线程**，批量领取、批量标记已发送。
 *
 * <p><b>为什么不是 N 个线程各自带 shard 条件去抢</b>：在 10 万级积压上实测，形如
 * {@code ... AND MOD(ABS(HASHTEXT(tenant_id)), N) = shard ORDER BY next_attempt_at LIMIT 500
 * FOR UPDATE SKIP LOCKED} 的语句会让优化器改走全表扫描并排序全部命中行
 * （EXPLAIN 实测 42ms/次、Rows Removed by Filter 9.4 万），4 个线程互相 SKIP 后
 * 排空反而掉到 ~84 条/s。改为「一个线程按索引顺序批量领取（~2ms/500 条）→ 内存里按
 * hash(tenant_id) 分流到 N 个队列 → N 个线程各自串行投递」，既保住租户内顺序，
 * 又把领取成本从「每次全表扫描」降到「一次索引区间扫描」。</p>
 *
 * <p><b>可靠性</b>：事务性 Outbox + 至少一次投递 + 消费端 event_id 幂等；领取即置 SENDING，
 * 只有投递成功才批量置 SENT，进程崩溃后 SENDING 行由 stale 回收重投。队列有界，
 * 投递端跟不上时领取端会被阻塞，形成自然回压，不会把 SENDING 行堆到不可控规模。</p>
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxStore store;
    private final OutboxDispatcher dispatcher;
    private final boolean inlineFlush;
    private final int batchSize;
    private final Duration staleThreshold;
    private final int workers;
    private final long pollIntervalMillis;
    private final long initialDelayMillis;
    private final long recoverIntervalMillis;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final List<Thread> threads = new ArrayList<>();
    private final BlockingQueue<OutboxMessage>[] queues;

    @SuppressWarnings("unchecked")
    public OutboxRelay(OutboxStore store, OutboxDispatcher dispatcher, boolean inlineFlush,
                       int batchSize, Duration staleThreshold, int workers,
                       long pollIntervalMillis, long initialDelayMillis,
                       long recoverIntervalMillis) {
        this.store = store;
        this.dispatcher = dispatcher;
        this.inlineFlush = inlineFlush;
        this.batchSize = Math.max(1, batchSize);
        this.staleThreshold = staleThreshold;
        this.workers = Math.max(1, workers);
        this.pollIntervalMillis = Math.max(1, pollIntervalMillis);
        this.initialDelayMillis = Math.max(0, initialDelayMillis);
        this.recoverIntervalMillis = Math.max(1_000, recoverIntervalMillis);
        this.queues = new BlockingQueue[this.workers];
        for (int i = 0; i < this.workers; i++) {
            // 有界队列：投递端慢时阻塞领取端，避免 SENDING 行无限膨胀
            queues[i] = new LinkedBlockingQueue<>(Math.max(2_000, this.batchSize * 4));
        }
    }

    public OutboxRelay(OutboxStore store, OutboxDispatcher dispatcher, boolean inlineFlush,
                       int batchSize, Duration staleThreshold) {
        this(store, dispatcher, inlineFlush, batchSize, staleThreshold, 1, 200, 2000, 30_000);
    }

    // 分片线程在启动后按 initial-delay 才开始工作：本地单测里的 Outbox 断言不受后台排空干扰，
    // 生产环境 2s 与旧版 @Scheduled 的初始延迟保持一致。
    /**
     * 启动相关数据。
     */
    @PostConstruct
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Thread claimer = new Thread(this::runClaimer, "outbox-relay-claimer");
        claimer.setDaemon(true);
        claimer.start();
        threads.add(claimer);
        for (int shard = 0; shard < workers; shard++) {
            final int index = shard;
            Thread thread = new Thread(() -> runDispatcher(index),
                    "outbox-relay-" + index + "/" + workers);
            thread.setDaemon(true);
            thread.start();
            threads.add(thread);
        }
        log.info("outbox relay started: workers={}, batchSize={}, poll={}ms, recover={}ms",
                workers, batchSize, pollIntervalMillis, recoverIntervalMillis);
    }

    /**
     * 停止相关数据。
     */
    @PreDestroy
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        threads.forEach(Thread::interrupt);
        threads.clear();
    }

    /** 领取线程：按 (next_attempt_at, id) 索引顺序批量领取，再按租户哈希分流到投递队列。 */
    private void runClaimer() {
        sleepQuietly(initialDelayMillis);
        long lastRecover = 0L;
        while (running.get()) {
            boolean full = false;
            try {
                if (System.currentTimeMillis() - lastRecover >= recoverIntervalMillis) {
                    lastRecover = System.currentTimeMillis();
                    int recovered = store.recoverStale(staleThreshold);
                    if (recovered > 0) {
                        log.warn("outbox recovered {} stale SENDING rows", recovered);
                    }
                }
                List<OutboxMessage> messages = store.claim(batchSize);
                if (!messages.isEmpty()) {
                    for (OutboxMessage message : messages) {
                        int shard = Math.floorMod(
                                message.tenantId() == null ? 0 : message.tenantId().hashCode(),
                                workers);
                        // 阻塞式入队：投递端积压时领取端自然降速（回压）
                        queues[shard].put(message);
                    }
                    full = messages.size() >= batchSize;
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException ex) {
                log.error("outbox claimer failed", ex);
            }
            if (!full) {
                sleepQuietly(pollIntervalMillis);
            }
        }
    }

    /** 投递线程：只消费本分片的队列，串行投递保证同租户事件顺序；成功者批量标记 SENT。 */
    private void runDispatcher(int shard) {
        List<String> sent = new ArrayList<>(Math.min(batchSize, 200));
        while (running.get()) {
            try {
                OutboxMessage message = queues[shard].poll(pollIntervalMillis,
                        TimeUnit.MILLISECONDS);
                if (message != null) {
                    deliver(message, sent);
                    if (sent.size() >= 200 || queues[shard].isEmpty()) {
                        flushSent(sent);
                    }
                } else if (!sent.isEmpty()) {
                    flushSent(sent);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                flushSent(sent);
                return;
            } catch (RuntimeException ex) {
                log.error("outbox dispatch shard {} failed", shard, ex);
            }
        }
        flushSent(sent);
    }

    private void deliver(OutboxMessage message, List<String> sent) {
        try {
            dispatcher.dispatch(message);
            sent.add(message.id());
        } catch (RuntimeException ex) {
            log.warn("outbox delivery failed: id={}, topic={}, attempts={}",
                    message.id(), message.topic(), message.attempts() + 1, ex);
            store.markFailed(message.id(), message.attempts(), rootMessage(ex));
        }
    }

    private void flushSent(List<String> sent) {
        if (sent.isEmpty()) {
            return;
        }
        try {
            store.markSentBatch(new ArrayList<>(sent));
        } catch (RuntimeException ex) {
            // 标记失败不影响正确性：行仍是 SENDING，stale 回收后会重投（消费端幂等）
            log.error("outbox batch mark-sent failed: size={}", sent.size(), ex);
        } finally {
            sent.clear();
        }
    }

    /**
     * 单次轮询（保留给测试与手工触发）：等价于领取一批并顺序投递一次。
     */
    public void poll() {
        try {
            List<OutboxMessage> messages = store.claim(batchSize);
            List<String> sent = new ArrayList<>(messages.size());
            for (OutboxMessage message : messages) {
                deliver(message, sent);
            }
            flushSent(sent);
        } catch (RuntimeException ex) {
            log.error("outbox relay poll failed", ex);
        }
    }

    /**
     * 响应相关数据，入参依次为事件。
     *
     * @param event 事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAppended(OutboxAppendedEvent event) {
        if (!inlineFlush) {
            return;
        }
        try {
            store.findPending(event.id()).ifPresent(this::dispatch);
        } catch (RuntimeException ex) {
            log.warn("outbox inline flush failed: id={}", event.id(), ex);
        }
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     */
    public void dispatch(OutboxMessage message) {
        try {
            dispatcher.dispatch(message);
            store.markSent(message.id());
        } catch (RuntimeException ex) {
            log.warn("outbox delivery failed: id={}, topic={}, attempts={}",
                    message.id(), message.topic(), message.attempts() + 1, ex);
            store.markFailed(message.id(), message.attempts(), rootMessage(ex));
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return current.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
