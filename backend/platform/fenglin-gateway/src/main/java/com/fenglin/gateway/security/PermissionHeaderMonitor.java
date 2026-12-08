package com.fenglin.gateway.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * PLAT-14：X-Permissions 头体积/条数阈值告警。
 *
 * <p>只告警不裁剪，避免改变权限语义；默认 12KB 或 600 条触发，60 秒内最多一条 WARN。</p>
 */
@Component
public class PermissionHeaderMonitor {

    private static final Logger log = LoggerFactory.getLogger(PermissionHeaderMonitor.class);

    private final int warnBytes;
    private final int warnCount;
    private final long warnIntervalMs;
    private final AtomicLong lastWarnAt = new AtomicLong(0);

    public PermissionHeaderMonitor(
            @Value("${fenglin.gateway.permission-header.warn-bytes:12288}") int warnBytes,
            @Value("${fenglin.gateway.permission-header.warn-count:600}") int warnCount,
            @Value("${fenglin.gateway.permission-header.warn-interval-ms:60000}") long warnIntervalMs) {
        this.warnBytes = warnBytes;
        this.warnCount = warnCount;
        this.warnIntervalMs = warnIntervalMs;
    }

    public void check(Long tenantId, Long userId, int count, int bytes) {
        if (!exceeds(count, bytes)) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = lastWarnAt.get();
        if (now - last < warnIntervalMs) {
            return;
        }
        if (!lastWarnAt.compareAndSet(last, now)) {
            return;
        }
        log.warn("PLAT-14 X-Permissions 超阈值 tenant={} user={} count={} bytes={} warn_count={} warn_bytes={}",
                tenantId, userId, count, bytes, warnCount, warnBytes);
    }

    boolean exceeds(int count, int bytes) {
        return count > warnCount || bytes > warnBytes;
    }
}
