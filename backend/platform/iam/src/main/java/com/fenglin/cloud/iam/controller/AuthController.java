package com.fenglin.cloud.iam.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.security.PublicEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.iam.dto.IamDtos;
import com.fenglin.cloud.iam.service.AuthService;
import com.fenglin.cloud.iam.service.IamAccountService;

/**
 * iam 对外接口控制器，路径与参数遵循 ecosystem/contracts/openapi 契约。
 */
@Tag(name = "身份与权限 · Auth")
@RestController
public class AuthController {

    private final AuthService authService;
    private final IamAccountService accountService;

    public AuthController(AuthService authService, IamAccountService accountService) {
        this.authService = authService;
        this.accountService = accountService;
    }

    @PublicEndpoint
    @PostMapping({"/api/v1/auth/login", "/api/auth/login"})
    public ApiResponse<IamDtos.LoginResponse> login(@Valid @RequestBody IamDtos.LoginRequest request,
                                                    HttpServletRequest http) {
        return ApiResponse.ok(authService.login(request, ip(http)));
    }

    /**
     * 一次性激活 + 首次设置口令：令牌从请求体传入，不依赖登录态，故网关白名单放行。
     */
    @PublicEndpoint
    @PostMapping({"/api/v1/auth/activate", "/api/auth/activate"})
    public ApiResponse<Map<String, Object>> activate(
            @Valid @RequestBody IamDtos.ActivateRequest request) {
        accountService.activate(request == null ? null : request.activationToken(),
                request == null ? null : request.newPassword());
        return ApiResponse.ok(Map.of("status", "ACTIVE", "activated", true));
    }

    /**
     * 首次改密 / 主动改密：使用登录返回的受限改密令牌。
     */
    @PublicEndpoint
    @PostMapping({"/api/v1/auth/password/change", "/api/auth/password/change"})
    public ApiResponse<Map<String, Object>> changePassword(
            @Valid @RequestBody IamDtos.ChangePasswordRequest request, HttpServletRequest http) {
        authService.changePassword(request == null ? null : request.passwordChangeToken(),
                request == null ? null : request.oldPassword(),
                request == null ? null : request.newPassword(), ip(http));
        return ApiResponse.ok(Map.of("status", "OK",
                "message", "口令已更新，请重新登录"));
    }

    @AuthenticatedEndpoint
    @PostMapping({"/api/v1/auth/switch-tenant", "/api/auth/switch-tenant"})
    public ApiResponse<IamDtos.SwitchTenantResponse> switchTenant(
            @Valid @RequestBody IamDtos.SwitchTenantRequest request, HttpServletRequest http) {
        return ApiResponse.ok(authService.switchTenant(request.tenantId(), ip(http)));
    }

    @AuthenticatedEndpoint
    @GetMapping({"/api/v1/auth/me", "/api/auth/me"})
    public ApiResponse<IamDtos.MeResponse> me() {
        return ApiResponse.ok(authService.me());
    }

    @GetMapping({"/api/v1/users", "/api/users"})
    @RequirePermission({"tenant.user.read"})
    public ApiResponse<List<IamDtos.UserListItem>> users() {
        return ApiResponse.ok(authService.usersOfCurrentTenant());
    }

    @InternalEndpoint
    @GetMapping({"/api/v1/internal/iam/token-status", "/api/internal/iam/token-status"})
    public ApiResponse<IamDtos.TokenStatusResponse> tokenStatus(
            @RequestParam String userId,
            @RequestParam(required = false) Integer tokenVersion) {
        return ApiResponse.ok(authService.tokenStatus(userId, tokenVersion));
    }

    /**
     * 令牌吊销纪元：网关每 500ms 拉一次，值变化即清空本地令牌状态缓存，
     * 把「停用/改密最迟生效窗口」压到 ≤1 秒（缓存 TTL 1000ms / 纪元轮询 500ms）。
     */
    @InternalEndpoint
    @GetMapping({"/api/v1/internal/iam/token-status/epoch", "/api/internal/iam/token-status/epoch"})
    public ApiResponse<IamDtos.TokenEpochResponse> tokenEpoch() {
        return ApiResponse.ok(authService.tokenEpoch());
    }

    private static String ip(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
