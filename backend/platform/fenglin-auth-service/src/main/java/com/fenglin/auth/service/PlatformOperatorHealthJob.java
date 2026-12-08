package com.fenglin.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * OPEN-06 平台运维巡检：活跃运维必须未过期且账号受保护。
 *
 * <p>异常只告警不自动改数据，避免巡检任务绕过双人审批。外部监控可直接查询
 * {@code fenglin_hub.v_platform_operator_health}。</p>
 */
@Component
public class PlatformOperatorHealthJob {

    private static final Logger log = LoggerFactory.getLogger(PlatformOperatorHealthJob.class);

    private static final String SQL = """
            SELECT user_id, home_tenant_id, expire_at, platform_protected,
                   expired_or_missing, unprotected
              FROM fenglin_hub.v_platform_operator_health
            """;

    private final JdbcTemplate jdbcTemplate;
    private final boolean enabled;

    public PlatformOperatorHealthJob(JdbcTemplate jdbcTemplate,
                                     @Value("${fenglin.platform.operator-health-enabled:true}") boolean enabled) {
        this.jdbcTemplate = jdbcTemplate;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        check();
    }

    @Scheduled(cron = "${fenglin.platform.operator-health-cron:0 15 4 * * *}")
    public void check() {
        if (!enabled) {
            return;
        }
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(SQL);
            if (rows.isEmpty()) {
                log.warn("OPEN-06 平台运维巡检：当前没有 ACTIVE 平台运维");
                return;
            }
            int abnormal = 0;
            for (Map<String, Object> row : rows) {
                boolean expired = Boolean.TRUE.equals(row.get("expired_or_missing"));
                boolean unprotected = Boolean.TRUE.equals(row.get("unprotected"));
                if (expired || unprotected) {
                    abnormal++;
                    log.error("OPEN-06 平台运维异常 user={} tenant={} expire_at={} platform_protected={} "
                                    + "expired_or_missing={} unprotected={}",
                            row.get("user_id"), row.get("home_tenant_id"), row.get("expire_at"),
                            row.get("platform_protected"), expired, unprotected);
                }
            }
            if (abnormal == 0) {
                log.info("OPEN-06 平台运维巡检通过：active={} abnormal=0", rows.size());
            }
        } catch (RuntimeException ex) {
            log.error("OPEN-06 平台运维巡检失败：{}", ex.getMessage(), ex);
        }
    }
}
