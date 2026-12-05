package com.fenglin.auth.web.dto;

import com.fenglin.auth.entity.PlatformAppointmentApprovalEntity;
import com.fenglin.auth.entity.PlatformAppointmentEntity;

import java.time.Instant;
import java.util.List;

/**
 * OPEN-06 二期 P2-2：任命单视图。
 */
public record AppointmentView(
        long appointmentId,
        String action,
        long subjectUserId,
        long homeTenantId,
        String status,
        String reason,
        long requestedBy,
        Instant requestedAt,
        Instant effectiveAt,
        Instant expireAt,
        String approvalPolicy,
        List<Approval> approvals) {

    public static AppointmentView of(PlatformAppointmentEntity entity,
                                     List<PlatformAppointmentApprovalEntity> approvals) {
        return new AppointmentView(
                entity.getId(),
                entity.getAction(),
                entity.getSubjectUserId(),
                entity.getHomeTenantId(),
                entity.getStatus(),
                entity.getReason(),
                entity.getRequestedBy(),
                entity.getRequestedAt(),
                entity.getEffectiveAt(),
                entity.getExpireAt(),
                entity.getApprovalPolicy(),
                approvals.stream()
                        .map(a -> new Approval(a.getStepNo(), a.getApproverId(), a.getApproverRole(),
                                a.getDecision(), a.getComment(), a.getDecidedAt()))
                        .toList());
    }

    public record Approval(int stepNo, long approverId, String approverRole, String decision,
                           String comment, Instant decidedAt) {
    }
}
