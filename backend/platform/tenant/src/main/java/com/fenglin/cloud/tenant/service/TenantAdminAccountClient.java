package com.fenglin.cloud.tenant.service;

/**
 * IAM 内部账号契约（租户开通调用）：创建租户管理员并取得一次性激活令牌。
 * 返回的令牌只用于拼接激活链接，租户中台不落库其他凭据。
 */
public interface TenantAdminAccountClient {

    Result ensureAdmin(String tenantId, String tenantName, String username, String displayName,
                       String employeeId, String mobile, String email);

    Result reissue(String tenantId, String userId);

    record Result(String userId, String username, String employeeId, String status,
                  String activationToken, String activationExpiresAt, String roleCode) {
    }
}
