package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 资金与银企（FL-FIN-06）接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的
 * Treasury* schema 一一对应。
 */
public final class FinTreasuryDtos {

    private FinTreasuryDtos() {
    }

    public record BankAccount(String id, String accountNo, String accountName, String bankName,
                              String bankCode, String accountType, String currency,
                              String entityCode, BigDecimal openingBalance,
                              BigDecimal currentBalance, String status, String createdAt,
                              String updatedAt) {
    }

    public record BankAccountPage(List<BankAccount> items, int total,
                                  BigDecimal totalBalance,
                                  Map<String, Integer> typeCounts) {
    }

    public record BankAccountCreate(String accountNo, String accountName, String bankName,
                                    String bankCode, String accountType, String currency,
                                    String entityCode, BigDecimal openingBalance) {
    }

    public record BankAccountUpdate(String accountName, String bankName, String bankCode,
                                    String accountType, String entityCode,
                                    BigDecimal currentBalance, String status) {
    }

    public record FundPlanItem(String id, int lineNo, String direction, String category,
                               String expectedDate, BigDecimal amount, String accountId,
                               String description) {
    }

    public record FundPlan(String id, String planNo, String name, String periodType,
                           String periodNo, String entityCode, String currency, String status,
                           BigDecimal inflowTotal, BigDecimal outflowTotal, BigDecimal netAmount,
                           String description, String createdBy, String createdByName,
                           String submittedAt, String approvedBy, String approvedByName,
                           String approvedAt, List<FundPlanItem> items, String createdAt,
                           String updatedAt) {
    }

    public record FundPlanPage(List<FundPlan> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    public record FundPlanItemRequest(String direction, String category, String expectedDate,
                                      BigDecimal amount, String accountId, String description) {
    }

    public record FundPlanCreate(String name, String periodType, String periodNo, String entityCode,
                                 String currency, String description,
                                 List<FundPlanItemRequest> items) {
    }

    public record FundPlanUpdate(String name, String description,
                                 List<FundPlanItemRequest> items) {
    }

    public record PaymentInstruction(String id, String instructionNo, String planId,
                                     String direction, String accountId, String accountNo,
                                     String counterpartName, BigDecimal amount, String currency,
                                     String method, String status, String bankRef,
                                     String bankMessage, String failReason, String executedAt,
                                     String executedBy, String executedByName, String createdBy,
                                     String createdByName, String createdAt, String updatedAt) {
    }

    public record PaymentInstructionPage(List<PaymentInstruction> items, int total, int page,
                                         int size, Map<String, Integer> statusCounts,
                                         BigDecimal executedTotal) {
    }

    public record PaymentInstructionCreate(String planId, String direction, String accountId,
                                           String counterpartName, BigDecimal amount,
                                           String currency, String method) {
    }

    public record PaymentExecuteRequest(String method) {
    }

    public record AccountPosition(String accountId, String accountNo, String accountName,
                                  String bankName, String currency, BigDecimal balance,
                                  String status) {
    }

    public record TreasuryPosition(String asOfDate, String entityCode, String currency,
                                   BigDecimal totalBalance, BigDecimal availableBalance,
                                   BigDecimal plannedInflow, BigDecimal plannedOutflow,
                                   BigDecimal projectedBalance, List<AccountPosition> accounts,
                                   int accountCount) {
    }

    public record CashPoolMember(String id, String accountId, String accountNo,
                                 String accountName, BigDecimal balance) {
    }

    public record CashPool(String id, String poolNo, String name, String mainAccountId,
                           String mainAccountNo, BigDecimal thresholdAmount, String status,
                           BigDecimal mainBalance, BigDecimal memberBalance,
                           List<CashPoolMember> members, String createdAt, String updatedAt) {
    }

    public record CashPoolCreate(String name, String mainAccountId, BigDecimal thresholdAmount,
                                 List<String> memberAccountIds) {
    }

    public record CashSweep(String id, String poolId, String fromAccountId, String toAccountId,
                            BigDecimal amount, String currency, String status, String sweptAt) {
    }

    public record CashSweepResult(String poolId, int sweptCount, BigDecimal sweptAmount,
                                  List<CashSweep> sweeps, BigDecimal mainBalance) {
    }

    public record Bill(String id, String billNo, String billType, String direction, String drawer,
                       BigDecimal amount, String currency, String issueDate, String dueDate,
                       String status, String accountId, String remark, String createdAt,
                       String updatedAt) {
    }

    public record BillPage(List<Bill> items, int total, Map<String, Integer> statusCounts,
                           BigDecimal receivedTotal, BigDecimal issuedTotal) {
    }

    public record BillCreate(String billNo, String billType, String direction, String drawer,
                             BigDecimal amount, String currency, String issueDate, String dueDate,
                             String accountId, String remark) {
    }

    public record BillStatusChange(String status, String remark) {
    }
}
