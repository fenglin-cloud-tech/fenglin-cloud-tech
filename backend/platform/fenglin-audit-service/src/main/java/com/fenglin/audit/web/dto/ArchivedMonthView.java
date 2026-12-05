package com.fenglin.audit.web.dto;

import java.time.Instant;

/**
 * 在线查询/链校验命中的退役月份。
 * <p>平台运维可见完整 URI/校验和；租户侧只保留月份、状态与链头，避免泄露存储布局。</p>
 */
public record ArchivedMonthView(
        long tenantId,
        String partitionKey,
        String eventClass,
        long logCount,
        long chainCount,
        boolean chainVerified,
        String firstChainHash,
        String lastChainHash,
        String retentionStatus,
        Instant archivedAt,
        Instant retainUntil,
        String wormMode,
        String archiveUri,
        String manifestUri,
        String archiveSha256,
        String manifestSha256,
        String objectVersionId) {
}
