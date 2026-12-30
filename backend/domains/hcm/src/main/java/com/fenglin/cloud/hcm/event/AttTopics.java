package com.fenglin.cloud.hcm.event;

/**
 * 考勤与排班领域事件 topic。均通过事务性 Outbox 发布，消费端按 eventId 幂等。
 */
public final class AttTopics {

    public static final String CLOCKED = "fl.hcm.attendance.clocked.v1";
    public static final String LEAVE_APPROVED = "fl.hcm.attendance.leave.approved.v1";
    public static final String OVERTIME_APPROVED = "fl.hcm.attendance.overtime.approved.v1";
    public static final String MONTHLY_CLOSED = "fl.hcm.attendance.monthly_closed.v1";

    private AttTopics() {
    }
}
