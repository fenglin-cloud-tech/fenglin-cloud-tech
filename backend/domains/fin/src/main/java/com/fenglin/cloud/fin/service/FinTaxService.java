package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinDtos;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxPaymentRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxRateRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.GenerateTaxSummaryRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxInvoice;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxInvoicePage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxLedgerItem;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxLedgerReport;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxPayment;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxPaymentPage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxRate;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxSummary;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxSummaryPage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxVerification;
import com.fenglin.cloud.fin.dto.FinTaxDtos.VerifyInvoiceRequest;
import com.fenglin.cloud.fin.event.FinTopics;
import com.fenglin.cloud.fin.service.FinVoucherService.SubledgerLine;

/**
 * 税务与发票：税率/税码、销项/进项发票池、发票查验、增值税汇总（销项-进项）、附加税、
 * 企业所得税预缴、税款缴纳与税务台账。
 *
 * <p>申报生成附加税与企业所得税计提凭证（借 6403/6801，贷 2221），缴款生成
 * “借应交税费、贷银行存款”凭证；凭证按申报单/缴款单幂等。申报状态机：
 * CALCULATED → FILED → PARTIALLY_PAID → PAID。</p>
 */
@Service
public class FinTaxService {

    static final String SOURCE_SUMMARY = "TAX_SUMMARY";
    static final String SOURCE_PAYMENT = "TAX_PAYMENT";

    private static final Set<String> DIRECTIONS = Set.of("OUTPUT", "INPUT");
    private static final Set<String> INVOICE_TYPES = Set.of("SPECIAL", "GENERAL", "ELECTRONIC");
    private static final Set<String> INVOICE_SOURCES = Set.of("MANUAL", "AR", "AP");
    private static final Set<String> TAX_TYPES = Set.of("VAT", "SURTAX", "CIT");
    private static final Set<String> TAX_SCOPES = Set.of("OUTPUT", "INPUT", "BOTH");
    private static final Set<String> PAYMENT_METHODS = Set.of("BANK", "CASH", "OTHER");
    private static final Pattern PERIOD = Pattern.compile("(\\d{4})-(\\d{2})");

    private static final String SURTAX_ACCOUNT = "6403";
    private static final String CIT_ACCOUNT = "6801";
    private static final String TAX_PAYABLE_ACCOUNT = "2221";
    private static final String BANK_ACCOUNT = "1002";

    private static final String INVOICE_COLUMNS = """
            id, tenant_id, direction, invoice_no, invoice_code, invoice_type, invoice_date,
            period_no, partner_name, partner_tax_no, tax_code, currency, amount_net, tax_rate,
            tax_amount, total_amount, status, verification_status, verified_at, source,
            source_ref, remark, created_by, created_by_name, created_at, updated_at
            """;

    private static final String SUMMARY_COLUMNS = """
            id, tenant_id, period_no, output_tax, input_tax, vat_payable, credit_carry_forward,
            surtax_rate, surtax_amount, cit_rate, cit_base, cit_amount, total_payable,
            paid_amount, status, voucher_id, voucher_no, remark, filed_by, filed_by_name,
            filed_at, created_at, updated_at
            """;

    private static final String PAYMENT_COLUMNS = """
            id, tenant_id, payment_no, summary_id, period_no, tax_type, amount, payment_date,
            method, reference_no, status, voucher_id, voucher_no, remark, created_by,
            created_by_name, paid_by, paid_by_name, paid_at, created_at, updated_at
            """;

    @Value("${fl.fin.tax.surtax-rate:0.12}")
    private BigDecimal defaultSurtaxRate;

    @Value("${fl.fin.tax.cit-rate:0.25}")
    private BigDecimal defaultCitRate;

    private final JdbcTemplate jdbc;
    private final FinVoucherService voucherService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinTaxService(JdbcTemplate jdbc, FinVoucherService voucherService,
                         DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.voucherService = voucherService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record InvoiceRow(String id, String tenantId, String direction, String invoiceNo,
                      String invoiceCode, String invoiceType, LocalDate invoiceDate,
                      String periodNo, String partnerName, String partnerTaxNo, String taxCode,
                      String currency, BigDecimal amountNet, BigDecimal taxRate,
                      BigDecimal taxAmount, BigDecimal totalAmount, String status,
                      String verificationStatus, Timestamp verifiedAt, String source,
                      String sourceRef, String remark, String createdBy, String createdByName,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    record SummaryRow(String id, String tenantId, String periodNo, BigDecimal outputTax,
                      BigDecimal inputTax, BigDecimal vatPayable, BigDecimal creditCarryForward,
                      BigDecimal surtaxRate, BigDecimal surtaxAmount, BigDecimal citRate,
                      BigDecimal citBase, BigDecimal citAmount, BigDecimal totalPayable,
                      BigDecimal paidAmount, String status, String voucherId, String voucherNo,
                      String remark, String filedBy, String filedByName, Timestamp filedAt,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    record PaymentRow(String id, String tenantId, String paymentNo, String summaryId,
                      String periodNo, String taxType, BigDecimal amount, LocalDate paymentDate,
                      String method, String referenceNo, String status, String voucherId,
                      String voucherNo, String remark, String createdBy, String createdByName,
                      String paidBy, String paidByName, Timestamp paidAt, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    // ---------------------------------------------------------------- 税率与税码

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<TaxRate> rates() {
        String tenantId = FinSupport.requireTenant();
        return jdbc.query("""
                        SELECT id, code, name, tax_type, rate, scope, status, effective_from,
                               remark, created_at
                        FROM fin_tax_rate WHERE tenant_id = ? ORDER BY tax_type, code
                        """, FinTaxService::mapRate, tenantId);
    }

    /**
     * 创建速率，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 速率
     */
    @Transactional
    public TaxRate createRate(CreateTaxRateRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = requireText(request.code(), "税码").toUpperCase();
        if (!code.matches("[A-Z0-9_-]{2,32}")) {
            throw ApiException.badRequest("税码只能包含字母、数字、下划线与短横线：" + request.code());
        }
        String name = requireText(request.name(), "税率名称");
        String taxType = normalize(request.taxType(), TAX_TYPES, "VAT", "税种");
        String scope = normalize(request.scope(), TAX_SCOPES, "BOTH", "适用范围");
        BigDecimal rate = rate(request.rate(), "税率");
        String status = normalize(request.status(), Set.of("ACTIVE", "DISABLED"), "ACTIVE",
                "税率状态");
        LocalDate effectiveFrom = request.effectiveFrom() == null
                || request.effectiveFrom().isBlank() ? LocalDate.now()
                : FinSupport.date(request.effectiveFrom(), "生效日期");
        String id = FinSupport.id("trt");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_tax_rate (id, tenant_id, code, name, tax_type, rate, scope,
                        status, effective_from, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name, taxType, rate, scope, status, effectiveFrom,
                    FinSupport.clip(text(request.remark()), 500), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("税码已存在：" + code);
        }
        audit(tenantId, "FIN_TAX_RATE_CREATE", id, "新增税率税码 " + code + "（" + name
                + "），税率=" + rate);
        return rates().stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("税率不存在：" + id));
    }

    // ---------------------------------------------------------------- 发票池

    public TaxInvoicePage invoices(String direction, String periodNo, String status,
                                   String keyword, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            where.append(" AND direction = ?");
            args.add(normalize(direction, DIRECTIONS, null, "发票方向"));
        }
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(validatePeriod(periodNo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(invoice_no) LIKE ? OR LOWER(partner_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_tax_invoice" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TaxInvoice> items = jdbc.query("SELECT " + INVOICE_COLUMNS + " FROM fin_tax_invoice"
                        + where + " ORDER BY invoice_date DESC, invoice_no DESC LIMIT ? OFFSET ?",
                FinTaxService::mapInvoice, pageArgs.toArray()).stream()
                .map(this::toInvoice).toList();
        Map<String, BigDecimal> totals = invoiceTotals(where, args);
        return new TaxInvoicePage(items, total == null ? 0 : total, currentPage, pageSize,
                invoiceStatusCounts(tenantId, direction, periodNo), totals.get("outputTax"),
                totals.get("inputTax"), totals.get("netAmount"));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    public TaxInvoice invoice(String invoiceId) {
        return toInvoice(requireInvoice(FinSupport.requireTenant(), invoiceId));
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public TaxInvoice createInvoice(CreateTaxInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String direction = normalize(request.direction(), DIRECTIONS, null, "发票方向");
        String invoiceNo = requireText(request.invoiceNo(), "发票号码");
        String invoiceType = normalize(request.invoiceType(), INVOICE_TYPES, "SPECIAL", "发票类型");
        LocalDate invoiceDate = FinSupport.date(request.invoiceDate(), "开票日期");
        String periodNo = YearMonth.from(invoiceDate).toString();
        BigDecimal net = FinSupport.money(request.amountNet());
        if (net.signum() <= 0) {
            throw ApiException.badRequest("不含税金额必须大于 0");
        }
        BigDecimal taxRate;
        String taxCode = text(request.taxCode());
        if (taxCode != null) {
            taxRate = rateOfCode(tenantId, taxCode);
        } else {
            taxRate = rate(request.taxRate() == null ? BigDecimal.ZERO : request.taxRate(), "税率");
        }
        BigDecimal taxAmount = request.taxAmount() == null
                ? FinSupport.money(net.multiply(taxRate)) : FinSupport.money(request.taxAmount());
        if (taxAmount.signum() < 0) {
            throw ApiException.badRequest("税额不能为负数");
        }
        String source = normalize(request.source(), INVOICE_SOURCES, "MANUAL", "发票来源");
        String sourceRef = text(request.sourceRef());
        if (!"MANUAL".equals(source) && sourceRef == null) {
            throw ApiException.badRequest("非手工来源发票必须提供来源单号");
        }
        String id = FinSupport.id("tin");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_tax_invoice (id, tenant_id, direction, invoice_no,
                        invoice_code, invoice_type, invoice_date, period_no, partner_name,
                        partner_tax_no, tax_code, currency, amount_net, tax_rate, tax_amount,
                        total_amount, status, verification_status, verified_at, source, source_ref,
                        remark, created_by, created_by_name, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REGISTERED',
                        'PENDING', NULL, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, direction, invoiceNo,
                    FinSupport.clip(text(request.invoiceCode()), 20), invoiceType, invoiceDate,
                    periodNo, requireText(request.partnerName(), "往来单位名称"),
                    FinSupport.clip(text(request.partnerTaxNo()), 40), taxCode,
                    currency(request.currency()), net, taxRate, taxAmount,
                    FinSupport.money(net.add(taxAmount)), source, sourceRef,
                    FinSupport.clip(text(request.remark()), 500), FinSupport.operatorId(),
                    FinSupport.operatorName(), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("该方向发票已登记：" + invoiceNo);
        }
        audit(tenantId, "FIN_TAX_INVOICE_CREATE", id, "登记" + directionLabel(direction)
                + "发票 " + invoiceNo + "，不含税=" + net + "，税额=" + taxAmount);
        return invoice(id);
    }

    /**
     * 发票查验登记：对已登记发票记录查验结果（PASS/FAIL），同一发票只允许查验一次。
     */
    @Transactional
    public TaxVerification verify(String invoiceId, VerifyInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        InvoiceRow row = requireInvoice(tenantId, invoiceId);
        if ("VOID".equals(row.status())) {
            throw ApiException.conflict("作废发票不能查验：" + row.invoiceNo());
        }
        if (!"PENDING".equals(row.verificationStatus())) {
            throw ApiException.conflict("发票已查验，不能重复查验：" + row.invoiceNo());
        }
        String result = request == null || request.result() == null || request.result().isBlank()
                ? "PASS" : normalize(request.result(), Set.of("PASS", "FAIL"), null, "查验结果");
        String message = FinSupport.clip(request == null || request.message() == null
                ? ("PASS".equals(result) ? "国家税务总局发票查验平台核验通过" : "发票查验未通过")
                : request.message(), 500);
        String id = FinSupport.id("tvr");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_tax_verification (id, tenant_id, invoice_id, invoice_no, result,
                    message, verified_by, verified_by_name, verified_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, invoiceId, row.invoiceNo(), result, message,
                FinSupport.operatorId(), FinSupport.operatorName(), now, now);
        jdbc.update("""
                UPDATE fin_tax_invoice SET verification_status = ?, verified_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND verification_status = 'PENDING'
                """, "PASS".equals(result) ? "VERIFIED" : "FAILED", now, now, tenantId, invoiceId);
        audit(tenantId, "FIN_TAX_INVOICE_VERIFY", invoiceId, "发票查验 " + row.invoiceNo()
                + "，结果=" + result);
        return new TaxVerification(id, invoiceId, row.invoiceNo(), result, message,
                FinSupport.operatorId(), FinSupport.operatorName(), FinSupport.iso(now));
    }

    // ---------------------------------------------------------------- 增值税汇总

    /**
     * 处理相关数据，入参依次为periodNo 入参、状态。
     *
     * @param periodNo periodNo 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public TaxSummaryPage summaries(String periodNo, String status) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(validatePeriod(periodNo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        List<TaxSummary> items = jdbc.query("SELECT " + SUMMARY_COLUMNS + " FROM fin_tax_summary"
                        + where + " ORDER BY period_no DESC", FinTaxService::mapSummary,
                args.toArray()).stream().map(this::toSummary).toList();
        return new TaxSummaryPage(items, items.size());
    }

    /**
     * 处理相关数据，入参依次为summaryId 入参。
     *
     * @param summaryId summaryId 入参
     *
     * @return 相关数据
     */
    public TaxSummary summary(String summaryId) {
        return toSummary(requireSummary(FinSupport.requireTenant(), summaryId));
    }

    /**
     * 生成/刷新增值税汇总：销项-进项得到应纳增值税，按配置税率计算附加税与企业所得税预缴。
     */
    @Transactional
    public TaxSummary generate(GenerateTaxSummaryRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null || request.periodNo() == null || request.periodNo().isBlank()) {
            throw ApiException.badRequest("申报期间不能为空");
        }
        String periodNo = validatePeriod(request.periodNo());
        BigDecimal outputTax = FinSupport.money(taxTotal(tenantId, periodNo, "OUTPUT"));
        BigDecimal inputTax = FinSupport.money(taxTotal(tenantId, periodNo, "INPUT"));
        BigDecimal difference = FinSupport.money(outputTax.subtract(inputTax));
        BigDecimal vatPayable = difference.signum() > 0 ? difference : FinSupport.ZERO;
        BigDecimal carryForward = difference.signum() < 0 ? difference.negate() : FinSupport.ZERO;
        BigDecimal surtaxRate = request.surtaxRate() == null ? defaultRate(defaultSurtaxRate,
                new BigDecimal("0.12")) : rate(request.surtaxRate(), "附加税税率");
        BigDecimal surtax = FinSupport.money(vatPayable.multiply(surtaxRate));
        BigDecimal citRate = request.citRate() == null ? defaultRate(defaultCitRate,
                new BigDecimal("0.25")) : rate(request.citRate(), "企业所得税税率");
        BigDecimal citBase = request.citBase() == null ? FinSupport.ZERO
                : FinSupport.money(request.citBase());
        if (citBase.signum() < 0) {
            throw ApiException.badRequest("企业所得税预缴基数不能为负数");
        }
        BigDecimal cit = FinSupport.money(citBase.multiply(citRate));
        BigDecimal total = FinSupport.sum(vatPayable, FinSupport.sum(surtax, cit));
        Timestamp now = Timestamp.from(Instant.now());

        List<SummaryRow> existing = jdbc.query("SELECT " + SUMMARY_COLUMNS + " FROM fin_tax_summary"
                        + " WHERE tenant_id = ? AND period_no = ?", FinTaxService::mapSummary,
                tenantId, periodNo);
        String summaryId;
        if (existing.isEmpty()) {
            summaryId = FinSupport.id("tsm");
            jdbc.update("""
                    INSERT INTO fin_tax_summary (id, tenant_id, period_no, output_tax, input_tax,
                        vat_payable, credit_carry_forward, surtax_rate, surtax_amount, cit_rate,
                        cit_base, cit_amount, total_payable, paid_amount, status, remark,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'CALCULATED', ?, ?, ?)
                    """, summaryId, tenantId, periodNo, outputTax, inputTax, vatPayable,
                    carryForward, surtaxRate, surtax, citRate, citBase, cit,
                    total, FinSupport.clip(text(request.remark()), 500), now, now);
        } else {
            SummaryRow row = existing.get(0);
            if (!"CALCULATED".equals(row.status()) && !"DRAFT".equals(row.status())) {
                throw ApiException.conflict("该期间已申报或已缴款，不能重新生成："
                        + row.periodNo() + "，当前状态：" + row.status());
            }
            if (FinSupport.money(row.paidAmount()).compareTo(total) > 0) {
                throw ApiException.conflict("已缴金额大于重新计算的应纳税额，不能刷新");
            }
            summaryId = row.id();
            jdbc.update("""
                    UPDATE fin_tax_summary SET output_tax = ?, input_tax = ?, vat_payable = ?,
                        credit_carry_forward = ?, surtax_rate = ?, surtax_amount = ?, cit_rate = ?,
                        cit_base = ?, cit_amount = ?, total_payable = ?, remark = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, outputTax, inputTax, vatPayable, carryForward, surtaxRate, surtax, citRate,
                    citBase, cit, total, FinSupport.clip(text(request.remark()), 500), now,
                    tenantId, summaryId);
        }
        audit(tenantId, "FIN_TAX_SUMMARY_GENERATE", summaryId, "生成增值税汇总 " + periodNo
                + "，销项=" + outputTax + "，进项=" + inputTax + "，应纳增值税=" + vatPayable
                + "，附加税=" + surtax + "，企业所得税=" + cit);
        return summary(summaryId);
    }

    /**
     * 纳税申报：CALCULATED → FILED，生成附加税与企业所得税计提凭证并登记税务台账，
     * 发布 {@code fl.fin.tax.filed.v1}；重复申报返回 409，不会重复投递事件。
     */
    @Transactional
    public TaxSummary file(String summaryId, FinDtos.ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        SummaryRow row = requireSummary(tenantId, summaryId);
        if (!"CALCULATED".equals(row.status()) && !"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有待申报汇总可以申报，当前状态：" + row.status());
        }
        String currency = FinSupport.DEFAULT_CURRENCY;
        BigDecimal surtax = FinSupport.money(row.surtaxAmount());
        BigDecimal cit = FinSupport.money(row.citAmount());
        BigDecimal accrual = FinSupport.sum(surtax, cit);
        String summaryText = "纳税申报 " + row.periodNo();
        String voucherId = null;
        String voucherNo = null;
        if (accrual.signum() > 0) {
            List<SubledgerLine> lines = new ArrayList<>();
            if (surtax.signum() > 0) {
                lines.add(new SubledgerLine(SURTAX_ACCOUNT, summaryText, surtax, FinSupport.ZERO,
                        null));
            }
            if (cit.signum() > 0) {
                lines.add(new SubledgerLine(CIT_ACCOUNT, summaryText, cit, FinSupport.ZERO, null));
            }
            lines.add(new SubledgerLine(TAX_PAYABLE_ACCOUNT, summaryText, FinSupport.ZERO, accrual,
                    null));
            var voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_SUMMARY,
                    row.id(), summaryText,
                    "增值税 " + row.vatPayable().toPlainString() + "，附加税 "
                            + surtax.toPlainString() + "，企业所得税 " + cit.toPlainString()
                            + (request == null || request.comment() == null
                            ? "" : "；" + request.comment()),
                    currency, YearMonth.parse(row.periodNo()).atEndOfMonth(), lines);
            voucherId = voucher.id();
            voucherNo = voucher.voucherNo();
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_tax_summary SET status = 'FILED', voucher_id = ?, voucher_no = ?,
                    filed_by = ?, filed_by_name = ?, filed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('CALCULATED', 'DRAFT')
                """, voucherId, voucherNo, FinSupport.operatorId(), FinSupport.operatorName(), now,
                now, tenantId, summaryId);
        if (updated == 0) {
            throw ApiException.conflict("申报状态已变化，请刷新后重试");
        }
        appendLedger(tenantId, row.periodNo(), "VAT", "CREDIT", row.vatPayable(), SOURCE_SUMMARY,
                row.id(), "增值税申报", now);
        appendLedger(tenantId, row.periodNo(), "SURTAX", "CREDIT", surtax, SOURCE_SUMMARY,
                row.id(), "附加税申报", now);
        appendLedger(tenantId, row.periodNo(), "CIT", "CREDIT", cit, SOURCE_SUMMARY, row.id(),
                "企业所得税预缴申报", now);

        SummaryRow filed = requireSummary(tenantId, summaryId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("summaryId", filed.id());
        payload.put("tenantId", tenantId);
        payload.put("periodNo", filed.periodNo());
        payload.put("outputTax", filed.outputTax());
        payload.put("inputTax", filed.inputTax());
        payload.put("vatPayable", filed.vatPayable());
        payload.put("surtaxAmount", filed.surtaxAmount());
        payload.put("citAmount", filed.citAmount());
        payload.put("totalPayable", filed.totalPayable());
        payload.put("status", filed.status());
        payload.put("voucherId", filed.voucherId());
        payload.put("voucherNo", filed.voucherNo());
        payload.put("filedBy", filed.filedBy());
        payload.put("filedAt", FinSupport.iso(filed.filedAt()));
        eventPublisher.publish(FinTopics.TAX_FILED, FinTopics.TAX_FILED, payload);
        audit(tenantId, "FIN_TAX_SUMMARY_FILE", summaryId, "纳税申报 " + filed.periodNo()
                + "，应纳增值税=" + filed.vatPayable() + "，附加税=" + filed.surtaxAmount()
                + "，企业所得税=" + filed.citAmount()
                + (voucherNo == null ? "" : "，计提凭证=" + voucherNo));
        return summary(summaryId);
    }

    // ---------------------------------------------------------------- 税款缴纳

    public TaxPaymentPage payments(String summaryId, String periodNo, String status, String page,
                                   String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (summaryId != null && !summaryId.isBlank()) {
            where.append(" AND summary_id = ?");
            args.add(summaryId.trim());
        }
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(validatePeriod(periodNo));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_tax_payment" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TaxPayment> items = jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM fin_tax_payment"
                        + where + " ORDER BY payment_date DESC, payment_no DESC LIMIT ? OFFSET ?",
                FinTaxService::mapPayment, pageArgs.toArray()).stream()
                .map(this::toPayment).toList();
        return new TaxPaymentPage(items, total == null ? 0 : total, currentPage, pageSize,
                paymentStatusCounts(tenantId));
    }

    /**
     * 处理支付，入参依次为支付。
     *
     * @param paymentId 支付
     *
     * @return 支付
     */
    public TaxPayment payment(String paymentId) {
        return toPayment(requirePayment(FinSupport.requireTenant(), paymentId));
    }

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public TaxPayment createPayment(CreateTaxPaymentRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        SummaryRow summary = requireSummary(tenantId, requireText(request.summaryId(), "纳税汇总"));
        if (!"FILED".equals(summary.status()) && !"PARTIALLY_PAID".equals(summary.status())) {
            throw ApiException.conflict("只有已申报汇总可以缴款，当前状态：" + summary.status());
        }
        String taxType = normalize(request.taxType(), TAX_TYPES, null, "税种");
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("缴款金额必须大于 0");
        }
        BigDecimal typeAmount = switch (taxType) {
            case "VAT" -> FinSupport.money(summary.vatPayable());
            case "SURTAX" -> FinSupport.money(summary.surtaxAmount());
            default -> FinSupport.money(summary.citAmount());
        };
        BigDecimal typePaid = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_tax_payment
                WHERE tenant_id = ? AND summary_id = ? AND tax_type = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, summary.id(), taxType);
        BigDecimal typeRemaining = FinSupport.money(typeAmount.subtract(
                FinSupport.money(typePaid)));
        if (amount.compareTo(typeRemaining) > 0) {
            throw ApiException.unprocessable("缴款金额超过该税种未缴余额：" + taxType
                    + " 未缴=" + typeRemaining + "，本次=" + amount);
        }
        String method = normalize(request.method(), PAYMENT_METHODS, "BANK", "缴款方式");
        LocalDate paymentDate = FinSupport.date(request.paymentDate(), "缴款日期");
        String id = FinSupport.id("tpay");
        String paymentNo = nextPaymentNo(tenantId, paymentDate);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_tax_payment (id, tenant_id, payment_no, summary_id, period_no,
                        tax_type, amount, payment_date, method, reference_no, status, remark,
                        created_by, created_by_name, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                    """, id, tenantId, paymentNo, summary.id(), summary.periodNo(), taxType,
                    amount, paymentDate, method,
                    FinSupport.clip(text(request.referenceNo()), 64),
                    FinSupport.clip(text(request.remark()), 500), FinSupport.operatorId(),
                    FinSupport.operatorName(), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("缴款单号生成冲突，请重试");
        }
        audit(tenantId, "FIN_TAX_PAYMENT_CREATE", id, "登记税款缴纳 " + paymentNo
                + "，期间=" + summary.periodNo() + "，税种=" + taxType + "，金额=" + amount);
        return payment(id);
    }

    /**
     * 缴款确认：DRAFT → CONFIRMED，生成“借应交税费、贷银行存款”凭证并登记台账借方，
     * 回写汇总已缴金额与状态（PAID / PARTIALLY_PAID）。
     */
    @Transactional
    public TaxPayment confirmPayment(String paymentId, FinDtos.ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        PaymentRow row = requirePayment(tenantId, paymentId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿缴款单可以确认，当前状态：" + row.status());
        }
        SummaryRow summary = requireSummary(tenantId, row.summaryId());
        BigDecimal paid = FinSupport.sum(summary.paidAmount(), row.amount());
        BigDecimal total = FinSupport.money(summary.totalPayable());
        if (paid.compareTo(total) > 0) {
            throw ApiException.unprocessable("累计缴款超过应纳税额，请检查缴款明细");
        }
        String summaryText = "税款缴纳 " + row.paymentNo() + "（" + row.taxType() + "）";
        var voucher = voucherService.createSubledgerVoucher(tenantId, SOURCE_PAYMENT, row.id(),
                summaryText,
                "期间 " + row.periodNo() + "，税种 " + row.taxType()
                        + (request == null || request.comment() == null
                        ? "" : "；" + request.comment()),
                FinSupport.DEFAULT_CURRENCY, row.paymentDate(),
                List.of(new SubledgerLine(TAX_PAYABLE_ACCOUNT, summaryText, row.amount(),
                                FinSupport.ZERO, null),
                        new SubledgerLine(BANK_ACCOUNT, summaryText, FinSupport.ZERO, row.amount(),
                                null)));
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_tax_payment SET status = 'CONFIRMED', voucher_id = ?, voucher_no = ?,
                    paid_by = ?, paid_by_name = ?, paid_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, voucher.id(), voucher.voucherNo(), FinSupport.operatorId(),
                FinSupport.operatorName(), now, now, tenantId, paymentId);
        if (updated == 0) {
            throw ApiException.conflict("缴款单状态已变化，请刷新后重试");
        }
        String summaryStatus = paid.compareTo(total) >= 0 ? "PAID" : "PARTIALLY_PAID";
        jdbc.update("""
                UPDATE fin_tax_summary SET paid_amount = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, paid, summaryStatus, now, tenantId, summary.id());
        appendLedger(tenantId, row.periodNo(), row.taxType(), "DEBIT", row.amount(),
                SOURCE_PAYMENT, row.id(), "税款缴纳", now);
        audit(tenantId, "FIN_TAX_PAYMENT_CONFIRM", paymentId, "税款缴纳确认 " + row.paymentNo()
                + "，金额=" + row.amount() + "，凭证=" + voucher.voucherNo()
                + "，汇总状态=" + summaryStatus);
        return payment(paymentId);
    }

    // ---------------------------------------------------------------- 税务台账

    /**
     * 处理相关数据，入参依次为periodNo 入参、个税。
     *
     * @param periodNo periodNo 入参
     *
     * @param taxType 个税
     *
     * @return 相关数据
     */
    public TaxLedgerReport ledger(String periodNo, String taxType) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(validatePeriod(periodNo));
        }
        if (taxType != null && !taxType.isBlank()) {
            where.append(" AND tax_type = ?");
            args.add(normalize(taxType, TAX_TYPES, null, "税种"));
        }
        List<TaxLedgerItem> items = jdbc.query("""
                        SELECT id, period_no, tax_type, direction, amount, balance_amount,
                               source_type, source_ref, description, occurred_at
                        FROM fin_tax_ledger""" + where + " ORDER BY occurred_at, id",
                (rs, index) -> new TaxLedgerItem(rs.getString("id"), rs.getString("period_no"),
                        rs.getString("tax_type"), rs.getString("direction"),
                        rs.getBigDecimal("amount"), rs.getBigDecimal("balance_amount"),
                        rs.getString("source_type"), rs.getString("source_ref"),
                        rs.getString("description"), FinSupport.iso(rs.getTimestamp("occurred_at"))),
                args.toArray());
        Map<String, BigDecimal> balances = new LinkedHashMap<>();
        jdbc.query("""
                SELECT tax_type, COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE 0 END), 0)
                       - COALESCE(SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE 0 END), 0)
                           AS balance
                FROM fin_tax_ledger WHERE tenant_id = ? GROUP BY tax_type
                """, rs -> {
            balances.put(rs.getString("tax_type"), FinSupport.money(rs.getBigDecimal("balance")));
        }, tenantId);
        return new TaxLedgerReport(periodNo, items.size(), balances, items);
    }

    // ---------------------------------------------------------------- 内部

    private void appendLedger(String tenantId, String periodNo, String taxType, String direction,
                              BigDecimal amount, String sourceType, String sourceRef,
                              String description, Timestamp now) {
        BigDecimal value = FinSupport.money(amount);
        if (value.signum() == 0) {
            return;
        }
        BigDecimal previous = currentBalance(tenantId, taxType);
        BigDecimal balance = "CREDIT".equals(direction) ? FinSupport.sum(previous, value)
                : FinSupport.money(previous.subtract(value));
        jdbc.update("""
                INSERT INTO fin_tax_ledger (id, tenant_id, period_no, tax_type, direction, amount,
                    balance_amount, source_type, source_ref, description, occurred_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, FinSupport.id("tlg"), tenantId, periodNo, taxType, direction, value, balance,
                sourceType, sourceRef, FinSupport.clip(description, 200), now, now);
    }

    private BigDecimal currentBalance(String tenantId, String taxType) {
        BigDecimal balance = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE 0 END), 0)
                       - COALESCE(SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE 0 END), 0)
                FROM fin_tax_ledger WHERE tenant_id = ? AND tax_type = ?
                """, BigDecimal.class, tenantId, taxType);
        return FinSupport.money(balance);
    }

    private BigDecimal taxTotal(String tenantId, String periodNo, String direction) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(tax_amount), 0) FROM fin_tax_invoice
                WHERE tenant_id = ? AND period_no = ? AND direction = ? AND status <> 'VOID'
                """, BigDecimal.class, tenantId, periodNo, direction);
        return total == null ? FinSupport.ZERO : total;
    }

    private Map<String, BigDecimal> invoiceTotals(StringBuilder where, List<Object> args) {
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        jdbc.query("""
                SELECT COALESCE(SUM(CASE WHEN direction = 'OUTPUT' THEN tax_amount ELSE 0 END), 0)
                           AS output_tax,
                       COALESCE(SUM(CASE WHEN direction = 'INPUT' THEN tax_amount ELSE 0 END), 0)
                           AS input_tax,
                       COALESCE(SUM(amount_net), 0) AS net_amount
                FROM fin_tax_invoice""" + where, rs -> {
            totals.put("outputTax", FinSupport.money(rs.getBigDecimal("output_tax")));
            totals.put("inputTax", FinSupport.money(rs.getBigDecimal("input_tax")));
            totals.put("netAmount", FinSupport.money(rs.getBigDecimal("net_amount")));
        }, args.toArray());
        totals.putIfAbsent("outputTax", FinSupport.ZERO);
        totals.putIfAbsent("inputTax", FinSupport.ZERO);
        totals.putIfAbsent("netAmount", FinSupport.ZERO);
        return totals;
    }

    private Map<String, Integer> invoiceStatusCounts(String tenantId, String direction,
                                                     String periodNo) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("REGISTERED", "VOID")) {
            counts.put(status, 0);
        }
        StringBuilder sql = new StringBuilder("SELECT status, COUNT(*) total FROM fin_tax_invoice"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            sql.append(" AND direction = ?");
            args.add(direction.trim().toUpperCase());
        }
        if (periodNo != null && !periodNo.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        sql.append(" GROUP BY status");
        jdbc.query(sql.toString(), rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, args.toArray());
        return counts;
    }

    private Map<String, Integer> paymentStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "CONFIRMED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_tax_payment WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private BigDecimal rateOfCode(String tenantId, String code) {
        List<BigDecimal> rates = jdbc.queryForList("""
                SELECT rate FROM fin_tax_rate
                WHERE tenant_id = ? AND UPPER(code) = ? AND status = 'ACTIVE'
                """, BigDecimal.class, tenantId, code.trim().toUpperCase());
        if (rates.isEmpty()) {
            throw ApiException.unprocessable("税率税码不存在或已停用：" + code);
        }
        return rates.get(0);
    }

    private InvoiceRow requireInvoice(String tenantId, String invoiceId) {
        return jdbc.query("SELECT " + INVOICE_COLUMNS + " FROM fin_tax_invoice"
                                + " WHERE tenant_id = ? AND id = ?", FinTaxService::mapInvoice,
                        tenantId, invoiceId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("发票不存在：" + invoiceId));
    }

    private SummaryRow requireSummary(String tenantId, String summaryId) {
        return jdbc.query("SELECT " + SUMMARY_COLUMNS + " FROM fin_tax_summary"
                                + " WHERE tenant_id = ? AND id = ?", FinTaxService::mapSummary,
                        tenantId, summaryId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("纳税汇总不存在：" + summaryId));
    }

    private PaymentRow requirePayment(String tenantId, String paymentId) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM fin_tax_payment"
                                + " WHERE tenant_id = ? AND id = ?", FinTaxService::mapPayment,
                        tenantId, paymentId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("缴款单不存在：" + paymentId));
    }

    private String nextPaymentNo(String tenantId, LocalDate date) {
        String prefix = "TAX-" + DateTimeFormatter.ofPattern("yyyyMM").format(date) + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_tax_payment"
                + " WHERE tenant_id = ? AND payment_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        int sequence = (count == null ? 0 : count) + 1;
        return prefix + String.format("%04d", sequence);
    }

    private TaxInvoice toInvoice(InvoiceRow row) {
        return new TaxInvoice(row.id(), row.direction(), row.invoiceNo(), row.invoiceCode(),
                row.invoiceType(), row.invoiceDate().toString(), row.periodNo(), row.partnerName(),
                row.partnerTaxNo(), row.taxCode(), row.currency(), row.amountNet(), row.taxRate(),
                row.taxAmount(), row.totalAmount(), row.status(), row.verificationStatus(),
                FinSupport.iso(row.verifiedAt()), row.source(), row.sourceRef(), row.remark(),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private TaxSummary toSummary(SummaryRow row) {
        return new TaxSummary(row.id(), row.periodNo(), row.outputTax(), row.inputTax(),
                row.vatPayable(), row.creditCarryForward(), row.surtaxRate(), row.surtaxAmount(),
                row.citRate(), row.citBase(), row.citAmount(), row.totalPayable(),
                row.paidAmount(), row.status(), row.voucherId(), row.voucherNo(), row.remark(),
                row.filedBy(), row.filedByName(), FinSupport.iso(row.filedAt()),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private TaxPayment toPayment(PaymentRow row) {
        return new TaxPayment(row.id(), row.paymentNo(), row.summaryId(), row.periodNo(),
                row.taxType(), row.amount(), row.paymentDate().toString(), row.method(),
                row.referenceNo(), row.status(), row.voucherId(), row.voucherNo(), row.remark(),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private static String directionLabel(String direction) {
        return "OUTPUT".equals(direction) ? "销项" : "进项";
    }

    private static String validatePeriod(String value) {
        String period = requireText(value, "期间");
        var matcher = PERIOD.matcher(period);
        if (!matcher.matches()) {
            throw ApiException.badRequest("期间必须为 YYYY-MM 格式：" + value);
        }
        try {
            YearMonth.parse(period);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("期间必须为 YYYY-MM 格式：" + value);
        }
        int month = Integer.parseInt(matcher.group(2));
        if (month < 1 || month > 12) {
            throw ApiException.badRequest("期间月份非法：" + value);
        }
        return period;
    }

    private static BigDecimal rate(BigDecimal value, String field) {
        if (value == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        BigDecimal normalized = value.setScale(6, RoundingMode.HALF_UP);
        if (normalized.signum() < 0 || normalized.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest(field + "取值范围为 0-1：" + value);
        }
        return normalized;
    }

    private static BigDecimal defaultRate(BigDecimal configured, BigDecimal fallback) {
        return configured == null ? fallback : configured;
    }

    private static String normalize(String value, Set<String> allowed, String fallback,
                                    String field) {
        if (value == null || value.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            throw ApiException.badRequest(field + "不能为空");
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw ApiException.badRequest(field + "取值非法：" + value);
        }
        return normalized;
    }

    private static String currency(String value) {
        if (value == null || value.isBlank()) {
            return FinSupport.DEFAULT_CURRENCY;
        }
        String code = value.trim().toUpperCase();
        if (!code.matches("[A-Z]{3}")) {
            throw ApiException.badRequest("币种必须为 3 位字母代码：" + value);
        }
        return code;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "fin_tax",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static TaxRate mapRate(ResultSet rs, int index) throws SQLException {
        Date effective = rs.getDate("effective_from");
        return new TaxRate(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("tax_type"), rs.getBigDecimal("rate"), rs.getString("scope"),
                rs.getString("status"), effective == null ? null : effective.toLocalDate().toString(),
                rs.getString("remark"), FinSupport.iso(rs.getTimestamp("created_at")));
    }

    private static InvoiceRow mapInvoice(ResultSet rs, int index) throws SQLException {
        return new InvoiceRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("direction"), rs.getString("invoice_no"),
                rs.getString("invoice_code"), rs.getString("invoice_type"),
                rs.getDate("invoice_date").toLocalDate(), rs.getString("period_no"),
                rs.getString("partner_name"), rs.getString("partner_tax_no"),
                rs.getString("tax_code"), rs.getString("currency"), rs.getBigDecimal("amount_net"),
                rs.getBigDecimal("tax_rate"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total_amount"), rs.getString("status"),
                rs.getString("verification_status"), rs.getTimestamp("verified_at"),
                rs.getString("source"), rs.getString("source_ref"), rs.getString("remark"),
                rs.getString("created_by"), rs.getString("created_by_name"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static SummaryRow mapSummary(ResultSet rs, int index) throws SQLException {
        return new SummaryRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("period_no"), rs.getBigDecimal("output_tax"),
                rs.getBigDecimal("input_tax"), rs.getBigDecimal("vat_payable"),
                rs.getBigDecimal("credit_carry_forward"), rs.getBigDecimal("surtax_rate"),
                rs.getBigDecimal("surtax_amount"), rs.getBigDecimal("cit_rate"),
                rs.getBigDecimal("cit_base"), rs.getBigDecimal("cit_amount"),
                rs.getBigDecimal("total_payable"), rs.getBigDecimal("paid_amount"),
                rs.getString("status"), rs.getString("voucher_id"), rs.getString("voucher_no"),
                rs.getString("remark"), rs.getString("filed_by"), rs.getString("filed_by_name"),
                rs.getTimestamp("filed_at"), rs.getTimestamp("created_at"),
                rs.getTimestamp("updated_at"));
    }

    private static PaymentRow mapPayment(ResultSet rs, int index) throws SQLException {
        return new PaymentRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("payment_no"), rs.getString("summary_id"),
                rs.getString("period_no"), rs.getString("tax_type"), rs.getBigDecimal("amount"),
                rs.getDate("payment_date").toLocalDate(), rs.getString("method"),
                rs.getString("reference_no"), rs.getString("status"), rs.getString("voucher_id"),
                rs.getString("voucher_no"), rs.getString("remark"), rs.getString("created_by"),
                rs.getString("created_by_name"), rs.getString("paid_by"),
                rs.getString("paid_by_name"), rs.getTimestamp("paid_at"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }
}
