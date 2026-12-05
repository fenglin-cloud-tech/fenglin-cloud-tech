package com.fenglin.iam.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.iam.entity.PlatformWriteExecutionEntity;
import com.fenglin.iam.mapper.PlatformWriteExecutionMapper;
import com.fenglin.iam.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OPEN-06 二期 2.1：跨租户写执行记录回填、目标租户 + 平台 -1 双份审计与补偿回滚。
 *
 * <p>只在网关注入 {@code X-Platform-Write=on} 后进入；写上下文同时跳过 P2-2 平台受保护账号
 * 的租户侧阻断，但动作、目标租户与执行记录仍由网关/认证服务双重校验。</p>
 */
@Service
public class PlatformWriteExecutionService {

    public static final String ACTION_USER_DISABLE = "iam.user.disable";
    public static final String ACTION_USER_MFA_RESET = "iam.user.mfa.reset";
    private static final String WRITE_ON = "on";
    private static final String RESULT_SUCCESS = "SUCCESS";
    private static final String RESULT_ROLLED_BACK = "ROLLED_BACK";
    private static final Pattern USER_PATH = Pattern.compile("/users/(\\d+)(?:/|$)");

    private final PlatformWriteExecutionMapper executionMapper;
    private final UserMapper userMapper;
    private final AuditSink auditSink;
    private final ObjectMapper objectMapper;

    public PlatformWriteExecutionService(PlatformWriteExecutionMapper executionMapper,
                                         UserMapper userMapper, AuditSink auditSink,
                                         ObjectMapper objectMapper) {
        this.executionMapper = executionMapper;
        this.userMapper = userMapper;
        this.auditSink = auditSink;
        this.objectMapper = objectMapper;
    }

    /** 跨租户写上下文：网关注入的可信头；缺失表示普通租户请求。 */
    public static PlatformWriteContext context(String platformWrite, Long executionId, Long grantId,
                                               String ticketNo, String actionCode, Long operatorId,
                                               Long mfaAt) {
        if (!WRITE_ON.equalsIgnoreCase(platformWrite) || actionCode == null || actionCode.isBlank()) {
            return null;
        }
        return new PlatformWriteContext(executionId, grantId, ticketNo, actionCode, operatorId, mfaAt);
    }

    /** IAM 写操作成功后回填执行记录，并写目标租户与平台 -1 双份 HIGH 审计。 */
    @Transactional
    public void recordSuccess(PlatformWriteContext context, long userId, String beforeStatus,
                              String afterStatus) {
        if (context == null || context.executionId() == null) {
            return;
        }
        long tenantId = TenantContext.requireTenantId();
        PlatformWriteExecutionEntity execution = executionMapper.selectById(context.executionId());
        if (execution == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "写执行记录不存在: " + context.executionId());
        }
        if (execution.getTargetTenantId() == null || execution.getTargetTenantId() != tenantId) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "写执行记录与当前租户不一致");
        }
        if (!context.actionCode().equals(execution.getActionCode())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "写执行动作不一致");
        }
        String beforeState = state(userId, beforeStatus);
        String afterState = state(userId, afterStatus);
        executionMapper.markSuccess(execution.getId(), sha256(beforeState), sha256(afterState));

        Map<String, Object> detail = detail(execution, userId, beforeState, afterState,
                RESULT_SUCCESS, null);
        publish(tenantId, execution, userId, "PLATFORM_CROSS_TENANT_WRITE", RESULT_SUCCESS, detail);
        publish(null, execution, userId, "PLATFORM_CROSS_TENANT_WRITE", RESULT_SUCCESS, detail);
    }

    @Transactional(readOnly = true)
    public List<PlatformWriteExecutionEntity> list(Integer limit) {
        int size = limit == null || limit < 1 ? 50 : Math.min(limit, 200);
        return executionMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PlatformWriteExecutionEntity>()
                .eq("deleted", 0)
                .orderByDesc("occurred_at")
                .last("LIMIT " + size));
    }

    /**
     * 可逆动作补偿：仅 SUCCESS + reversible + iam.user.disable 允许回滚。
     * 回滚在目标租户上下文中把账号恢复 ACTIVE，并追加一条 ROLLED_BACK 执行记录。
     */
    @Transactional
    public PlatformWriteExecutionEntity rollback(long executionId, long operatorId) {
        PlatformWriteExecutionEntity original = executionMapper.selectById(executionId);
        if (original == null || original.getDeleted() != null && original.getDeleted() == 1) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "写执行记录不存在: " + executionId);
        }
        if (!RESULT_SUCCESS.equals(original.getResult())) {
            throw new BizException(CommonErrorCode.CONFLICT, "仅 SUCCESS 的执行记录可回滚: " + original.getResult());
        }
        if (original.getReversible() == null || original.getReversible() != 1
                || !ACTION_USER_DISABLE.equals(original.getActionCode())) {
            throw new BizException(CommonErrorCode.CONFLICT, "该动作不支持自动回滚");
        }
        long userId = parseUserId(original.getPath());
        long tenantId = original.getTargetTenantId();

        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.set(tenantId, operatorId, "ADMIN", RequestContext.requestId(), false);
        try {
            Map<String, Object> user = userMapper.findById(tenantId, userId);
            if (user == null) {
                throw new BizException(CommonErrorCode.NOT_FOUND, "目标用户不存在: " + userId);
            }
            String currentStatus = (String) user.get("status");
            if (!"DISABLED".equals(currentStatus)) {
                throw new BizException(CommonErrorCode.CONFLICT,
                        "仅停用状态可回滚，当前状态: " + currentStatus);
            }
            userMapper.updateProfile(tenantId, userId, false, null, false, null,
                    false, null, null, false, null, null, false, null, false, null,
                    "ACTIVE", null, operatorId);
            userMapper.bumpPermissionVersion(tenantId, userId);

            Instant now = Instant.now();
            PlatformWriteExecutionEntity rollback = new PlatformWriteExecutionEntity();
            rollback.setId(com.baomidou.mybatisplus.core.toolkit.IdWorker.getId());
            rollback.setGrantId(original.getGrantId());
            rollback.setTargetTenantId(tenantId);
            rollback.setSwitchId(original.getSwitchId());
            rollback.setJti(original.getJti());
            rollback.setOperatorId(operatorId);
            rollback.setActionCode(original.getActionCode());
            rollback.setHttpMethod(original.getHttpMethod());
            rollback.setPath(original.getPath());
            rollback.setRequestId(RequestContext.requestId());
            rollback.setBeforeHash(original.getAfterHash());
            rollback.setAfterHash(sha256(state(userId, "ACTIVE")));
            rollback.setReversible(0);
            rollback.setResult(RESULT_ROLLED_BACK);
            rollback.setRollbackOf(original.getId());
            rollback.setOccurredAt(now);
            rollback.setCreatedAt(now);
            rollback.setUpdatedAt(now);
            rollback.setDeleted(0);
            rollback.setVersion(0);
            executionMapper.insert(rollback);
            if (executionMapper.markRolledBack(original.getId()) == 0) {
                throw new BizException(CommonErrorCode.CONFLICT, "原执行记录已被回滚");
            }

            Map<String, Object> detail = detail(original, userId, currentStatus, "ACTIVE",
                    RESULT_ROLLED_BACK, null);
            detail.put("rollback_execution_id", rollback.getId());
            publish(tenantId, original, operatorId, "PLATFORM_CROSS_TENANT_WRITE_ROLLBACK",
                    RESULT_ROLLED_BACK, detail);
            publish(null, original, operatorId, "PLATFORM_CROSS_TENANT_WRITE_ROLLBACK",
                    RESULT_ROLLED_BACK, detail);
            return rollback;
        } finally {
            TenantContext.restore(previous);
        }
    }

    private long parseUserId(String path) {
        Matcher matcher = USER_PATH.matcher(path == null ? "" : path);
        if (!matcher.find()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "无法从执行路径解析用户 ID: " + path);
        }
        return Long.parseLong(matcher.group(1));
    }

    private Map<String, Object> detail(PlatformWriteExecutionEntity execution, long userId,
                                       String beforeState, String afterState, String result,
                                       String message) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("execution_id", execution.getId());
        detail.put("grant_id", execution.getGrantId());
        detail.put("switch_id", execution.getSwitchId());
        detail.put("action_code", execution.getActionCode());
        detail.put("target_tenant_id", execution.getTargetTenantId());
        detail.put("target_user_id", userId);
        detail.put("before", beforeState);
        detail.put("after", afterState);
        detail.put("result", result);
        if (message != null) {
            detail.put("message", message);
        }
        return detail;
    }

    private void publish(Long tenantId, PlatformWriteExecutionEntity execution, long operatorId,
                         String eventType, String result, Map<String, Object> detail) {
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                eventType,
                "iam",
                execution.getActionCode(),
                "HIGH",
                tenantId,
                operatorId,
                "ADMIN",
                RequestContext.requestId(),
                "PLATFORM_WRITE_EXECUTION",
                String.valueOf(execution.getId()),
                Instant.now(),
                detail));
    }

    private String state(long userId, String status) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("user_id", userId);
        state.put("status", status);
        try {
            return objectMapper.writeValueAsString(state);
        } catch (Exception ex) {
            return "{\"user_id\":" + userId + ",\"status\":\"" + status + "\"}";
        }
    }

    private String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(
                    (raw == null ? "" : raw).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /** 网关注入的写上下文（不含权限判断，权限已由网关二次校验）。 */
    public record PlatformWriteContext(Long executionId, Long grantId, String ticketNo,
                                       String actionCode, Long operatorId, Long mfaAt) {
    }
}
