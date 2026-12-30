package com.fenglin.cloud.fin.event;

/**
 * 财务会计领域事件 topic。
 *
 * <p>消费费用域实际发布的审批通过事件 {@code fl.expense.report.approved}（见
 * fl-biz-expense 的 ExpenseEventConsumer）、固定资产域的折旧计提事件
 * {@code fl.eam.depreciation.run.v1} 与薪酬域的工资表审批通过事件
 * {@code fl.pay.payroll.approved.v1}，不另造 topic；
 * 本域对外发布凭证记账与期间关账事件。</p>
 */
public final class FinTopics {

    public static final String EXPENSE_REPORT_APPROVED = "fl.expense.report.approved";
    public static final String EAM_DEPRECIATION_RUN = "fl.eam.depreciation.run.v1";
    public static final String PAYROLL_APPROVED = "fl.pay.payroll.approved.v1";
    public static final String VOUCHER_POSTED = "fl.fin.voucher.posted.v1";
    public static final String PERIOD_CLOSED = "fl.fin.period.closed.v1";
    public static final String AR_INVOICE_ISSUED = "fl.fin.ar.invoice.issued.v1";
    public static final String AR_RECEIPT_REGISTERED = "fl.fin.ar.receipt.registered.v1";
    public static final String AR_INVOICE_VOIDED = "fl.fin.ar.invoice.voided.v1";
    static final String GRC_CONTRACT_EFFECTIVE = "fl.grc.contract.effective.v1";
    static final String PM_COST_POSTED = "fl.pm.cost.posted.v1";
    static final String PM_REVENUE_RECOGNIZED = "fl.pm.revenue.recognized.v1";
    static final String PM_SETTLEMENT_CONFIRMED = "fl.pm.settlement.confirmed.v1";
    public static final String MOM_COST_SETTLED = "fl.mom.cost.settled.v1";
    static final String SCM_GOODS_RECEIPT = "fl.scm.goods.receipt.v1";
    static final String CRM_ACCOUNT_CHANGED = "fl.crm.account.changed.v1";
    static final String SCM_SUPPLIER_CHANGED = "fl.scm.supplier.changed.v1";
    public static final String AP_INVOICE_REGISTERED = "fl.fin.ap.invoice.registered.v1";
    public static final String AP_PAYMENT_COMPLETED = "fl.fin.ap.payment.completed.v1";
    public static final String BUDGET_APPROVED = "fl.fin.budget.approved.v1";
    public static final String BUDGET_ALERT = "fl.fin.budget.alert.v1";
    public static final String TAX_FILED = "fl.fin.tax.filed.v1";
    public static final String TRAVEL_APPROVED = "fl.fin.travel.approved.v1";
    public static final String TREASURY_PAYMENT_EXECUTED = "fl.fin.treasury.payment.executed.v1";
    public static final String CONSOLIDATION_COMPLETED = "fl.fin.consolidation.completed.v1";

    private FinTopics() {
    }
}
