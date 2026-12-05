package com.fenglin.audit.web.dto;

/**
 * 保留策略写入请求。scope=GLOBAL 时 tenantId 必须为空；TENANT 时必须为正整数。
 */
public record RetentionPolicyRequest(
        String scope,
        Long tenantId,
        String eventClass,
        Integer onlineMonths,
        Integer archiveYears,
        Boolean enabled,
        String remark) {
}
