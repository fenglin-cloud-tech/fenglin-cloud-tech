package com.fenglin.tenant.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.tenant.service.BillingService;
import com.fenglin.tenant.web.dto.BillingDtos.BillView;
import com.fenglin.tenant.web.dto.BillingDtos.GenerateBillRequest;
import com.fenglin.tenant.web.dto.BillingDtos.MeteringView;
import com.fenglin.tenant.web.dto.BillingDtos.PackageView;
import com.fenglin.tenant.web.dto.BillingDtos.RegisterPaymentRequest;
import com.fenglin.tenant.web.dto.BillingDtos.UpdateInvoiceStatusRequest;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * 平台租户运营：套餐、计量、账单、缴费与导出。
 *
 * <p>读接口要求 platform:tenant:switch（与租户列表一致，仅平台运维可见）；
 * 出账、缴费登记、发票状态等写接口要求 platform:tenant:manage。</p>
 */
@RestController
@RequestMapping("/api/hub/v1/admin")
public class BillingController {

    private static final String READ_PERMISSION = "platform:tenant:switch";
    private static final String WRITE_PERMISSION = "platform:tenant:manage";

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping("/packages")
    public ApiResponse<List<PackageView>> packages(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(billingService.listPackages());
    }

    @GetMapping("/metering")
    public ApiResponse<PageResult<MeteringView>> metering(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam long tenantId,
            @RequestParam(required = false) String metricCode,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(billingService.listMetering(tenantId, metricCode, from, to, page, size));
    }

    @GetMapping("/billings")
    public ApiResponse<PageResult<BillView>> billings(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam long tenantId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(billingService.listBills(tenantId, period, status, page, size));
    }

    @GetMapping("/billings/{id}")
    public ApiResponse<BillView> bill(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @RequestParam long tenantId) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        return ApiResponse.success(billingService.getBill(tenantId, id));
    }

    @PostMapping("/billings:generate")
    public ApiResponse<BillView> generate(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @Valid @RequestBody GenerateBillRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(billingService.generate(request));
    }

    @PostMapping("/billings/{id}/payments")
    public ApiResponse<BillView> registerPayment(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @Valid @RequestBody RegisterPaymentRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(billingService.registerPayment(id, request));
    }

    @PostMapping("/billings/{id}/invoice-status")
    public ApiResponse<BillView> updateInvoiceStatus(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id,
            @Valid @RequestBody UpdateInvoiceStatusRequest request) {
        PermissionGuard.require(permissions, WRITE_PERMISSION);
        return ApiResponse.success(billingService.updateInvoiceStatus(id, request));
    }

    @GetMapping("/billings:export")
    public ResponseEntity<byte[]> export(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam long tenantId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, READ_PERMISSION);
        BillingService.CsvFile file = billingService.exportBills(tenantId, period, status);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(file.filename(), StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(file.content(), headers, HttpStatus.OK);
    }
}
