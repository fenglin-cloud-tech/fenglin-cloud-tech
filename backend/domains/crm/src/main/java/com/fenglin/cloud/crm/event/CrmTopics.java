package com.fenglin.cloud.crm.event;

/**
 * 客户域领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class CrmTopics {

    /** 客户主数据新建（含由线索转化自动建档）。 */
    public static final String ACCOUNT_CREATED = "fl.crm.account.created.v1";

    /** 线索转化为客户与商机（同一事务只投递一次）。 */
    public static final String LEAD_CONVERTED = "fl.crm.lead.converted.v1";

    /** 商机赢单。 */
    public static final String OPPORTUNITY_WON = "fl.crm.opportunity.won.v1";

    /** 报价审批通过（低折扣自动审批与人工审批共用同一事件）。 */
    public static final String QUOTE_APPROVED = "fl.crm.quote.approved.v1";

    /** 销售合同签署完成。 */
    public static final String CONTRACT_SIGNED = "fl.crm.contract.signed.v1";

    /** 销售订单确认。 */
    public static final String ORDER_CONFIRMED = "fl.crm.order.confirmed.v1";

    /** 销售订单发货。 */
    public static final String ORDER_SHIPPED = "fl.crm.order.shipped.v1";

    /** 销售订单关闭。 */
    public static final String ORDER_CLOSED = "fl.crm.order.closed.v1";

    /** 销售订单开票完成（FIN 应收发票已生成）。 */
    public static final String ORDER_INVOICED = "fl.crm.order.invoiced.v1";

    /** 销售订单回款完成（FIN 收款已登记）。 */
    public static final String ORDER_PAID = "fl.crm.order.paid.v1";

    /** 销售订单退货登记（SCM 销售退货入库）。 */
    public static final String ORDER_RETURNED = "fl.crm.order.returned.v1";

    /** 客户主数据变更（供 FIN/SCM 编码对齐）。 */
    public static final String ACCOUNT_CHANGED = "fl.crm.account.changed.v1";

    /** 会员等级变更（积分升级或人工调整）。 */
    public static final String MEMBER_LEVEL_CHANGED = "fl.crm.member.level_changed.v1";

    /** 营销活动启动。 */
    public static final String CAMPAIGN_LAUNCHED = "fl.crm.campaign.launched.v1";

    /** 服务请求关闭（含 SLA 与满意度快照）。 */
    public static final String SERVICE_REQUEST_CLOSED = "fl.crm.service.request.closed.v1";

    /** 渠道返利结算确认。 */
    public static final String CHANNEL_REBATE_SETTLED = "fl.crm.channel.rebate.settled.v1";

    // ---------------------------------------------------------------- 零售 P0（POS / 促销 / 全渠道）

    /** POS 订单支付完成（含离线补传）。重复补传不重复投递。 */
    public static final String POS_ORDER_PAID = "fl.crm.pos.order.paid.v1";

    /** POS 订单退款冲正完成。 */
    public static final String POS_ORDER_REFUNDED = "fl.crm.pos.refunded.v1";

    /** 门店日结完成。 */
    public static final String POS_DAYCLOSE_COMPLETED = "fl.crm.pos.dayclose.completed.v1";

    /** 促销活动发布生效。 */
    public static final String PROMOTION_PUBLISHED = "fl.crm.promotion.published.v1";

    /** 价格试算完成（仅试算接口投递，落单内部定价不投递）。 */
    public static final String PRICE_CALCULATED = "fl.crm.price.calculated.v1";

    /** 全渠道订单接入。 */
    public static final String OMNI_ORDER_ACCEPTED = "fl.crm.omni.order.accepted.v1";

    /** 全渠道订单完成门店路由或拆单。 */
    public static final String OMNI_ORDER_ROUTED = "fl.crm.omni.order.routed.v1";

    /** 全渠道订单全部行履约完成。 */
    public static final String OMNI_ORDER_FULFILLED = "fl.crm.omni.order.fulfilled.v1";

    private CrmTopics() {
    }
}
