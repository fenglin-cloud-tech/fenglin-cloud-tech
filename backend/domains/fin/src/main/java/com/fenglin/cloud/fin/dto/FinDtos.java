package com.fenglin.cloud.fin.dto;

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

    /**
     * 选项记录，作为财务域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }

    // ---------------------------------------------------------------- 科目

    /**
     * 账号记录，作为财务域内部传递的数据载体。
     */
    public record Account(String id, String code, String name, String parentId, String parentName,
                          int level, String accountType, String accountTypeLabel,
                          String balanceDirection, List<String> auxiliaryDimensions,
                          boolean leaf, String status, int sortOrder, String createdAt) {
    }

    /**
     * 账号记录，作为财务域内部传递的数据载体。
     */
    public record AccountNode(String id, String code, String name, String parentId, int level,
                              String accountType, String accountTypeLabel,
                              String balanceDirection, List<String> auxiliaryDimensions,
                              boolean leaf, String status, int sortOrder,
                              List<AccountNode> children) {
    }

    /**
     * 账号记录，作为财务域内部传递的数据载体。
     */
    public record AccountTree(String tenantId, List<AccountNode> items, int accountCount,
                              int leafCount, int maxLevel) {
    }

    /**
     * 账号请求体，字段与契约 schema 一一对应。
     */
    public record CreateAccountRequest(String code, String name, String parentId,
                                       String accountType, String balanceDirection,
                                       List<String> auxiliaryDimensions, Integer sortOrder) {
    }

    /**
     * 账号请求体，字段与契约 schema 一一对应。
     */
    public record UpdateAccountRequest(String id, String name, String status,
                                       List<String> auxiliaryDimensions, Integer sortOrder) {
    }

    // ---------------------------------------------------------------- 币种与汇率

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record Currency(String code, String name, String symbol, int decimalPlaces,
                           boolean baseCurrency, String status) {
    }

    /**
     * 速率记录，作为财务域内部传递的数据载体。
     */
    public record ExchangeRate(String id, String fromCurrency, String toCurrency, String rateDate,
                               BigDecimal rate) {
    }

    /**
     * 速率请求体，字段与契约 schema 一一对应。
     */
    public record ExchangeRateRequest(String fromCurrency, String toCurrency, String rateDate,
                                      BigDecimal rate) {
    }

    // ---------------------------------------------------------------- 期间

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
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

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record PeriodCloseResult(Period period, Voucher closingVoucher,
                                    boolean closingGenerated, BigDecimal periodProfit,
                                    BigDecimal totalDebit, BigDecimal totalCredit) {
    }

    // ---------------------------------------------------------------- 核算维度与期初

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record Dimension(String id, String type, String code, String name, String status) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record OpeningBalance(String accountId, String accountCode, String accountName,
                                 String accountType, String balanceDirection,
                                 BigDecimal debitAmount, BigDecimal creditAmount) {
    }

    /**
     * 分页记录，作为财务域内部传递的数据载体。
     */
    public record OpeningBalancePage(int fiscalYear, List<OpeningBalance> items,
                                     BigDecimal totalDebit, BigDecimal totalCredit,
                                     boolean balanced) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record OpeningBalanceRequest(String accountId, String accountCode,
                                        BigDecimal debitAmount, BigDecimal creditAmount) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record OpeningBalanceUpsertRequest(Integer fiscalYear,
                                              List<OpeningBalanceRequest> items) {
    }

    // ---------------------------------------------------------------- 凭证

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record Attachment(String fileName, String contentType, Long sizeBytes,
                             String storageKey) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record VoucherLine(String id, int lineNo, String accountId, String accountCode,
                              String accountName, String summary, BigDecimal debitAmount,
                              BigDecimal creditAmount, String legalEntity, String department,
                              String costCenter, String project) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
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

    /**
     * 分页记录，作为财务域内部传递的数据载体。
     */
    public record VoucherPage(List<Voucher> items, int total, int page, int size,
                              Map<String, Integer> counts) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record VoucherLineRequest(String accountId, String accountCode, String summary,
                                     BigDecimal debitAmount, BigDecimal creditAmount,
                                     String legalEntity, String department, String costCenter,
                                     String project) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record AttachmentRequest(@NotBlank String fileName, String contentType, Long sizeBytes,
                                    String storageKey) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record CreateVoucherRequest(String id, String voucherDate, String periodId,
                                       String summary, String memo, String currency,
                                       AttachmentRequest attachment,
                                       List<VoucherLineRequest> lines) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record UpdateVoucherRequest(String id, String voucherDate, String periodId,
                                       String summary, String memo, String currency,
                                       AttachmentRequest attachment,
                                       List<VoucherLineRequest> lines) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record ActionRequest(String comment) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record PeriodCloseRequest(String comment) {
    }

    // ---------------------------------------------------------------- 报表

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record StatementLine(String code, String name, BigDecimal amount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record StatementSection(String code, String name, List<StatementLine> lines,
                                   BigDecimal total) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record BalanceSheet(String periodId, String periodNo, String asOfDate,
                               List<StatementSection> sections, BigDecimal totalAssets,
                               BigDecimal totalLiabilities, BigDecimal totalEquity,
                               BigDecimal unclosedProfit, BigDecimal totalLiabilitiesAndEquity,
                               boolean balanced) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ProfitLossLine(String code, String name, BigDecimal currentAmount,
                                 BigDecimal yearAmount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ProfitLossSection(String code, String name, List<ProfitLossLine> lines,
                                    BigDecimal currentTotal, BigDecimal yearTotal) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ProfitLoss(String periodId, String periodNo,
                             List<ProfitLossSection> sections, BigDecimal currentRevenue,
                             BigDecimal currentCost, BigDecimal currentExpense,
                             BigDecimal currentProfit, BigDecimal yearRevenue,
                             BigDecimal yearCost, BigDecimal yearExpense,
                             BigDecimal yearProfit) {
    }

    /**
     * 项目记录，作为财务域内部传递的数据载体。
     */
    public record CashFlowItem(String code, String name, BigDecimal amount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record CashFlow(String periodId, String periodNo, List<CashFlowItem> operating,
                           List<CashFlowItem> investing, List<CashFlowItem> financing,
                           BigDecimal operatingNet, BigDecimal investingNet,
                           BigDecimal financingNet, BigDecimal netIncrease,
                           BigDecimal openingCash, BigDecimal closingCash,
                           boolean reconciled) {
    }

    /**
     * 账号记录，作为财务域内部传递的数据载体。
     */
    public record LedgerAccountRow(String accountId, String accountCode, String accountName,
                                   String accountType, String balanceDirection,
                                   BigDecimal openingDebit, BigDecimal openingCredit,
                                   BigDecimal periodDebit, BigDecimal periodCredit,
                                   BigDecimal closingDebit, BigDecimal closingCredit) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record LedgerEntry(String voucherId, String voucherNo, String voucherDate,
                              String summary, BigDecimal debitAmount, BigDecimal creditAmount,
                              BigDecimal runningBalance, String direction) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record Ledger(String periodId, String periodNo, String accountId,
                         List<LedgerAccountRow> accounts, BigDecimal totalOpeningDebit,
                         BigDecimal totalOpeningCredit, BigDecimal totalPeriodDebit,
                         BigDecimal totalPeriodCredit, BigDecimal totalClosingDebit,
                         BigDecimal totalClosingCredit, boolean balanced,
                         List<LedgerEntry> entries, int entriesTotal) {
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 报销映射记录，作为财务域内部传递的数据载体。
     */
    public record ExpenseCategoryMapping(String category, String categoryLabel,
                                         String expenseAccountId, String expenseAccountCode,
                                         String expenseAccountName, String payableAccountId,
                                         String payableAccountCode, String payableAccountName) {
    }

    /**
     * 元数据记录，作为财务域内部传递的数据载体。
     */
    public record MetaOptions(List<Option> accountTypes, List<Option> balanceDirections,
                              List<Option> auxiliaryDimensionTypes, List<Option> voucherStatuses,
                              List<Option> voucherSources, List<Currency> currencies,
                              List<Dimension> dimensions, List<Period> periods,
                              List<ExpenseCategoryMapping> expenseCategoryMappings) {
    }
}
