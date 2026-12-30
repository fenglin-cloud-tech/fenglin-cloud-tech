package com.fenglin.cloud.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 客户域接口数据传输对象：字段与 ecosystem/contracts/openapi/crm.yaml 一一对应。
 * 金额与数量统一使用 BigDecimal，JSON 序列化为数字；折扣率为小数（0.10 = 10%）。
 */
public final class CrmDtos {

    private CrmDtos() {
    }

    /** 通用动作请求：审批意见 / 驳回、终止原因。 */
    public record CrmActionRequest(String comment, String reason) {
    }

    /** 商机阶段推进请求；赢单/输单请使用 win / lose 接口以记录原因。 */
    public record StageRequest(String stage, String comment) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record WinRequest(String winReason, String competitor) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record LoseRequest(String lossReason, String competitor) {
    }

    // ---------------------------------------------------------------- 客户主数据与 360

    /**
     * 账号记录，作为客户关系域内部传递的数据载体。
     */
    public record Account(String id, String code, String name, String shortName, String industry,
                          String scale, String scaleLabel, String region, String level,
                          String levelLabel, String status, String statusLabel, String ownerId,
                          String ownerName, String parentAccountId, String parentAccountName,
                          List<String> tags, String phone, String website, String taxNo,
                          String province, String city, String address, String bankName,
                          String bankAccount, String bankBranch, String source, String remark,
                          String createdBy, String createdAt, String updatedAt) {
    }

    /**
     * 账号请求体，字段与契约 schema 一一对应。
     */
    public record AccountRequest(String code, @NotBlank String name, String shortName, String industry,
                                 String scale, String region, String level, String status,
                                 String ownerId, String ownerName, String parentAccountId,
                                 List<String> tags, String phone, String website, String taxNo,
                                 String province, String city, String address, String bankName,
                                 String bankAccount, String bankBranch, String source,
                                 String remark) {
    }

    /**
     * 账号分页记录，作为客户关系域内部传递的数据载体。
     */
    public record AccountPage(List<Account> items, int total, int page, int size,
                              Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Contact(String id, String accountId, String name, String title, String department,
                          String phone, String mobile, String email, String wechat, boolean primary,
                          String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ContactRequest(@NotBlank String name, String title, String department, String phone,
                                 String mobile, String email, String wechat, Boolean primary,
                                 String status, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Activity(String id, String accountId, String contactId, String contactName,
                           String opportunityId, String type, String typeLabel, String subject,
                           String content, String occurredAt, String operator, String createdAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ActivityRequest(String contactId, String opportunityId, String type,
                                  @NotBlank String subject, String content, String occurredAt) {
    }

    /** 应收发票只读快照（来源域 FIN）。 */
    public record InvoiceSnapshot(String id, String invoiceNo, String invoiceDate,
                                  BigDecimal amount, BigDecimal paidAmount, String currency,
                                  String status, String sourceSystem, String syncedAt) {
    }

    /** 订单只读快照（来源域 SCM）。 */
    public record OrderSnapshot(String id, String orderNo, String orderDate, BigDecimal amount,
                                String currency, String status, String sourceSystem,
                                String syncedAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Account360Stats(int opportunityCount, int openOpportunityCount,
                                  BigDecimal openOpportunityAmount,
                                  BigDecimal wonOpportunityAmount, int quoteCount,
                                  BigDecimal approvedQuoteAmount, int contractCount,
                                  BigDecimal signedContractAmount) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Account360(Account account, List<Contact> contacts, List<Activity> timeline,
                             Account360Stats stats, List<Opportunity> opportunities,
                             List<Quote> quotes, List<Contract> contracts,
                             List<InvoiceSnapshot> invoices, List<OrderSnapshot> orders) {
    }

    // ---------------------------------------------------------------- 线索与商机

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Lead(String id, String leadNo, String name, String contactName,
                       String contactPhone, String contactEmail, String source,
                       String sourceLabel, String status, String statusLabel, String ownerId,
                       String ownerName, String industry, String region, String scale,
                       String scaleLabel, BigDecimal estimatedAmount, String accountId,
                       String opportunityId, String convertedAt, String convertedBy,
                       String invalidReason, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record LeadRequest(@NotBlank String name, String contactName, String contactPhone,
                              String contactEmail, String source, String ownerId, String ownerName,
                              String industry, String region, String scale,
                              BigDecimal estimatedAmount, String remark) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record LeadPage(List<Lead> items, int total, int page, int size,
                           Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ConvertRequest(String accountId, String accountName, String opportunityName,
                                 BigDecimal amount, String ownerId, String ownerName,
                                 String remark) {
    }

    /** 线索转化结果：客户主数据 + 新建商机（已有关联客户时 account 为关联客户）。 */
    public record Conversion(String leadId, String leadNo, String leadStatus, Account account,
                             Opportunity opportunity) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Opportunity(String id, String opportunityNo, String name, String accountId,
                              String accountName, String leadId, String stage, String stageLabel,
                              BigDecimal amount, int probability, BigDecimal forecastAmount,
                              String currency, String expectedCloseDate, String ownerId,
                              String ownerName, String competitor, String winReason,
                              String lossReason, String closedAt, String remark, String createdAt,
                              String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record OpportunityRequest(@NotBlank String name, String accountId, String leadId,
                                     BigDecimal amount, Integer probability,
                                     String expectedCloseDate, String ownerId, String ownerName,
                                     String competitor, String remark) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record OpportunityPage(List<Opportunity> items, int total, int page, int size,
                                  Map<String, Integer> stageCounts) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PipelineStage(String stage, String stageLabel, int count, BigDecimal amount,
                                BigDecimal forecastAmount) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Pipeline(BigDecimal totalAmount, BigDecimal totalForecast, int openCount,
                           List<PipelineStage> stages) {
    }

    // ---------------------------------------------------------------- 报价与销售合同

    /**
     * 报价记录，作为客户关系域内部传递的数据载体。
     */
    public record QuoteLineInput(String productCode, String productName, String spec, String unit,
                                 BigDecimal quantity, BigDecimal listPrice, BigDecimal unitPrice,
                                 String remark) {
    }

    /**
     * 报价记录，作为客户关系域内部传递的数据载体。
     */
    public record QuoteLine(String id, int lineNo, String productCode, String productName,
                            String spec, String unit, BigDecimal quantity, BigDecimal listPrice,
                            BigDecimal unitPrice, BigDecimal amount, String remark) {
    }

    /**
     * 报价请求体，字段与契约 schema 一一对应。
     */
    public record QuoteRequest(String quoteNo, String name, String accountId, String opportunityId,
                               String validUntil, BigDecimal discountRate, String ownerId,
                               String ownerName, String remark, List<QuoteLineInput> lines) {
    }

    /**
     * 报价记录，作为客户关系域内部传递的数据载体。
     */
    public record Quote(String id, String quoteNo, int version, boolean latest, String name,
                        String accountId, String accountName, String opportunityId,
                        String opportunityName, String status, String statusLabel, String currency,
                        BigDecimal subtotalAmount, BigDecimal discountRate,
                        BigDecimal discountAmount, BigDecimal totalAmount, String validUntil,
                        String ownerId, String ownerName, String approvalNote, String approvedBy,
                        String approvedAt, String rejectReason, String convertedContractId,
                        String remark, List<QuoteLine> lines, String createdAt, String updatedAt) {
    }

    /**
     * 报价分页记录，作为客户关系域内部传递的数据载体。
     */
    public record QuotePage(List<Quote> items, int total, int page, int size,
                            Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record TermInput(String title, String content) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record InstallmentInput(String name, BigDecimal amount, String dueDate) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
    public record ContractRequest(String name, String accountId, String opportunityId,
                                  String quoteId, String grcContractId, BigDecimal amount,
                                  String currency, String signDate, String startDate, String endDate,
                                  String ownerId, String ownerName, String remark,
                                  List<TermInput> terms, List<InstallmentInput> installments) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Term(String id, int termNo, String title, String content) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Installment(String id, int seqNo, String name, BigDecimal amount,
                              String dueDate, String status, String paidAt, String remark) {
    }

    /**
     * 合同记录，作为客户关系域内部传递的数据载体。
     */
    public record Contract(String id, String contractNo, String name, String accountId,
                           String accountName, String opportunityId, String quoteId,
                           String grcContractId, BigDecimal amount, String currency, String status,
                           String statusLabel, String ownerId, String ownerName, String signDate,
                           String startDate, String endDate, String signedBy, String signedAt,
                           String terminatedReason, String remark, List<Term> terms,
                           List<Installment> installments, String createdAt, String updatedAt) {
    }

    /**
     * 合同分页记录，作为客户关系域内部传递的数据载体。
     */
    public record ContractPage(List<Contract> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }
}
