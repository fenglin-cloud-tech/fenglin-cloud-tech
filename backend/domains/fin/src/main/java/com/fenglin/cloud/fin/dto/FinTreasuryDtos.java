package com.fenglin.cloud.fin.dto;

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

    /**
     * 银行账号记录，作为财务域内部传递的数据载体。
     */
    public record BankAccount(String id, String accountNo, String accountName, String bankName,
                              String bankCode, String accountType, String currency,
                              String entityCode, BigDecimal openingBalance,
                              BigDecimal currentBalance, String status, String createdAt,
                              String updatedAt) {
    }

    /**
     * 银行账号分页记录，作为财务域内部传递的数据载体。
     */
    public record BankAccountPage(List<BankAccount> items, int total,
                                  BigDecimal totalBalance,
                                  Map<String, Integer> typeCounts) {
    }

    /**
     * 银行账号记录，作为财务域内部传递的数据载体。
     */
    public record BankAccountCreate(String accountNo, String accountName, String bankName,
                                    String bankCode, String accountType, String currency,
                                    String entityCode, BigDecimal openingBalance) {
    }

    /**
     * 银行账号记录，作为财务域内部传递的数据载体。
     */
    public record BankAccountUpdate(String accountName, String bankName, String bankCode,
                                    String accountType, String entityCode,
                                    BigDecimal currentBalance, String status) {
    }

    /**
     * 项目记录，作为财务域内部传递的数据载体。
     */
    public record FundPlanItem(String id, int lineNo, String direction, String category,
                               String expectedDate, BigDecimal amount, String accountId,
                               String description) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record FundPlan(String id, String planNo, String name, String periodType,
                           String periodNo, String entityCode, String currency, String status,
                           BigDecimal inflowTotal, BigDecimal outflowTotal, BigDecimal netAmount,
                           String description, String createdBy, String createdByName,
                           String submittedAt, String approvedBy, String approvedByName,
                           String approvedAt, List<FundPlanItem> items, String createdAt,
                           String updatedAt) {
    }

    /**
     * 分页记录，作为财务域内部传递的数据载体。
     */
    public record FundPlanPage(List<FundPlan> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record FundPlanItemRequest(String direction, String category, String expectedDate,
                                      BigDecimal amount, String accountId, String description) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record FundPlanCreate(String name, String periodType, String periodNo, String entityCode,
                                 String currency, String description,
                                 List<FundPlanItemRequest> items) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record FundPlanUpdate(String name, String description,
                                 List<FundPlanItemRequest> items) {
    }

    /**
     * 支付记录，作为财务域内部传递的数据载体。
     */
    public record PaymentInstruction(String id, String instructionNo, String planId,
                                     String direction, String accountId, String accountNo,
                                     String counterpartName, BigDecimal amount, String currency,
                                     String method, String status, String bankRef,
                                     String bankMessage, String failReason, String executedAt,
                                     String executedBy, String executedByName, String createdBy,
                                     String createdByName, String createdAt, String updatedAt) {
    }

    /**
     * 支付分页记录，作为财务域内部传递的数据载体。
     */
    public record PaymentInstructionPage(List<PaymentInstruction> items, int total, int page,
                                         int size, Map<String, Integer> statusCounts,
                                         BigDecimal executedTotal) {
    }

    /**
     * 支付记录，作为财务域内部传递的数据载体。
     */
    public record PaymentInstructionCreate(String planId, String direction, String accountId,
                                           String counterpartName, BigDecimal amount,
                                           String currency, String method) {
    }

    /**
     * 支付请求体，字段与契约 schema 一一对应。
     */
    public record PaymentExecuteRequest(String method) {
    }

    /**
     * 账号记录，作为财务域内部传递的数据载体。
     */
    public record AccountPosition(String accountId, String accountNo, String accountName,
                                  String bankName, String currency, BigDecimal balance,
                                  String status) {
    }

    /**
     * 资金记录，作为财务域内部传递的数据载体。
     */
    public record TreasuryPosition(String asOfDate, String entityCode, String currency,
                                   BigDecimal totalBalance, BigDecimal availableBalance,
                                   BigDecimal plannedInflow, BigDecimal plannedOutflow,
                                   BigDecimal projectedBalance, List<AccountPosition> accounts,
                                   int accountCount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashPoolMember(String id, String accountId, String accountNo,
                                 String accountName, BigDecimal balance) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashPool(String id, String poolNo, String name, String mainAccountId,
                           String mainAccountNo, BigDecimal thresholdAmount, String status,
                           BigDecimal mainBalance, BigDecimal memberBalance,
                           List<CashPoolMember> members, String createdAt, String updatedAt) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashPoolCreate(String name, String mainAccountId, BigDecimal thresholdAmount,
                                 List<String> memberAccountIds) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashSweep(String id, String poolId, String fromAccountId, String toAccountId,
                            BigDecimal amount, String currency, String status, String sweptAt) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashSweepResult(String poolId, int sweptCount, BigDecimal sweptAmount,
                                  List<CashSweep> sweeps, BigDecimal mainBalance) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record Bill(String id, String billNo, String billType, String direction, String drawer,
                       BigDecimal amount, String currency, String issueDate, String dueDate,
                       String status, String accountId, String remark, String createdAt,
                       String updatedAt) {
    }

    /**
     * 分页记录，作为财务域内部传递的数据载体。
     */
    public record BillPage(List<Bill> items, int total, Map<String, Integer> statusCounts,
                           BigDecimal receivedTotal, BigDecimal issuedTotal) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record BillCreate(String billNo, String billType, String direction, String drawer,
                             BigDecimal amount, String currency, String issueDate, String dueDate,
                             String accountId, String remark) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record BillStatusChange(String status, String remark) {
    }
}
