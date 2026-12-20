package com.fenglin.cloud.eam;

/**
 * 固定资产领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等。
 */
final class EamTopics {

    /** 月度折旧计提完成，由财务会计消费生成折旧凭证。 */
    static final String DEPRECIATION_RUN = "fl.eam.depreciation.run.v1";

    /** 会议室预约成功（EAM-02 设施与空间），供协同办公与门禁联动。 */
    static final String FACILITY_BOOKED = "fl.eam.facility.booked.v1";

    /** 访客登记放行（EAM-02 设施与空间），供门禁与安全审计消费。 */
    static final String VISITOR_CHECKED_IN = "fl.eam.visitor.checked_in.v1";

    private EamTopics() {
    }
}
