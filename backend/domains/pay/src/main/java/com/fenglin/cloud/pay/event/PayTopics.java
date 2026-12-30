package com.fenglin.cloud.pay.event;

/**
 * 薪酬与个税领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 */
public final class PayTopics {

    /** 工资表审批通过，财务会计据此生成工资凭证。 */
    public static final String PAYROLL_APPROVED = "fl.pay.payroll.approved.v1";

    /** 工资条发放。 */
    public static final String PAYSLIP_ISSUED = "fl.pay.payslip.issued.v1";

    private PayTopics() {
    }
}
