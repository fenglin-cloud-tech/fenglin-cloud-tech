package com.fenglin.cloud.cln.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 业务单号序列：租户 + 单据类型级原子自增，格式 {prefix}{yyyyMMdd}{6 位}。
 */
@Component
class ClnSequence {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final JdbcTemplate jdbc;

    ClnSequence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    String next(String seqKey, String prefix) {
        String tenantId = ClnSupport.requireTenant();
        for (int attempt = 0; attempt < 3; attempt++) {
            int updated = jdbc.update("""
                    UPDATE cln_sequence SET next_val = next_val + 1
                    WHERE tenant_id = ? AND seq_key = ?
                    """, tenantId, seqKey);
            if (updated == 0) {
                try {
                    jdbc.update("""
                            INSERT INTO cln_sequence (tenant_id, seq_key, next_val) VALUES (?, ?, 1)
                            """, tenantId, seqKey);
                } catch (DuplicateKeyException ignored) {
                    continue;
                }
            }
            Integer value = jdbc.queryForObject("""
                    SELECT next_val FROM cln_sequence WHERE tenant_id = ? AND seq_key = ?
                    """, Integer.class, tenantId, seqKey);
            return prefix + LocalDate.now(ClnSupport.ZONE).format(DAY)
                    + String.format("%06d", value == null ? 1 : value);
        }
        throw new IllegalStateException("业务单号生成失败：" + seqKey);
    }
}
