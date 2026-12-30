package com.fenglin.cloud.crm;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 渠道与经销接口数据传输对象：字段与 ecosystem/contracts/openapi/crm.yaml 一一对应。
 * 金额使用 BigDecimal（DECIMAL(20,2)），数量与单价使用 BigDecimal（DECIMAL(20,4)）。
 */
public final class CrmChannelDtos {

    private CrmChannelDtos() {
    }

    public record DealerRequest(@NotBlank String name, String shortName, String level, String region,
                                String contactName, String phone, String email, String taxNo,
                                String address, String qualificationNo, BigDecimal creditLimit,
                                String ownerId, String ownerName, String remark) {
    }

    public record ApproveRequest(String remark) {
    }

    public record RejectRequest(String reason) {
    }

    public record SuspendRequest(String reason) {
    }

    public record Dealer(String id, String dealerNo, String name, String shortName, String level,
                         String levelLabel, String region, String contactName, String phone,
                         String email, String taxNo, String address, String qualificationNo,
                         BigDecimal creditLimit, String status, String statusLabel,
                         String approvedBy, String approvedAt, String rejectReason,
                         String ownerId, String ownerName, String remark, String createdAt,
                         String updatedAt) {
    }

    public record DealerPage(List<Dealer> items, int total, int page, int size,
                             Map<String, Integer> statusCounts) {
    }

    public record PolicyPriceInput(String productCode, String productName,
                                   BigDecimal listPrice, BigDecimal channelPrice,
                                   BigDecimal minPrice, String remark) {
    }

    public record PolicyRequest(@NotBlank String name, String dealerLevel, String productCategory,
                                BigDecimal discountRate, BigDecimal minAmount, String startDate,
                                String endDate, String status, String remark,
                                List<PolicyPriceInput> prices) {
    }

    public record PolicyPrice(String id, String productCode, String productName,
                              BigDecimal listPrice, BigDecimal channelPrice, BigDecimal minPrice,
                              String remark) {
    }

    public record Policy(String id, String policyNo, String name, String dealerLevel,
                         String dealerLevelLabel, String productCategory, BigDecimal discountRate,
                         BigDecimal minAmount, String startDate, String endDate, String status,
                         String statusLabel, String remark, String createdAt, String updatedAt,
                         List<PolicyPrice> prices) {
    }

    public record RebateRuleRequest(@NotBlank String name, String dealerLevel, String basis,
                                    BigDecimal rebateRate, BigDecimal minAmount,
                                    String periodType, String startDate, String endDate,
                                    String status, String remark) {
    }

    public record RebateRule(String id, String ruleNo, String name, String dealerLevel,
                             String dealerLevelLabel, String basis, String basisLabel,
                             BigDecimal rebateRate, BigDecimal minAmount, String periodType,
                             String periodTypeLabel, String startDate, String endDate,
                             String status, String statusLabel, String remark, String createdAt,
                             String updatedAt) {
    }

    public record SettlementRequest(@NotBlank String dealerId, @NotBlank String ruleId, String periodStart,
                                    String periodEnd, String remark) {
    }

    public record Settlement(String id, String settlementNo, String dealerId, String dealerName,
                             String ruleId, String ruleName, String period, String periodStart,
                             String periodEnd, BigDecimal orderAmount, BigDecimal rebateRate,
                             BigDecimal rebateAmount, String currency, String status,
                             String statusLabel, String settledAt, String settledBy, String remark,
                             String createdAt, String updatedAt) {
    }

    public record ChannelOrderRequest(@NotBlank String dealerId, String orderDate, BigDecimal totalAmount,
                                      String productSummary, String crmOrderId, String ownerId,
                                      String ownerName, String remark) {
    }

    public record ChannelOrder(String id, String channelOrderNo, String dealerId,
                               String dealerName, String orderDate, String currency,
                               BigDecimal totalAmount, String status, String statusLabel,
                               String crmOrderId, String productSummary, String ownerId,
                               String ownerName, String remark, String createdAt,
                               String updatedAt) {
    }

    public record InventoryItemInput(String productCode, String productName,
                                     BigDecimal quantityOnHand, BigDecimal quantityInTransit,
                                     BigDecimal quantitySold, String warehouseName, String remark) {
    }

    public record InventoryReportRequest(@NotBlank String dealerId, String reportDate,
                                         List<InventoryItemInput> items) {
    }

    public record InventoryItem(String id, String reportNo, String dealerId, String dealerName,
                                String reportDate, String productCode, String productName,
                                BigDecimal quantityOnHand, BigDecimal quantityInTransit,
                                BigDecimal quantitySold, String warehouseName, String remark,
                                String createdAt) {
    }

    public record PortalView(Dealer dealer, int orderCount, BigDecimal orderAmount,
                             BigDecimal settledRebate, BigDecimal pendingRebate,
                             List<ChannelOrder> recentOrders, List<InventoryItem> latestInventory,
                             List<Policy> activePolicies) {
    }
}
