package com.fenglin.cloud.edu.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 冲突留痕：排课被拒后仍需要留证据，因此用 REQUIRES_NEW 独立事务写入，
 * 不随主事务回滚；{@code ON CONFLICT DO NOTHING} 保证重复检测幂等。
 */
@Component
class EduConflictRecorder {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate requiresNew;

    EduConflictRecorder(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void record(String tenantId, String term, String scheduleId, List<Map<String, Object>> conflicts) {
        if (conflicts == null || conflicts.isEmpty()) {
            return;
        }
        requiresNew.executeWithoutResult(status -> {
            Timestamp now = Timestamp.from(Instant.now());
            for (Map<String, Object> conflict : conflicts) {
                String type = String.valueOf(conflict.get("conflictType"));
                Object other = conflict.get("conflictingScheduleId");
                String key = type + ":" + (other == null ? "none" : other);
                jdbc.update("""
                        INSERT INTO edu_schedule_conflict (id, tenant_id, term, conflict_type,
                            schedule_id, conflicting_schedule_id, conflict_key, detail, detected_at,
                            resolution)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
                        ON CONFLICT DO NOTHING
                        """, EduSupport.id("cft"), tenantId, term, type, scheduleId,
                        other == null ? null : String.valueOf(other), key,
                        String.valueOf(conflict.get("detail")), now);
            }
        });
    }
}
