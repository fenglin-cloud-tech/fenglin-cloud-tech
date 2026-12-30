package com.fenglin.cloud.fin.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceipt;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.BudgetCommitRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.BudgetCommitResult;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.BudgetReleaseRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.OrderInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinCrossDomainDtos.OrderReceiptRequest;
import com.fenglin.cloud.fin.service.FinCrossDomainService;
import com.fenglin.cloud.fin.service.FinSupport;

/**
 * 财务内部接口：仅服务间调用，不经过用户端网关。
 * 覆盖 CRM 订单开票/收款、预算占用/释放与应收计划查询。
 */
@Tag(name = "财务 · FinInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/fin", "/api/internal/fin"})
public class FinInternalController {

    private final FinCrossDomainService crossDomainService;
    private final JdbcTemplate jdbc;

    public FinInternalController(FinCrossDomainService crossDomainService, JdbcTemplate jdbc) {
        this.crossDomainService = crossDomainService;
        this.jdbc = jdbc;
    }

    /**
     * 处理发票订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票订单
     */
    @PostMapping("/ar/invoices/from-order")
    public ApiResponse<ArInvoice> invoiceFromOrder(@Valid @RequestBody OrderInvoiceRequest request) {
        return ApiResponse.ok(crossDomainService.invoiceFromOrder(request));
    }

    /**
     * 处理订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/ar/receipts/from-order")
    public ApiResponse<ArReceipt> receiptFromOrder(@Valid @RequestBody OrderReceiptRequest request) {
        return ApiResponse.ok(crossDomainService.receiptFromOrder(request));
    }

    /**
     * 处理预算，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 预算
     */
    @PostMapping("/budget/commit")
    public ApiResponse<BudgetCommitResult> commitBudget(@Valid @RequestBody BudgetCommitRequest request) {
        return ApiResponse.ok(crossDomainService.commitBudget(request));
    }

    @PostMapping("/budget/release")
    public ApiResponse<Map<String, Object>> releaseBudget(
            @Valid @RequestBody BudgetReleaseRequest request) {
        int released = crossDomainService.releaseBudget(request == null ? null
                        : request.businessType(), request == null ? null : request.businessId(),
                request == null ? null : request.reason());
        return ApiResponse.ok(Map.of("released", released));
    }

    @GetMapping("/ar/plans")
    public ApiResponse<List<Map<String, Object>>> plans(
            @RequestParam(required = false) String contractId) {
        String tenantId = FinSupport.requireTenant();
        if (contractId != null && !contractId.isBlank()) {
            return ApiResponse.ok(jdbc.queryForList("""
                    SELECT id, contract_id, contract_no, customer_name, amount, currency, tax_rate,
                           billing_cycle, next_invoice_date, status, source, source_ref, created_at
                    FROM fin_ar_plan WHERE tenant_id = ? AND contract_id = ?
                    ORDER BY created_at DESC
                    """, tenantId, contractId.trim()));
        }
        return ApiResponse.ok(jdbc.queryForList("""
                SELECT id, contract_id, contract_no, customer_name, amount, currency, tax_rate,
                       billing_cycle, next_invoice_date, status, source, source_ref, created_at
                FROM fin_ar_plan WHERE tenant_id = ? ORDER BY created_at DESC
                """, tenantId));
    }
}
