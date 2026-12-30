package com.fenglin.cloud.tenant.suite;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallRequest;
import com.fenglin.cloud.tenant.suite.SuiteDtos.InstallView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.UpgradeRequest;

/**
 * 套件安装/升级/卸载 API（设计 04 §2.1.3）。
 *
 * <p>管理端写操作必须带 {@code Idempotency-Key}；重复请求返回同一 installId 与步骤快照。</p>
 */
@Tag(name = "租户 · SuiteInstall")
@RestController
@RequestMapping({
        "/api/v1/admin/tenants/{tenantId}/suite-installations",
        "/api/admin/tenants/{tenantId}/suite-installations"})
/**
 * 租户平台接口层：套件安装相关端点的入参校验与统一返回体封装。
 */
public class SuiteInstallController {

    private final SuiteInstallService service;
    private final SuiteInstallWorker worker;

    public SuiteInstallController(SuiteInstallService service, SuiteInstallWorker worker) {
        this.service = service;
        this.worker = worker;
    }

    @PostMapping
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<InstallView>> install(
            @PathVariable String tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InstallRequest request) {
        InstallView view = service.createInstall(tenantId, request, idempotencyKey, actor());
        worker.submitInstall(view.installId());
        if (worker.synchronous()) {
            view = service.getInstall(tenantId, view.installId());
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }

    @GetMapping
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<List<InstallView>> list(@PathVariable String tenantId,
                                               @RequestParam(required = false) String suiteCode) {
        return ApiResponse.ok(service.listInstalls(tenantId, suiteCode));
    }

    @GetMapping("/{installId}")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<InstallView> detail(@PathVariable String tenantId,
                                           @PathVariable String installId) {
        return ApiResponse.ok(service.getInstall(tenantId, installId));
    }

    @PostMapping("/{installId}/retry")
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<InstallView>> retry(@PathVariable String tenantId,
                                                          @PathVariable String installId) {
        InstallView view = service.retry(tenantId, installId);
        worker.submitRetry(installId, operationOf(view.status()));
        if (worker.synchronous()) {
            view = service.getInstall(tenantId, installId);
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }

    @PostMapping("/{installId}/upgrade")
    @RequirePermission({"admin.suite.install"})
    public ResponseEntity<ApiResponse<InstallView>> upgrade(
            @PathVariable String tenantId,
            @PathVariable String installId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody UpgradeRequest request) {
        InstallView view = service.upgrade(tenantId, installId, request, idempotencyKey, actor());
        worker.submitUpgrade(installId);
        if (worker.synchronous()) {
            view = service.getInstall(tenantId, installId);
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }

    @DeleteMapping("/{installId}")
    @RequirePermission({"admin.suite.uninstall"})
    public ResponseEntity<ApiResponse<InstallView>> uninstall(
            @PathVariable String tenantId,
            @PathVariable String installId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        InstallView view = service.uninstall(tenantId, installId, idempotencyKey, actor());
        if (!SuiteInstallRepository.UNINSTALLED.equals(view.status())) {
            worker.submitUninstall(installId);
            if (worker.synchronous()) {
                view = service.getInstall(tenantId, installId);
            }
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(view));
    }

    private static String operationOf(String status) {
        return SuiteInstallRepository.UPGRADING.equals(status) ? "UPGRADE"
                : SuiteInstallRepository.UNINSTALLING.equals(status) ? "UNINSTALL" : "INSTALL";
    }

    private static String actor() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "suite-installer" : userId;
    }
}
