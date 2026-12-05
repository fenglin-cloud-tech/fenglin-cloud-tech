package com.fenglin.audit.web.dto;

import java.time.Instant;

/**
 * 恢复演练结果：只读回归档对象并复算校验和/链连续性，不把数据写回在线分区。
 */
public record RestoreDrillResult(
        long archiveId,
        long tenantId,
        String partitionKey,
        long logCount,
        long chainCount,
        boolean checksumVerified,
        boolean chainVerified,
        boolean logChainMatched,
        Instant restoredAt,
        String message) {
}
