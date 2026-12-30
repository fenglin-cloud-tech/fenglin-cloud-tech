package com.fenglin.cloud.hcm;

/**
 * 招聘与人才领域事件 topic。均通过事务性 Outbox 发布，消费端按 eventId 幂等。
 */
final class RecruitTopics {

    static final String REQUISITION_OPENED = "fl.hcm.requisition.opened.v1";
    static final String OFFER_ACCEPTED = "fl.hcm.offer.accepted.v1";

    private RecruitTopics() {
    }
}
