package com.fenglin.cloud.fin.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 商旅与差旅（FL-FIN-02）接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的
 * Travel* schema 一一对应。
 */
public final class FinTravelDtos {

    private FinTravelDtos() {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStandard(String id, String grade, String cityTier, String season,
                                 BigDecimal hotelLimit, BigDecimal mealAllowance,
                                 String transportClass, BigDecimal localTransportLimit,
                                 String effectiveFrom, String status, String createdAt,
                                 String updatedAt) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStandardList(List<TravelStandard> items, int total,
                                     List<String> grades, List<String> cityTiers,
                                     List<String> seasons) {
    }

    /**
     * 差旅请求体，字段与契约 schema 一一对应。
     */
    public record TravelStandardRequest(String grade, String cityTier, String season,
                                        BigDecimal hotelLimit, BigDecimal mealAllowance,
                                        String transportClass, BigDecimal localTransportLimit,
                                        String effectiveFrom, String status) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStandardLookup(TravelStandard standard, int days,
                                       BigDecimal hotelEstimate, BigDecimal mealEstimate,
                                       BigDecimal localTransportEstimate,
                                       BigDecimal estimatedAmount, String message) {
    }

    /**
     * 差旅请求体，字段与契约 schema 一一对应。
     */
    public record TravelRequest(String id, String requestNo, String applicantId,
                                String applicantName, String department, String costCenter,
                                String destinationCity, String cityTier, String startDate,
                                String endDate, int days, String purpose, String grade,
                                String status, BigDecimal estimatedAmount, String currency,
                                String rejectReason, String submittedAt, String approvedBy,
                                String approvedByName, String approvedAt, String cancelledAt,
                                BigDecimal bookedAmount, int bookingCount,
                                List<TravelBooking> bookings, String createdAt, String updatedAt) {
    }

    /**
     * 差旅分页记录，作为财务域内部传递的数据载体。
     */
    public record TravelRequestPage(List<TravelRequest> items, int total, int page, int size,
                                    Map<String, Integer> statusCounts) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelRequestCreate(String applicantId, String applicantName, String department,
                                      String costCenter, String destinationCity, String cityTier,
                                      String startDate, String endDate, String purpose, String grade,
                                      BigDecimal estimatedAmount, String currency) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelRequestUpdate(String department, String costCenter,
                                      String destinationCity, String cityTier, String startDate,
                                      String endDate, String purpose, String grade,
                                      BigDecimal estimatedAmount, String currency) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelBooking(String id, String bookingNo, String requestId, String requestNo,
                                String bookingType, String supplierCode, String supplierName,
                                boolean agreementPrice, BigDecimal unitPrice, BigDecimal quantity,
                                BigDecimal amount, String currency, String status,
                                String externalRef, String bookedAt, String changedAt,
                                String cancelledAt, String cancelReason, int changeCount,
                                String createdAt, String updatedAt) {
    }

    /**
     * 差旅分页记录，作为财务域内部传递的数据载体。
     */
    public record TravelBookingPage(List<TravelBooking> items, int total, int page, int size,
                                    Map<String, Integer> statusCounts) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelBookingCreate(String requestId, String bookingType, String supplierCode,
                                      String city, String grade, BigDecimal quantity) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelBookingChange(BigDecimal quantity, String reason) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelBookingCancel(String reason) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStatement(String id, String statementNo, String periodNo, String status,
                                  int bookingCount, BigDecimal totalAmount,
                                  BigDecimal reconciledAmount, String currency,
                                  String generatedAt, String confirmedAt, String confirmedBy,
                                  String confirmedByName, String remark,
                                  List<TravelStatementLine> lines, int pendingClaimCount,
                                  String createdAt, String updatedAt) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStatementLine(String id, int lineNo, String supplierCode,
                                      String supplierName, int bookingCount, BigDecimal amount,
                                      BigDecimal reconciledAmount, String status) {
    }

    /**
     * 差旅分页记录，作为财务域内部传递的数据载体。
     */
    public record TravelStatementPage(List<TravelStatement> items, int total) {
    }

    /**
     * 差旅记录，作为财务域内部传递的数据载体。
     */
    public record TravelStatementGenerate(String periodNo, String remark) {
    }

    /**
     * 差旅报销记录，作为财务域内部传递的数据载体。
     */
    public record TravelExpensePending(String id, String statementId, String bookingId,
                                       String requestId, String applicantId, String applicantName,
                                       String department, String costCenter, String category,
                                       BigDecimal amount, String currency, String status,
                                       String expenseRef, String createdAt) {
    }

    /**
     * 差旅报销分页记录，作为财务域内部传递的数据载体。
     */
    public record TravelExpensePendingPage(List<TravelExpensePending> items, int total,
                                           BigDecimal totalAmount) {
    }
}
