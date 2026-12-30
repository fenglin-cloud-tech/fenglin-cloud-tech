package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 全面预算接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的预算 schema 一一对应。
 */
public final class FinBudgetDtos {

    private FinBudgetDtos() {
    }

    public record BudgetItem(String id, int lineNo, String accountCode, String accountName,
                             String legalEntity, String department, String costCenter,
                             String project, String periodNo, BigDecimal amount) {
    }

    public record BudgetSummary(BigDecimal budgetAmount, BigDecimal committedAmount,
                                BigDecimal actualAmount, BigDecimal usedAmount,
                                BigDecimal availableAmount, BigDecimal usageRate, int itemCount) {
    }

    public record Budget(String id, String budgetNo, String name, int fiscalYear,
                         String periodType, String periodNo, int versionNo, String status,
                         String currency, BigDecimal totalAmount, String description,
                         String createdBy, String createdByName, String createdAt,
                         String submittedBy, String submittedByName, String submittedAt,
                         String approvedBy, String approvedByName, String approvedAt,
                         String lockedBy, String lockedByName, String lockedAt,
                         List<BudgetItem> items, BudgetSummary summary) {
    }

    public record BudgetPage(List<Budget> items, int total, int page, int size,
                             Map<String, Integer> statusCounts) {
    }

    public record BudgetItemRequest(String accountCode, String legalEntity, String department,
                                    String costCenter, String project, String periodNo,
                                    BigDecimal amount) {
    }

    public record CreateBudgetRequest(String budgetNo, @NotBlank String name, Integer fiscalYear,
                                      String periodType, String periodNo, String currency,
                                      String description, List<BudgetItemRequest> items) {
    }

    public record UpdateBudgetRequest(String name, String currency, String description,
                                      List<BudgetItemRequest> items) {
    }

    public record ExecutionRequest(@NotBlank String itemId, String executionType, BigDecimal amount,
                                   String periodNo, String businessType, String businessId,
                                   String businessNo, String occurredAt, String description) {
    }

    public record BudgetExecution(String id, String budgetId, String itemId, String executionType,
                                  String periodNo, BigDecimal amount, String businessType,
                                  String businessId, String businessNo, String description,
                                  String occurredAt, String createdBy, String createdAt) {
    }

    public record VarianceItem(String itemId, int lineNo, String accountCode, String accountName,
                               String legalEntity, String department, String costCenter,
                               String project, String periodNo, BigDecimal budgetAmount,
                               BigDecimal committedAmount, BigDecimal actualAmount,
                               BigDecimal usedAmount, BigDecimal availableAmount,
                               BigDecimal varianceAmount, BigDecimal usageRate,
                               String alertLevel) {
    }

    public record VarianceReport(String budgetId, String budgetNo, String name, String status,
                                 String periodType, String periodNo, BigDecimal budgetAmount,
                                 BigDecimal committedAmount, BigDecimal actualAmount,
                                 BigDecimal usedAmount, BigDecimal availableAmount,
                                 BigDecimal usageRate, int itemCount, int alertCount,
                                 List<VarianceItem> items) {
    }

    public record BudgetAlert(String id, String budgetId, String budgetNo, String itemId,
                              String accountCode, String periodNo, String level,
                              BigDecimal budgetAmount, BigDecimal usedAmount,
                              BigDecimal usageRate, String message, String status,
                              String createdAt) {
    }

    public record BudgetAlertPage(List<BudgetAlert> items, int total,
                                  Map<String, Integer> levelCounts) {
    }

    public record BudgetCheckRequest(@NotBlank String accountCode, String legalEntity, String department,
                                     String costCenter, String project, @NotBlank String periodNo,
                                     BigDecimal amount) {
    }

    public record BudgetCheckResult(boolean enforced, boolean budgetFound, boolean sufficient,
                                    String budgetId, String budgetNo, String itemId,
                                    String accountCode, String periodNo, BigDecimal budgetAmount,
                                    BigDecimal usedAmount, BigDecimal availableAmount,
                                    BigDecimal requestAmount, BigDecimal remainingAfter,
                                    String message) {
    }
}
