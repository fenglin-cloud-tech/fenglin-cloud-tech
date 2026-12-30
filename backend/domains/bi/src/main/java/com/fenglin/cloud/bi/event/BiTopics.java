package com.fenglin.cloud.bi.event;

/**
 * 数据域（FL-BI-01）领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class BiTopics {

    /** 驾驶舱发布（含版本号与组件快照，重复发布无变更时不重复投递）。 */
    public static final String DASHBOARD_PUBLISHED = "fl.bi.dashboard.published.v1";

    /** 报表生成（手工查询、CSV 导出与定时订阅共用同一事件）。 */
    public static final String REPORT_GENERATED = "fl.bi.report.generated.v1";

    /** 指标口径变更（公式/口径变化时版本号递增并投递一次）。 */
    public static final String METRIC_CHANGED = "fl.bi.metric.changed.v1";

    /** 数据质量规则校验失败。 */
    public static final String QUALITY_FAILED = "fl.bi.quality.failed.v1";

    private BiTopics() {
    }
}
