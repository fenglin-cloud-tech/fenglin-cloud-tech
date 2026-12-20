package com.fenglin.cloud.workbench;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/**
 * 内部写幂等：同一租户同一 Idempotency-Key 重放返回首次结果，避免重复点击重复回调源域。
 */
@Component
public class WorkbenchIdempotencyStore {

    private final JdbcTemplate jdbc;

    public WorkbenchIdempotencyStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> find(String tenantId, String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("SELECT response FROM wb_idempotency WHERE tenant_id = ? AND idem_key = ?",
                (rs, i) -> rs.getString("response"), tenantId, key).stream().findFirst();
    }

    public void save(String tenantId, String key, String scope, String response) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            jdbc.update("""
                            INSERT INTO wb_idempotency (tenant_id, idem_key, scope, response,
                                created_at) VALUES (?, ?, ?, ?, ?)
                            """, tenantId, key, scope,
                    response.length() > 4000 ? response.substring(0, 4000) : response,
                    Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 并发同键：首次写入生效
        }
    }
}
