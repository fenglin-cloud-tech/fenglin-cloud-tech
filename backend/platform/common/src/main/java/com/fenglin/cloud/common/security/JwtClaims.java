package com.fenglin.cloud.common.security;

import java.util.List;

/**
 * 访问令牌中的身份与授权快照。
 * tenantId 可为空（未选择租户的登录态）；tokenVersion 用于账号停用/改密后的即时吊销。
 */
public record JwtClaims(
        String userId,
        String userName,
        String tenantId,
        String clientId,
        List<String> roles,
        List<String> permissions,
        int tokenVersion) {

    /** 兼容旧调用点：未显式指定令牌版本时按 0 处理。 */
    public JwtClaims(String userId, String userName, String tenantId, String clientId,
                     List<String> roles, List<String> permissions) {
        this(userId, userName, tenantId, clientId, roles, permissions, 0);
    }
}
