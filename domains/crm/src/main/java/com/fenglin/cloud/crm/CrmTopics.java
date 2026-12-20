package com.fenglin.cloud.crm;

/**
 * 客户域领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
final class CrmTopics {

    /** 客户主数据新建（含由线索转化自动建档）。 */
    static final String ACCOUNT_CREATED = "fl.crm.account.created.v1";

    /** 线索转化为客户与商机（同一事务只投递一次）。 */
    static final String LEAD_CONVERTED = "fl.crm.lead.converted.v1";

    /** 商机赢单。 */
    static final String OPPORTUNITY_WON = "fl.crm.opportunity.won.v1";

    /** 报价审批通过（低折扣自动审批与人工审批共用同一事件）。 */
    static final String QUOTE_APPROVED = "fl.crm.quote.approved.v1";

    /** 销售合同签署完成。 */
    static final String CONTRACT_SIGNED = "fl.crm.contract.signed.v1";

    /** 销售订单确认。 */
    static final String ORDER_CONFIRMED = "fl.crm.order.confirmed.v1";

    /** 销售订单发货。 */
    static final String ORDER_SHIPPED = "fl.crm.order.shipped.v1";

    /** 销售订单关闭。 */
    static final String ORDER_CLOSED = "fl.crm.order.closed.v1";

    /** 销售订单开票完成（FIN 应收发票已生成）。 */
    static final String ORDER_INVOICED = "fl.crm.order.invoiced.v1";

    /** 销售订单回款完成（FIN 收款已登记）。 */
    static final String ORDER_PAID = "fl.crm.order.paid.v1";

    /** 销售订单退货登记（SCM 销售退货入库）。 */
    static final String ORDER_RETURNED = "fl.crm.order.returned.v1";

    /** 客户主数据变更（供 FIN/SCM 编码对齐）。 */
    static final String ACCOUNT_CHANGED = "fl.crm.account.changed.v1";

    /** 会员等级变更（积分升级或人工调整）。 */
    static final String MEMBER_LEVEL_CHANGED = "fl.crm.member.level_changed.v1";

    /** 营销活动启动。 */
    static final String CAMPAIGN_LAUNCHED = "fl.crm.campaign.launched.v1";

    /** 服务请求关闭（含 SLA 与满意度快照）。 */
    static final String SERVICE_REQUEST_CLOSED = "fl.crm.service.request.closed.v1";

    /** 渠道返利结算确认。 */
    static final String CHANNEL_REBATE_SETTLED = "fl.crm.channel.rebate.settled.v1";

    private CrmTopics() {
    }
}
