package com.fenglin.cloud.billing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.service.BillService;
import com.fenglin.cloud.billing.service.InvoiceService;
import com.fenglin.cloud.billing.service.SubscriptionService;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 租户侧只读计费接口（经 8080 用户端网关，权限 billing:read）。
 * 订阅摘要由计费服务提供，不放在 tenant 路径下以免网关路由歧义。
 */
@Tag(name = "计费 · BillingRead")
@RestController
@RequestMapping({"/api/v1/billing", "/api/billing"})
public class BillingReadController {

    private final SubscriptionService subscriptions;
    private final BillService bills;
    private final InvoiceService invoices;

    public BillingReadController(SubscriptionService subscriptions, BillService bills,
                                 InvoiceService invoices) {
        this.subscriptions = subscriptions;
        this.bills = bills;
        this.invoices = invoices;
    }

    @GetMapping("/subscription")
    @RequirePermission({"billing:read"})
    public ApiResponse<BillingDtos.SubscriptionView> subscription() {
        return ApiResponse.ok(subscriptions.current(tenantId()));
    }

    @GetMapping("/bills")
    @RequirePermission({"billing:read"})
    public ApiResponse<BillingDtos.PageResult<BillingDtos.BillView>> bills(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(bills.list(tenantId(), page, size));
    }

    @GetMapping("/invoices")
    @RequirePermission({"billing:read"})
    public ApiResponse<BillingDtos.PageResult<BillingDtos.InvoiceView>> invoices(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(invoices.list(tenantId(), page, size));
    }

    private static String tenantId() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return tenantId;
    }
}
