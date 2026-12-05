package com.fenglin.auth.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.auth.entity.PlatformAppointmentApprovalEntity;
import com.fenglin.auth.entity.PlatformAppointmentEntity;
import com.fenglin.auth.entity.PlatformOperatorEntity;
import com.fenglin.auth.entity.TenantEntity;
import com.fenglin.auth.entity.UserEntity;
import com.fenglin.auth.mapper.PlatformAppointmentApprovalMapper;
import com.fenglin.auth.mapper.PlatformAppointmentMapper;
import com.fenglin.auth.mapper.PlatformOperatorMapper;
import com.fenglin.auth.mapper.TenantMapper;
import com.fenglin.auth.mapper.UserMapper;
import com.fenglin.auth.web.dto.AppointmentView;
import com.fenglin.auth.web.dto.CreateAppointmentRequest;
import com.fenglin.auth.web.dto.PlatformOperatorView;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * OPEN-06 二期 P2-2：平台超管任命、审批、撤销、续期、强制任期与平台运维 MFA 重置。
 *
 * <p>身份仍以全局白名单 {@code hub_platform_operator} 为唯一来源；任命单与审批记录同样
 * 是全局表，不启用租户 RLS。所有状态变化写平台作用域 HIGH 审计（tenant_id=-1），
 * 审计写入失败时事务回滚，避免“任命生效但审计缺失”。</p>
 *
 * <p>安全约束：申请人不得自批、同一审批人不得跨步、审批链固定 OPERATOR + SECURITY，
 * 最后一名启用中的平台运维不可被罢免。预约生效与到期由 {@code effective_at/expire_at}
 * 在查询侧 lazy 判定，不依赖定时任务。</p>
 */
@Service
public class PlatformOperatorAdminService {

    public static final String PERM_APPOINT_REQUEST = "platform:operator:appoint:request";
    public static final String PERM_APPOINT_APPROVE = "platform:operator:appoint:approve";
    public static final String PERM_APPOINT_APPROVE_SECURITY =
            "platform:operator:appoint:approve:security";
    public static final String PERM_REVOKE = "platform:operator:revoke";
    public static final String PERM_READ = "platform:operator:read";
    public static final String PERM_MFA_RESET = "platform:operator:mfa:reset";

    private static final String ACTION_APPOINT = "APPOINT";
    private static final String ACTION_REVOKE = "REVOKE";
    private static final String ACTION_RENEW = "RENEW";
    private static final String ACTION_MFA_RESET = "MFA_RESET";

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String STATUS_EFFECTIVE = "EFFECTIVE";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String USER_STATUS_ACTIVE = "ACTIVE";

    private static final String POLICY_SINGLE = "SINGLE";
    private static final String POLICY_DUAL = "DUAL";
    private static final String ROLE_OPERATOR = "OPERATOR";
    private static final String ROLE_SECURITY = "SECURITY";
    private static final String DECISION_APPROVE = "APPROVE";
    private static final String DECISION_REJECT = "REJECT";
    private static final Duration MAX_TERM = Duration.ofDays(180);

    private final PlatformOperatorMapper operatorMapper;
    private final PlatformAppointmentMapper appointmentMapper;
    private final PlatformAppointmentApprovalMapper approvalMapper;
    private final UserMapper userMapper;
    private final TenantMapper tenantMapper;
    private final PlatformAccessService platformAccessService;
    private final MfaService mfaService;
    private final AuthService authService;
    private final AuditSink auditSink;

    public PlatformOperatorAdminService(PlatformOperatorMapper operatorMapper,
                                        PlatformAppointmentMapper appointmentMapper,
                                        PlatformAppointmentApprovalMapper approvalMapper,
                                        UserMapper userMapper, TenantMapper tenantMapper,
                                        PlatformAccessService platformAccessService,
                                        MfaService mfaService, AuthService authService,
                                        AuditSink auditSink) {
        this.operatorMapper = operatorMapper;
        this.appointmentMapper = appointmentMapper;
        this.approvalMapper = approvalMapper;
        this.userMapper = userMapper;
        this.tenantMapper = tenantMapper;
        this.platformAccessService = platformAccessService;
        this.mfaService = mfaService;
        this.authService = authService;
        this.auditSink = auditSink;
    }

    /** 提名任命或续期；审批通过前不改变白名单。 */
    @Transactional
    public AppointmentView createAppointment(CreateAppointmentRequest request, long operatorId) {
        String action = normalizeAction(request.action());
        if (!ACTION_APPOINT.equals(action) && !ACTION_RENEW.equals(action)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "action 仅支持 APPOINT / RENEW");
        }
        requireActiveOperator(operatorId);
        validateWindow(request.effectiveAt(), request.expireAt());
        long subjectUserId = request.subjectUserId();
        long homeTenantId = request.homeTenantId();
        requireActiveTenant(homeTenantId);
        requireActiveSubject(homeTenantId, subjectUserId);
        if (ACTION_RENEW.equals(action)) {
            PlatformOperatorEntity current = requireOperator(subjectUserId);
            if (!STATUS_ACTIVE.equals(current.getStatus()) || current.getRevokedAt() != null) {
                throw new BizException(CommonErrorCode.CONFLICT, "该用户已被罢免，不能续期");
            }
        }
        appointmentMapper.lockSubject(subjectUserId);
        requireNoPendingAppointment(subjectUserId);

        String policy = request.approvalPolicy() == null || request.approvalPolicy().isBlank()
                ? POLICY_DUAL : request.approvalPolicy().trim().toUpperCase();
        if (!POLICY_DUAL.equals(policy) && !POLICY_SINGLE.equals(policy)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "approval_policy 仅支持 SINGLE / DUAL");
        }
        Instant now = Instant.now();
        PlatformAppointmentEntity appointment = new PlatformAppointmentEntity();
        appointment.setId(IdWorker.getId());
        appointment.setAction(action);
        appointment.setSubjectUserId(subjectUserId);
        appointment.setHomeTenantId(homeTenantId);
        appointment.setStatus(STATUS_PENDING);
        appointment.setReason(request.reason().trim());
        appointment.setRequestedBy(operatorId);
        appointment.setRequestedAt(now);
        appointment.setEffectiveAt(request.effectiveAt());
        appointment.setExpireAt(request.expireAt());
        appointment.setApprovalPolicy(policy);
        appointment.setCreatedAt(now);
        appointment.setUpdatedAt(now);
        appointment.setDeleted(0);
        appointment.setVersion(0);
        try {
            appointmentMapper.insert(appointment);
        } catch (DuplicateKeyException ex) {
            throw new BizException(CommonErrorCode.CONFLICT, "该用户已有待审批的任命单");
        }
        audit("PLATFORM_OPERATOR_APPOINTMENT_REQUESTED", action, appointment, operatorId,
                "PENDING", Map.of("reason", appointment.getReason(),
                        "approval_policy", policy));
        return AppointmentView.of(appointment, List.of());
    }

    /** 发起罢免：创建 REVOKE 任命单，审批通过后立即失效并吊销会话。 */
    @Transactional
    public AppointmentView requestRevoke(long subjectUserId, String reason, long operatorId) {
        requireActiveOperator(operatorId);
        PlatformOperatorEntity current = requireOperator(subjectUserId);
        if (!STATUS_ACTIVE.equals(current.getStatus()) || current.getRevokedAt() != null) {
            throw new BizException(CommonErrorCode.CONFLICT, "该用户已不在平台运维名单中");
        }
        appointmentMapper.lockSubject(subjectUserId);
        requireNoPendingAppointment(subjectUserId);

        Instant now = Instant.now();
        PlatformAppointmentEntity appointment = new PlatformAppointmentEntity();
        appointment.setId(IdWorker.getId());
        appointment.setAction(ACTION_REVOKE);
        appointment.setSubjectUserId(subjectUserId);
        appointment.setHomeTenantId(current.getHomeTenantId());
        appointment.setStatus(STATUS_PENDING);
        appointment.setReason(reason.trim());
        appointment.setRequestedBy(operatorId);
        appointment.setRequestedAt(now);
        appointment.setEffectiveAt(now);
        appointment.setApprovalPolicy(POLICY_DUAL);
        appointment.setCreatedAt(now);
        appointment.setUpdatedAt(now);
        appointment.setDeleted(0);
        appointment.setVersion(0);
        try {
            appointmentMapper.insert(appointment);
        } catch (DuplicateKeyException ex) {
            throw new BizException(CommonErrorCode.CONFLICT, "该用户已有待审批的任命单");
        }
        audit("PLATFORM_OPERATOR_REVOKE_REQUESTED", ACTION_REVOKE, appointment, operatorId,
                "PENDING", Map.of("reason", appointment.getReason()));
        return AppointmentView.of(appointment, List.of());
    }

    /** 平台运维 MFA 重置：创建 SINGLE 审批单，由另一名启用中的平台运维批准后执行。 */
    @Transactional
    public AppointmentView requestMfaReset(long subjectUserId, long operatorId) {
        requireActiveOperator(operatorId);
        if (subjectUserId == operatorId) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "不能重置自己的 MFA");
        }
        PlatformOperatorEntity subject = requireOperator(subjectUserId);
        if (!platformAccessService.isActiveOperator(subjectUserId)) {
            throw new BizException(CommonErrorCode.CONFLICT, "目标用户不是启用中的平台运维");
        }
        appointmentMapper.lockSubject(subjectUserId);
        requireNoPendingAppointment(subjectUserId);

        Instant now = Instant.now();
        PlatformAppointmentEntity appointment = new PlatformAppointmentEntity();
        appointment.setId(IdWorker.getId());
        appointment.setAction(ACTION_MFA_RESET);
        appointment.setSubjectUserId(subjectUserId);
        appointment.setHomeTenantId(subject.getHomeTenantId());
        appointment.setStatus(STATUS_PENDING);
        appointment.setReason("平台运维 MFA 重置");
        appointment.setRequestedBy(operatorId);
        appointment.setRequestedAt(now);
        appointment.setEffectiveAt(now);
        appointment.setApprovalPolicy(POLICY_SINGLE);
        appointment.setCreatedAt(now);
        appointment.setUpdatedAt(now);
        appointment.setDeleted(0);
        appointment.setVersion(0);
        try {
            appointmentMapper.insert(appointment);
        } catch (DuplicateKeyException ex) {
            throw new BizException(CommonErrorCode.CONFLICT, "该用户已有待审批的任命单");
        }
        audit("PLATFORM_OPERATOR_MFA_RESET_REQUESTED", ACTION_MFA_RESET, appointment, operatorId,
                "PENDING", Map.of());
        return AppointmentView.of(appointment, List.of());
    }

    /** 审批通过；最后一步完成后在同一事务内执行任免动作。 */
    @Transactional
    public AppointmentView approve(long appointmentId, String comment, long operatorId,
                                   String permissionsHeader) {
        appointmentMapper.lockLifecycle();
        PlatformAppointmentEntity appointment = requirePendingAppointment(appointmentId);
        appointmentMapper.lockSubject(appointment.getSubjectUserId());
        appointment = requirePendingAppointment(appointmentId);
        List<PlatformAppointmentApprovalEntity> approvals = listApprovals(appointmentId);
        requireNoRejection(approvals);
        Step step = nextStep(appointment, approvals);
        validateApprover(appointment, step, operatorId, permissionsHeader, approvals);

        recordApproval(appointment, step, operatorId, DECISION_APPROVE, comment);
        if (!step.finalStep()) {
            audit("PLATFORM_OPERATOR_APPROVED", appointment.getAction(), appointment, operatorId,
                    "PENDING", Map.of("step_no", step.stepNo(), "approver_role", step.role()));
            return AppointmentView.of(appointment, listApprovals(appointmentId));
        }

        execute(appointment, operatorId);
        appointment.setStatus(STATUS_EFFECTIVE);
        appointment.setUpdatedAt(Instant.now());
        appointmentMapper.updateById(appointment);
        audit("PLATFORM_OPERATOR_APPROVED", appointment.getAction(), appointment, operatorId,
                STATUS_EFFECTIVE, Map.of("step_no", step.stepNo(), "approver_role", step.role(),
                        "final", true));
        return AppointmentView.of(appointment, listApprovals(appointmentId));
    }

    /** 审批拒绝：任一审批人拒绝即终止整张任命单。 */
    @Transactional
    public AppointmentView reject(long appointmentId, String comment, long operatorId,
                                  String permissionsHeader) {
        PlatformAppointmentEntity appointment = requirePendingAppointment(appointmentId);
        appointmentMapper.lockSubject(appointment.getSubjectUserId());
        appointment = requirePendingAppointment(appointmentId);
        List<PlatformAppointmentApprovalEntity> approvals = listApprovals(appointmentId);
        Step step = nextStep(appointment, approvals);
        validateApprover(appointment, step, operatorId, permissionsHeader, approvals);

        recordApproval(appointment, step, operatorId, DECISION_REJECT, comment);
        appointment.setStatus(STATUS_REJECTED);
        appointment.setUpdatedAt(Instant.now());
        appointmentMapper.updateById(appointment);
        audit("PLATFORM_OPERATOR_REJECTED", appointment.getAction(), appointment, operatorId,
                STATUS_REJECTED, Map.of("step_no", step.stepNo(), "approver_role", step.role(),
                        "comment", comment == null ? "" : comment));
        return AppointmentView.of(appointment, listApprovals(appointmentId));
    }

    @Transactional(readOnly = true)
    public List<PlatformOperatorView> listOperators(String status) {
        Instant now = Instant.now();
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        return operatorMapper.selectList(Wrappers.<PlatformOperatorEntity>lambdaQuery()
                        .eq(PlatformOperatorEntity::getDeleted, 0)
                        .eq(normalized != null, PlatformOperatorEntity::getStatus, normalized)
                        .orderByDesc(PlatformOperatorEntity::getId))
                .stream()
                .map(entity -> PlatformOperatorView.of(entity, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public PlatformOperatorView getOperator(long userId) {
        return PlatformOperatorView.of(requireOperator(userId), Instant.now());
    }

    private void execute(PlatformAppointmentEntity appointment, long operatorId) {
        switch (appointment.getAction()) {
            case ACTION_APPOINT, ACTION_RENEW -> activateOperator(appointment);
            case ACTION_REVOKE -> revokeOperator(appointment, operatorId);
            case ACTION_MFA_RESET -> resetOperatorMfa(appointment, operatorId);
            default -> throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "不支持的任命动作: " + appointment.getAction());
        }
    }

    private void activateOperator(PlatformAppointmentEntity appointment) {
        Instant now = Instant.now();
        Instant effectiveAt = appointment.getEffectiveAt().isBefore(now) ? now : appointment.getEffectiveAt();
        PlatformOperatorEntity existing = findOperatorRow(appointment.getSubjectUserId());
        if (existing == null) {
            PlatformOperatorEntity entity = new PlatformOperatorEntity();
            entity.setId(IdWorker.getId());
            entity.setUserId(appointment.getSubjectUserId());
            entity.setHomeTenantId(appointment.getHomeTenantId());
            entity.setStatus(STATUS_ACTIVE);
            entity.setEffectiveAt(effectiveAt);
            entity.setExpireAt(appointment.getExpireAt());
            entity.setAppointmentId(appointment.getId());
            entity.setGrantedBy(appointment.getRequestedBy());
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            entity.setDeleted(0);
            entity.setVersion(0);
            operatorMapper.insert(entity);
        } else {
            operatorMapper.update(null, Wrappers.<PlatformOperatorEntity>lambdaUpdate()
                    .eq(PlatformOperatorEntity::getId, existing.getId())
                    .set(PlatformOperatorEntity::getStatus, STATUS_ACTIVE)
                    .set(PlatformOperatorEntity::getHomeTenantId, appointment.getHomeTenantId())
                    .set(PlatformOperatorEntity::getEffectiveAt, effectiveAt)
                    .set(PlatformOperatorEntity::getExpireAt, appointment.getExpireAt())
                    .set(PlatformOperatorEntity::getAppointmentId, appointment.getId())
                    .set(PlatformOperatorEntity::getGrantedBy, appointment.getRequestedBy())
                    .set(PlatformOperatorEntity::getRevokedAt, null)
                    .set(PlatformOperatorEntity::getRevokedBy, null)
                    .set(PlatformOperatorEntity::getRevokeReason, null)
                    .set(PlatformOperatorEntity::getUpdatedAt, now)
                    .setSql("version = version + 1"));
        }
        appointment.setEffectiveAt(effectiveAt);
        withTenant(appointment.getHomeTenantId(), appointment.getSubjectUserId(),
                () -> userMapper.setPlatformProtected(appointment.getHomeTenantId(),
                        appointment.getSubjectUserId(), 1));
        audit(ACTION_APPOINT.equals(appointment.getAction())
                        ? "PLATFORM_OPERATOR_APPOINTED" : "PLATFORM_OPERATOR_RENEWED",
                appointment.getAction(), appointment, appointment.getRequestedBy(),
                STATUS_EFFECTIVE, Map.of("effective_at", effectiveAt.toString(),
                        "expire_at", appointment.getExpireAt().toString()));
    }

    private void revokeOperator(PlatformAppointmentEntity appointment, long operatorId) {
        long remaining = operatorMapper.selectCount(Wrappers.<PlatformOperatorEntity>lambdaQuery()
                .eq(PlatformOperatorEntity::getDeleted, 0)
                .eq(PlatformOperatorEntity::getStatus, STATUS_ACTIVE)
                .isNull(PlatformOperatorEntity::getRevokedAt)
                .le(PlatformOperatorEntity::getEffectiveAt, Instant.now())
                .and(w -> w.isNull(PlatformOperatorEntity::getExpireAt)
                        .or().gt(PlatformOperatorEntity::getExpireAt, Instant.now()))
                .ne(PlatformOperatorEntity::getUserId, appointment.getSubjectUserId()));
        if (remaining <= 0) {
            throw new BizException(CommonErrorCode.CONFLICT,
                    "最后一名平台运维不能罢免，请走 break-glass 线下流程");
        }
        Instant now = Instant.now();
        PlatformOperatorEntity operator = requireOperator(appointment.getSubjectUserId());
        operatorMapper.update(null, Wrappers.<PlatformOperatorEntity>lambdaUpdate()
                .eq(PlatformOperatorEntity::getId, operator.getId())
                .set(PlatformOperatorEntity::getStatus, STATUS_DISABLED)
                .set(PlatformOperatorEntity::getRevokedAt, now)
                .set(PlatformOperatorEntity::getRevokedBy, operatorId)
                .set(PlatformOperatorEntity::getRevokeReason, appointment.getReason())
                .set(PlatformOperatorEntity::getAppointmentId, appointment.getId())
                .set(PlatformOperatorEntity::getUpdatedAt, now)
                .setSql("version = version + 1"));
        long homeTenantId = appointment.getHomeTenantId();
        long subjectUserId = appointment.getSubjectUserId();
        withTenant(homeTenantId, subjectUserId,
                () -> userMapper.setPlatformProtected(homeTenantId, subjectUserId, 0));
        withTenant(homeTenantId, subjectUserId,
                () -> authService.revokeAllSessions(homeTenantId, subjectUserId));
        withTenant(homeTenantId, subjectUserId,
                () -> authService.bumpTokenVersion(homeTenantId, subjectUserId));
        appointment.setEffectiveAt(now);
        audit("PLATFORM_OPERATOR_REVOKED", ACTION_REVOKE, appointment, operatorId,
                STATUS_EFFECTIVE, Map.of("reason", appointment.getReason(),
                        "revoked_at", now.toString()));
    }

    private void resetOperatorMfa(PlatformAppointmentEntity appointment, long operatorId) {
        boolean reset = withTenant(appointment.getHomeTenantId(), appointment.getSubjectUserId(),
                () -> mfaService.adminReset(appointment.getHomeTenantId(),
                        appointment.getSubjectUserId(), operatorId));
        appointment.setEffectiveAt(Instant.now());
        audit("PLATFORM_OPERATOR_MFA_RESET", ACTION_MFA_RESET, appointment, operatorId,
                STATUS_EFFECTIVE, Map.of("mfa_was_enabled", reset));
    }

    private Step nextStep(PlatformAppointmentEntity appointment,
                          List<PlatformAppointmentApprovalEntity> approvals) {
        if (POLICY_SINGLE.equals(appointment.getApprovalPolicy())
                || ACTION_MFA_RESET.equals(appointment.getAction())) {
            return new Step(1, ROLE_OPERATOR, PERM_MFA_RESET, true);
        }
        boolean operatorApproved = approvals.stream()
                .anyMatch(a -> a.getStepNo() == 1 && DECISION_APPROVE.equals(a.getDecision()));
        if (operatorApproved) {
            return new Step(2, ROLE_SECURITY, PERM_APPOINT_APPROVE_SECURITY, true);
        }
        return new Step(1, ROLE_OPERATOR, PERM_APPOINT_APPROVE, false);
    }

    private void validateApprover(PlatformAppointmentEntity appointment, Step step, long operatorId,
                                  String permissionsHeader,
                                  List<PlatformAppointmentApprovalEntity> approvals) {
        if (operatorId == appointment.getRequestedBy()) {
            throw new BizException(CommonErrorCode.CONFLICT, "申请人不得审批自己的提名");
        }
        if (operatorId == appointment.getSubjectUserId()) {
            throw new BizException(CommonErrorCode.CONFLICT, "被任命人不得审批自己的任命");
        }
        if (approvals.stream().anyMatch(a -> a.getApproverId() == operatorId)) {
            throw new BizException(CommonErrorCode.CONFLICT, "同一审批人不能跨步审批");
        }
        if (ROLE_OPERATOR.equals(step.role()) && !platformAccessService.isActiveOperator(operatorId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "审批人不是启用中的平台运维");
        }
        if (!PermissionGuard.has(permissionsHeader, step.permission())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "缺少权限点: " + step.permission());
        }
    }

    private void recordApproval(PlatformAppointmentEntity appointment, Step step, long operatorId,
                                String decision, String comment) {
        PlatformAppointmentApprovalEntity approval = new PlatformAppointmentApprovalEntity();
        approval.setId(IdWorker.getId());
        approval.setAppointmentId(appointment.getId());
        approval.setStepNo(step.stepNo());
        approval.setApproverId(operatorId);
        approval.setApproverRole(step.role());
        approval.setDecision(decision);
        approval.setComment(comment == null || comment.isBlank() ? null : comment.trim());
        approval.setDecidedAt(Instant.now());
        approval.setCreatedAt(Instant.now());
        approvalMapper.insert(approval);
    }

    private PlatformAppointmentEntity requirePendingAppointment(long appointmentId) {
        PlatformAppointmentEntity appointment = appointmentMapper.selectById(appointmentId);
        if (appointment == null || appointment.getDeleted() != null && appointment.getDeleted() == 1) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "任命单不存在: " + appointmentId);
        }
        if (!STATUS_PENDING.equals(appointment.getStatus())) {
            throw new BizException(CommonErrorCode.CONFLICT,
                    "任命单当前状态不可审批: " + appointment.getStatus());
        }
        return appointment;
    }

    private List<PlatformAppointmentApprovalEntity> listApprovals(long appointmentId) {
        return new ArrayList<>(approvalMapper.selectList(
                Wrappers.<PlatformAppointmentApprovalEntity>lambdaQuery()
                        .eq(PlatformAppointmentApprovalEntity::getAppointmentId, appointmentId)
                        .orderByAsc(PlatformAppointmentApprovalEntity::getStepNo)
                        .orderByAsc(PlatformAppointmentApprovalEntity::getDecidedAt)));
    }

    private void requireNoRejection(List<PlatformAppointmentApprovalEntity> approvals) {
        if (approvals.stream().anyMatch(a -> DECISION_REJECT.equals(a.getDecision()))) {
            throw new BizException(CommonErrorCode.CONFLICT, "任命单已被拒绝");
        }
    }

    private void requireNoPendingAppointment(long subjectUserId) {
        long count = appointmentMapper.selectCount(Wrappers.<PlatformAppointmentEntity>lambdaQuery()
                .eq(PlatformAppointmentEntity::getSubjectUserId, subjectUserId)
                .eq(PlatformAppointmentEntity::getDeleted, 0)
                .in(PlatformAppointmentEntity::getStatus, "DRAFT", STATUS_PENDING, "APPROVED"));
        if (count > 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "该用户已有待审批的任命单");
        }
    }

    private void requireActiveOperator(long operatorId) {
        if (!platformAccessService.isActiveOperator(operatorId)) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "当前账号没有启用中的平台运维身份");
        }
    }

    private PlatformOperatorEntity requireOperator(long userId) {
        PlatformOperatorEntity entity = findOperatorRow(userId);
        if (entity == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "平台运维不存在: " + userId);
        }
        return entity;
    }

    private PlatformOperatorEntity findOperatorRow(long userId) {
        return operatorMapper.selectOne(Wrappers.<PlatformOperatorEntity>lambdaQuery()
                .eq(PlatformOperatorEntity::getUserId, userId)
                .eq(PlatformOperatorEntity::getDeleted, 0));
    }

    private void requireActiveTenant(long tenantId) {
        TenantEntity tenant = tenantMapper.selectById(tenantId);
        if (tenant == null || tenant.getDeleted() != null && tenant.getDeleted() == 1
                || !STATUS_ACTIVE.equals(tenant.getStatus())) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "home_tenant_id 不存在或未启用");
        }
    }

    private void requireActiveSubject(long homeTenantId, long subjectUserId) {
        UserEntity user = withTenant(homeTenantId, subjectUserId,
                () -> userMapper.selectById(subjectUserId));
        if (user == null || user.getDeleted() != null && user.getDeleted() == 1
                || !USER_STATUS_ACTIVE.equals(user.getStatus())) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "被任命用户不存在或未启用");
        }
        if (user.getTenantId() == null || user.getTenantId() != homeTenantId) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "被任命用户不属于 home_tenant_id");
        }
    }

    private void validateWindow(Instant effectiveAt, Instant expireAt) {
        if (effectiveAt == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "effective_at 不能为空");
        }
        if (expireAt == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "expire_at 不能为空");
        }
        if (!expireAt.isAfter(effectiveAt)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "expire_at 必须晚于 effective_at");
        }
        Instant maxExpire = Instant.now().plus(MAX_TERM);
        if (expireAt.isAfter(maxExpire)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "单次任期最长 180 天");
        }
    }

    private String normalizeAction(String action) {
        return action == null || action.isBlank() ? ACTION_APPOINT : action.trim().toUpperCase();
    }

    private <T> T withTenant(long tenantId, long userId, Supplier<T> action) {
        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.set(tenantId, userId, "SYSTEM", RequestContext.requestId(), false);
        try {
            return action.get();
        } finally {
            TenantContext.restore(previous);
        }
    }

    private void audit(String eventType, String action, PlatformAppointmentEntity appointment,
                       long operatorId, String result, Map<String, Object> extra) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("appointment_id", appointment.getId());
        detail.put("subject_user_id", appointment.getSubjectUserId());
        detail.put("home_tenant_id", appointment.getHomeTenantId());
        detail.put("action", appointment.getAction());
        detail.put("effective_at", appointment.getEffectiveAt() == null
                ? null : appointment.getEffectiveAt().toString());
        detail.put("expire_at", appointment.getExpireAt() == null
                ? null : appointment.getExpireAt().toString());
        detail.put("result", result);
        detail.putAll(extra);
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                eventType,
                "platform",
                action,
                "HIGH",
                null,
                operatorId,
                "ADMIN",
                RequestContext.requestId(),
                "PLATFORM_APPOINTMENT",
                String.valueOf(appointment.getId()),
                Instant.now(),
                detail));
    }

    private record Step(int stepNo, String role, String permission, boolean finalStep) {
    }
}
