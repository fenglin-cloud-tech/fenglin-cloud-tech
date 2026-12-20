package com.fenglin.cloud.iam;

import java.util.List;

/**
 * 平台三员控制台契约：入口、用户与授权、密钥与策略。
 */
public final class PlatformConsoleDtos {

    private PlatformConsoleDtos() {
    }

    public record EntryResponse(List<String> entries, List<String> roles,
                                boolean separationOfDutiesOk, String violation) {
    }

    public record PlatformUser(String userId, String username, String displayName, String status,
                               List<String> roles, String tenantId) {
    }

    public record CreateUserRequest(String username, String displayName, String role) {
    }

    public record CreatedUser(String userId, String username, String displayName, String role,
                              String status, String activationToken, String activationExpiresAt) {
    }

    public record AssignRolesRequest(List<String> roles) {
    }

    public record Policy(String key, String value, String description, String updatedAt,
                         String updatedBy) {
    }

    public record UpdatePolicyRequest(String key, String value, String reason) {
    }

    public record KeyInfo(String keyId, String algorithm, String status, String createdAt,
                          boolean active) {
    }
}
