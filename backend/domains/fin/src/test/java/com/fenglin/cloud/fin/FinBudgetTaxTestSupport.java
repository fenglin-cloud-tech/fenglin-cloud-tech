package com.fenglin.cloud.fin;

/**
 * 全面预算与税务测试用 JSON 构造器：字段与 fin.yaml 契约保持一致。
 */
final class FinBudgetTaxTestSupport {

    private FinBudgetTaxTestSupport() {
    }

    static String budgetBody(String budgetNo, String name, int fiscalYear, String periodType,
                             String periodNo, String items) {
        return """
                {"budgetNo":%s,"name":"%s","fiscalYear":%d,"periodType":"%s","periodNo":"%s",
                 "currency":"CNY","description":"集成测试预算","items":[%s]}
                """.formatted(budgetNo == null ? "null" : '"' + budgetNo + '"', name, fiscalYear,
                periodType, periodNo, items);
    }

    static String item(String accountCode, String legalEntity, String department,
                       String costCenter, String project, String periodNo, double amount) {
        return """
                {"accountCode":"%s","legalEntity":%s,"department":%s,"costCenter":%s,
                 "project":%s,"periodNo":"%s","amount":%s}
                """.formatted(accountCode, nullable(legalEntity), nullable(department),
                nullable(costCenter), nullable(project), periodNo, amount);
    }

    static String executionBody(String itemId, String executionType, double amount,
                                String businessType, String businessId) {
        return """
                {"itemId":"%s","executionType":"%s","amount":%s,"businessType":%s,
                 "businessId":%s,"businessNo":%s,"description":"集成测试执行数"}
                """.formatted(itemId, executionType, amount, nullable(businessType),
                nullable(businessId), nullable(businessId));
    }

    static String checkBody(String accountCode, String legalEntity, String department,
                            String costCenter, String project, String periodNo, double amount) {
        return """
                {"accountCode":"%s","legalEntity":%s,"department":%s,"costCenter":%s,
                 "project":%s,"periodNo":"%s","amount":%s}
                """.formatted(accountCode, nullable(legalEntity), nullable(department),
                nullable(costCenter), nullable(project), periodNo, amount);
    }

    static String taxInvoiceBody(String direction, String invoiceNo, String invoiceDate,
                                 String partnerName, String taxCode, double amountNet) {
        return """
                {"direction":"%s","invoiceNo":"%s","invoiceCode":"031002699999",
                 "invoiceType":"SPECIAL","invoiceDate":"%s","partnerName":"%s",
                 "partnerTaxNo":"91310000TESTTAX01","taxCode":"%s","currency":"CNY",
                 "amountNet":%s,"source":"MANUAL"}
                """.formatted(direction, invoiceNo, invoiceDate, partnerName, taxCode, amountNet);
    }

    static String summaryBody(String periodNo, double citBase) {
        return """
                {"periodNo":"%s","citBase":%s,"remark":"集成测试申报汇总"}
                """.formatted(periodNo, citBase);
    }

    static String paymentBody(String summaryId, String taxType, double amount, String date) {
        return """
                {"summaryId":"%s","taxType":"%s","amount":%s,"paymentDate":"%s",
                 "method":"BANK","referenceNo":"TRF-TAX-TEST-001","remark":"集成测试缴款"}
                """.formatted(summaryId, taxType, amount, date);
    }

    private static String nullable(String value) {
        return value == null ? "null" : '"' + value + '"';
    }
}
