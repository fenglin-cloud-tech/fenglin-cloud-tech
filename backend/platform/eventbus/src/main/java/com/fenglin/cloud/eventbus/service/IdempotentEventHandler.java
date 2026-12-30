package com.fenglin.cloud.eventbus.service;

import java.util.function.Consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fenglin.cloud.eventbus.dao.ProcessedEventStore;

/**
 * 幂等消费处理器：先查重，再按配置重试执行，成功后落消费记录。
 * 最终仍失败则抛出，交由上层（Kafka 消费位点 / Outbox）继续重试。
 */
public class IdempotentEventHandler {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventHandler.class);

    private final ProcessedEventStore store;
    private final ObjectMapper objectMapper;
    private final int maxAttempts;
    private final long backoffMillis;

    public IdempotentEventHandler(ProcessedEventStore store, ObjectMapper objectMapper,
                                  int maxAttempts, long backoffMillis) {
        this.store = store;
        this.objectMapper = objectMapper;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMillis = Math.max(0, backoffMillis);
    }

    /**
     * 以消费组为粒度去重执行处理器，重复事件直接跳过。
     *
     * @return true 表示本次真正处理，false 表示重复事件已跳过
     */
    public <T> boolean handle(String consumer, EventEnvelope envelope, Class<T> payloadType,
                              Consumer<T> handler) {
        if (store.exists(consumer, envelope.eventId())) {
            log.debug("skip duplicated event: consumer={}, eventId={}", consumer, envelope.eventId());
            return false;
        }
        T payload = objectMapper.convertValue(envelope.payload(), payloadType);
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                handler.accept(payload);
                // 并发投递时只有一个消费者能写入消费记录，只有它算「真正处理」
                return store.mark(consumer, envelope.eventId());
            } catch (RuntimeException ex) {
                last = ex;
                log.warn("event handling failed: consumer={}, eventId={}, attempt={}/{}",
                        consumer, envelope.eventId(), attempt, maxAttempts, ex);
                sleep(backoffMillis * attempt);
            }
        }
        throw last == null ? new IllegalStateException("event handling failed") : last;
    }

    private static void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
