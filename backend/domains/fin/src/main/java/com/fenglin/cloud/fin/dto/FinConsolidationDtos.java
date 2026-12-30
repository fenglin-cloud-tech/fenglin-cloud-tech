package com.fenglin.cloud.fin.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 集团合并（FL-FIN-09）接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的
 * Consolidation* schema 一一对应。
 */
public final class FinConsolidationDtos {

    private FinConsolidationDtos() {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record GroupEntity(String id, String code, String name, String parentCode,
                              BigDecimal ownershipPct, String consolidationMethod,
                              BigDecimal investmentAmount, String currency, String status,
                              int sortOrder, BigDecimal effectivePct, boolean consolidated,
                              String createdAt, String updatedAt) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record GroupEntityList(List<GroupEntity> items, int total,
                                  BigDecimal consolidatedOwnership, int fullCount,
                                  int equityCount) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record GroupEntityRequest(@NotBlank String code, @NotBlank String name, String parentCode,
                                     BigDecimal ownershipPct, String consolidationMethod,
                                     BigDecimal investmentAmount, String currency, String status,
                                     Integer sortOrder) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record EntityFigure(String id, String entityId, String periodNo, String statement,
                               String section, String lineCode, String lineName, String caliber,
                               BigDecimal amount) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record EntityFigureRequest(String entityId, String periodNo, String statement,
                                      String section, String lineCode, String lineName,
                                      String caliber, BigDecimal amount) {
    }

    /**
     * 内部记录，作为财务域内部传递的数据载体。
     */
    public record InternalTransaction(String id, String periodNo, String transactionNo,
                                      String fromEntityId, String fromEntityName,
                                      String toEntityId, String toEntityName,
                                      String transactionType, BigDecimal amount,
                                      BigDecimal counterpartyAmount, BigDecimal difference,
                                      String currency, String status, String description,
                                      String createdAt, String updatedAt) {
    }

    /**
     * 内部分页记录，作为财务域内部传递的数据载体。
     */
    public record InternalTransactionPage(List<InternalTransaction> items, int total,
                                          BigDecimal totalAmount,
                                          Map<String, Integer> statusCounts) {
    }

    /**
     * 内部记录，作为财务域内部传递的数据载体。
     */
    public record InternalTransactionCreate(String periodNo, String transactionNo,
                                            String fromEntityId, String toEntityId,
                                            String transactionType, BigDecimal amount,
                                            BigDecimal counterpartyAmount, String currency,
                                            String revenueAccount, String costAccount,
                                            String receivableAccount, String payableAccount,
                                            String description) {
    }

    /**
     * 内部记录，作为财务域内部传递的数据载体。
     */
    public record InternalReconciliation(String id, String periodNo, String fromEntityId,
                                         String fromEntityName, String toEntityId,
                                         String toEntityName, BigDecimal ourAmount,
                                         BigDecimal counterpartyAmount, BigDecimal difference,
                                         String status, String reconciledAt) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ReconciliationReport(String periodNo, int pairCount, int matchedCount,
                                       int differentCount, BigDecimal totalAmount,
                                       BigDecimal totalDifference,
                                       List<InternalReconciliation> items) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record EliminationEntry(String id, String eliminationType, int lineNo,
                                   String debitAccount, String debitAccountName,
                                   String creditAccount, String creditAccountName,
                                   BigDecimal amount, String sourceRef, String description) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ConsolidationStatementLine(String statement, String section, String lineCode,
                                             String lineName, String caliber,
                                             BigDecimal entityAmount,
                                             BigDecimal eliminatedAmount,
                                             BigDecimal consolidatedAmount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record StatementSection(String section, String sectionName,
                                   List<ConsolidationStatementLine> lines, BigDecimal total) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ConsolidationStatement(String statement, String statementName, String caliber,
                                         List<StatementSection> sections,
                                         BigDecimal totalAmount) {
    }

    /**
     * 财务记录，作为财务域内部传递的数据载体。
     */
    public record ConsolidationRun(String id, String runNo, String periodNo,
                                   List<String> calibers, String status, int entityCount,
                                   int eliminationCount, BigDecimal totalAssets,
                                   BigDecimal totalLiabilities, BigDecimal totalEquity,
                                   BigDecimal totalLiabilitiesAndEquity, BigDecimal revenue,
                                   BigDecimal profit, boolean balanced, String startedAt,
                                   String completedAt, String completedBy,
                                   String completedByName, String remark,
                                   List<EliminationEntry> eliminations,
                                   List<ConsolidationStatement> statements, String createdAt,
                                   String updatedAt) {
    }

    /**
     * 分页记录，作为财务域内部传递的数据载体。
     */
    public record ConsolidationRunPage(List<ConsolidationRun> items, int total,
                                       Map<String, Integer> statusCounts) {
    }

    /**
     * 财务请求体，字段与契约 schema 一一对应。
     */
    public record ConsolidationRunRequest(@NotBlank String periodNo, List<String> calibers, String remark) {
    }
}
