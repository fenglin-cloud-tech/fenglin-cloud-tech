package com.fenglin.cloud.common.audit;

/**
 * 审计投递入口。P1 起实现由 fl-eventbus 提供：写入本地事务性 Outbox，
 * 再由中继可靠投递到审计中心，业务代码只依赖本接口。
 */
public interface AuditClient {

    void record(AuditEvent event);
}
