package com.fenglin.cloud.crm.dto;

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

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record DealerRequest(@NotBlank String name, String shortName, String level, String region,
                                String contactName, String phone, String email, String taxNo,
                                String address, String qualificationNo, BigDecimal creditLimit,
                                String ownerId, String ownerName, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ApproveRequest(String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record RejectRequest(String reason) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record SuspendRequest(String reason) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Dealer(String id, String dealerNo, String name, String shortName, String level,
                         String levelLabel, String region, String contactName, String phone,
                         String email, String taxNo, String address, String qualificationNo,
                         BigDecimal creditLimit, String status, String statusLabel,
                         String approvedBy, String approvedAt, String rejectReason,
                         String ownerId, String ownerName, String remark, String createdAt,
                         String updatedAt) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record DealerPage(List<Dealer> items, int total, int page, int size,
                             Map<String, Integer> statusCounts) {
    }

    /**
     * 策略记录，作为客户关系域内部传递的数据载体。
     */
    public record PolicyPriceInput(String productCode, String productName,
                                   BigDecimal listPrice, BigDecimal channelPrice,
                                   BigDecimal minPrice, String remark) {
    }

    /**
     * 策略请求体，字段与契约 schema 一一对应。
     */
    public record PolicyRequest(@NotBlank String name, String dealerLevel, String productCategory,
                                BigDecimal discountRate, BigDecimal minAmount, String startDate,
                                String endDate, String status, String remark,
                                List<PolicyPriceInput> prices) {
    }

    /**
     * 策略记录，作为客户关系域内部传递的数据载体。
     */
    public record PolicyPrice(String id, String productCode, String productName,
                              BigDecimal listPrice, BigDecimal channelPrice, BigDecimal minPrice,
                              String remark) {
    }

    /**
     * 策略记录，作为客户关系域内部传递的数据载体。
     */
    public record Policy(String id, String policyNo, String name, String dealerLevel,
                         String dealerLevelLabel, String productCategory, BigDecimal discountRate,
                         BigDecimal minAmount, String startDate, String endDate, String status,
                         String statusLabel, String remark, String createdAt, String updatedAt,
                         List<PolicyPrice> prices) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record RebateRuleRequest(@NotBlank String name, String dealerLevel, String basis,
                                    BigDecimal rebateRate, BigDecimal minAmount,
                                    String periodType, String startDate, String endDate,
                                    String status, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record RebateRule(String id, String ruleNo, String name, String dealerLevel,
                             String dealerLevelLabel, String basis, String basisLabel,
                             BigDecimal rebateRate, BigDecimal minAmount, String periodType,
                             String periodTypeLabel, String startDate, String endDate,
                             String status, String statusLabel, String remark, String createdAt,
                             String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record SettlementRequest(@NotBlank String dealerId, @NotBlank String ruleId, String periodStart,
                                    String periodEnd, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Settlement(String id, String settlementNo, String dealerId, String dealerName,
                             String ruleId, String ruleName, String period, String periodStart,
                             String periodEnd, BigDecimal orderAmount, BigDecimal rebateRate,
                             BigDecimal rebateAmount, String currency, String status,
                             String statusLabel, String settledAt, String settledBy, String remark,
                             String createdAt, String updatedAt) {
    }

    /**
     * 渠道订单请求体，字段与契约 schema 一一对应。
     */
    public record ChannelOrderRequest(@NotBlank String dealerId, String orderDate, BigDecimal totalAmount,
                                      String productSummary, String crmOrderId, String ownerId,
                                      String ownerName, String remark) {
    }

    /**
     * 渠道订单记录，作为客户关系域内部传递的数据载体。
     */
    public record ChannelOrder(String id, String channelOrderNo, String dealerId,
                               String dealerName, String orderDate, String currency,
                               BigDecimal totalAmount, String status, String statusLabel,
                               String crmOrderId, String productSummary, String ownerId,
                               String ownerName, String remark, String createdAt,
                               String updatedAt) {
    }

    /**
     * 库存项目记录，作为客户关系域内部传递的数据载体。
     */
    public record InventoryItemInput(String productCode, String productName,
                                     BigDecimal quantityOnHand, BigDecimal quantityInTransit,
                                     BigDecimal quantitySold, String warehouseName, String remark) {
    }

    /**
     * 库存请求体，字段与契约 schema 一一对应。
     */
    public record InventoryReportRequest(@NotBlank String dealerId, String reportDate,
                                         List<InventoryItemInput> items) {
    }

    /**
     * 库存项目记录，作为客户关系域内部传递的数据载体。
     */
    public record InventoryItem(String id, String reportNo, String dealerId, String dealerName,
                                String reportDate, String productCode, String productName,
                                BigDecimal quantityOnHand, BigDecimal quantityInTransit,
                                BigDecimal quantitySold, String warehouseName, String remark,
                                String createdAt) {
    }

    /**
     * 客户关系视图对象，仅承载对外展示字段。
     */
    public record PortalView(Dealer dealer, int orderCount, BigDecimal orderAmount,
                             BigDecimal settledRebate, BigDecimal pendingRebate,
                             List<ChannelOrder> recentOrders, List<InventoryItem> latestInventory,
                             List<Policy> activePolicies) {
    }
}
