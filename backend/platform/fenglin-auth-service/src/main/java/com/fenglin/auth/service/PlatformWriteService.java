package com.fenglin.auth.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.auth.entity.PlatformOperatorEntity;
import com.fenglin.auth.entity.PlatformWriteActionEntity;
import com.fenglin.auth.entity.PlatformWriteExecutionEntity;
import com.fenglin.auth.entity.PlatformWriteGrantApprovalEntity;
import com.fenglin.auth.entity.PlatformWriteGrantEntity;
import com.fenglin.auth.mapper.PlatformOperatorMapper;
import com.fenglin.auth.mapper.PlatformWriteActionMapper;
import com.fenglin.auth.mapper.PlatformWriteExecutionMapper;
import com.fenglin.auth.mapper.PlatformWriteGrantApprovalMapper;
import com.fenglin.auth.mapper.PlatformWriteGrantMapper;
import com.fenglin.auth.web.dto.CreateWriteGrantRequest;
import com.fenglin.auth.web.dto.PlatformWriteActionView;
import com.fenglin.auth.web.dto.WriteAuthorizeRequest;
import com.fenglin.auth.web.dto.WriteAuthorizeResponse;
import com.fenglin.auth.web.dto.WriteGrantView;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.security.PermissionGuard;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OPEN-06 二期 2.1：跨租户写工单、双人审批、单次写授权与执行记录。
 *
 * <p>写工单、审批、执行记录均为全局表，不启用租户 RLS；平台运维身份仍以
 * {@code hub_platform_operator} 为唯一来源，并且要求 {@code write_enabled=1}。
 * 工单窗口内单次消费：网关每次写请求调用 {@link #authorize} 原子递增 used_count
 * 并落一条执行记录，IAM 成功后回填结果；失败由网关回填 FAILED。</p>
 */
@Service
public class PlatformWriteService {

    public static final String PERM_REQUEST = "platform:tenant:write:request";
    public static final String PERM_APPROVE = "platform:tenant:write:approve";
    public static final String PERM_APPROVE_SECURITY = "platform:tenant:write:approve:security";
    public static final String PERM_REVOKE = "platform:tenant:write:revoke";
    public static final String PERM_READ = "platform:tenant:write:read";
    public static final String PERM_WRITE = "platform:tenant:write:write";
    public static final String PERM_ROLLBACK = "platform:tenant:write:rollback";

    public static final String ACTION_USER_DISABLE = "iam.user.disable";
    public static final String ACTION_USER_MFA_RESET = "iam.user.mfa.reset";

    private static final Map<String, String> ACTION_PERMISSIONS = Map.of(
            ACTION_USER_DISABLE, "tenant:iam:user:update",
            ACTION_USER_MFA_RESET, "tenant:iam:user:mfa:reset");

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_ACTIVE_GRANT = "ACTIVE";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String STATUS_REVOKED = "REVOKED";
    private static final String POLICY_SINGLE = "SINGLE";
    private static final String POLICY_DUAL = "DUAL";
    private static final String ROLE_OPERATOR = "OPERATOR";
    private static final String ROLE_SECURITY = "SECURITY";
    private static final String DECISION_APPROVE = "APPROVE";
    private static final String DECISION_REJECT = "REJECT";
    private static final Duration DEFAULT_WINDOW = Duration.ofHours(2);
    private static final Duration MAX_WINDOW = Duration.ofHours(24);
    private static final int MAX_USES = 10;

    private final PlatformWriteActionMapper actionMapper;
    private final PlatformWriteGrantMapper grantMapper;
    private final PlatformWriteGrantApprovalMapper approvalMapper;
    private final PlatformWriteExecutionMapper executionMapper;
    private final PlatformOperatorMapper operatorMapper;
    private final AuditSink auditSink;
    private final ObjectMapper objectMapper;

    public PlatformWriteService(PlatformWriteActionMapper actionMapper,
                                PlatformWriteGrantMapper grantMapper,
                                PlatformWriteGrantApprovalMapper approvalMapper,
                                PlatformWriteExecutionMapper executionMapper,
                                PlatformOperatorMapper operatorMapper,
                                AuditSink auditSink, ObjectMapper objectMapper) {
        this.actionMapper = actionMapper;
        this.grantMapper = grantMapper;
        this.approvalMapper = approvalMapper;
        this.executionMapper = executionMapper;
        this.operatorMapper = operatorMapper;
        this.auditSink = auditSink;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PlatformWriteActionView> listActions() {
        return actionMapper.selectList(Wrappers.<PlatformWriteActionEntity>lambdaQuery()
                        .eq(PlatformWriteActionEntity::getDeleted, 0)
                        .orderByAsc(PlatformWriteActionEntity::getDomain)
                        .orderByAsc(PlatformWriteActionEntity::getActionCode))
                .stream()
                .map(PlatformWriteActionView::of)
                .toList();
    }

    /** 申请写工单：风险等级与审批策略由动作目录决定，申请人必须是启用中的平台运维。 */
    @Transactional
    public WriteGrantView createGrant(CreateWriteGrantRequest request, long operatorId) {
        requireActiveOperator(operatorId);
        PlatformWriteActionEntity action = requireEnabledAction(request.actionCode());
        Instant now = Instant.now();
        Instant from = request.effectiveFrom() == null ? now : request.effectiveFrom();
        Instant to = request.effectiveTo() == null ? from.plus(DEFAULT_WINDOW) : request.effectiveTo();
        if (!to.isAfter(from)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "effective_to 必须晚于 effective_from");
        }
        if (to.isAfter(from.plus(MAX_WINDOW))) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "写工单有效期最长 24 小时");
        }
        int maxUses = request.maxUses() == null ? 1 : request.maxUses();
        if (maxUses < 1 || maxUses > MAX_USES) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "max_uses 必须在 1-" + MAX_USES + " 之间");
        }
        String policy = "LOW".equals(action.getRiskClass()) ? POLICY_SINGLE : POLICY_DUAL;
        String targetFilter = "{}";
        if (request.targetFilter() != null && !request.targetFilter().isEmpty()) {
            try {
                targetFilter = objectMapper.writeValueAsString(request.targetFilter());
            } catch (Exception e) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "target_filter 不是合法 JSON");
            }
        }

        PlatformWriteGrantEntity grant = new PlatformWriteGrantEntity();
        grant.setId(IdWorker.getId());
        grant.setTargetTenantId(request.targetTenantId());
        grant.setActionCode(action.getActionCode());
        grant.setTargetFilter(targetFilter);
        grant.setTicketNo(request.ticketNo().trim());
        grant.setReason(request.reason().trim());
        grant.setRiskClass(action.getRiskClass());
        grant.setApprovalPolicy(policy);
        grant.setStatus(STATUS_PENDING);
        grant.setRequestedBy(operatorId);
        grant.setRequestedAt(now);
        grant.setEffectiveFrom(from);
        grant.setEffectiveTo(to);
        grant.setMaxUses(maxUses);
        grant.setUsedCount(0);
        grant.setCreatedAt(now);
        grant.setUpdatedAt(now);
        grant.setDeleted(0);
        grant.setVersion(0);
        try {
            grantMapper.insertGrant(grant);
        } catch (DuplicateKeyException ex) {
            throw new BizException(CommonErrorCode.CONFLICT, "同一租户/动作下该工单号已存在");
        }
        audit("PLATFORM_WRITE_GRANT_REQUESTED", grant, operatorId, "PENDING",
                Map.of("ticket_no", grant.getTicketNo(), "risk_class", grant.getRiskClass(),
                        "approval_policy", policy));
        return WriteGrantView.of(grant, List.of());
    }

    @Transactional(readOnly = true)
    public List<WriteGrantView> listGrants(String status) {
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        List<PlatformWriteGrantEntity> grants = grantMapper.selectList(
                Wrappers.<PlatformWriteGrantEntity>lambdaQuery()
                        .eq(PlatformWriteGrantEntity::getDeleted, 0)
                        .eq(normalized != null, PlatformWriteGrantEntity::getStatus, normalized)
                        .orderByDesc(PlatformWriteGrantEntity::getRequestedAt));
        List<WriteGrantView> views = new ArrayList<>(grants.size());
        for (PlatformWriteGrantEntity grant : grants) {
            views.add(WriteGrantView.of(grant, listApprovals(grant.getId())));
        }
        return views;
    }

    @Transactional(readOnly = true)
    public WriteGrantView getGrant(long grantId) {
        PlatformWriteGrantEntity grant = requireGrant(grantId);
        return WriteGrantView.of(grant, listApprovals(grantId));
    }

    /** 审批：DUAL 依次 OPERATOR、SECURITY；SINGLE 仅 OPERATOR 一步。最后一步完成后置 APPROVED。 */
    @Transactional
    public WriteGrantView approve(long grantId, String comment, long operatorId, String permissionsHeader) {
        grantMapper.lockGrant(grantId);
        PlatformWriteGrantEntity grant = requirePendingGrant(grantId);
        List<PlatformWriteGrantApprovalEntity> approvals = listApprovals(grantId);
        requireNoRejection(approvals);
        Step step = nextStep(grant, approvals);
        validateApprover(grant, step, operatorId, permissionsHeader, approvals);

        recordApproval(grant, step, operatorId, DECISION_APPROVE, comment);
        Instant now = Instant.now();
        if (!step.finalStep()) {
            grant.setApprovedBy(operatorId);
            grant.setApprovedAt(now);
            grant.setUpdatedAt(now);
            updateGrant(grant);
            audit("PLATFORM_WRITE_GRANT_APPROVED", grant, operatorId, "PENDING",
                    Map.of("step_no", step.stepNo(), "approver_role", step.role()));
            return WriteGrantView.of(grant, listApprovals(grantId));
        }
        if (ROLE_SECURITY.equals(step.role())) {
            grant.setSecondApprovedBy(operatorId);
            grant.setSecondApprovedAt(now);
        } else {
            grant.setApprovedBy(operatorId);
            grant.setApprovedAt(now);
        }
        grant.setStatus(STATUS_APPROVED);
        grant.setUpdatedAt(now);
        updateGrant(grant);
        audit("PLATFORM_WRITE_GRANT_APPROVED", grant, operatorId, STATUS_APPROVED,
                Map.of("step_no", step.stepNo(), "approver_role", step.role(), "final", true));
        return WriteGrantView.of(grant, listApprovals(grantId));
    }

    @Transactional
    public WriteGrantView reject(long grantId, String comment, long operatorId, String permissionsHeader) {
        grantMapper.lockGrant(grantId);
        PlatformWriteGrantEntity grant = requirePendingGrant(grantId);
        List<PlatformWriteGrantApprovalEntity> approvals = listApprovals(grantId);
        Step step = nextStep(grant, approvals);
        validateApprover(grant, step, operatorId, permissionsHeader, approvals);

        recordApproval(grant, step, operatorId, DECISION_REJECT, comment);
        grant.setStatus(STATUS_REJECTED);
        grant.setUpdatedAt(Instant.now());
        updateGrant(grant);
        audit("PLATFORM_WRITE_GRANT_REJECTED", grant, operatorId, STATUS_REJECTED,
                Map.of("step_no", step.stepNo(), "approver_role", step.role(),
                        "comment", comment == null ? "" : comment));
        return WriteGrantView.of(grant, listApprovals(grantId));
    }

    @Transactional
    public WriteGrantView revoke(long grantId, String reason, long operatorId) {
        grantMapper.lockGrant(grantId);
        PlatformWriteGrantEntity grant = requireGrant(grantId);
        if (!STATUS_PENDING.equals(grant.getStatus()) && !STATUS_APPROVED.equals(grant.getStatus())
                && !STATUS_ACTIVE_GRANT.equals(grant.getStatus())) {
            throw new BizException(CommonErrorCode.CONFLICT, "工单当前状态不可撤销: " + grant.getStatus());
        }
        Instant now = Instant.now();
        grant.setStatus(STATUS_REVOKED);
        grant.setRevokedBy(operatorId);
        grant.setRevokedAt(now);
        grant.setRevokeReason(reason.trim());
        grant.setUpdatedAt(now);
        updateGrant(grant);
        audit("PLATFORM_WRITE_GRANT_REVOKED", grant, operatorId, STATUS_REVOKED,
                Map.of("reason", grant.getRevokeReason()));
        return WriteGrantView.of(grant, listApprovals(grantId));
    }

    /**
     * 写令牌签发前的工单校验：状态、目标租户、窗口、剩余次数、审批完整性、动作目录启用。
     */
    @Transactional(readOnly = true)
    public PlatformWriteGrantEntity requireGrantForWrite(long operatorId, long targetTenantId, long grantId) {
        PlatformWriteGrantEntity grant = requireGrant(grantId);
        if (grant.getTargetTenantId() == null
                || grant.getTargetTenantId().longValue() != targetTenantId) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "工单目标租户与切换租户不一致");
        }
        if (!STATUS_APPROVED.equals(grant.getStatus()) && !STATUS_ACTIVE_GRANT.equals(grant.getStatus())) {
            throw new BizException(CommonErrorCode.CONFLICT, "工单未通过审批或已失效: " + grant.getStatus());
        }
        Instant now = Instant.now();
        if (now.isBefore(grant.getEffectiveFrom()) || !now.isBefore(grant.getEffectiveTo())) {
            throw new BizException(CommonErrorCode.CONFLICT, "写工单不在有效窗口内");
        }
        if (grant.getUsedCount() >= grant.getMaxUses()) {
            throw new BizException(CommonErrorCode.CONFLICT, "写工单已用尽");
        }
        requireApprovalsComplete(grant);
        requireEnabledAction(grant.getActionCode());
        return grant;
    }

    /**
     * 网关写授权：原子消费一次工单并落执行记录。失败返回 authorized=false，不抛异常，
     * 便于网关统一返回 403；拒绝原因写入目标租户 HIGH 审计。
     */
    @Transactional(noRollbackFor = BizException.class)
    public WriteAuthorizeResponse authorize(WriteAuthorizeRequest request) {
        try {
            PlatformOperatorEntity operator = requireWriter(request.operatorId());
            PlatformWriteActionEntity action = requireEnabledAction(request.actionCode());
            PlatformWriteGrantEntity grant = requireGrant(request.grantId());
            if (operator.getHomeTenantId() == null) {
                return deny(request, "平台运维缺少 home 租户");
            }
            if (grant.getTargetTenantId() == null || request.targetTenantId() == null
                    || grant.getTargetTenantId().longValue() != request.targetTenantId()) {
                return deny(request, "工单目标租户与写令牌不一致");
            }
            if (!grant.getActionCode().equals(request.actionCode())) {
                return deny(request, "写令牌动作与工单不一致");
            }
            if (!STATUS_APPROVED.equals(grant.getStatus()) && !STATUS_ACTIVE_GRANT.equals(grant.getStatus())) {
                return deny(request, "工单状态不可执行: " + grant.getStatus());
            }
            if (!action.getHttpMethod().equalsIgnoreCase(request.method())
                    || !matches(action.getPathPattern(), request.path())) {
                return deny(request, "请求方法与路径不在动作目录范围");
            }
            if (!matchesTargetFilter(grant.getTargetFilter(), request.path())) {
                return deny(request, "请求目标不在工单 target_filter 范围");
            }
            String requiredPermission = ACTION_PERMISSIONS.get(action.getActionCode());
            if (requiredPermission == null) {
                return deny(request, "动作未配置下游权限");
            }

            grantMapper.lockGrant(grant.getId());
            PlatformWriteGrantEntity locked = requireGrant(grant.getId());
            if (!STATUS_APPROVED.equals(locked.getStatus()) && !STATUS_ACTIVE_GRANT.equals(locked.getStatus())) {
                return deny(request, "工单已被并发消费: " + locked.getStatus());
            }
            requireApprovalsComplete(locked);
            if (grantMapper.consumeOnce(locked.getId()) != 1) {
                return deny(request, "工单已用尽、撤销或不在有效窗口内");
            }

            Instant now = Instant.now();
            PlatformWriteExecutionEntity execution = new PlatformWriteExecutionEntity();
            execution.setId(IdWorker.getId());
            execution.setGrantId(locked.getId());
            execution.setTargetTenantId(locked.getTargetTenantId());
            execution.setSwitchId(truncate(request.switchId(), 64));
            execution.setJti(truncate(request.jti(), 64));
            execution.setOperatorId(request.operatorId());
            execution.setActionCode(action.getActionCode());
            execution.setHttpMethod(request.method().toUpperCase());
            execution.setPath(truncate(request.path(), 512));
            execution.setRequestId(truncate(request.requestId(), 128));
            execution.setReversible(action.getReversible() == null ? 0 : action.getReversible());
            execution.setResult("FAILED");
            execution.setOccurredAt(now);
            execution.setCreatedAt(now);
            execution.setUpdatedAt(now);
            execution.setDeleted(0);
            execution.setVersion(0);
            try {
                executionMapper.insert(execution);
            } catch (DuplicateKeyException ex) {
                return deny(request, "同一 request_id 已执行过写操作");
            }
            auditForTenant(locked.getTargetTenantId(), operator, "PLATFORM_CROSS_TENANT_WRITE_AUTHORIZED",
                    locked, execution, "SUCCESS", null);
            return new WriteAuthorizeResponse(true, execution.getId(), locked.getId(),
                    action.getActionCode(), requiredPermission, "OK");
        } catch (BizException ex) {
            return deny(request, ex.getMessage());
        }
    }

    /** 网关下游非 2xx 时回填失败；成功路径由 IAM 回填 before/after。 */
    @Transactional
    public boolean finalizeFailure(long executionId, String errorMessage) {
        return executionMapper.markFailed(executionId, truncate(errorMessage, 512)) > 0;
    }

    private void updateGrant(PlatformWriteGrantEntity grant) {
        // jsonb 字段不参与 updateById，避免 varchar → jsonb 隐式转换失败
        grant.setTargetFilter(null);
        grantMapper.updateById(grant);
    }

    private WriteAuthorizeResponse deny(WriteAuthorizeRequest request, String message) {
        PlatformWriteGrantEntity grant = request.grantId() == null ? null : safeGrant(request.grantId());
        PlatformOperatorEntity operator = safeOperator(request.operatorId());
        if (grant != null) {
            auditForTenant(grant.getTargetTenantId(), operator, "PLATFORM_CROSS_TENANT_WRITE_DENIED",
                    grant, null, "FAILED", message);
        }
        return WriteAuthorizeResponse.deny(message);
    }

    private void requireApprovalsComplete(PlatformWriteGrantEntity grant) {
        List<PlatformWriteGrantApprovalEntity> approvals = listApprovals(grant.getId());
        requireNoRejection(approvals);
        long step1 = approvals.stream()
                .filter(a -> a.getStepNo() == 1 && DECISION_APPROVE.equals(a.getDecision()))
                .count();
        if (step1 == 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "工单尚未完成第一审批");
        }
        if (POLICY_DUAL.equals(grant.getApprovalPolicy())) {
            long step2 = approvals.stream()
                    .filter(a -> a.getStepNo() == 2 && DECISION_APPROVE.equals(a.getDecision()))
                    .count();
            if (step2 == 0) {
                throw new BizException(CommonErrorCode.CONFLICT, "HIGH 风险工单缺少安全审批");
            }
        }
    }

    private Step nextStep(PlatformWriteGrantEntity grant, List<PlatformWriteGrantApprovalEntity> approvals) {
        if (POLICY_SINGLE.equals(grant.getApprovalPolicy())) {
            return new Step(1, ROLE_OPERATOR, PERM_APPROVE, true);
        }
        boolean operatorApproved = approvals.stream()
                .anyMatch(a -> a.getStepNo() == 1 && DECISION_APPROVE.equals(a.getDecision()));
        if (operatorApproved) {
            return new Step(2, ROLE_SECURITY, PERM_APPROVE_SECURITY, true);
        }
        return new Step(1, ROLE_OPERATOR, PERM_APPROVE, false);
    }

    private void validateApprover(PlatformWriteGrantEntity grant, Step step, long operatorId,
                                  String permissionsHeader,
                                  List<PlatformWriteGrantApprovalEntity> approvals) {
        if (operatorId == grant.getRequestedBy()) {
            throw new BizException(CommonErrorCode.CONFLICT, "申请人不得审批自己的工单");
        }
        if (approvals.stream().anyMatch(a -> a.getApproverId() == operatorId)) {
            throw new BizException(CommonErrorCode.CONFLICT, "同一审批人不能跨步审批");
        }
        if (ROLE_OPERATOR.equals(step.role())) {
            requireActiveOperator(operatorId);
        }
        if (!PermissionGuard.has(permissionsHeader, step.permission())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "缺少权限点: " + step.permission());
        }
    }

    private void recordApproval(PlatformWriteGrantEntity grant, Step step, long operatorId,
                                String decision, String comment) {
        PlatformWriteGrantApprovalEntity approval = new PlatformWriteGrantApprovalEntity();
        approval.setId(IdWorker.getId());
        approval.setGrantId(grant.getId());
        approval.setStepNo(step.stepNo());
        approval.setApproverId(operatorId);
        approval.setApproverRole(step.role());
        approval.setDecision(decision);
        approval.setComment(comment == null || comment.isBlank() ? null : comment.trim());
        approval.setDecidedAt(Instant.now());
        approval.setCreatedAt(Instant.now());
        approvalMapper.insert(approval);
    }

    private PlatformWriteGrantEntity requireGrant(long grantId) {
        PlatformWriteGrantEntity grant = grantMapper.selectById(grantId);
        if (grant == null || grant.getDeleted() != null && grant.getDeleted() == 1) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "写工单不存在: " + grantId);
        }
        return grant;
    }

    private PlatformWriteGrantEntity safeGrant(long grantId) {
        try {
            return grantMapper.selectById(grantId);
        } catch (Exception ex) {
            return null;
        }
    }

    private PlatformWriteGrantEntity requirePendingGrant(long grantId) {
        PlatformWriteGrantEntity grant = requireGrant(grantId);
        if (!STATUS_PENDING.equals(grant.getStatus())) {
            throw new BizException(CommonErrorCode.CONFLICT, "工单当前状态不可审批: " + grant.getStatus());
        }
        return grant;
    }

    private List<PlatformWriteGrantApprovalEntity> listApprovals(long grantId) {
        return new ArrayList<>(approvalMapper.selectList(
                Wrappers.<PlatformWriteGrantApprovalEntity>lambdaQuery()
                        .eq(PlatformWriteGrantApprovalEntity::getGrantId, grantId)
                        .orderByAsc(PlatformWriteGrantApprovalEntity::getStepNo)
                        .orderByAsc(PlatformWriteGrantApprovalEntity::getDecidedAt)));
    }

    private void requireNoRejection(List<PlatformWriteGrantApprovalEntity> approvals) {
        if (approvals.stream().anyMatch(a -> DECISION_REJECT.equals(a.getDecision()))) {
            throw new BizException(CommonErrorCode.CONFLICT, "工单已被拒绝");
        }
    }

    private PlatformWriteActionEntity requireEnabledAction(String actionCode) {
        PlatformWriteActionEntity action = actionCode == null ? null : actionMapper.selectById(actionCode);
        if (action == null || action.getDeleted() != null && action.getDeleted() == 1) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "写动作不存在: " + actionCode);
        }
        if (action.getEnabled() == null || action.getEnabled() != 1) {
            throw new BizException(CommonErrorCode.CONFLICT, "写动作尚未启用: " + actionCode);
        }
        return action;
    }

    private void requireActiveOperator(long operatorId) {
        PlatformOperatorEntity operator = requireWriter(operatorId);
        if (!"ACTIVE".equals(operator.getStatus()) || operator.getRevokedAt() != null) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "当前账号没有启用中的平台运维身份");
        }
    }

    private PlatformOperatorEntity requireWriter(long operatorId) {
        PlatformOperatorEntity operator = safeOperator(operatorId);
        if (operator == null) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "当前账号不在平台运维白名单");
        }
        if (operator.getWriteEnabled() == null || operator.getWriteEnabled() != 1) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "当前平台运维未开启跨租户写能力");
        }
        return operator;
    }

    private PlatformOperatorEntity safeOperator(long operatorId) {
        return operatorMapper.selectOne(Wrappers.<PlatformOperatorEntity>lambdaQuery()
                .eq(PlatformOperatorEntity::getUserId, operatorId)
                .eq(PlatformOperatorEntity::getDeleted, 0));
    }

    /** 路径模板匹配：{xxx} 匹配单段非空路径。 */
    static boolean matches(String pattern, String path) {
        if (pattern == null || path == null) {
            return false;
        }
        StringBuilder regex = new StringBuilder("^");
        Matcher matcher = Pattern.compile("\\{[^/}]+\\}").matcher(pattern);
        int cursor = 0;
        while (matcher.find()) {
            regex.append(Pattern.quote(pattern.substring(cursor, matcher.start()))).append("[^/]+");
            cursor = matcher.end();
        }
        regex.append(Pattern.quote(pattern.substring(cursor))).append("$");
        return path.matches(regex.toString());
    }

    private boolean matchesTargetFilter(String targetFilter, String path) {
        if (targetFilter == null || targetFilter.isBlank() || "{}".equals(targetFilter.trim())) {
            return true;
        }
        try {
            JsonNode node = objectMapper.readTree(targetFilter);
            JsonNode userId = node.get("user_id");
            if (userId == null || userId.isNull()) {
                return true;
            }
            Long pathUserId = lastNumericSegment(path);
            return pathUserId != null && pathUserId == userId.asLong();
        } catch (Exception ex) {
            return false;
        }
    }

    private Long lastNumericSegment(String path) {
        Matcher matcher = Pattern.compile("(\\d+)(?:/[^/]*)?$").matcher(path);
        return matcher.find() ? Long.valueOf(matcher.group(1)) : null;
    }

    private void audit(String eventType, PlatformWriteGrantEntity grant, long operatorId,
                       String result, Map<String, Object> extra) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("grant_id", grant.getId());
        detail.put("target_tenant_id", grant.getTargetTenantId());
        detail.put("action_code", grant.getActionCode());
        detail.put("ticket_no", grant.getTicketNo());
        detail.put("risk_class", grant.getRiskClass());
        detail.put("result", result);
        detail.putAll(extra);
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                eventType,
                "platform",
                grant.getActionCode(),
                "HIGH",
                null,
                operatorId,
                "ADMIN",
                RequestContext.requestId(),
                "PLATFORM_WRITE_GRANT",
                String.valueOf(grant.getId()),
                Instant.now(),
                detail));
    }

    private void auditForTenant(long tenantId, PlatformOperatorEntity operator, String eventType,
                                PlatformWriteGrantEntity grant, PlatformWriteExecutionEntity execution,
                                String result, String message) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("grant_id", grant.getId());
        detail.put("ticket_no", grant.getTicketNo());
        detail.put("action_code", grant.getActionCode());
        detail.put("target_tenant_id", grant.getTargetTenantId());
        detail.put("operator_id", operator == null ? null : operator.getUserId());
        detail.put("execution_id", execution == null ? null : execution.getId());
        detail.put("result", result);
        if (message != null) {
            detail.put("message", message);
        }
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                eventType,
                "platform",
                grant.getActionCode(),
                "HIGH",
                tenantId,
                operator == null ? null : operator.getUserId(),
                "ADMIN",
                RequestContext.requestId(),
                "PLATFORM_WRITE_EXECUTION",
                execution == null ? String.valueOf(grant.getId()) : String.valueOf(execution.getId()),
                Instant.now(),
                detail));
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Step(int stepNo, String role, String permission, boolean finalStep) {
    }
}
