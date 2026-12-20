package com.fenglin.cloud.scm;

/**
 * 供应链领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
final class ScmTopics {

    /** 供应商准入审核通过。 */
    static final String SUPPLIER_APPROVED = "fl.scm.supplier.approved.v1";

    /** 采购订单审批通过。 */
    static final String PURCHASE_ORDER_APPROVED = "fl.scm.purchase.order.approved.v1";

    /** 收货/退货确认完成（已写入库存）。 */
    static final String GOODS_RECEIPT = "fl.scm.goods.receipt.v1";

    /** 库存低于安全库存预警（同一物料同一仓库同一预警周期只投递一次）。 */
    static final String STOCK_LOW = "fl.scm.stock.low.v1";

    /** 运单签收完成（SCM-04 物流与运输，签收幂等，重复签收不重复投递）。 */
    static final String SHIPMENT_DELIVERED = "fl.scm.shipment.delivered.v1";

    /** 补货建议生成（SCM-05 需求计划与补货，同一账期同一物料同一仓库只投递一次）。 */
    static final String REPLENISHMENT_SUGGESTED = "fl.scm.replenishment.suggested.v1";

    /** 库存预留成功（C3 销售订单分配）。 */
    static final String STOCK_RESERVED = "fl.scm.stock.reserved.v1";

    /** 按预留出库完成（C3 销售发货）。 */
    static final String STOCK_ISSUED = "fl.scm.stock.issued.v1";

    /** 预留释放（订单取消/超时）。 */
    static final String STOCK_RELEASED = "fl.scm.stock.released.v1";

    /** 销售退货入库完成。 */
    static final String STOCK_RETURNED = "fl.scm.stock.returned.v1";

    /** 物料主数据变更（供下游按 SKU 对齐）。 */
    static final String MATERIAL_CHANGED = "fl.scm.material.changed.v1";

    /** 供应商主数据变更（供 FIN 客商对齐）。 */
    static final String SUPPLIER_CHANGED = "fl.scm.supplier.changed.v1";

    private ScmTopics() {
    }
}
