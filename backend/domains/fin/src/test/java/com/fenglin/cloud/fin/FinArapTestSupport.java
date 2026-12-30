package com.fenglin.cloud.fin;

/**
 * 应收应付测试用 JSON 构造器：字段与 fin.yaml 契约保持一致。
 */
final class FinArapTestSupport {

    private FinArapTestSupport() {
    }

    static String partnerBody(String type, String code, String name, String creditLimit,
                              int creditDays) {
        return """
                {"type":"%s","code":"%s","name":"%s","taxNo":"91310000TEST%05d",
                 "creditLimit":%s,"creditDays":%d,"contactName":"测试联系人",
                 "contactPhone":"13800000000","contactEmail":"test@example.com",
                 "status":"ACTIVE","remark":"集成测试创建"}
                """.formatted(type, code, name, Math.abs(code.hashCode() % 100000), creditLimit,
                creditDays);
    }

    static String arInvoiceBody(String customerId, String invoiceDate, String dueDate,
                                double net, double rate) {
        return """
                {"invoiceDate":"%s","dueDate":"%s","customerId":"%s","source":"MANUAL",
                 "currency":"CNY","amountNet":%s,"taxRate":%s,"description":"集成测试销售发票"}
                """.formatted(invoiceDate, dueDate, customerId, net, rate);
    }

    static String arContractInvoiceBody(String customerId, String invoiceDate, String dueDate,
                                        double net, double rate, String contractNo) {
        return """
                {"invoiceDate":"%s","dueDate":"%s","customerId":"%s","source":"CONTRACT",
                 "sourceRef":"%s","contractNo":"%s","currency":"CNY","amountNet":%s,
                 "taxRate":%s,"description":"合同来源销售发票"}
                """.formatted(invoiceDate, dueDate, customerId, contractNo, contractNo, net, rate);
    }

    static String receiptBody(String customerId, String receiptDate, double amount) {
        return """
                {"receiptDate":"%s","customerId":"%s","amount":%s,"method":"BANK",
                 "referenceNo":"PAY-TEST-001","currency":"CNY","remark":"集成测试收款"}
                """.formatted(receiptDate, customerId, amount);
    }

    static String allocationBody(String invoiceId, double amount) {
        return """
                {"allocations":[{"invoiceId":"%s","amount":%s}],"comment":"集成测试核销"}
                """.formatted(invoiceId, amount);
    }

    static String apInvoiceBody(String supplierId, String invoiceDate, String dueDate,
                                double net, double rate, String source, String sourceRef,
                                String expenseAccountCode) {
        return """
                {"invoiceDate":"%s","dueDate":"%s","supplierId":"%s","source":"%s",
                 "sourceRef":%s,"currency":"CNY","amountNet":%s,"taxRate":%s,
                 "expenseAccountCode":"%s","description":"集成测试采购发票"}
                """.formatted(invoiceDate, dueDate, supplierId, source,
                sourceRef == null ? "null" : '"' + sourceRef + '"', net, rate,
                expenseAccountCode);
    }

    static String paymentBody(String supplierId, String paymentDate, double amount,
                              String paymentType) {
        return """
                {"paymentDate":"%s","supplierId":"%s","amount":%s,"paymentType":"%s",
                 "method":"BANK","referenceNo":"TRF-TEST-001","currency":"CNY",
                 "remark":"集成测试付款"}
                """.formatted(paymentDate, supplierId, amount, paymentType);
    }
}
