package com.fenglin.cloud.iam;

import java.util.List;

/**
 * IAM 请求/响应 DTO 集合，字段与 IAM 开放契约保持一致。
 */
public final class IamDtos {

    private IamDtos() {
    }

    public record LoginRequest(String username, String password, String clientId) {
    }

    public record SwitchTenantRequest(String tenantId) {
    }

    public record UserView(String id, String username, String displayName) {
    }

    public record TenantView(String tenantId, String tenantName, List<String> roles) {
    }

    /**
     * 登录响应。启用 MFA 且需要二次认证时 token 为空，改用 mfaToken 完成挑战或绑定。
     * passwordChangeRequired=true 时 token 为空，改用 passwordChangeToken 完成首次改密。
     */
    public record LoginResponse(String token, long expiresIn, UserView user, List<TenantView> tenants,
                                boolean mfaRequired, boolean mfaEnrollmentRequired, String mfaToken,
                                boolean passwordChangeRequired, String passwordChangeToken) {
    }

    public record TokenStatusResponse(boolean active, int tokenVersion,
                                      boolean passwordChangeRequired, String reason) {
    }

    /**
     * 令牌吊销纪元：全部账号 token_version 之和，任何停止/改密/改角色都会让它单调增大。
     * 网关按此值主动失效本地令牌状态缓存（见 IamTokenStatusClient）。
     */
    public record TokenEpochResponse(long epoch) {
    }

    public record ActivateRequest(String activationToken, String newPassword) {
    }

    public record ChangePasswordRequest(String passwordChangeToken, String oldPassword,
                                        String newPassword) {
    }

    public record SwitchTenantResponse(String token, long expiresIn, String tenantId,
                                       List<String> roles, List<String> permissions) {
    }

    public record MeResponse(UserView user, String tenantId, String clientId,
                             List<String> roles, List<String> permissions) {
    }

    public record UserListItem(String id, String username, String displayName,
                               String status, List<String> roles) {
    }

    /**
     * 费用域审批回退候选（租户管理员 / HR 管理员）。
     */
    public record ApproverCandidate(String userId, String displayName, String role) {
    }

    public record MfaEnrollRequest(String mfaToken) {
    }

    public record MfaCodeRequest(String mfaToken, String code) {
    }

    public record MfaDisableRequest(String code) {
    }

    public record MfaEnrollResponse(String secret, String otpauthUri, List<String> recoveryCodes) {
    }
}
