package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 财务会计接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的 schema 一一对应。
 */
public final class FinDtos {

    private FinDtos() {
    }

    public record Option(String code, String label) {
    }

    // ---------------------------------------------------------------- 科目

    public record Account(String id, String code, String name, String parentId, String parentName,
                          int level, String accountType, String accountTypeLabel,
                          String balanceDirection, List<String> auxiliaryDimensions,
                          boolean leaf, String status, int sortOrder, String createdAt) {
    }

    public record AccountNode(String id, String code, String name, String parentId, int level,
                              String accountType, String accountTypeLabel,
                              String balanceDirection, List<String> auxiliaryDimensions,
                              boolean leaf, String status, int sortOrder,
                              List<AccountNode> children) {
    }

    public record AccountTree(String tenantId, List<AccountNode> items, int accountCount,
                              int leafCount, int maxLevel) {
    }

    public record CreateAccountRequest(String code, String name, String parentId,
                                       String accountType, String balanceDirection,
                                       List<String> auxiliaryDimensions, Integer sortOrder) {
    }

    public record UpdateAccountRequest(String id, String name, String status,
                                       List<String> auxiliaryDimensions, Integer sortOrder) {
    }

    // ---------------------------------------------------------------- 币种与汇率

    public record Currency(String code, String name, String symbol, int decimalPlaces,
                           boolean baseCurrency, String status) {
    }

    public record ExchangeRate(String id, String fromCurrency, String toCurrency, String rateDate,
                               BigDecimal rate) {
    }

    public record ExchangeRateRequest(String fromCurrency, String toCurrency, String rateDate,
                                      BigDecimal rate) {
    }

    // ---------------------------------------------------------------- 期间

    public record Period(String id, int year, int month, String periodNo, String startDate,
                         String endDate, String status, String closedAt, String closedBy,
                         int voucherCount, int pendingCount, int draftCount,
                         BigDecimal debitTotal, BigDecimal creditTotal, boolean balanced) {

        /** 单期间返回（关账结果、期间详情、元数据）不带统计口径，统计仅用于期间列表。 */
        public Period(String id, int year, int month, String periodNo, String startDate,
                      String endDate, String status, String closedAt, String closedBy) {
            this(id, year, month, periodNo, startDate, endDate, status, closedAt, closedBy,
                    0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, true);
        }
    }

    public record PeriodCloseResult(Period period, Voucher closingVoucher,
                                    boolean closingGenerated, BigDecimal periodProfit,
                                    BigDecimal totalDebit, BigDecimal totalCredit) {
    }

    // ---------------------------------------------------------------- 核算维度与期初

    public record Dimension(String id, String type, String code, String name, String status) {
    }

    public record OpeningBalance(String accountId, String accountCode, String accountName,
                                 String accountType, String balanceDirection,
                                 BigDecimal debitAmount, BigDecimal creditAmount) {
    }

    public record OpeningBalancePage(int fiscalYear, List<OpeningBalance> items,
                                     BigDecimal totalDebit, BigDecimal totalCredit,
                                     boolean balanced) {
    }

    public record OpeningBalanceRequest(String accountId, String accountCode,
                                        BigDecimal debitAmount, BigDecimal creditAmount) {
    }

    public record OpeningBalanceUpsertRequest(Integer fiscalYear,
                                              List<OpeningBalanceRequest> items) {
    }

    // ---------------------------------------------------------------- 凭证

    public record Attachment(String fileName, String contentType, Long sizeBytes,
                             String storageKey) {
    }

    public record VoucherLine(String id, int lineNo, String accountId, String accountCode,
                              String accountName, String summary, BigDecimal debitAmount,
                              BigDecimal creditAmount, String legalEntity, String department,
                              String costCenter, String project) {
    }

    public record Voucher(String id, String voucherNo, String voucherDate, String periodId,
                          String periodNo, String status, String source, String sourceRef,
                          String summary, String memo, String currency, BigDecimal totalDebit,
                          BigDecimal totalCredit, List<VoucherLine> lines,
                          Attachment attachment, String createdBy, String createdByName,
                          String reviewedBy, String reviewedByName, String reviewedAt,
                          String postedBy, String postedByName, String postedAt,
                          String reversedBy, String reversedByName, String reversedAt,
                          String reversalOf, boolean crossPeriod, String createdAt,
                          String updatedAt) {
    }

    public record VoucherPage(List<Voucher> items, int total, int page, int size,
                              Map<String, Integer> counts) {
    }

    public record VoucherLineRequest(String accountId, String accountCode, String summary,
                                     BigDecimal debitAmount, BigDecimal creditAmount,
                                     String legalEntity, String department, String costCenter,
                                     String project) {
    }

    public record AttachmentRequest(@NotBlank String fileName, String contentType, Long sizeBytes,
                                    String storageKey) {
    }

    public record CreateVoucherRequest(String id, String voucherDate, String periodId,
                                       String summary, String memo, String currency,
                                       AttachmentRequest attachment,
                                       List<VoucherLineRequest> lines) {
    }

    public record UpdateVoucherRequest(String id, String voucherDate, String periodId,
                                       String summary, String memo, String currency,
                                       AttachmentRequest attachment,
                                       List<VoucherLineRequest> lines) {
    }

    public record ActionRequest(String comment) {
    }

    public record PeriodCloseRequest(String comment) {
    }

    // ---------------------------------------------------------------- 报表

    public record StatementLine(String code, String name, BigDecimal amount) {
    }

    public record StatementSection(String code, String name, List<StatementLine> lines,
                                   BigDecimal total) {
    }

    public record BalanceSheet(String periodId, String periodNo, String asOfDate,
                               List<StatementSection> sections, BigDecimal totalAssets,
                               BigDecimal totalLiabilities, BigDecimal totalEquity,
                               BigDecimal unclosedProfit, BigDecimal totalLiabilitiesAndEquity,
                               boolean balanced) {
    }

    public record ProfitLossLine(String code, String name, BigDecimal currentAmount,
                                 BigDecimal yearAmount) {
    }

    public record ProfitLossSection(String code, String name, List<ProfitLossLine> lines,
                                    BigDecimal currentTotal, BigDecimal yearTotal) {
    }

    public record ProfitLoss(String periodId, String periodNo,
                             List<ProfitLossSection> sections, BigDecimal currentRevenue,
                             BigDecimal currentCost, BigDecimal currentExpense,
                             BigDecimal currentProfit, BigDecimal yearRevenue,
                             BigDecimal yearCost, BigDecimal yearExpense,
                             BigDecimal yearProfit) {
    }

    public record CashFlowItem(String code, String name, BigDecimal amount) {
    }

    public record CashFlow(String periodId, String periodNo, List<CashFlowItem> operating,
                           List<CashFlowItem> investing, List<CashFlowItem> financing,
                           BigDecimal operatingNet, BigDecimal investingNet,
                           BigDecimal financingNet, BigDecimal netIncrease,
                           BigDecimal openingCash, BigDecimal closingCash,
                           boolean reconciled) {
    }

    public record LedgerAccountRow(String accountId, String accountCode, String accountName,
                                   String accountType, String balanceDirection,
                                   BigDecimal openingDebit, BigDecimal openingCredit,
                                   BigDecimal periodDebit, BigDecimal periodCredit,
                                   BigDecimal closingDebit, BigDecimal closingCredit) {
    }

    public record LedgerEntry(String voucherId, String voucherNo, String voucherDate,
                              String summary, BigDecimal debitAmount, BigDecimal creditAmount,
                              BigDecimal runningBalance, String direction) {
    }

    public record Ledger(String periodId, String periodNo, String accountId,
                         List<LedgerAccountRow> accounts, BigDecimal totalOpeningDebit,
                         BigDecimal totalOpeningCredit, BigDecimal totalPeriodDebit,
                         BigDecimal totalPeriodCredit, BigDecimal totalClosingDebit,
                         BigDecimal totalClosingCredit, boolean balanced,
                         List<LedgerEntry> entries, int entriesTotal) {
    }

    // ---------------------------------------------------------------- 元数据

    public record ExpenseCategoryMapping(String category, String categoryLabel,
                                         String expenseAccountId, String expenseAccountCode,
                                         String expenseAccountName, String payableAccountId,
                                         String payableAccountCode, String payableAccountName) {
    }

    public record MetaOptions(List<Option> accountTypes, List<Option> balanceDirections,
                              List<Option> auxiliaryDimensionTypes, List<Option> voucherStatuses,
                              List<Option> voucherSources, List<Currency> currencies,
                              List<Dimension> dimensions, List<Period> periods,
                              List<ExpenseCategoryMapping> expenseCategoryMappings) {
    }
}
