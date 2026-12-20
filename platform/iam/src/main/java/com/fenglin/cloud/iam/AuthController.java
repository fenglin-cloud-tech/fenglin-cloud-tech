package com.fenglin.cloud.iam;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    private final AuthService authService;
    private final IamAccountService accountService;

    public AuthController(AuthService authService, IamAccountService accountService) {
        this.authService = authService;
        this.accountService = accountService;
    }

    @PostMapping("/api/auth/login")
    public ApiResponse<IamDtos.LoginResponse> login(@RequestBody IamDtos.LoginRequest request,
                                                    HttpServletRequest http) {
        return ApiResponse.ok(authService.login(request, ip(http)));
    }

    /**
     * 一次性激活 + 首次设置口令：令牌从请求体传入，不依赖登录态，故网关白名单放行。
     */
    @PostMapping("/api/auth/activate")
    public ApiResponse<java.util.Map<String, Object>> activate(
            @RequestBody IamDtos.ActivateRequest request) {
        accountService.activate(request == null ? null : request.activationToken(),
                request == null ? null : request.newPassword());
        return ApiResponse.ok(java.util.Map.of("status", "ACTIVE", "activated", true));
    }

    /**
     * 首次改密 / 主动改密：使用登录返回的受限改密令牌。
     */
    @PostMapping("/api/auth/password/change")
    public ApiResponse<java.util.Map<String, Object>> changePassword(
            @RequestBody IamDtos.ChangePasswordRequest request, HttpServletRequest http) {
        authService.changePassword(request == null ? null : request.passwordChangeToken(),
                request == null ? null : request.oldPassword(),
                request == null ? null : request.newPassword(), ip(http));
        return ApiResponse.ok(java.util.Map.of("status", "OK",
                "message", "口令已更新，请重新登录"));
    }

    @PostMapping("/api/auth/switch-tenant")
    public ApiResponse<IamDtos.SwitchTenantResponse> switchTenant(
            @RequestBody IamDtos.SwitchTenantRequest request, HttpServletRequest http) {
        return ApiResponse.ok(authService.switchTenant(request.tenantId(), ip(http)));
    }

    @GetMapping("/api/auth/me")
    public ApiResponse<IamDtos.MeResponse> me() {
        return ApiResponse.ok(authService.me());
    }

    @GetMapping("/api/users")
    @RequirePermission({"tenant.user.read"})
    public ApiResponse<java.util.List<IamDtos.UserListItem>> users() {
        return ApiResponse.ok(authService.usersOfCurrentTenant());
    }

    @GetMapping("/api/internal/iam/token-status")
    public ApiResponse<IamDtos.TokenStatusResponse> tokenStatus(
            @org.springframework.web.bind.annotation.RequestParam String userId,
            @org.springframework.web.bind.annotation.RequestParam(required = false) Integer tokenVersion) {
        return ApiResponse.ok(authService.tokenStatus(userId, tokenVersion));
    }

    /**
     * 令牌吊销纪元：网关每 500ms 拉一次，值变化即清空本地令牌状态缓存，
     * 把「停用/改密最迟生效窗口」压到 ≤1 秒（缓存 TTL 1000ms / 纪元轮询 500ms）。
     */
    @GetMapping("/api/internal/iam/token-status/epoch")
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
