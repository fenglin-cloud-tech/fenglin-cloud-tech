package com.fenglin.auth.web;

import com.fenglin.auth.service.AuthService;
import com.fenglin.auth.service.MfaService;
import com.fenglin.auth.service.PasswordResetService;
import com.fenglin.auth.service.PlatformWriteService;
import com.fenglin.auth.web.dto.PrincipalPermissionPayload;
import com.fenglin.auth.web.dto.PrincipalProfilePayload;
import com.fenglin.auth.web.dto.WriteAuthorizeRequest;
import com.fenglin.auth.web.dto.WriteAuthorizeResponse;
import com.fenglin.auth.web.dto.WriteFinalizeRequest;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 网关使用的内部契约：令牌撤销与会话状态校验。
 * 《接口文档》未定义该内部接口（INT-1xx 未覆盖），属 P1 契约缺口，待补充。
 */
@RestController
@RequestMapping("/internal/v1/auth")
public class InternalAuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final MfaService mfaService;
    private final PlatformWriteService platformWriteService;

    public InternalAuthController(AuthService authService, PasswordResetService passwordResetService,
                                  MfaService mfaService, PlatformWriteService platformWriteService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.mfaService = mfaService;
        this.platformWriteService = platformWriteService;
    }

    @GetMapping("/revocations/{jti}")
    public ApiResponse<Map<String, Boolean>> revoked(@PathVariable String jti) {
        return ApiResponse.success(Map.of("revoked", authService.isRevokedJti(jti)));
    }

    @GetMapping("/sessions/{sessionId}/status")
    public ApiResponse<Map<String, Boolean>> sessionStatus(@PathVariable String sessionId) {
        return ApiResponse.success(Map.of("online", authService.isSessionOnline(sessionId)));
    }

    /**
     * IAM 管理员重置口令后调用：吊销该用户全部会话与刷新令牌（复用登出链路）。
     */
    @PostMapping("/users/{userId}/sessions:revoke")
    public ApiResponse<Map<String, Integer>> revokeUserSessions(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @PathVariable long userId) {
        return ApiResponse.success(Map.of("closed_sessions", authService.revokeAllSessions(tenantId, userId)));
    }

    /**
     * PLAT-10：网关权限解析回源。pv 为网关期望校验的版本号（提示值），
     * 响应中的 permission_version 为权威值，网关以响应为准刷新缓存。
     */
    @GetMapping("/principals/{userId}/permissions")
    public ApiResponse<PrincipalPermissionPayload> principalPermissions(
            @PathVariable long userId,
            @RequestParam(required = false) Long pv) {
        return ApiResponse.success(authService.permissionsOf(userId));
    }

    /** COL-21：云协在线成员批量解析姓名/头像，仅返回展示字段。 */
    @GetMapping("/principals:batch")
    public ApiResponse<List<PrincipalProfilePayload>> principalProfiles(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @RequestParam("userIds") String userIds) {
        List<Long> ids;
        try {
            ids = Arrays.stream(userIds.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .map(Long::valueOf)
                    .distinct()
                    .toList();
        } catch (NumberFormatException ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "userIds 必须是逗号分隔的数字");
        }
        return ApiResponse.success(authService.profilesOf(tenantId, ids));
    }

    /** PLAT-22：网关比对的权威用户令牌版本（每次请求实时查询，不做缓存）。 */
    @GetMapping("/principals/{userId}/token-version")
    public ApiResponse<Map<String, Long>> tokenVersion(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @PathVariable long userId) {
        return ApiResponse.success(Map.of("token_version", authService.tokenVersionOf(tenantId, userId)));
    }

    /** PLAT-22：管理员重置口令后递增令牌版本，令该用户旧 access token 全部失效。 */
    @PostMapping("/users/{userId}/token-version:bump")
    public ApiResponse<Map<String, Long>> bumpTokenVersion(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @PathVariable long userId) {
        return ApiResponse.success(Map.of("token_version", authService.bumpTokenVersion(tenantId, userId)));
    }

    /** OPEN-06 P2-1：IAM 管理员重置普通用户 MFA；清密钥、作废恢复码、吊销会话并递增令牌版本。 */
    @PostMapping("/users/{userId}/mfa:reset")
    public ApiResponse<Map<String, Boolean>> resetUserMfa(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @RequestHeader(value = "X-Operator-Id", required = false) Long operatorId,
            @PathVariable long userId) {
        return ApiResponse.success(Map.of("reset",
                mfaService.adminReset(tenantId, userId, operatorId == null ? 0L : operatorId)));
    }

    /** PLAT-22：管理员生成一次性重置链接（无 SMTP 时的兜底，由管理员线下转交）。 */
    @PostMapping("/users/{userId}/password-reset-link")
    public ApiResponse<PasswordResetService.AdminResetLink> createPasswordResetLink(
            @RequestHeader(TenantHeaders.TENANT_ID) long tenantId,
            @RequestHeader(value = "X-Operator-Id", required = false) Long operatorId,
            @RequestHeader(value = "X-Forwarded-For", required = false) String forwardedFor,
            @PathVariable long userId) {
        String ip = forwardedFor == null ? null : forwardedFor.split(",")[0].trim();
        return ApiResponse.success(passwordResetService.createAdminLink(tenantId, userId,
                operatorId == null ? 0L : operatorId, ip));
    }

    /** OPEN-06 二期 2.1：网关写令牌授权（动作目录、工单、审批完整性、原子消费与执行记录）。 */
    @PostMapping("/platform-write/authorize")
    public ApiResponse<WriteAuthorizeResponse> authorizeWrite(@RequestBody WriteAuthorizeRequest request) {
        return ApiResponse.success(platformWriteService.authorize(request));
    }

    /** OPEN-06 二期 2.1：网关下游非 2xx 时回填执行失败。 */
    @PostMapping("/platform-write/executions/{id}:finalize")
    public ApiResponse<Map<String, Boolean>> finalizeWriteExecution(
            @PathVariable long id,
            @RequestBody(required = false) WriteFinalizeRequest request) {
        String message = request == null ? null : request.errorMessage();
        return ApiResponse.success(Map.of("finalized", platformWriteService.finalizeFailure(id, message)));
    }
}
