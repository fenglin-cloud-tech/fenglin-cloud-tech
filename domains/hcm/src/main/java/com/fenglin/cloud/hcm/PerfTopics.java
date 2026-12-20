package com.fenglin.cloud.hcm;

/**
 * 绩效与目标领域事件 topic。均通过事务性 Outbox 发布，消费端按 eventId 幂等。
 */
final class PerfTopics {

    static final String CYCLE_CLOSED = "fl.hcm.performance.cycle.closed.v1";

    private PerfTopics() {
    }
}
