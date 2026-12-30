package com.fenglin.cloud.tenant.dao;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 租户管理员账号与激活链接记录：一个租户一个初始管理员，重试时覆盖为最新链接。
 */
@Repository
public class TenantAdminAccountRepository {

    private final JdbcTemplate jdbc;

    public TenantAdminAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Row(String tenantId, String userId, String username, String employeeId,
                      String status, String activationLink, Instant activationExpiresAt,
                      String provisioningId, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<Row> find(String tenantId) {
        return jdbc.query("SELECT tenant_id, user_id, username, employee_id, status, activation_link, "
                + "activation_expires_at, provisioning_id, created_at, "
                + "updated_at FROM tenant_admin_account WHERE tenant_id = ?",
                (rs, i) -> new Row(rs.getString("tenant_id"), rs.getString("user_id"),
                        rs.getString("username"), rs.getString("employee_id"),
                        rs.getString("status"), rs.getString("activation_link"),
                        rs.getTimestamp("activation_expires_at") == null ? null
                                : rs.getTimestamp("activation_expires_at").toInstant(),
                        rs.getString("provisioning_id"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()), tenantId).stream().findFirst();
    }

    /**
     * 保存相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void upsert(Row row) {
        int updated = jdbc.update("""
                UPDATE tenant_admin_account SET user_id = ?, username = ?, employee_id = ?,
                    status = ?, activation_link = ?, activation_expires_at = ?,
                    provisioning_id = ?, updated_at = ?
                WHERE tenant_id = ?
                """, row.userId(), row.username(), row.employeeId(), row.status(),
                row.activationLink(), ts(row.activationExpiresAt()), row.provisioningId(),
                ts(row.updatedAt()), row.tenantId());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO tenant_admin_account (tenant_id, user_id, username, employee_id,
                        status, activation_link, activation_expires_at, provisioning_id,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.tenantId(), row.userId(), row.username(), row.employeeId(), row.status(),
                    row.activationLink(), ts(row.activationExpiresAt()), row.provisioningId(),
                    ts(row.createdAt()), ts(row.updatedAt()));
        }
    }

    private static Timestamp ts(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
