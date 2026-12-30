package com.fenglin.cloud.billing.service.tax;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.repository.BillingDocumentRepository;

/**
 * 沙箱税控：本地生成票号/发票代码，用于联调与演示；不产生真实税务数据。
 * 票号来自 billing_sequence，跨实例并发安全。
 */
@Component
@ConditionalOnProperty(name = "fl.billing.tax.provider", havingValue = "SANDBOX",
        matchIfMissing = true)
/**
 * 计费域个税发票网关组件。
 */
public class SandboxTaxInvoiceGateway implements TaxInvoiceGateway {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneOffset.UTC);

    private final BillingDocumentRepository documents;
    private final Clock clock;

    public SandboxTaxInvoiceGateway(BillingDocumentRepository documents, Clock clock) {
        this.documents = documents;
        this.clock = clock;
    }

    @Override
    public String provider() {
        return "SANDBOX";
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public Result issue(Request request) {
        long seq = documents.nextSequence("tax_invoice_no");
        String day = DAY.format(Instant.now(clock));
        String invoiceNo = "SBX" + day + String.format("%08d", seq % 100000000);
        return new Result(invoiceNo, "033001900111", "TC" + day + seq,
                "oss://billing/tax/" + invoiceNo + ".pdf", Instant.now(clock));
    }

    @Override
    public Result redFlush(Request request) {
        long seq = documents.nextSequence("tax_invoice_no");
        String day = DAY.format(Instant.now(clock));
        String invoiceNo = "HC" + day + String.format("%08d", seq % 100000000);
        return new Result(invoiceNo, "033001900111", "TC" + day + seq,
                "oss://billing/tax/" + invoiceNo + ".pdf", Instant.now(clock));
    }
}
