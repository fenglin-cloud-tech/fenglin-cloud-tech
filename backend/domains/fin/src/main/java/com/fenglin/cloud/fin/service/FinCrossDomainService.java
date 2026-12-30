package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinArapDtos;
import com.fenglin.cloud.fin.dto.FinArapDtos.AllocationLineRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.AllocationRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceipt;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateApInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArReceiptRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckResult;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.ExecutionRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.BudgetCommitRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.BudgetCommitResult;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.OrderInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.OrderLine;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.OrderReceiptRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;

/**
 * 跨域资金链路服务（C4/C6/C7 + SCM→AP）：
 * <ul>
 *   <li>CRM 销售订单 → 应收发票 / 收款核销（内部 API，按来源单据幂等）；</li>
 *   <li>GRC 合同生效 → 应收计划；</li>
 *   <li>PM 成本/收入 → 项目维度凭证；</li>
 *   <li>SCM 采购入库 → 应付发票登记；</li>
 *   <li>预算占用与释放（费用/采购/合同提交时强控）。</li>
 * </ul>
 *
 * <p>所有入口都按 {@code (tenant, source, source_ref)} 或 {@code (businessType, businessId)}
 * 幂等，重复投递不会重复开票、重复记账或重复占用预算。</p>
 */
@Service
public class FinCrossDomainService {

    private static final Logger log = LoggerFactory.getLogger(FinCrossDomainService.class);

    private static final Map<String, String> DEFAULT_COST_DEBIT = Map.of(
            "LABOR", "6601",
            "EXPENSE", "6602",
            "PURCHASE", "1401",
            "OTHER", "6603");

    private static final Map<String, String> DEFAULT_COST_CREDIT = Map.of(
            "LABOR", "2211",
            "EXPENSE", "2241",
            "PURCHASE", "2202",
            "OTHER", "2241");

    private final JdbcTemplate jdbc;
    private final FinPartyService partyService;
    private final FinReceivableService receivableService;
    private final FinPayableService payableService;
    private final FinBudgetService budgetService;
    private final FinVoucherService voucherService;
    private final DomainEventPublisher eventPublisher;

    public FinCrossDomainService(JdbcTemplate jdbc, FinPartyService partyService,
                                 FinReceivableService receivableService,
                                 FinPayableService payableService, FinBudgetService budgetService,
                                 FinVoucherService voucherService,
                                 DomainEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.partyService = partyService;
        this.receivableService = receivableService;
        this.payableService = payableService;
        this.budgetService = budgetService;
        this.voucherService = voucherService;
        this.eventPublisher = eventPublisher;
    }

    // ---------------------------------------------------------------- C4 CRM → 应收

    /**
     * 处理发票订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票订单
     */
    @Transactional
    public ArInvoice invoiceFromOrder(OrderInvoiceRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null || FinSupport.text(request.orderId()) == null) {
            throw ApiException.badRequest("orderId 不能为空");
        }
        String invoiceNo = FinSupport.text(request.invoiceNo());
        if (invoiceNo == null) {
            throw ApiException.badRequest("invoiceNo 不能为空");
        }
        String sourceRef = "crm-order:" + request.orderId() + ":invoice:" + invoiceNo;
        ArInvoice existing = findArInvoice(tenantId, "CRM_ORDER", sourceRef);
        if (existing != null) {
            return existing;
        }
        FinPartyService.PartnerRow customer = resolveCustomer(tenantId, request.customerId(),
                request.customerCode());
        BigDecimal amountNet = amountNet(request.lines(), request.taxRate());
        BigDecimal taxRate = rate(request.taxRate());
        BigDecimal taxAmount = amountNet.multiply(taxRate).setScale(4, RoundingMode.HALF_UP);
        CreateArInvoiceRequest create = new CreateArInvoiceRequest(
                request.invoiceDate(), request.dueDate(), customer.id(), "CRM_ORDER", sourceRef,
                null, null, amountNet, taxRate, taxAmount,
                request.description() == null
                        ? "CRM 销售订单 " + FinSupport.text(request.orderNo()) + " 开票"
                        : request.description());
        ArInvoice invoice = receivableService.createInvoice(create);
        return receivableService.issue(invoice.id(),
                new FinArapDtos.IssueInvoiceRequest(request.overrideCreditLimit(), "CRM 订单开票"));
    }

    /**
     * 处理订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public ArReceipt receiptFromOrder(OrderReceiptRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null || FinSupport.text(request.orderId()) == null) {
            throw ApiException.badRequest("orderId 不能为空");
        }
        String paymentNo = FinSupport.text(request.paymentNo());
        if (paymentNo == null) {
            throw ApiException.badRequest("paymentNo 不能为空");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id FROM fin_ar_receipt
                WHERE tenant_id = ? AND reference_no = ? ORDER BY created_at
                """, tenantId, paymentNo);
        if (!existing.isEmpty()) {
            return receivableService.receipt(String.valueOf(existing.get(0).get("id")));
        }
        FinPartyService.PartnerRow customer = resolveCustomer(tenantId, request.customerId(),
                request.customerCode());
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("收款金额必须大于 0");
        }
        String paidDate = FinSupport.text(request.paidAt());
        if (paidDate.length() > 10) {
            paidDate = paidDate.substring(0, 10);
        }
        ArReceipt receipt = receivableService.createReceipt(new CreateArReceiptRequest(
                paidDate, customer.id(), amount, mapMethod(request.method()), paymentNo,
                null, request.remark() == null
                        ? "CRM 销售订单 " + FinSupport.text(request.orderNo()) + " 回款"
                        : request.remark()));
        receivableService.confirmReceipt(receipt.id(), new ActionRequest("CRM 订单回款"));
        List<String> invoiceIds = request.invoiceIds() == null ? List.of()
                : request.invoiceIds().stream().filter(id -> id != null && !id.isBlank()).toList();
        if (!invoiceIds.isEmpty()) {
            List<AllocationLineRequest> lines = new ArrayList<>();
            BigDecimal remaining = amount;
            for (String invoiceId : invoiceIds) {
                if (remaining.signum() <= 0) {
                    break;
                }
                ArInvoice invoice = receivableService.invoice(invoiceId);
                BigDecimal allocate = remaining.min(invoice.outstandingAmount());
                if (allocate.signum() > 0) {
                    lines.add(new AllocationLineRequest(invoiceId, allocate));
                    remaining = remaining.subtract(allocate);
                }
            }
            if (!lines.isEmpty()) {
                receivableService.allocate(receipt.id(),
                        new AllocationRequest(lines, "CRM 订单回款核销"));
            }
        }
        return receivableService.receipt(receipt.id());
    }

    private ArInvoice findArInvoice(String tenantId, String source, String sourceRef) {
        return jdbc.query("SELECT id FROM fin_ar_invoice WHERE tenant_id = ? AND source = ?"
                        + " AND source_ref = ?", (rs, i) -> rs.getString(1), tenantId, source,
                sourceRef).stream().findFirst().map(receivableService::invoice).orElse(null);
    }

    private BigDecimal amountNet(List<OrderLine> lines, BigDecimal taxRate) {
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest("开票明细不能为空");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (OrderLine line : lines) {
            if (line == null || line.quantity() == null || line.unitPrice() == null) {
                throw ApiException.badRequest("开票明细缺少数量或单价");
            }
            total = total.add(line.quantity().multiply(line.unitPrice()));
        }
        BigDecimal net = total.setScale(4, RoundingMode.HALF_UP);
        if (net.signum() <= 0) {
            throw ApiException.badRequest("开票金额必须大于 0");
        }
        return net;
    }

    private static BigDecimal rate(BigDecimal value) {
        BigDecimal rate = value == null ? new BigDecimal("0.13") : value;
        if (rate.compareTo(BigDecimal.ONE) > 0) {
            rate = rate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        }
        return rate;
    }

    private static String mapMethod(String method) {
        String value = method == null ? "" : method.trim().toUpperCase();
        if (value.contains("CASH")) {
            return "CASH";
        }
        if (value.contains("BANK") || value.contains("TRANSFER") || value.isEmpty()) {
            return "BANK";
        }
        return "OTHER";
    }

    /**
     * 客户映射：优先 CRM 账户 ID（external_ref.crmAccountId），其次客户编码；
     * 缺失映射返回 422，禁止按名称模糊匹配。
     */
    FinPartyService.PartnerRow resolveCustomer(String tenantId, String customerRef,
                                               String customerCode) {
        String id = FinSupport.text(customerRef);
        String code = FinSupport.text(customerCode);
        if (id != null) {
            String external = "{\"crmAccountId\":\"" + id + "\"}";
            List<String> found = jdbc.query("""
                            SELECT id FROM fin_business_partner
                            WHERE tenant_id = ? AND partner_type IN ('CUSTOMER', 'BOTH')
                              AND (id = ? OR external_ref = ?)
                            """, (rs, i) -> rs.getString(1), tenantId, id, external);
            if (!found.isEmpty()) {
                return partyService.require(tenantId, found.get(0), "CUSTOMER");
            }
        }
        if (code != null) {
            FinPartyService.PartnerRow row = partyService.findByCode(tenantId, code);
            if (row != null && ("CUSTOMER".equals(row.type()) || "BOTH".equals(row.type()))) {
                return partyService.require(tenantId, row.id(), "CUSTOMER");
            }
        }
        throw ApiException.unprocessable("未找到客户映射，请先在 FIN 建立客商或同步主数据"
                + "（customerRef=" + customerRef + ", customerCode=" + customerCode
                + "），错误码 FL110604");
    }

    FinPartyService.PartnerRow resolveSupplier(String tenantId, String supplierRef,
                                               String supplierCode) {
        String id = FinSupport.text(supplierRef);
        if (id != null) {
            List<String> found = jdbc.query("""
                            SELECT id FROM fin_business_partner
                            WHERE tenant_id = ? AND partner_type IN ('SUPPLIER', 'BOTH')
                              AND (id = ? OR external_ref LIKE ?)
                            """, (rs, i) -> rs.getString(1), tenantId, id, "%" + id + "%");
            if (!found.isEmpty()) {
                return partyService.require(tenantId, found.get(0), "SUPPLIER");
            }
        }
        String code = FinSupport.text(supplierCode);
        if (code != null) {
            FinPartyService.PartnerRow row = partyService.findByCode(tenantId, code);
            if (row != null && ("SUPPLIER".equals(row.type()) || "BOTH".equals(row.type()))) {
                return partyService.require(tenantId, row.id(), "SUPPLIER");
            }
        }
        throw ApiException.unprocessable("未找到供应商映射，请先在 FIN 建立客商或同步主数据"
                + "（supplierRef=" + supplierRef + ", supplierCode=" + supplierCode + "）");
    }

    // ---------------------------------------------------------------- 预算占用 / 释放

    /**
     * 处理预算，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 预算
     */
    @Transactional
    public BudgetCommitResult commitBudget(BudgetCommitRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null || FinSupport.text(request.businessType()) == null
                || FinSupport.text(request.businessId()) == null) {
            throw ApiException.badRequest("businessType 与 businessId 不能为空");
        }
        BudgetCheckResult check = budgetService.check(new BudgetCheckRequest(
                request.accountCode(), request.legalEntity(), request.department(),
                request.costCenter(), request.project(), request.periodNo(), request.amount()));
        if (!check.budgetFound()) {
            log.debug("[fin-budget] 未找到预算，按无预算控制放行 business={}:{}",
                    request.businessType(), request.businessId());
            return new BudgetCommitResult(null, null, null, check.periodNo(),
                    FinSupport.money(request.amount()), check.availableAmount());
        }
        var execution = budgetService.recordExecution(check.budgetId(),
                new ExecutionRequest(check.itemId(), "COMMITTED", request.amount(),
                        check.periodNo(), request.businessType(), request.businessId(),
                        request.businessNo(), null,
                        request.description() == null ? "跨域提交预算占用" : request.description()));
        BigDecimal availableAfter = FinSupport.money(
                check.availableAmount().subtract(FinSupport.money(request.amount())));
        return new BudgetCommitResult(check.budgetId(), check.itemId(), execution.id(),
                execution.periodNo(), execution.amount(), availableAfter);
    }

    /**
     * 处理预算，入参依次为businessType 入参、businessId 入参、变更原因。
     *
     * @param businessType businessType 入参
     *
     * @param businessId businessId 入参
     *
     * @param reason 变更原因
     *
     * @return 预算
     */
    @Transactional
    public int releaseBudget(String businessType, String businessId, String reason) {
        String tenantId = FinSupport.requireTenant();
        if (FinSupport.text(businessType) == null || FinSupport.text(businessId) == null) {
            throw ApiException.badRequest("businessType 与 businessId 不能为空");
        }
        int removed = jdbc.update("""
                DELETE FROM fin_budget_execution
                WHERE tenant_id = ? AND business_type = ? AND business_id = ?
                  AND execution_type = 'COMMITTED'
                """, tenantId, businessType.trim(), businessId.trim());
        if (removed > 0) {
            log.info("[fin-budget] 释放预算占用 {} 条，business={}:{}，原因={}", removed,
                    businessType, businessId, reason);
        }
        return removed;
    }

    // ---------------------------------------------------------------- C6 GRC 合同 → 应收计划

    @Transactional
    public Map<String, Object> applyContractEffective(String tenantId, String eventId,
                                                      Map<String, Object> payload) {
        String contractId = FinSupport.text(payload.get("contractId"));
        if (contractId.isBlank()) {
            throw new IllegalArgumentException("合同生效事件缺少 contractId");
        }
        String revision = FinSupport.text(payload.get("revision"));
        String sourceRef = "grc-contract:" + contractId + ":effective:"
                + (revision.isBlank() ? "1" : revision);
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, status FROM fin_ar_plan
                WHERE tenant_id = ? AND source = 'GRC_CONTRACT' AND source_ref = ?
                """, tenantId, sourceRef);
        if (!existing.isEmpty()) {
            return Map.of("planId", String.valueOf(existing.get(0).get("id")), "duplicated", true);
        }
        BigDecimal amount = FinSupport.decimal(payload.get("amount"), "合同金额");
        BigDecimal taxRate = payload.get("taxRate") == null
                ? new BigDecimal("0.13") : rate(FinSupport.decimal(payload.get("taxRate"), "税率"));
        String paymentTerms = FinSupport.text(payload.get("paymentTerms"));
        String currency = payload.get("currency") == null ? "CNY"
                : String.valueOf(payload.get("currency"));
        LocalDate effectiveAt = payload.get("effectiveAt") == null ? LocalDate.now()
                : LocalDate.parse(String.valueOf(payload.get("effectiveAt")).substring(0, 10));
        String planId = FinSupport.id("arp");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_ar_plan (id, tenant_id, contract_id, contract_no, customer_id,
                    customer_code, customer_name, amount, currency, tax_rate, billing_cycle,
                    next_invoice_date, status, source, source_ref, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, 'PLANNED', 'GRC_CONTRACT', ?, ?, ?,
                    ?)
                """, planId, tenantId, contractId, FinSupport.text(payload.get("contractNo")),
                FinSupport.text(payload.get("counterpartyName")), amount, currency, taxRate,
                paymentTerms == null ? "ONE_OFF" : paymentTerms, effectiveAt, sourceRef,
                "合同生效自动生成应收计划，事件 " + eventId, now, now);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("planId", planId);
        result.put("contractId", contractId);
        result.put("amount", amount);
        result.put("duplicated", false);
        return result;
    }

    // ---------------------------------------------------------------- SCM 采购入库 → 应付

    @Transactional
    public Map<String, Object> applyGoodsReceipt(String tenantId, String eventId,
                                                 Map<String, Object> payload) {
        String receiptId = FinSupport.text(payload.get("receiptId"));
        if (receiptId.isBlank()) {
            throw new IllegalArgumentException("收货事件缺少 receiptId");
        }
        if ("RETURN".equalsIgnoreCase(FinSupport.text(payload.get("type")))) {
            return Map.of("skipped", true, "reason", "采购退货不生成应付发票");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, invoice_no FROM fin_ap_invoice
                WHERE tenant_id = ? AND source = 'SCM_RECEIPT' AND source_ref = ?
                """, tenantId, receiptId);
        if (!existing.isEmpty()) {
            return Map.of("invoiceId", String.valueOf(existing.get(0).get("id")),
                    "invoiceNo", String.valueOf(existing.get(0).get("invoice_no")),
                    "duplicated", true);
        }
        FinPartyService.PartnerRow supplier = resolveSupplier(tenantId,
                FinSupport.text(payload.get("supplierId")), FinSupport.text(payload.get("supplierCode")));
        BigDecimal total = payload.get("totalAmount") == null ? BigDecimal.ZERO
                : FinSupport.decimal(payload.get("totalAmount"), "收货金额");
        BigDecimal amountNet = payload.get("amountNet") == null
                ? total.divide(new BigDecimal("1.13"), 4, RoundingMode.HALF_UP)
                : FinSupport.decimal(payload.get("amountNet"), "不含税金额");
        BigDecimal taxRate = payload.get("taxRate") == null
                ? new BigDecimal("0.13")
                : rate(FinSupport.decimal(payload.get("taxRate"), "税率"));
        BigDecimal taxAmount = payload.get("taxAmount") == null
                ? amountNet.multiply(taxRate).setScale(4, RoundingMode.HALF_UP)
                : FinSupport.decimal(payload.get("taxAmount"), "税额");
        String invoiceDate = payload.get("receiptDate") == null ? LocalDate.now().toString()
                : String.valueOf(payload.get("receiptDate"));
        var invoice = payableService.createInvoice(new CreateApInvoiceRequest(invoiceDate, null,
                supplier.id(), "SCM_RECEIPT", receiptId, null, amountNet, taxRate, taxAmount, null,
                "SCM 采购入库 " + FinSupport.text(payload.get("receiptNo")) + " 自动生成应付"));
        var registered = payableService.register(invoice.id(), new ActionRequest("SCM 入库自动登记"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("invoiceId", registered.id());
        result.put("invoiceNo", registered.invoiceNo());
        result.put("eventId", eventId);
        result.put("duplicated", false);
        return result;
    }

    // ---------------------------------------------------------------- C7 PM 分包结算 → 应付

    /**
     * PM 分包结算确认 → 应付发票：按 settlementId 幂等，净额按价税分离生成，
     * 质保金与扣款已在 PM 结算单内扣除，此处只登记应付净额。
     */
    @Transactional
    public Map<String, Object> applySubcontractSettlement(String tenantId, String eventId,
                                                          Map<String, Object> payload) {
        String settlementId = FinSupport.text(payload.get("settlementId"));
        if (settlementId.isBlank()) {
            throw new IllegalArgumentException("分包结算事件缺少 settlementId");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, invoice_no FROM fin_ap_invoice
                WHERE tenant_id = ? AND source = 'PM_SUBCONTRACT' AND source_ref = ?
                """, tenantId, settlementId);
        if (!existing.isEmpty()) {
            return Map.of("invoiceId", String.valueOf(existing.get(0).get("id")),
                    "invoiceNo", String.valueOf(existing.get(0).get("invoice_no")),
                    "duplicated", true);
        }
        BigDecimal payable = FinSupport.decimal(payload.get("payableAmount"), "应付金额");
        if (payable.signum() <= 0) {
            return Map.of("skipped", true, "reason", "分包结算应付金额为 0，不生成应付发票");
        }
        FinPartyService.PartnerRow supplier = resolveSupplier(tenantId,
                FinSupport.text(payload.get("supplierId")),
                FinSupport.text(payload.get("supplierCode")));
        BigDecimal taxRate = payload.get("taxRate") == null
                ? new BigDecimal("0.13")
                : rate(FinSupport.decimal(payload.get("taxRate"), "税率"));
        BigDecimal amountNet = payload.get("amountNet") == null
                ? payable.divide(BigDecimal.ONE.add(taxRate), 4, RoundingMode.HALF_UP)
                : FinSupport.decimal(payload.get("amountNet"), "不含税金额");
        BigDecimal taxAmount = payload.get("taxAmount") == null
                ? payable.subtract(amountNet)
                : FinSupport.decimal(payload.get("taxAmount"), "税额");
        String invoiceDate = payload.get("payableOn") == null ? LocalDate.now().toString()
                : String.valueOf(payload.get("payableOn")).substring(0, 10);
        var invoice = payableService.createInvoice(new CreateApInvoiceRequest(invoiceDate, null,
                supplier.id(), "PM_SUBCONTRACT", settlementId, null, amountNet, taxRate,
                taxAmount, null, "PM 分包结算 " + FinSupport.text(payload.get("settlementNo"))
                        + " 自动生成应付"));
        var registered = payableService.register(invoice.id(),
                new ActionRequest("PM 分包结算自动登记"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("invoiceId", registered.id());
        result.put("invoiceNo", registered.invoiceNo());
        result.put("eventId", eventId);
        result.put("duplicated", false);
        return result;
    }

    // ---------------------------------------------------------------- C7 PM 成本/收入 → 凭证

    /**
     * 提交成本，入参依次为租户标识、事件载荷。
     *
     * @param tenantId 租户标识
     *
     * @param payload 事件载荷
     *
     * @return 成本
     */
    @Transactional
    public Voucher applyProjectCost(String tenantId, Map<String, Object> payload) {
        String costEntryId = FinSupport.text(payload.get("costEntryId"));
        if (costEntryId.isBlank()) {
            throw new IllegalArgumentException("项目成本事件缺少 costEntryId");
        }
        String costType = payload.get("costType") == null ? "OTHER"
                : String.valueOf(payload.get("costType")).toUpperCase();
        BigDecimal amount = FinSupport.decimal(payload.get("amount"), "成本金额");
        if (amount.signum() <= 0) {
            throw ApiException.unprocessable("项目成本金额必须大于 0");
        }
        String debit = accountFor(tenantId, costType,
                FinSupport.text(payload.get("glAccountCode")), true);
        String credit = accountFor(tenantId, costType, null, false);
        String projectId = FinSupport.text(payload.get("projectId"));
        String projectNo = FinSupport.text(payload.get("projectNo"));
        String summary = "项目成本归集 " + (projectNo.isBlank() ? projectId : projectNo);
        LocalDate businessDate = payload.get("incurredOn") == null ? LocalDate.now()
                : LocalDate.parse(String.valueOf(payload.get("incurredOn")).substring(0, 10));
        List<FinVoucherService.SubledgerLine> lines = List.of(
                new FinVoucherService.SubledgerLine(debit, summary, amount, FinSupport.ZERO, null),
                new FinVoucherService.SubledgerLine(credit, summary, FinSupport.ZERO, amount, null));
        return voucherService.createProjectVoucher(tenantId, "PM_COST", costEntryId, summary,
                "来源 PM 成本 " + FinSupport.text(payload.get("costNo")) + "，类型=" + costType,
                payload.get("currency") == null ? "CNY" : String.valueOf(payload.get("currency")),
                businessDate, projectId, FinSupport.text(payload.get("costCenterId")), lines);
    }

    /**
     * 提交相关数据，入参依次为租户标识、事件载荷。
     *
     * @param tenantId 租户标识
     *
     * @param payload 事件载荷
     *
     * @return 相关数据
     */
    @Transactional
    public Voucher applyProjectRevenue(String tenantId, Map<String, Object> payload) {
        String revenueId = FinSupport.text(payload.get("revenueId"));
        if (revenueId.isBlank()) {
            throw new IllegalArgumentException("项目收入事件缺少 revenueId");
        }
        BigDecimal amount = FinSupport.decimal(payload.get("amount"), "收入金额");
        if (amount.signum() <= 0) {
            throw ApiException.unprocessable("项目收入金额必须大于 0");
        }
        BigDecimal taxRate = payload.get("taxRate") == null
                ? new BigDecimal("0.13") : rate(FinSupport.decimal(payload.get("taxRate"), "税率"));
        BigDecimal net = amount.divide(BigDecimal.ONE.add(taxRate), 4, RoundingMode.HALF_UP);
        BigDecimal tax = amount.subtract(net).setScale(4, RoundingMode.HALF_UP);
        String summary = "项目收入确认 " + FinSupport.text(payload.get("projectNo"));
        List<FinVoucherService.SubledgerLine> lines = new ArrayList<>();
        lines.add(new FinVoucherService.SubledgerLine("1122", summary, amount, FinSupport.ZERO, null));
        lines.add(new FinVoucherService.SubledgerLine("6001", summary, FinSupport.ZERO, net, null));
        if (tax.signum() > 0) {
            lines.add(new FinVoucherService.SubledgerLine("2221", summary, FinSupport.ZERO, tax,
                    null));
        }
        LocalDate businessDate = payload.get("recognizedOn") == null ? LocalDate.now()
                : LocalDate.parse(String.valueOf(payload.get("recognizedOn")).substring(0, 10));
        return voucherService.createProjectVoucher(tenantId, "PM_REVENUE", revenueId, summary,
                "来源 PM 收入 " + FinSupport.text(payload.get("revenueNo")),
                payload.get("currency") == null ? "CNY" : String.valueOf(payload.get("currency")),
                businessDate, FinSupport.text(payload.get("projectId")), null, lines);
    }

    private String accountFor(String tenantId, String costType, String explicit, boolean debit) {
        String code = FinSupport.text(explicit);
        if (code != null && !code.isBlank()) {
            return code;
        }
        List<String> configured = jdbc.query("""
                        SELECT gl_account_code FROM fin_project_account_mapping
                        WHERE tenant_id = ? AND cost_type = ?
                        """, (rs, i) -> rs.getString(1), tenantId, costType);
        if (!configured.isEmpty()) {
            return configured.get(0);
        }
        String prefix = debit ? DEFAULT_COST_DEBIT.getOrDefault(costType, "6603")
                : DEFAULT_COST_CREDIT.getOrDefault(costType, "2241");
        List<String> leaves = jdbc.query("""
                        SELECT a.code FROM fin_account a
                        WHERE a.tenant_id = ? AND a.code LIKE ? AND a.status = 'ACTIVE'
                          AND NOT EXISTS (SELECT 1 FROM fin_account c
                                          WHERE c.tenant_id = a.tenant_id AND c.parent_id = a.id)
                        ORDER BY a.code LIMIT 1
                        """, (rs, i) -> rs.getString(1), tenantId, prefix + "%");
        if (!leaves.isEmpty()) {
            return leaves.get(0);
        }
        return debit ? "660204" : "224101";
    }

    // ---------------------------------------------------------------- 主数据同步

    /** CRM 客户变更 → FIN 客商镜像（按编码 upsert，external_ref 保存 crmAccountId）。 */
    @Transactional
    public void syncCustomer(String tenantId, Map<String, Object> payload) {
        String code = FinSupport.text(payload.get("accountCode"));
        String name = FinSupport.text(payload.get("accountName"));
        if (code.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("CRM 客户事件缺少 accountCode/accountName");
        }
        String externalRef = "{\"crmAccountId\":\"" + FinSupport.text(payload.get("accountId")) + "\"}";
        partyService.syncFromMasterData(tenantId, "CUSTOMER", code, name,
                FinSupport.text(payload.get("taxNo")), externalRef,
                partnerStatus(FinSupport.text(payload.get("status"))), "CRM");
    }

    /** SCM 供应商变更 → FIN 客商镜像（external_ref 保存 scmSupplierId）。 */
    @Transactional
    public void syncSupplier(String tenantId, Map<String, Object> payload) {
        String code = FinSupport.text(payload.get("supplierCode"));
        String name = FinSupport.text(payload.get("supplierName"));
        if (code.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("SCM 供应商事件缺少 supplierCode/supplierName");
        }
        String externalRef = "{\"scmSupplierId\":\"" + FinSupport.text(payload.get("supplierId")) + "\"}";
        partyService.syncFromMasterData(tenantId, "SUPPLIER", code, name,
                FinSupport.text(payload.get("taxNo")), externalRef,
                partnerStatus(FinSupport.text(payload.get("status"))), "SCM");
    }

    /** 主数据状态映射到 FIN 客商状态（APPROVED/PENDING → ACTIVE，BLACKLISTED → INACTIVE）。 */
    private static String partnerStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ACTIVE";
        }
        return switch (status.trim().toUpperCase()) {
            case "APPROVED", "ACTIVE", "ENABLED" -> "ACTIVE";
            case "BLACKLISTED", "DISABLED", "REJECTED", "INACTIVE" -> "INACTIVE";
            default -> "ACTIVE";
        };
    }

    // ---------------------------------------------------------------- 工具

    /** 内部调用身份：HTTP 传输只带租户头，业务审计使用固定操作人。 */
    static String decodeUserName(String encoded) {
        if (encoded == null || !encoded.startsWith("b64:")) {
            return encoded;
        }
        return new String(Base64.getDecoder().decode(encoded.substring(4)), StandardCharsets.UTF_8);
    }

    static String operatorId() {
        return TenantContext.userId() == null ? "system" : TenantContext.userId();
    }
}
