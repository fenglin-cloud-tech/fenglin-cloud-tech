package com.fenglin.cloud.tenant.suite;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 租户级互斥锁：开通/安装/升级/卸载串行执行，锁过期由后台或下一次抢占清理。
 */
@Repository
public class TenantOperationLockRepository {

    private final JdbcTemplate jdbc;

    public TenantOperationLockRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 处理相关数据，入参依次为租户标识、operation 入参、owner 入参、ttl 入参。
     *
     * @param tenantId 租户标识
     *
     * @param operation operation 入参
     *
     * @param owner owner 入参
     *
     * @param ttl ttl 入参
     *
     * @return 相关数据
     */
    public boolean acquire(String tenantId, String operation, String owner, Duration ttl) {
        Instant now = Instant.now();
        jdbc.update("DELETE FROM tenant_operation_lock WHERE tenant_id = ? AND expires_at < ?",
                tenantId, Timestamp.from(now));
        try {
            jdbc.update("""
                            INSERT INTO tenant_operation_lock (tenant_id, operation, owner,
                                locked_at, expires_at)
                            VALUES (?, ?, ?, ?, ?)
                            """,
                    tenantId, operation, owner, Timestamp.from(now),
                    Timestamp.from(now.plus(ttl)));
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    /**
     * 处理相关数据，入参依次为租户标识、owner 入参。
     *
     * @param tenantId 租户标识
     *
     * @param owner owner 入参
     */
    public void release(String tenantId, String owner) {
        jdbc.update("DELETE FROM tenant_operation_lock WHERE tenant_id = ? AND owner = ?",
                tenantId, owner);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<String> holder(String tenantId) {
        return jdbc.query("SELECT operation FROM tenant_operation_lock WHERE tenant_id = ?",
                (rs, i) -> rs.getString("operation"), tenantId).stream().findFirst();
    }
}
