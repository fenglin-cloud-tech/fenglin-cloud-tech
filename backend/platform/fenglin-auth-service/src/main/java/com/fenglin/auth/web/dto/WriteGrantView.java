package com.fenglin.auth.web.dto;

import com.fenglin.auth.entity.PlatformWriteGrantApprovalEntity;
import com.fenglin.auth.entity.PlatformWriteGrantEntity;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * OPEN-06 二期 2.1：跨租户写工单视图。
 */
public record WriteGrantView(
        long grantId,
        long targetTenantId,
        String actionCode,
        Map<String, Object> targetFilter,
        String ticketNo,
        String reason,
        String riskClass,
        String approvalPolicy,
        String status,
        long requestedBy,
        Instant requestedAt,
        Long approvedBy,
        Instant approvedAt,
        Long secondApprovedBy,
        Instant secondApprovedAt,
        Instant effectiveFrom,
        Instant effectiveTo,
        int maxUses,
        int usedCount,
        Long revokedBy,
        Instant revokedAt,
        String revokeReason,
        List<Approval> approvals) {

    public static WriteGrantView of(PlatformWriteGrantEntity entity,
                                    List<PlatformWriteGrantApprovalEntity> approvals) {
        return new WriteGrantView(
                entity.getId(),
                entity.getTargetTenantId(),
                entity.getActionCode(),
                Map.of(),
                entity.getTicketNo(),
                entity.getReason(),
                entity.getRiskClass(),
                entity.getApprovalPolicy(),
                entity.getStatus(),
                entity.getRequestedBy(),
                entity.getRequestedAt(),
                entity.getApprovedBy(),
                entity.getApprovedAt(),
                entity.getSecondApprovedBy(),
                entity.getSecondApprovedAt(),
                entity.getEffectiveFrom(),
                entity.getEffectiveTo(),
                entity.getMaxUses() == null ? 1 : entity.getMaxUses(),
                entity.getUsedCount() == null ? 0 : entity.getUsedCount(),
                entity.getRevokedBy(),
                entity.getRevokedAt(),
                entity.getRevokeReason(),
                approvals.stream()
                        .map(a -> new Approval(a.getStepNo(), a.getApproverId(), a.getApproverRole(),
                                a.getDecision(), a.getComment(), a.getMfaAt(), a.getDecidedAt()))
                        .toList());
    }

    public record Approval(int stepNo, long approverId, String approverRole, String decision,
                           String comment, Instant mfaAt, Instant decidedAt) {
    }
}
