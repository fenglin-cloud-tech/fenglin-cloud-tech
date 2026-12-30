package com.fenglin.cloud.iam.dto;

import java.util.List;

/**
 * 平台三员控制台契约：入口、用户与授权、密钥与策略。
 */
public final class PlatformConsoleDtos {

    private PlatformConsoleDtos() {
    }

    /**
     * 身份与权限视图对象，仅承载对外展示字段。
     */
    public record EntryResponse(List<String> entries, List<String> roles,
                                boolean separationOfDutiesOk, String violation) {
    }

    /**
     * 平台记录，作为身份与权限域内部传递的数据载体。
     */
    public record PlatformUser(String userId, String username, String displayName, String status,
                               List<String> roles, String tenantId) {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record CreateUserRequest(String username, String displayName, String role) {
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record CreatedUser(String userId, String username, String displayName, String role,
                              String status, String activationToken, String activationExpiresAt) {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record AssignRolesRequest(List<String> roles) {
    }

    /**
     * 策略记录，作为身份与权限域内部传递的数据载体。
     */
    public record Policy(String key, String value, String description, String updatedAt,
                         String updatedBy) {
    }

    /**
     * 策略请求体，字段与契约 schema 一一对应。
     */
    public record UpdatePolicyRequest(String key, String value, String reason) {
    }

    /**
     * 密钥记录，作为身份与权限域内部传递的数据载体。
     */
    public record KeyInfo(String keyId, String algorithm, String status, String createdAt,
                          boolean active) {
    }
}
