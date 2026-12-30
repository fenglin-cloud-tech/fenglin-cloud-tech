package com.fenglin.cloud.scm.event;

/**
 * 供应链领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class ScmTopics {

    /** 供应商准入审核通过。 */
    public static final String SUPPLIER_APPROVED = "fl.scm.supplier.approved.v1";

    /** 采购订单审批通过。 */
    public static final String PURCHASE_ORDER_APPROVED = "fl.scm.purchase.order.approved.v1";

    /** 收货/退货确认完成（已写入库存）。 */
    public static final String GOODS_RECEIPT = "fl.scm.goods.receipt.v1";

    /** 库存低于安全库存预警（同一物料同一仓库同一预警周期只投递一次）。 */
    public static final String STOCK_LOW = "fl.scm.stock.low.v1";

    /** 运单签收完成（SCM-04 物流与运输，签收幂等，重复签收不重复投递）。 */
    public static final String SHIPMENT_DELIVERED = "fl.scm.shipment.delivered.v1";

    /** 补货建议生成（SCM-05 需求计划与补货，同一账期同一物料同一仓库只投递一次）。 */
    public static final String REPLENISHMENT_SUGGESTED = "fl.scm.replenishment.suggested.v1";

    /** 库存预留成功（C3 销售订单分配）。 */
    public static final String STOCK_RESERVED = "fl.scm.stock.reserved.v1";

    /** 按预留出库完成（C3 销售发货）。 */
    public static final String STOCK_ISSUED = "fl.scm.stock.issued.v1";

    /** 预留释放（订单取消/超时）。 */
    public static final String STOCK_RELEASED = "fl.scm.stock.released.v1";

    /** 销售退货入库完成。 */
    public static final String STOCK_RETURNED = "fl.scm.stock.returned.v1";

    /** 物料主数据变更（供下游按 SKU 对齐）。 */
    public static final String MATERIAL_CHANGED = "fl.scm.material.changed.v1";

    /** 供应商主数据变更（供 FIN 客商对齐）。 */
    public static final String SUPPLIER_CHANGED = "fl.scm.supplier.changed.v1";

    // ---------------------------------------------------------------- 物流运输闭环 MVP

    /** 运输订单确认（SCM-V01a）：计划已建，订单进入调度池。 */
    public static final String TMS_ORDER_CONFIRMED = "fl.scm.tms.order.confirmed.v1";

    /** 运输订单取消（SCM-V01a）。 */
    public static final String TMS_ORDER_CANCELLED = "fl.scm.tms.order.cancelled.v1";

    /** 调度派车确认（SCM-V01b）：运单已生成且车辆司机已回写。 */
    public static final String TMS_DISPATCH_CONFIRMED = "fl.scm.tms.dispatch.confirmed.v1";

    /** 调度改派（SCM-V01b）。 */
    public static final String TMS_DISPATCH_REASSIGNED = "fl.scm.tms.dispatch.reassigned.v1";

    /** 调度单取消（SCM-V01b）。 */
    public static final String TMS_DISPATCH_CANCELLED = "fl.scm.tms.dispatch.cancelled.v1";

    /** 出车（SCM-V01b）。 */
    public static final String TMS_TRIP_STARTED = "fl.scm.tms.trip.started.v1";

    /** 完结算（SCM-V01b）：趟次事实供 HCM 计薪与 SCM-V03 计费。 */
    public static final String TMS_TRIP_COMPLETED = "fl.scm.tms.trip.completed.v1";

    /** 轨迹聚合更新（SCM-V02，每批次按运单聚合）。 */
    public static final String TMS_TRACK_UPDATED = "fl.scm.tms.track.updated.v1";

    /** 围栏进入/离开/闯入（SCM-V02）。 */
    public static final String TMS_GEOFENCE_ALERT = "fl.scm.tms.geofence.alert.v1";

    /** 温度越界确认（SCM-V02）。 */
    public static final String TMS_TEMPERATURE_EXCURSION = "fl.scm.tms.temperature.excursion.v1";

    /** 告警关闭（SCM-V02）。 */
    public static final String TMS_ALERT_CLOSED = "fl.scm.tms.alert.closed.v1";

    /** 计费单生成或重算（SCM-V03）。 */
    public static final String FREIGHT_CALCULATED = "fl.scm.freight.calculated.v1";

    /** 计费规则发布/停用/替代（SCM-V03）。 */
    public static final String FREIGHT_RULE_CHANGED = "fl.scm.freight.rule.changed.v1";

    /** 计费单确认（SCM-V03）。 */
    public static final String FREIGHT_CALC_CONFIRMED = "fl.scm.freight.calc.confirmed.v1";

    /** 对账确认（SCM-V03）。 */
    public static final String FREIGHT_RECONCILED = "fl.scm.freight.reconciled.v1";

    private ScmTopics() {
    }
}
