package com.fenglin.cloud.pay.service;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 薪酬域审计埋点：薪酬档案、薪资项目、社保配置、专项附加扣除、工资条发放与银行代发文件导出。
 * 走既有 Outbox → 审计服务链路，与 PAYROLL_* 事件保持同一采集口径。
 */
@Component
public class PayAudit {

    private final AuditClient auditClient;

    public PayAudit(AuditClient auditClient) {
        this.auditClient = auditClient;
    }

    public void record(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(),
                TenantContext.userId(), TenantContext.userName(), TenantContext.clientId(),
                action, objectType, objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
