package com.fenglin.cloud.mom.event;

/**
 * 制造域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
public final class MomTopics {

    /** BOM 版本发布（工艺与 BOM 单元）：下游可用于成本滚算、采购需求与 MOM-02 执行。 */
    public static final String BOM_RELEASED = "fl.mom.bom.released.v1";

    /** 生产工单下达（生产计划与排程单元）：供 MOM-02 车间执行与领料投料。 */
    public static final String WORK_ORDER_RELEASED = "fl.mom.workorder.released.v1";

    /** 工序报工（车间执行单元）：供成本、库存与生产看板消费。 */
    public static final String PRODUCTION_REPORTED = "fl.mom.production.reported.v1";

    /** 不良处理 NCR（质量管理单元）：供质量追溯、供应商绩效与返工任务消费。 */
    public static final String QUALITY_NCR = "fl.mom.quality.ncr.v1";

    /** 设备停机（设备与 TPM 单元）：供 OEE、维修与排产调整消费。 */
    public static final String EQUIPMENT_DOWNTIME = "fl.mom.equipment.downtime.v1";

    /** 成本归集（MOM-V01 制造成本单元）：供 FIN 归集生产成本与成本分析消费。 */
    public static final String COST_COLLECTED = "fl.mom.cost.collected.v1";

    /** 成本结算（MOM-V01 制造成本单元）：供 FIN 生成完工结转凭证。 */
    public static final String COST_SETTLED = "fl.mom.cost.settled.v1";

    /** 成本差异（MOM-V01 制造成本单元）：供 FIN/BI 做差异分析与责任追溯。 */
    public static final String COST_VARIANCE_RAISED = "fl.mom.cost.variance.raised.v1";

    private MomTopics() {
    }
}
