package com.fenglin.cloud.ai.event;

/**
 * 智能应用域（FL-DAI-04）领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class AiTopics {

    /** 预测批次完成（含回测准确率）。 */
    public static final String FORECAST_COMPLETED = "fl.ai.forecast.completed.v1";

    /** 风险预警生成（客户流失高风险或经营异常高严重度）。 */
    public static final String RISK_ALERT_RAISED = "fl.ai.risk.alert.raised.v1";

    /** 智能审单建议生成（只给建议，不过账）。 */
    public static final String REVIEW_SUGGESTED = "fl.ai.review.suggested.v1";

    /** 智能审单人工确认结果（含操作人与留痕）。 */
    public static final String REVIEW_CONFIRMED = "fl.ai.review.confirmed.v1";

    /** 受限问答已作答（含数据来源与口径引用）。 */
    public static final String ASSISTANT_ANSWERED = "fl.ai.assistant.answered.v1";

    private AiTopics() {
    }
}
