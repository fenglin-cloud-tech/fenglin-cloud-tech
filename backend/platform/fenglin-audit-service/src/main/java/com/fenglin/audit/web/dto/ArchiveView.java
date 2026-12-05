package com.fenglin.audit.web.dto;

import java.time.Instant;

/**
 * 归档记录视图。URI/校验和属于平台运维可见的完整元数据，租户侧只使用最小视图。
 */
public record ArchiveView(
        long id,
        long tenantId,
        String partitionKey,
        String partitionName,
        Instant periodFrom,
        Instant periodTo,
        String maxEventClass,
        long logCount,
        long chainCount,
        boolean chainVerified,
        String firstChainHash,
        String lastChainHash,
        String archiveUri,
        String manifestUri,
        String archiveSha256,
        String manifestSha256,
        String wormMode,
        Instant retainUntil,
        String objectVersionId,
        String status,
        Instant archivedAt,
        Instant purgedAt,
        String failureReason,
        Instant restoredAt) {
}
