package com.fenglin.tenant.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 计费域 DTO：套餐、计量、账单、缴费。JSON 字段由全局 SNAKE_CASE 策略转换。
 */
public final class BillingDtos {

    private BillingDtos() {
    }

    public record PackageItemView(
            long id,
            String itemCode,
            String itemName,
            long quota,
            String unit,
            BigDecimal unitPrice) {
    }

    public record PackageView(
            long id,
            String code,
            String name,
            String description,
            String status,
            BigDecimal priceMonth,
            BigDecimal priceYear,
            String currency,
            List<PackageItemView> items) {
    }

    public record MeteringView(
            long id,
            long tenantId,
            String metricCode,
            BigDecimal quantity,
            String sourceType,
            String sourceId,
            Instant occurredAt) {
    }

    public record BillItemView(
            long id,
            String itemCode,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount) {
    }

    public record BillPaymentView(
            long id,
            String paymentNo,
            BigDecimal amount,
            String method,
            Instant paidAt,
            String remark,
            Instant createdAt) {
    }

    public record BillView(
            long id,
            long tenantId,
            String billNo,
            String period,
            LocalDate periodStart,
            LocalDate periodEnd,
            String status,
            BigDecimal amount,
            BigDecimal paidAmount,
            BigDecimal outstandingAmount,
            String currency,
            Instant dueAt,
            Instant paidAt,
            String invoiceStatus,
            Instant createdAt,
            List<BillItemView> items,
            List<BillPaymentView> payments) {
    }

    public record GenerateBillRequest(
            @NotNull Long tenantId,
            @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "账期格式应为 YYYY-MM") String period,
            Boolean force) {
    }

    public record RegisterPaymentRequest(
            @NotNull Long tenantId,
            @NotNull @DecimalMin(value = "0.01", message = "缴费金额必须大于 0") BigDecimal amount,
            @Size(max = 32) String method,
            Instant paidAt,
            @Size(max = 512) String remark) {
    }

    public record UpdateInvoiceStatusRequest(
            @NotNull Long tenantId,
            @NotBlank @Pattern(regexp = "NOT_ISSUED|ISSUED|VOID",
                    message = "发票状态仅支持 NOT_ISSUED/ISSUED/VOID") String invoiceStatus) {
    }
}
