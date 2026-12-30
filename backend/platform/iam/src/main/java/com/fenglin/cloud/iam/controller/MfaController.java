package com.fenglin.cloud.iam.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.common.security.PublicEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.dto.IamDtos;
import com.fenglin.cloud.iam.mfa.MfaService;
import com.fenglin.cloud.iam.service.AuthService;

/**
 * 管理端 MFA（TOTP）：
 * - /verify 用挑战令牌 + 动态码换取正式令牌；
 * - /enroll、/activate 用挑战令牌完成首次绑定（网关放行，不注入身份头）；
 * - /status、/disable 需要正常登录态。
 */
@Tag(name = "身份与权限 · Mfa")
@RestController
public class MfaController {

    private final MfaService mfaService;
    private final AuthService authService;
    private final JwtService jwtService;
    private final AuditClient auditClient;

    public MfaController(MfaService mfaService, AuthService authService,
                         JwtService jwtService, AuditClient auditClient) {
        this.mfaService = mfaService;
        this.authService = authService;
        this.jwtService = jwtService;
        this.auditClient = auditClient;
    }

    @PublicEndpoint
    @PostMapping({"/api/v1/auth/mfa/enroll", "/api/auth/mfa/enroll"})
    public ApiResponse<IamDtos.MfaEnrollResponse> enroll(
            @Valid @RequestBody(required = false) IamDtos.MfaEnrollRequest request,
            HttpServletRequest http) {
        JwtService.MfaChallenge challenge = challenge(request == null ? null : request.mfaToken());
        MfaService.EnrollResult result = mfaService.enroll(challenge.userId(), challenge.userName());
        audit(challenge.userId(), challenge.userName(), challenge.clientId(), "MFA_ENROLL",
                "SUCCESS", "生成动态口令绑定信息", http);
        return ApiResponse.ok(new IamDtos.MfaEnrollResponse(result.secret(),
                result.otpauthUri(), result.recoveryCodes()));
    }

    @PublicEndpoint
    @PostMapping({"/api/v1/auth/mfa/activate", "/api/auth/mfa/activate"})
    public ApiResponse<Map<String, Object>> activate(@Valid @RequestBody IamDtos.MfaCodeRequest request,
                                                     HttpServletRequest http) {
        JwtService.MfaChallenge challenge = challenge(request == null ? null : request.mfaToken());
        mfaService.activate(challenge.userId(), request == null ? null : request.code());
        audit(challenge.userId(), challenge.userName(), challenge.clientId(), "MFA_ACTIVATE",
                "SUCCESS", "动态口令绑定完成", http);
        return ApiResponse.ok(Map.of("status", "ACTIVE", "mfaEnabled", true));
    }

    @PublicEndpoint
    @PostMapping({"/api/v1/auth/mfa/verify", "/api/auth/mfa/verify"})
    public ApiResponse<IamDtos.LoginResponse> verify(@Valid @RequestBody IamDtos.MfaCodeRequest request,
                                                     HttpServletRequest http) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return ApiResponse.ok(
                authService.completeMfaLogin(request.mfaToken(), request.code(), ip(http)));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @AuthenticatedEndpoint
    @GetMapping({"/api/v1/auth/mfa/status", "/api/auth/mfa/status"})
    public ApiResponse<Map<String, Object>> status() {
        String userId = requireUser();
        MfaService.Status status = mfaService.status(userId);
        return ApiResponse.ok(Map.of(
                "mfaAvailable", mfaService.enabled(),
                "enrolled", status.enrolled(),
                "active", status.active(),
                "recoveryCodesLeft", status.recoveryCodesLeft()));
    }

    @AuthenticatedEndpoint
    @PostMapping({"/api/v1/auth/mfa/disable", "/api/auth/mfa/disable"})
    public ApiResponse<Map<String, Object>> disable(@Valid @RequestBody IamDtos.MfaDisableRequest request,
                                                    HttpServletRequest http) {
        String userId = requireUser();
        mfaService.disable(userId, request == null ? null : request.code());
        audit(userId, TenantContext.userName(), TenantContext.clientId(), "MFA_DISABLE",
                "SUCCESS", "已解绑动态口令", http);
        return ApiResponse.ok(Map.of("status", "DISABLED", "mfaEnabled", false));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @AuthenticatedEndpoint
    @GetMapping({"/api/v1/auth/mfa/recovery-codes", "/api/auth/mfa/recovery-codes"})
    public ApiResponse<List<String>> recoveryCodesHint() {
        requireUser();
        MfaService.Status status = mfaService.status(TenantContext.userId());
        return ApiResponse.ok(List.of("剩余恢复码数量：" + status.recoveryCodesLeft()));
    }

    private JwtService.MfaChallenge challenge(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.unauthorized("缺少 MFA 挑战令牌");
        }
        try {
            return jwtService.parseMfaChallenge(token);
        } catch (RuntimeException ex) {
            throw ApiException.unauthorized("MFA 挑战令牌无效或已过期");
        }
    }

    private static String requireUser() {
        String userId = TenantContext.userId();
        if (userId == null || userId.isBlank()) {
            throw ApiException.unauthorized("登录态缺失");
        }
        return userId;
    }

    private void audit(String actorId, String actorName, String clientId, String action,
                       String result, String detail, HttpServletRequest http) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), actorId, actorName,
                clientId == null ? TenantContext.clientId() : clientId, action, "mfa",
                null, result, detail, null, ip(http), Instant.now()));
    }

    private static String ip(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
