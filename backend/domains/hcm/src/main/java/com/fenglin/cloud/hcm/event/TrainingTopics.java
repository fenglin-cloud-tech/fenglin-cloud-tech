package com.fenglin.cloud.hcm.event;

/**
 * 培训与学习领域事件 topic。均通过事务性 Outbox 发布，消费端按 eventId 幂等。
 */
public final class TrainingTopics {

    public static final String TRAINING_COMPLETED = "fl.hcm.training.completed.v1";
    public static final String CERTIFICATE_ISSUED = "fl.hcm.certificate.issued.v1";

    private TrainingTopics() {
    }
}
