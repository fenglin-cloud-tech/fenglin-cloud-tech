package com.fenglin.cloud.hcm;

/**
 * 考勤与排班领域事件 topic。均通过事务性 Outbox 发布，消费端按 eventId 幂等。
 */
final class AttTopics {

    static final String CLOCKED = "fl.hcm.attendance.clocked.v1";
    static final String LEAVE_APPROVED = "fl.hcm.attendance.leave.approved.v1";
    static final String OVERTIME_APPROVED = "fl.hcm.attendance.overtime.approved.v1";
    static final String MONTHLY_CLOSED = "fl.hcm.attendance.monthly_closed.v1";

    private AttTopics() {
    }
}
