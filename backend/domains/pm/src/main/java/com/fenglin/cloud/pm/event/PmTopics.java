package com.fenglin.cloud.pm.event;

/**
 * 项目域领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class PmTopics {

    /** 项目立项审批通过。 */
    public static final String PROJECT_APPROVED = "fl.pm.project.approved.v1";

    /** 里程碑达成（同一里程碑只发布一次）。 */
    public static final String MILESTONE_REACHED = "fl.pm.milestone.reached.v1";

    /** 工时审批通过（人工成本已同事务归集）。 */
    public static final String TIMESHEET_APPROVED = "fl.pm.timesheet.approved.v1";

    /** 成本入账（工时归集人工成本与手工录入费用/采购成本）。 */
    public static final String COST_POSTED = "fl.pm.cost.posted.v1";

    /** 收入确认（里程碑达成的自动确认与完工百分比手工确认）。 */
    public static final String REVENUE_RECOGNIZED = "fl.pm.revenue.recognized.v1";

    /** WBS 进度填报审批通过。 */
    public static final String WBS_PROGRESS_APPROVED = "fl.pm.wbs_progress.approved.v1";

    /** 变更签证审批通过。 */
    public static final String CHANGE_ORDER_APPROVED = "fl.pm.change_order.approved.v1";

    /** 月度计量单审批通过（产值确认的依据）。 */
    public static final String MEASUREMENT_APPROVED = "fl.pm.measurement.approved.v1";

    /** 产值确认（同一计量单审批时累计产值口径）。 */
    public static final String OUTPUT_VALUE_RECOGNIZED = "fl.pm.output_value.recognized.v1";

    /** 分包计量确认。 */
    public static final String SUBCONTRACT_MEASUREMENT_CONFIRMED =
            "fl.pm.subcontract.measurement.confirmed.v1";

    /** 分包结算确认（载荷含应付建单字段，FIN 幂等生成应付发票）。 */
    public static final String SETTLEMENT_CONFIRMED = "fl.pm.settlement.confirmed.v1";

    private PmTopics() {
    }
}
