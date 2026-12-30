package com.fenglin.cloud.eventbus.service.impl;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fenglin.cloud.eventbus.service.EventTransport;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

/**
 * 本地事件总线适配器：写入日志并保留最近 N 条事件，便于本地联调与测试断言。
 */
public class LoggingEventTransport implements EventTransport {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventTransport.class);

    private final int capacity;
    private final Deque<OutboxMessage> recent = new ConcurrentLinkedDeque<>();

    public LoggingEventTransport() {
        this(200);
    }

    public LoggingEventTransport(int capacity) {
        this.capacity = capacity;
    }

    @Override
    public void send(OutboxMessage message) {
        log.info("[eventbus] topic={} eventId={} tenant={} attempts={} payload={}",
                message.topic(), message.id(), message.tenantId(), message.attempts(),
                message.payload());
        recent.addFirst(message);
        while (recent.size() > capacity) {
            recent.removeLast();
        }
    }

    /**
     * 处理相关数据，入参依次为limit 入参。
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<OutboxMessage> recent(int limit) {
        List<OutboxMessage> snapshot = new ArrayList<>();
        for (OutboxMessage message : recent) {
            if (snapshot.size() >= limit) {
                break;
            }
            snapshot.add(message);
        }
        return snapshot;
    }

    public long size() {
        return recent.size();
    }
}
