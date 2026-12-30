package com.fenglin.cloud.iam.dto;

/**
 * 内部账号开通契约：仅由 HCM 等服务在服务端调用，不通过用户端网关暴露。
 */
public final class IamAccountDtos {

    private IamAccountDtos() {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record ProvisionRequest(String tenantId, String username, String displayName,
                                   String employeeId, String departmentId, String positionId,
                                   String roleCode, String tenantName) {
    }

    /**
     * 开通结果。activationToken 仅在本次响应返回一次（库内只存摘要），
     * 由 HCM / 租户开通编排通过短信/邮件/激活链接等可信渠道交给员工完成首次设置。
     * roleCode 为空时默认 EMPLOYEE；租户开通管理员时传 TENANT_ADMIN。
     */
    public record AccountResponse(String userId, String username, String status, String employeeId,
                                  String activationToken, String activationExpiresAt,
                                  String roleCode) {
    }

    /**
     * 令牌视图对象，仅承载对外展示字段。
     */
    public record ActivationTokenResponse(String userId, String activationToken,
                                          String activationExpiresAt) {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record DisableRequest(String reason) {
    }

    /**
     * 组织请求体，字段与契约 schema 一一对应。
     */
    public record OrgRequest(String departmentId, String positionId) {
    }
}
