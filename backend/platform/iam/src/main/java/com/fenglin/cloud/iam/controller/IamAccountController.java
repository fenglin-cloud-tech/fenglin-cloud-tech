package com.fenglin.cloud.iam.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.iam.dto.IamAccountDtos;
import com.fenglin.cloud.iam.service.IamAccountService;

/**
 * 内部账号接口：仅由 HCM 等服务在生产网络内调用，用户端网关不暴露 /api/internal/**。
 * 调用方需携带受信身份头（X-FL-User / X-FL-Tenant），租户由请求头派生。
 */
@Tag(name = "身份与权限 · IamAccount")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/iam/accounts", "/api/internal/iam/accounts"})
public class IamAccountController {

    private final IamAccountService service;

    public IamAccountController(IamAccountService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<IamAccountDtos.AccountResponse> provision(
            @Valid @RequestBody IamAccountDtos.ProvisionRequest request) {
        return ApiResponse.ok(service.provision(request));
    }

    @PostMapping("/{userId}/disable")
    public ApiResponse<IamAccountDtos.AccountResponse> disable(
            @PathVariable String userId,
            @Valid @RequestBody(required = false) IamAccountDtos.DisableRequest request) {
        return ApiResponse.ok(service.disable(userId, request == null ? null : request.reason()));
    }

    @PostMapping("/{userId}/activation-token")
    public ApiResponse<IamAccountDtos.ActivationTokenResponse> reissueActivation(
            @PathVariable String userId) {
        return ApiResponse.ok(service.reissueActivation(userId));
    }

    /**
     * 按 employee_id 补发激活令牌：租户开通自动建号后 Saga 重试时使用，
     * 避免因重复建号冲突导致开通失败。
     */
    @PostMapping("/by-employee/{employeeId}/activation-token")
    public ApiResponse<IamAccountDtos.ActivationTokenResponse> reissueByEmployee(
            @PathVariable String employeeId) {
        return ApiResponse.ok(service.reissueActivationByEmployee(employeeId));
    }

    @PutMapping("/{userId}/org")
    public ApiResponse<IamAccountDtos.AccountResponse> updateOrg(
            @PathVariable String userId,
            @Valid @RequestBody IamAccountDtos.OrgRequest request) {
        return ApiResponse.ok(service.updateOrg(userId, request));
    }
}
