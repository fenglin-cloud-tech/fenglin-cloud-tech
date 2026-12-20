package com.fenglin.cloud.tenant;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 套件目录与租户套件安装/升级/卸载（8090 管理网关）。
 */
@RestController
@RequestMapping("/api/admin")
public class SuiteController {

    private final SuiteCatalogService catalog;
    private final SuiteInstallService installs;

    public SuiteController(SuiteCatalogService catalog, SuiteInstallService installs) {
        this.catalog = catalog;
        this.installs = installs;
    }

    @GetMapping("/suites")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<List<TenantDtos.SuiteSummary>> suites(
            @RequestParam(required = false) String industryCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(catalog.list(industryCode, status, keyword));
    }

    @GetMapping("/suites/{suiteCode}")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<TenantDtos.SuiteDetail> suite(@PathVariable String suiteCode,
                                                     @RequestParam(required = false) String version) {
        return ApiResponse.ok(catalog.detail(suiteCode, version));
    }

    @PostMapping("/tenants/{tenantId}/suite-installations")
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<TenantDtos.InstallResponse>> install(
            @PathVariable String tenantId, @RequestBody TenantDtos.SuiteInstallRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(installs.install(tenantId, request, idempotencyKey)));
    }

    @GetMapping("/tenants/{tenantId}/suite-installations")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<List<TenantDtos.InstallResponse>> installs(@PathVariable String tenantId) {
        return ApiResponse.ok(installs.list(tenantId));
    }

    @GetMapping("/tenants/{tenantId}/suite-installations/{installId}")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<TenantDtos.InstallResponse> install(@PathVariable String tenantId,
                                                           @PathVariable String installId) {
        return ApiResponse.ok(installs.get(tenantId, installId));
    }

    @PostMapping("/tenants/{tenantId}/suite-installations/{installId}/retry")
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<TenantDtos.InstallResponse>> retry(
            @PathVariable String tenantId, @PathVariable String installId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(installs.retry(tenantId, installId)));
    }

    @PostMapping("/tenants/{tenantId}/suite-installations/{installId}/upgrade")
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<TenantDtos.InstallResponse>> upgrade(
            @PathVariable String tenantId, @PathVariable String installId,
            @RequestBody(required = false) TenantDtos.UpgradeRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(installs.upgrade(tenantId, installId,
                        request == null ? null : request.version())));
    }

    @DeleteMapping("/tenants/{tenantId}/suite-installations/{installId}")
    @RequirePermission({"admin.suite.uninstall"})
    public ResponseEntity<ApiResponse<TenantDtos.InstallResponse>> uninstall(
            @PathVariable String tenantId, @PathVariable String installId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(installs.uninstall(tenantId, installId)));
    }
}
