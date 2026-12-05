package com.fenglin.audit.web.dto;

import java.time.Instant;

public record RetirementView(
        String partitionKey,
        String partitionName,
        Instant periodFrom,
        Instant periodTo,
        String maxEventClass,
        String status,
        int archiveCount,
        boolean archiveVerified,
        Instant retireAfter,
        Instant purgeAfter,
        int attemptCount,
        String lastError,
        String blockReason,
        Instant updatedAt) {
}
