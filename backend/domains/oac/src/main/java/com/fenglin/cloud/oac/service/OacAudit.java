package com.fenglin.cloud.oac.service;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;

/**
 * OAC 域审计埋点统一入口：只补齐“变更类操作”的成功审计，
 * 租户/操作人/请求号由 OutboxAuditClient 从 TenantContext 补齐，与既有审计 Outbox 链路一致。
 *
 * <p>action 命名遵循 {@code OAC_<对象>_<动作>}，便于审计中心按域检索与导出。</p>
 */
@Component
public class OacAudit {

    private final AuditClient auditClient;

    public OacAudit(AuditClient auditClient) {
        this.auditClient = auditClient;
    }

    public void record(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, null, null, null, null, action, objectType,
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
