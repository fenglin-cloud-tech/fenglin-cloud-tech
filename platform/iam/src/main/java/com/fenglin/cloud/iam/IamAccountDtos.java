package com.fenglin.cloud.iam;

/**
 * 内部账号开通契约：仅由 HCM 等服务在服务端调用，不通过用户端网关暴露。
 */
public final class IamAccountDtos {

    private IamAccountDtos() {
    }

    public record ProvisionRequest(String tenantId, String username, String displayName,
                                   String employeeId, String departmentId, String positionId) {
    }

    /**
     * 开通结果。activationToken 仅在本次响应返回一次（库内只存摘要），
     * 由 HCM 通过短信/邮件等可信渠道交给员工完成首次设置。
     */
    public record AccountResponse(String userId, String username, String status, String employeeId,
                                  String activationToken, String activationExpiresAt) {
    }

    public record ActivationTokenResponse(String userId, String activationToken,
                                          String activationExpiresAt) {
    }

    public record DisableRequest(String reason) {
    }

    public record OrgRequest(String departmentId, String positionId) {
    }
}
