package com.fenglin.cloud.cln.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 写接口幂等（Idempotency-Key）：同租户同 scope 下同键同请求回放首次响应，
 * 同键不同请求返回 409；首次响应快照与业务同库保存，便于跨实例回放。
 */
@Component
public class ClnIdempotency {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    ClnIdempotency(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    /**
     * 处理相关数据。
     *
     * @param scope scope 入参
     * @param key key 入参
     * @param request request 入参
     * @param responseType responseType 入参
     * @param action action 入参
     * @return 处理结果
     */
    public <T> T execute(String scope, String key, Object request, Class<T> responseType,
                         Supplier<T> action) {
        String tenantId = ClnSupport.requireTenant();
        String requestHash = hash(request);
        var existing = jdbc.query("""
                        SELECT request_hash, response_json FROM cln_idempotency
                        WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                        """,
                (rs, i) -> new String[]{rs.getString("request_hash"),
                        rs.getString("response_json")},
                tenantId, scope, key).stream().findFirst();
        if (existing.isPresent()) {
            if (!existing.get()[0].equals(requestHash)) {
                throw new ApiException("FL100409",
                        "幂等键冲突：同一 Idempotency-Key 对应不同请求内容",
                        HttpStatus.CONFLICT);
            }
            if (existing.get()[1] != null) {
                try {
                    return objectMapper.readValue(existing.get()[1], responseType);
                } catch (JsonProcessingException ignored) {
                    // 响应快照不可解析时按首次请求重放业务（极少数类型变更场景）
                }
            }
        }
        T result = action.get();
        try {
            jdbc.update("""
                    INSERT INTO cln_idempotency (tenant_id, scope, idempotency_key, request_hash,
                        response_json, created_at) VALUES (?, ?, ?, ?, ?, ?)
                    """, tenantId, scope, key, requestHash, toJson(result),
                    Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 并发同键：以先写入者为准，本次结果已按同一业务规则计算
        }
        return result;
    }

    private String hash(Object request) {
        return ClnCrypto.sha256Hex(request == null ? "" : toJson(request));
    }

    private String toJson(Object value) {
        if (value == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("幂等请求序列化失败", ex);
        }
    }
}
