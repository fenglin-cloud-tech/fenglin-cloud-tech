package com.fenglin.audit.web.dto;

import java.time.Instant;

public record RetentionPolicyView(
        long id,
        String scope,
        Long tenantId,
        String eventClass,
        int onlineMonths,
        int archiveYears,
        boolean enabled,
        String remark,
        Instant updatedAt) {
}
