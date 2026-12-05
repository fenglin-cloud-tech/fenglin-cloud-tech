package com.fenglin.auth.web;

import com.fenglin.auth.config.AuthErrorCode;
import com.fenglin.auth.service.AuthService;
import com.fenglin.auth.service.MfaService;
import com.fenglin.auth.service.PasswordResetService;
import com.fenglin.auth.service.PlatformAccessService;
import com.fenglin.auth.web.dto.ChangePasswordRequest;
import com.fenglin.auth.web.dto.ChangePasswordResult;
import com.fenglin.auth.web.dto.ForgotPasswordRequest;
import com.fenglin.auth.web.dto.LoginRequest;
import com.fenglin.auth.web.dto.LogoutPayload;
import com.fenglin.auth.web.dto.LogoutRequest;
import com.fenglin.auth.web.dto.MfaCodeRequest;
import com.fenglin.auth.web.dto.MfaVerifyRequest;
import com.fenglin.auth.web.dto.RefreshRequest;
import com.fenglin.auth.web.dto.ResetPasswordRequest;
import com.fenglin.auth.web.dto.RevokeRequest;
import com.fenglin.auth.web.dto.TenantSwitchRequest;
import com.fenglin.auth.web.dto.TokenPayload;
import com.fenglin.auth.web.dto.TokenRequest;
import com.fenglin.auth.web.dto.UserInfoPayload;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.RequestContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/hub/v1/sso")
public class SsoController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final PlatformAccessService platformAccessService;
    private final MfaService mfaService;

    public SsoController(AuthService authService, PasswordResetService passwordResetService,
                         PlatformAccessService platformAccessService, MfaService mfaService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.platformAccessService = platformAccessService;
        this.mfaService = mfaService;
    }

    /**
     * 首方口令登录（契约缺口，见 LoginRequest 注释）。
     * OPEN-06 P2-1：需要 MFA 时返回 401 + mfa_token；强制未绑定返回 401 + enroll 令牌。
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<?>> login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult result = authService.login(request);
        if (result.mfa() != null) {
            AuthErrorCode code = result.mfa().enrollmentRequired()
                    ? AuthErrorCode.MFA_ENROLLMENT_REQUIRED : AuthErrorCode.MFA_REQUIRED;
            ApiResponse<MfaService.MfaChallenge> body = new ApiResponse<>(code.code(),
                    result.mfa().enrollmentRequired() ? "当前账号需要先绑定 MFA" : code.message(),
                    result.mfa(), RequestContext.requestId(), Instant.now());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header("X-MFA-Token", result.mfa().mfaToken())
                    .body(body);
        }
        return ResponseEntity.ok(ApiResponse.success(result.token()));
    }

    /** OPEN-06 P2-1：登录二步验证（TOTP 或恢复码）。 */
    @PostMapping("/mfa:verify")
    public ApiResponse<TokenPayload> verifyMfa(@Valid @RequestBody MfaVerifyRequest request) {
        return ApiResponse.success(authService.verifyMfa(request.mfaToken(), request.code(), request.method()));
    }

    /** OPEN-06 P2-1：个人安全设置查询 MFA 状态。 */
    @GetMapping("/mfa:status")
    public ApiResponse<MfaService.MfaStatus> mfaStatus(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ApiResponse.success(mfaService.status(extractBearer(authorization)));
    }

    /** OPEN-06 P2-1：生成 TOTP 密钥与 otpauth URI（仅返回一次）。 */
    @PostMapping("/mfa/totp:enroll")
    public ApiResponse<MfaService.Enrollment> enrollMfa(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ApiResponse.success(mfaService.startEnrollment(extractBearer(authorization)));
    }

    /** OPEN-06 P2-1：校验 6 位码并启用 MFA，返回 10 个一次性恢复码。 */
    @PostMapping("/mfa/totp:confirm")
    public ApiResponse<Map<String, List<String>>> confirmMfa(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody MfaCodeRequest request) {
        return ApiResponse.success(Map.of("recovery_codes",
                mfaService.confirmEnrollment(extractBearer(authorization), request.code())));
    }

    /** OPEN-06 P2-1：关闭 MFA，需要当前 TOTP/恢复码验证。 */
    @PostMapping("/mfa:toggle")
    public ApiResponse<Map<String, Boolean>> toggleMfa(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody MfaCodeRequest request) {
        mfaService.disable(extractBearer(authorization), request.code(), request.method());
        return ApiResponse.success(Map.of("disabled", true));
    }

    /** OPEN-06 P2-1：重新生成恢复码，旧批次全部作废。 */
    @PostMapping("/mfa/recovery-codes:regenerate")
    public ApiResponse<Map<String, List<String>>> regenerateRecoveryCodes(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody MfaCodeRequest request) {
        return ApiResponse.success(Map.of("recovery_codes",
                mfaService.regenerateRecoveryCodes(extractBearer(authorization), request.code(), request.method())));
    }

    /** HUB-API-104 令牌端点，P1 支持 grant_type=refresh_token */
    @PostMapping("/token")
    public ApiResponse<TokenPayload> token(@RequestBody TokenRequest request) {
        String grantType = request.grantType() == null ? "refresh_token" : request.grantType();
        if (!"refresh_token".equals(grantType)) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER,
                    "P1 仅支持 refresh_token，authorization_code 待 SSO 里程碑");
        }
        if (request.refreshToken() == null || request.refreshToken().isBlank()) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "refresh_token 不能为空");
        }
        return ApiResponse.success(authService.refresh(request.refreshToken()));
    }

    /** HUB-API-105 刷新令牌 */
    @PostMapping("/token:refresh")
    public ApiResponse<TokenPayload> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.success(authService.refresh(request.refreshToken()));
    }

    /** HUB-API-106 撤销令牌 */
    @PostMapping("/token:revoke")
    public ApiResponse<Map<String, Boolean>> revoke(@Valid @RequestBody RevokeRequest request) {
        return ApiResponse.success(Map.of("revoked", authService.revoke(request.token(), request.tokenTypeHint())));
    }

    /** HUB-API-107 登出 */
    @PostMapping("/logout")
    public ApiResponse<LogoutPayload> logout(@Valid @RequestBody LogoutRequest request) {
        return ApiResponse.success(authService.logout(request.idTokenHint(), request.allSessions()));
    }

    /** OPEN-06 一期：平台身份显式切换到目标租户，签发 30 分钟只读令牌（不换绑 refresh）。 */
    @PostMapping("/tenant:switch")
    public ApiResponse<TokenPayload> switchTenant(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody TenantSwitchRequest request) {
        if (request.targetTenantId() == null) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "target_tenant_id 不能为空");
        }
        return ApiResponse.success(platformAccessService.switchTenant(
                extractBearer(authorization), request.targetTenantId(), request.reason(),
                request.grantId(), request.mode()));
    }

    /** HUB-API-108 用户信息 */
    @GetMapping("/userinfo")
    public ApiResponse<UserInfoPayload> userinfo(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ApiResponse.success(authService.userinfo(extractBearer(authorization)));
    }

    /** 自助修改口令：以当前 access token 识别登录人，校验旧口令后更新 */
    @PostMapping("/password/change")
    public ApiResponse<ChangePasswordResult> changePassword(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.success(authService.changePassword(extractBearer(authorization), request));
    }

    /**
     * PLAT-22 忘记密码（匿名）：SMTP 未配置时返回 UNAVAILABLE，提示联系管理员；
     * 已配置时恒返回 EMAIL 语义，防止账号枚举。
     */
    @PostMapping("/password/forgot")
    public ApiResponse<PasswordResetService.ForgotResult> forgot(
            @RequestBody ForgotPasswordRequest request,
            @RequestHeader(value = "X-Forwarded-For", required = false) String forwardedFor) {
        if (request == null || request.tenantCode() == null || request.tenantCode().isBlank()
                || request.username() == null || request.username().isBlank()) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "租户编码与登录名不能为空");
        }
        String ip = forwardedFor == null ? null : forwardedFor.split(",")[0].trim();
        return ApiResponse.success(passwordResetService.forgot(request.tenantCode().trim(),
                request.username().trim(), ip));
    }

    /** PLAT-22 一次性令牌重置口令（匿名）：单次使用、30 分钟有效，成功后旧令牌全部失效。 */
    @PostMapping("/password/reset")
    public ApiResponse<Map<String, Boolean>> reset(@RequestBody ResetPasswordRequest request) {
        if (request == null || request.token() == null || request.token().isBlank()
                || request.newPassword() == null || request.newPassword().isBlank()) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "令牌与新口令不能为空");
        }
        passwordResetService.reset(request.token().trim(), request.newPassword());
        return ApiResponse.success(Map.of("reset", true));
    }

    private String extractBearer(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "缺少 Bearer 令牌");
        }
        return authorization.substring(BEARER_PREFIX.length()).trim();
    }
}
