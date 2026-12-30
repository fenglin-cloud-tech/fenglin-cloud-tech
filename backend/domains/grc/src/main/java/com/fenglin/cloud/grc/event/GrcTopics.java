package com.fenglin.cloud.grc.event;

/**
 * 合同领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 */
public final class GrcTopics {

    /** 合同起草完成。 */
    public static final String CONTRACT_CREATED = "fl.grc.contract.created.v1";

    /** 合同审批通过。 */
    public static final String CONTRACT_APPROVED = "fl.grc.contract.approved.v1";

    /** 合同签署完成。 */
    public static final String CONTRACT_SIGNED = "fl.grc.contract.signed.v1";

    /** 合同即将到期，需要评估续签。 */
    public static final String RENEWAL_DUE = "fl.grc.contract.renewal.due.v1";

    /** 合同终止。 */
    public static final String CONTRACT_TERMINATED = "fl.grc.contract.terminated.v1";

    /** 合同生效（C6）：FIN 生成应收计划、PM 回写项目合同字段。 */
    public static final String CONTRACT_EFFECTIVE = "fl.grc.contract.effective.v1";

    /** 法务案件结案（GRC-02）：下游可冲销预计负债、释放风险敞口或触发回款核销。 */
    public static final String LEGAL_CASE_CLOSED = "fl.grc.legal.case.closed.v1";

    /** 审计问题提出（GRC-03）：下游可创建整改待办、通知责任部门并纳入考核。 */
    public static final String AUDIT_FINDING_RAISED = "fl.grc.audit.finding.raised.v1";

    private GrcTopics() {
    }
}
