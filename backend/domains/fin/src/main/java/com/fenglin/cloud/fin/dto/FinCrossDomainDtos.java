package com.fenglin.cloud.fin.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 跨域内部接口请求/响应：CRM 销售订单开票收款、预算占用与释放、SCM 采购入库转应付。
 */
public final class FinCrossDomainDtos {

    private FinCrossDomainDtos() {
    }

    /** CRM 订单行：金额由数量 × 单价计算，税额按整单税率。 */
    public record OrderLine(String materialCode, String description, BigDecimal quantity,
                            BigDecimal unitPrice) {
    }

    /** CRM 订单开票请求；idempotencyKey 由 CRM 生成（crm-order:{orderId}:invoice:{invoiceNo}）。 */
    public record OrderInvoiceRequest(String orderId, String orderNo, String customerId,
                                      String customerCode, String invoiceNo, String invoiceDate,
                                      String dueDate, BigDecimal taxRate,
                                      Boolean overrideCreditLimit, List<OrderLine> lines,
                                      String description) {
    }

    /** CRM 订单收款请求；invoiceIds 用于核销，缺省时只登记收款不核销。 */
    public record OrderReceiptRequest(String orderId, String orderNo, String customerId,
                                      String customerCode, String paymentNo, BigDecimal amount,
                                      String method, String paidAt, List<String> invoiceIds,
                                      String remark) {
    }

    /** 预算占用/释放请求：businessType + businessId 为跨域幂等键。 */
    public record BudgetCommitRequest(String businessType, String businessId, String businessNo,
                                      String accountCode, String periodNo, String legalEntity,
                                      String department, String costCenter, String project,
                                      BigDecimal amount, String description) {
    }

    /**
     * 预算请求体，字段与契约 schema 一一对应。
     */
    public record BudgetReleaseRequest(String businessType, String businessId, String reason) {
    }

    /**
     * 预算记录，作为财务域内部传递的数据载体。
     */
    public record BudgetCommitResult(String budgetId, String itemId, String executionId,
                                     String periodNo, BigDecimal amount, BigDecimal availableAfter) {
    }
}
