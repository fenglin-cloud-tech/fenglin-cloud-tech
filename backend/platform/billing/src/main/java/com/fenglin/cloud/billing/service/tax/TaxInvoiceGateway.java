package com.fenglin.cloud.billing.service.tax;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 金税开票适配接口：计费只依赖本契约，税控厂商（航信/百望/自建网关）实现可替换。
 *
 * <p>实现方必须保证：同一 {@code invoiceId} 重复开具返回同一票号（幂等），
 * 红冲必须携带原蓝票票号与代码，便于税局稽核。</p>
 */
public interface TaxInvoiceGateway {

    String provider();

    /** 是否已完成税控接入配置；未配置时计费降级为人工录入票号。 */
    boolean configured();

    Result issue(Request request);

    Result redFlush(Request request);

    record Request(String invoiceId, String tenantId, String invoiceType, String title,
                   String taxNo, BigDecimal amount, BigDecimal taxAmount, BigDecimal totalAmount,
                   String remark, String originalInvoiceNo, String originalInvoiceCode) {
    }

    record Result(String invoiceNo, String invoiceCode, String taxControlNo, String fileRef,
                  Instant issuedAt) {
    }
}
