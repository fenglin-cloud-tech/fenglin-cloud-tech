package com.fenglin.cloud.fin;

/**
 * 商旅、资金与合并测试用 JSON 构造器：字段与 fin.yaml 契约保持一致。
 */
final class FinTravelTreasuryTestSupport {

    private FinTravelTreasuryTestSupport() {
    }

    static String travelRequestBody(String city, String cityTier, String start, String end,
                                    String grade) {
        return """
                {"applicantId":"u_caiwu","applicantName":"陈会计","department":"dept_demo_fin",
                 "costCenter":"CC-FIN-001","destinationCity":"%s","cityTier":"%s",
                 "startDate":"%s","endDate":"%s","purpose":"集成测试出差","grade":"%s"}
                """.formatted(city, cityTier, start, end, grade);
    }

    static String bookingBody(String requestId, String bookingType, String supplierCode,
                              String city, String grade, double quantity) {
        return """
                {"requestId":"%s","bookingType":"%s","supplierCode":%s,"city":"%s",
                 "grade":"%s","quantity":%s}
                """.formatted(requestId, bookingType, nullable(supplierCode), city, grade, quantity);
    }

    static String bookingChangeBody(double quantity) {
        return """
                {"quantity":%s,"reason":"集成测试改签"}
                """.formatted(quantity);
    }

    static String planBody(String periodType, String periodNo, String items) {
        return """
                {"name":"集成测试资金计划","periodType":"%s","periodNo":"%s","entityCode":"le_demo",
                 "currency":"CNY","description":"集成测试资金计划","items":[%s]}
                """.formatted(periodType, periodNo, items);
    }

    static String planItem(String direction, String category, String expectedDate, double amount) {
        return """
                {"direction":"%s","category":"%s","expectedDate":"%s","amount":%s,
                 "accountId":"ba_demo_001","description":"集成测试明细"}
                """.formatted(direction, category, expectedDate, amount);
    }

    static String paymentBody(String accountId, String planId, String counterpartName,
                              double amount) {
        return """
                {"planId":%s,"direction":"PAYMENT","accountId":"%s","counterpartName":"%s",
                 "amount":%s,"currency":"CNY","method":"BANK_DIRECT"}
                """.formatted(nullable(planId), accountId, counterpartName, amount);
    }

    static String internalTransactionBody(String periodNo, String fromEntityId, String toEntityId,
                                          String transactionType, double amount,
                                          double counterpartyAmount) {
        return """
                {"periodNo":"%s","fromEntityId":"%s","toEntityId":"%s","transactionType":"%s",
                 "amount":%s,"counterpartyAmount":%s,"currency":"CNY",
                 "description":"集成测试内部交易"}
                """.formatted(periodNo, fromEntityId, toEntityId, transactionType, amount,
                counterpartyAmount);
    }

    static String consolidationRunBody(String periodNo) {
        return """
                {"periodNo":"%s","calibers":["STATUTORY","MANAGEMENT"],"remark":"集成测试合并批次"}
                """.formatted(periodNo);
    }

    static String entityBody(String code, String name, String parentCode, double ownershipPct,
                             double investmentAmount) {
        return """
                {"code":"%s","name":"%s","parentCode":%s,"ownershipPct":%s,
                 "consolidationMethod":"FULL","investmentAmount":%s,"currency":"CNY"}
                """.formatted(code, name, nullable(parentCode), ownershipPct, investmentAmount);
    }

    private static String nullable(String value) {
        return value == null ? "null" : '"' + value + '"';
    }
}
