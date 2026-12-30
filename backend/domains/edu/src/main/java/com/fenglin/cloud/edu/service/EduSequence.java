package com.fenglin.cloud.edu.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 业务单号序列：租户 + 单据类型级原子自增。
 * {@link #next} 输出 {prefix}{yyyyMMdd}{6 位}；{@link #nextPlain} 只输出 6 位序列。
 */
@Component
class EduSequence {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final JdbcTemplate jdbc;

    EduSequence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    String next(String seqKey, String prefix) {
        int value = increment(seqKey);
        return prefix + LocalDate.now(EduSupport.ZONE).format(DAY) + String.format("%06d", value);
    }

    String nextPlain(String seqKey) {
        return String.format("%06d", increment(seqKey));
    }

    private int increment(String seqKey) {
        String tenantId = EduSupport.requireTenant();
        for (int attempt = 0; attempt < 3; attempt++) {
            int updated = jdbc.update("""
                    UPDATE edu_sequence SET next_val = next_val + 1
                    WHERE tenant_id = ? AND seq_key = ?
                    """, tenantId, seqKey);
            if (updated == 0) {
                try {
                    jdbc.update("""
                            INSERT INTO edu_sequence (tenant_id, seq_key, next_val) VALUES (?, ?, 1)
                            """, tenantId, seqKey);
                } catch (DuplicateKeyException ignored) {
                    continue;
                }
            }
            Integer value = jdbc.queryForObject("""
                    SELECT next_val FROM edu_sequence WHERE tenant_id = ? AND seq_key = ?
                    """, Integer.class, tenantId, seqKey);
            return value == null ? 1 : value;
        }
        throw new IllegalStateException("业务单号生成失败：" + seqKey);
    }
}
