package com.fenglin.cloud.billing.web;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.service.BillService;
import com.fenglin.cloud.billing.service.BillingErrors;
import com.fenglin.cloud.billing.service.IdempotencyService;
import com.fenglin.cloud.billing.service.InvoiceService;
import com.fenglin.cloud.billing.service.PaymentService;
import com.fenglin.cloud.billing.service.PlanCatalogService;
import com.fenglin.cloud.billing.service.ProrationService;
import com.fenglin.cloud.billing.service.RefundService;
import com.fenglin.cloud.billing.service.SubscriptionService;
import com.fenglin.cloud.billing.service.UsageService;
import com.fenglin.cloud.billing.service.payment.PaymentGatewayService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 管理端计费接口（经 8090 管理网关）：套餐/订阅/账单/收款/发票/用量。
 * 写接口支持 Idempotency-Key；订阅创建与收款强制幂等。
 */
@Tag(name = "计费 · AdminBilling")
@RestController
@RequestMapping({"/api/v1/admin/billing", "/api/admin/billing"})
public class AdminBillingController {

    private final PlanCatalogService plans;
    private final SubscriptionService subscriptions;
    private final BillService bills;
    private final PaymentService payments;
    private final InvoiceService invoices;
    private final UsageService usage;
    private final IdempotencyService idempotency;
    private final ProrationService prorations;
    private final RefundService refunds;
    private final PaymentGatewayService paymentGateway;

    public AdminBillingController(PlanCatalogService plans, SubscriptionService subscriptions,
                                  BillService bills, PaymentService payments, InvoiceService invoices,
                                  UsageService usage, IdempotencyService idempotency,
                                  ProrationService prorations,
                                  RefundService refunds,
                                  PaymentGatewayService paymentGateway) {
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.bills = bills;
        this.payments = payments;
        this.invoices = invoices;
        this.usage = usage;
        this.idempotency = idempotency;
        this.prorations = prorations;
        this.refunds = refunds;
        this.paymentGateway = paymentGateway;
    }

    @GetMapping("/plans")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.PlanSummary>> plans() {
        return ApiResponse.ok(plans.list());
    }

    @GetMapping("/plans/{planCode}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.PlanDetail> plan(@PathVariable String planCode,
                                                    @RequestParam(required = false) Integer version) {
        return ApiResponse.ok(plans.detail(planCode, version));
    }

    @PostMapping("/plans")
    @RequirePermission({"admin.billing.price"})
    public ApiResponse<BillingDtos.PlanDetail> createPlan(
            @Valid @RequestBody BillingDtos.CreatePlanRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ApiResponse.ok(idem("plan.create", key, request,
                BillingDtos.PlanDetail.class, () -> plans.createPlan(request)));
    }

    @PostMapping("/plans/{planCode}/versions")
    @RequirePermission({"admin.billing.price"})
    public ApiResponse<BillingDtos.PlanDetail> createVersion(
            @PathVariable String planCode, @Valid @RequestBody BillingDtos.VersionRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ApiResponse.ok(idem("plan.version:" + planCode, key, request,
                BillingDtos.PlanDetail.class, () -> plans.createVersion(planCode, request)));
    }

    @PostMapping("/plans/{planCode}/versions/{version}/publish")
    @RequirePermission({"admin.billing.price"})
    public ApiResponse<BillingDtos.PlanDetail> publish(@PathVariable String planCode,
                                                       @PathVariable int version) {
        return ApiResponse.ok(plans.publish(planCode, version));
    }

    /**
     * 处理租户订阅，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户订阅
     */
    @GetMapping("/tenants/{tenantId}/subscription")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.SubscriptionView> tenantSubscription(@PathVariable String tenantId) {
        return ApiResponse.ok(subscriptions.current(tenantId));
    }

    /**
     * 处理订阅，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 订阅
     */
    @GetMapping("/subscriptions/{subscriptionId}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.SubscriptionView> subscription(@PathVariable String subscriptionId) {
        return ApiResponse.ok(subscriptions.get(subscriptionId));
    }

    @PostMapping("/subscriptions")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> createSubscription(
            @Valid @RequestBody BillingDtos.CreateSubscriptionRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        String idempotencyKey = resolveKey(key, request == null ? null : request.idempotencyKey());
        if (idempotencyKey == null) {
            throw BillingErrors.idempotency(
                    "创建订阅必须提供 Idempotency-Key");
        }
        return ApiResponse.ok(idempotency.execute("subscription.create", idempotencyKey, request,
                BillingDtos.SubscriptionView.class, () -> subscriptions.create(request)));
    }

    @PostMapping("/subscriptions/{subscriptionId}/activate")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> activate(
            @PathVariable String subscriptionId,
            @Valid @RequestBody(required = false) BillingDtos.ActivateRequest request) {
        return ApiResponse.ok(subscriptions.activate(subscriptionId,
                request == null ? null : request.reason()));
    }

    @PostMapping("/subscriptions/{subscriptionId}/change")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> changePlan(
            @PathVariable String subscriptionId,
            @Valid @RequestBody BillingDtos.ChangePlanRequest request) {
        return ApiResponse.ok(subscriptions.changePlan(subscriptionId, request));
    }

    @PostMapping("/subscriptions/{subscriptionId}/seats")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> changeSeats(
            @PathVariable String subscriptionId, @Valid @RequestBody BillingDtos.SeatsRequest request) {
        return ApiResponse.ok(subscriptions.changeSeats(subscriptionId, request));
    }

    @PostMapping("/subscriptions/{subscriptionId}/items")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> changeItem(
            @PathVariable String subscriptionId, @Valid @RequestBody BillingDtos.ItemRequest request) {
        return ApiResponse.ok(subscriptions.changeItem(subscriptionId, request));
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    @PostMapping("/subscriptions/{subscriptionId}/renew")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> renew(@PathVariable String subscriptionId) {
        return ApiResponse.ok(subscriptions.renew(subscriptionId));
    }

    @PostMapping("/subscriptions/{subscriptionId}/suspend")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> suspend(
            @PathVariable String subscriptionId, @Valid @RequestBody BillingDtos.LifecycleRequest request) {
        return ApiResponse.ok(subscriptions.suspend(subscriptionId,
                request == null ? null : request.reason()));
    }

    /**
     * 处理相关数据，入参依次为订阅。
     *
     * @param subscriptionId 订阅
     *
     * @return 相关数据
     */
    @PostMapping("/subscriptions/{subscriptionId}/resume")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> resume(@PathVariable String subscriptionId) {
        return ApiResponse.ok(subscriptions.resume(subscriptionId));
    }

    @PostMapping("/subscriptions/{subscriptionId}/cancel")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.SubscriptionView> cancel(
                        @PathVariable String subscriptionId,
            @Valid @RequestBody(required = false) BillingDtos.LifecycleRequest request) {
        return ApiResponse.ok(subscriptions.cancel(subscriptionId,
                request == null ? null : request.reason()));
    }

    @GetMapping("/tenants/{tenantId}/bills")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.PageResult<BillingDtos.BillView>> bills(
            @PathVariable String tenantId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(bills.list(tenantId, page, size));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bills/{billId}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.BillView> bill(@PathVariable String billId) {
        return ApiResponse.ok(bills.get(billId));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/bills/{billId}/issue")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.BillView> issueBill(@PathVariable String billId) {
        return ApiResponse.ok(bills.issue(billId));
    }

    @PostMapping("/bills/{billId}/void")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.BillView> voidBill(
            @PathVariable String billId,
            @Valid @RequestBody(required = false) BillingDtos.LifecycleRequest request) {
        return ApiResponse.ok(bills.voidBill(billId, request == null ? null : request.reason()));
    }

    @PostMapping("/bills/{billId}/payments")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.PaymentView> registerPayment(
            @PathVariable String billId, @Valid @RequestBody BillingDtos.PaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ApiResponse.ok(idem("payment.register:" + billId, key, request,
                BillingDtos.PaymentView.class,
                () -> payments.register(billId, request, key)));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bills/{billId}/payments")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.PaymentView>> payments(@PathVariable String billId) {
        return ApiResponse.ok(payments.list(billId));
    }

    // ---------------------------------------------------------------- 在线支付 / 对账

    @PostMapping("/bills/{billId}/payment-orders")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.PaymentOrderView> createPaymentOrder(
            @PathVariable String billId, @Valid @RequestBody BillingDtos.PaymentOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        String idempotencyKey = resolveKey(key, request == null ? null : request.idempotencyKey());
        return ApiResponse.ok(paymentGateway.createOrder(billId, request, idempotencyKey));
    }

    /**
     * 处理支付订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 支付订单
     */
    @GetMapping("/payment-orders/{orderId}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.PaymentOrderView> paymentOrder(@PathVariable String orderId) {
        return ApiResponse.ok(paymentGateway.get(orderId));
    }

    @GetMapping("/tenants/{tenantId}/payment-orders")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.PaymentOrderView>> paymentOrders(
            @PathVariable String tenantId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(paymentGateway.list(tenantId, page, size));
    }

    /**
     * 处理薪酬，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 薪酬
     */
    @PostMapping("/payment-orders/{orderId}/sandbox-pay")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.PaymentCallbackResult> sandboxPay(@PathVariable String orderId) {
        return ApiResponse.ok(paymentGateway.sandboxPay(orderId));
    }

    @PostMapping("/payments/reconcile")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.ReconciliationView> reconcile(
            @RequestParam String channel,
            @RequestParam(required = false) @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE)
            LocalDate date) {
        return ApiResponse.ok(paymentGateway.reconcile(channel, date));
    }

    @GetMapping("/payments/reconciliations")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.ReconciliationView> reconciliation(
            @RequestParam String channel,
            @RequestParam(required = false) @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE)
            LocalDate date) {
        return ApiResponse.ok(paymentGateway.reconciliation(channel, date));
    }

    @PostMapping("/bills/{billId}/invoices")
    @RequirePermission({"admin.billing.invoice"})
    public ApiResponse<BillingDtos.InvoiceView> applyInvoice(
            @PathVariable String billId, @Valid @RequestBody BillingDtos.InvoiceApplyRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ApiResponse.ok(idem("invoice.apply:" + billId, key, request,
                BillingDtos.InvoiceView.class, () -> invoices.apply(billId, request)));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bills/{billId}/invoices")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.InvoiceView>> billInvoices(@PathVariable String billId) {
        return ApiResponse.ok(invoices.byBill(billId));
    }

    @PostMapping("/invoices/{invoiceId}/issue")
    @RequirePermission({"admin.billing.invoice"})
    public ApiResponse<BillingDtos.InvoiceView> issueInvoice(
            @PathVariable String invoiceId, @Valid @RequestBody BillingDtos.InvoiceIssueRequest request) {
        return ApiResponse.ok(invoices.issue(invoiceId, request));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @PostMapping("/invoices/{invoiceId}/void")
    @RequirePermission({"admin.billing.invoice"})
    public ApiResponse<BillingDtos.InvoiceView> voidInvoice(@PathVariable String invoiceId) {
        return ApiResponse.ok(invoices.voidInvoice(invoiceId));
    }

    @PostMapping("/invoices/{invoiceId}/submit")
    @RequirePermission({"admin.billing.invoice"})
    public ApiResponse<BillingDtos.InvoiceView> submitInvoice(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) BillingDtos.InvoiceSubmitRequest request) {
        return ApiResponse.ok(invoices.submit(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/red-flush")
    @RequirePermission({"admin.billing.invoice"})
    public ApiResponse<BillingDtos.InvoiceView> redFlush(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) BillingDtos.RedFlushRequest request) {
        return ApiResponse.ok(invoices.redFlush(invoiceId, request));
    }

    // ---------------------------------------------------------------- 比例折算 / 退款

    @PostMapping("/subscriptions/{subscriptionId}/proration-preview")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.ProrationPreview> prorationPreview(
            @PathVariable String subscriptionId,
            @Valid @RequestBody BillingDtos.AdjustmentRequest request) {
        return ApiResponse.ok(prorations.preview(subscriptionId, request));
    }

    @PostMapping("/subscriptions/{subscriptionId}/adjustments")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.AdjustmentView> createAdjustment(
            @PathVariable String subscriptionId,
            @Valid @RequestBody BillingDtos.AdjustmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        String idempotencyKey = resolveKey(key,
                request == null ? null : request.idempotencyKey());
        if (idempotencyKey == null) {
            throw BillingErrors.idempotency(
                    "创建调整单必须提供 Idempotency-Key");
        }
        return ApiResponse.ok(idempotency.execute("adjustment.create:" + subscriptionId,
                idempotencyKey, request, BillingDtos.AdjustmentView.class,
                () -> prorations.create(subscriptionId, request, idempotencyKey)));
    }

    /**
     * 处理相关数据，入参依次为adjustmentId 入参。
     *
     * @param adjustmentId adjustmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/adjustments/{adjustmentId}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.AdjustmentView> adjustment(@PathVariable String adjustmentId) {
        return ApiResponse.ok(prorations.get(adjustmentId));
    }

    @GetMapping("/tenants/{tenantId}/adjustments")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.PageResult<BillingDtos.AdjustmentView>> adjustments(
            @PathVariable String tenantId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(prorations.list(tenantId, page, size));
    }

    @PostMapping("/adjustments/{adjustmentId}/issue")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.AdjustmentView> issueAdjustment(
            @PathVariable String adjustmentId) {
        return ApiResponse.ok(prorations.issue(adjustmentId));
    }

    @PostMapping("/adjustments/{adjustmentId}/settle")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.AdjustmentView> settleAdjustment(
            @PathVariable String adjustmentId) {
        return ApiResponse.ok(prorations.settle(adjustmentId));
    }

    @PostMapping("/adjustments/{adjustmentId}/void")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.AdjustmentView> voidAdjustment(
            @PathVariable String adjustmentId,
            @Valid @RequestBody(required = false) BillingDtos.LifecycleRequest request) {
        return ApiResponse.ok(prorations.voidAdjustment(adjustmentId,
                request == null ? null : request.reason()));
    }

    @PostMapping("/refunds")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.RefundView> requestRefund(
            @RequestParam String subscriptionId,
            @RequestParam(required = false) String billId,
            @Valid @RequestBody BillingDtos.RefundRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        String idempotencyKey = resolveKey(key,
                request == null ? null : request.idempotencyKey());
        if (idempotencyKey == null) {
            throw BillingErrors.idempotency(
                    "发起退款必须提供 Idempotency-Key");
        }
        String resolved = idempotencyKey;
        return ApiResponse.ok(idempotency.execute("refund.request:" + subscriptionId, resolved,
                request, BillingDtos.RefundView.class,
                () -> refunds.request(subscriptionId, billId, new BillingDtos.RefundRequest(
                        request.amount(), request.channel(), request.reason(),
                        request.referenceNo(), resolved))));
    }

    /**
     * 处理相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/refunds/{refundId}")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.RefundView> refund(@PathVariable String refundId) {
        return ApiResponse.ok(refunds.get(refundId));
    }

    @GetMapping("/tenants/{tenantId}/refunds")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<BillingDtos.PageResult<BillingDtos.RefundView>> refunds(
            @PathVariable String tenantId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(refunds.list(tenantId, page, size));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bills/{billId}/refunds")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.RefundView>> billRefunds(@PathVariable String billId) {
        return ApiResponse.ok(refunds.byBill(billId));
    }

    /**
     * 审批通过相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/refunds/{refundId}/approve")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.RefundView> approveRefund(@PathVariable String refundId) {
        return ApiResponse.ok(refunds.approve(refundId));
    }

    @PostMapping("/refunds/{refundId}/reject")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.RefundView> rejectRefund(
            @PathVariable String refundId,
            @Valid @RequestBody(required = false) BillingDtos.LifecycleRequest request) {
        return ApiResponse.ok(refunds.reject(refundId, request == null ? null : request.reason()));
    }

    @PostMapping("/refunds/{refundId}/pay")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.RefundView> payRefund(
            @PathVariable String refundId, @Valid @RequestBody BillingDtos.RefundSettleRequest request) {
        return ApiResponse.ok(refunds.pay(refundId, request));
    }

    /**
     * 取消相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/refunds/{refundId}/cancel")
    @RequirePermission({"admin.billing.write"})
    public ApiResponse<BillingDtos.RefundView> cancelRefund(@PathVariable String refundId) {
        return ApiResponse.ok(refunds.cancel(refundId));
    }

    /**
     * 处理用量，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 用量
     */
    @GetMapping("/tenants/{tenantId}/usage")
    @RequirePermission({"admin.billing.read"})
    public ApiResponse<List<BillingDtos.UsageView>> usage(@PathVariable String tenantId) {
        return ApiResponse.ok(usage.list(tenantId));
    }

    private <T> T idem(String scope, String key, Object request, Class<T> type, Supplier<T> action) {
        if (key == null || key.isBlank()) {
            return action.get();
        }
        return idempotency.execute(scope, key, request, type, action);
    }

    private static String resolveKey(String header, String body) {
        if (header != null && !header.isBlank()) {
            return header;
        }
        return body == null || body.isBlank() ? null : body;
    }
}
