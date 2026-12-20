package com.fenglin.cloud.pm;

/**
 * 项目域领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
final class PmTopics {

    /** 项目立项审批通过。 */
    static final String PROJECT_APPROVED = "fl.pm.project.approved.v1";

    /** 里程碑达成（同一里程碑只发布一次）。 */
    static final String MILESTONE_REACHED = "fl.pm.milestone.reached.v1";

    /** 工时审批通过（人工成本已同事务归集）。 */
    static final String TIMESHEET_APPROVED = "fl.pm.timesheet.approved.v1";

    /** 成本入账（工时归集人工成本与手工录入费用/采购成本）。 */
    static final String COST_POSTED = "fl.pm.cost.posted.v1";

    /** 收入确认（里程碑达成的自动确认与完工百分比手工确认）。 */
    static final String REVENUE_RECOGNIZED = "fl.pm.revenue.recognized.v1";

    private PmTopics() {
    }
}
