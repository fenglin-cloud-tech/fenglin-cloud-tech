package com.fenglin.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.auth.config.AuthErrorCode;
import com.fenglin.auth.config.AuthProperties;
import com.fenglin.auth.entity.PlatformOperatorEntity;
import com.fenglin.auth.entity.PlatformWriteGrantEntity;
import com.fenglin.auth.entity.TenantEntity;
import com.fenglin.auth.entity.UserEntity;
import com.fenglin.auth.mapper.PermissionQueryMapper;
import com.fenglin.auth.mapper.PlatformOperatorMapper;
import com.fenglin.auth.mapper.TenantMapper;
import com.fenglin.auth.mapper.UserMapper;
import com.fenglin.auth.web.dto.TokenPayload;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.tenant.TenantContext;
import com.nimbusds.jwt.JWTClaimsSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * OPEN-06：平台运维身份与跨租户只读切换。
 *
 * <p>一期只放行平台治理域；二期把八个业务域纳入只读范围，但写操作仍在网关按方法拒绝。
 * 平台运维白名单为全局表，不自动升级存量 PLATFORM_ADMIN。</p>
 */
@Service
public class PlatformAccessService {

    public static final String SWITCH_PERMISSION = "platform:tenant:switch";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String USER_STATUS_ACTIVE = "ACTIVE";
    private static final String PLATFORM_ROLE_CODE = "PLATFORM_OPS";

    private final PlatformOperatorMapper operatorMapper;
    private final PermissionQueryMapper permissionQueryMapper;
    private final TenantMapper tenantMapper;
    private final UserMapper userMapper;
    private final JwtKeyProvider keyProvider;
    private final JwtTokenService jwtTokenService;
    private final AuthProperties properties;
    private final AuditSink auditSink;
    private final PlatformWriteService platformWriteService;

    public PlatformAccessService(PlatformOperatorMapper operatorMapper,
                                 PermissionQueryMapper permissionQueryMapper,
                                 TenantMapper tenantMapper, UserMapper userMapper,
                                 JwtKeyProvider keyProvider, JwtTokenService jwtTokenService,
                                 AuthProperties properties, AuditSink auditSink,
                                 PlatformWriteService platformWriteService) {
        this.operatorMapper = operatorMapper;
        this.permissionQueryMapper = permissionQueryMapper;
        this.tenantMapper = tenantMapper;
        this.userMapper = userMapper;
        this.keyProvider = keyProvider;
        this.jwtTokenService = jwtTokenService;
        this.properties = properties;
        this.auditSink = auditSink;
        this.platformWriteService = platformWriteService;
    }

    /** 当前用户是否是启用中的平台运维（全局白名单，按 user_id 唯一）。 */
    @Transactional(readOnly = true)
    public boolean isActiveOperator(long userId) {
        return activeOperator(userId) != null;
    }

    @Transactional(readOnly = true)
    public PlatformOperatorEntity activeOperator(long userId) {
        Instant now = Instant.now();
        return operatorMapper.selectOne(Wrappers.<PlatformOperatorEntity>lambdaQuery()
                .eq(PlatformOperatorEntity::getUserId, userId)
                .eq(PlatformOperatorEntity::getStatus, STATUS_ACTIVE)
                .eq(PlatformOperatorEntity::getDeleted, 0)
                .isNull(PlatformOperatorEntity::getRevokedAt)
                .and(w -> w.isNull(PlatformOperatorEntity::getEffectiveAt)
                        .or().le(PlatformOperatorEntity::getEffectiveAt, now))
                .and(w -> w.isNull(PlatformOperatorEntity::getExpireAt)
                        .or().gt(PlatformOperatorEntity::getExpireAt, now)));
    }

    /**
     * 目标租户的跨租户只读权限：治理域按读类后缀收敛，业务域下发 TENANT_ADMIN 业务权限
     * （GET 接口既可能用 view/read，也可能用 manage/design 命名），高敏 PII/金额权限默认剔除。
     * RLS 由当前 X-Tenant-Id（目标租户）承担。
     */
    @Transactional(readOnly = true)
    public List<String> crossTenantReadPermissions(long targetTenantId) {
        List<String> permissions = new ArrayList<>(permissionQueryMapper
                .findRolePermissionCodes(targetTenantId, "TENANT_ADMIN"));
        permissions.removeIf(code -> !CrossTenantPermissionPolicy.isCrossTenantReadable(code));
        if (!permissions.contains(SWITCH_PERMISSION)) {
            permissions.add(SWITCH_PERMISSION);
        }
        return List.copyOf(permissions);
    }

    /** 网关权限解析的平台分支：白名单 + 目标租户 ACTIVE 才返回跨租户只读权限。 */
    @Transactional(readOnly = true)
    public List<String> permissionsForTarget(long userId, long targetTenantId) {
        if (!isActiveOperator(userId)) {
            return List.of();
        }
        TenantEntity target = tenantMapper.selectById(targetTenantId);
        if (target == null || (target.getDeleted() != null && target.getDeleted() == 1)
                || !STATUS_ACTIVE.equals(target.getStatus())) {
            return List.of();
        }
        return crossTenantReadPermissions(targetTenantId);
    }

    public List<String> roleCodes() {
        return List.of(PLATFORM_ROLE_CODE);
    }

    /**
     * 显式租户切换：校验 home 租户令牌 + 平台白名单 + 目标租户 ACTIVE，
     * 签发短时只读令牌（不换绑 refresh，不允许再次切换），并写切换审计。
     */
    @Transactional(noRollbackFor = BizException.class)
    public TokenPayload switchTenant(String rawAccessToken, long targetTenantId, String reason) {
        return switchTenant(rawAccessToken, targetTenantId, reason, null, "READ_ONLY");
    }

    /**
     * 显式租户切换：READ_ONLY 签发 30 分钟只读令牌；WRITE 需要写工单、MFA 新鲜度与
     * write_enabled=1，签发 15 分钟单次写令牌。
     */
    @Transactional(noRollbackFor = BizException.class)
    public TokenPayload switchTenant(String rawAccessToken, long targetTenantId, String reason,
                                     Long grantId, String mode) {
        JWTClaimsSet claims = keyProvider.verify(rawAccessToken, JwtTokenService.USE_ACCESS);
        Object tenantClaim = claims.getClaim("tenant_id");
        Long claimTenantId = tenantClaim instanceof Number number ? number.longValue() : null;
        String subject = claims.getSubject();
        if (claimTenantId == null || subject == null) {
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "令牌缺少身份信息");
        }
        long homeTenantId = claimTenantId;
        long userId = Long.parseLong(subject);
        Long contextTenantId = TenantContext.getTenantId();
        if (contextTenantId != null && contextTenantId != homeTenantId) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "令牌租户与请求上下文不一致");
        }
        String clientType = (String) claims.getClaim("client_type");
        if (!"ADMIN".equals(clientType)) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "仅管理端可发起跨租户切换");
        }
        if (claims.getClaim("platform_ops") != null) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "切换令牌不允许再次切换");
        }
        String normalizedMode = mode == null || mode.isBlank() ? "READ_ONLY" : mode.trim().toUpperCase();
        if (!"READ_ONLY".equals(normalizedMode) && !"WRITE".equals(normalizedMode)) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "mode 仅支持 READ_ONLY / WRITE");
        }
        PlatformOperatorEntity operator = activeOperator(userId);
        if (operator == null || operator.getHomeTenantId() == null
                || operator.getHomeTenantId() != homeTenantId) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "当前账号没有平台运维身份");
        }
        if (targetTenantId == homeTenantId) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "目标租户不能与当前租户相同");
        }
        TenantEntity target = tenantMapper.selectById(targetTenantId);
        if (target == null || (target.getDeleted() != null && target.getDeleted() == 1)) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "目标租户不存在");
        }
        if (!STATUS_ACTIVE.equals(target.getStatus())) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "目标租户未启用，仅允许切入 ACTIVE 租户");
        }
        UserEntity user = userMapper.selectById(userId);
        if (user == null || !USER_STATUS_ACTIVE.equals(user.getStatus())) {
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "平台运维账号不可用");
        }

        Instant now = Instant.now();
        String switchId = UUID.randomUUID().toString().replace("-", "");
        if ("WRITE".equals(normalizedMode)) {
            return issueWriteToken(claims, target, user, homeTenantId, userId, operator, grantId,
                    switchId, now, reason);
        }
        JwtTokenService.IssuedToken token = jwtTokenService.platformSwitchToken(
                target, user, homeTenantId, switchId, now);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("home_tenant_id", homeTenantId);
        detail.put("target_tenant_id", targetTenantId);
        detail.put("switch_id", switchId);
        detail.put("operator_username", user.getUsername());
        detail.put("reason", normalizeReason(reason));
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "PLATFORM_TENANT_SWITCH",
                "platform",
                "SWITCH",
                "HIGH",
                targetTenantId,
                userId,
                "ADMIN",
                RequestContext.requestId(),
                "TENANT",
                String.valueOf(targetTenantId),
                now,
                detail));

        return new TokenPayload(token.token(), "Bearer",
                properties.getPlatformSwitch().getTtl().toSeconds(),
                null, null, "openid profile", null, false);
    }

    private TokenPayload issueWriteToken(JWTClaimsSet homeClaims, TenantEntity target, UserEntity user,
                                         long homeTenantId, long userId, PlatformOperatorEntity operator,
                                         Long grantId, String switchId, Instant now, String reason) {
        if (grantId == null) {
            throw new BizException(AuthErrorCode.INVALID_PARAMETER, "WRITE 模式必须提供 grant_id");
        }
        if (operator.getWriteEnabled() == null || operator.getWriteEnabled() != 1) {
            throw new BizException(AuthErrorCode.ACCESS_DENIED, "当前平台运维未开启跨租户写能力");
        }
        Long mfaAt = null;
        try {
            mfaAt = homeClaims.getLongClaim("mfa_at");
        } catch (Exception ignored) {
            // 缺少 mfa_at 按 MFA 不新鲜处理
        }
        if (mfaAt == null || Instant.ofEpochSecond(mfaAt)
                .isBefore(now.minus(properties.getPlatformSwitch().getWriteMfaFresh()))) {
            throw new BizException(AuthErrorCode.MFA_REQUIRED, "写操作要求 10 分钟内完成过 MFA 验证");
        }
        PlatformWriteGrantEntity grant = platformWriteService.requireGrantForWrite(
                userId, target.getId(), grantId);
        String pov = sha256(grantId + ":" + grant.getTicketNo() + ":" + userId + ":" + switchId);
        JwtTokenService.IssuedToken token = jwtTokenService.platformWriteToken(
                target, user, homeTenantId, switchId, grantId, grant.getTicketNo(),
                grant.getActionCode(), pov, mfaAt, now);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("home_tenant_id", homeTenantId);
        detail.put("target_tenant_id", target.getId());
        detail.put("switch_id", switchId);
        detail.put("grant_id", grantId);
        detail.put("ticket_no", grant.getTicketNo());
        detail.put("action_code", grant.getActionCode());
        detail.put("mode", "WRITE");
        detail.put("operator_username", user.getUsername());
        detail.put("reason", normalizeReason(reason));
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "PLATFORM_TENANT_WRITE_SWITCH",
                "platform",
                "SWITCH",
                "HIGH",
                target.getId(),
                userId,
                "ADMIN",
                RequestContext.requestId(),
                "PLATFORM_WRITE_GRANT",
                String.valueOf(grantId),
                now,
                detail));
        return new TokenPayload(token.token(), "Bearer",
                properties.getPlatformSwitch().getWriteTtl().toSeconds(),
                null, null, "openid profile", null, false);
    }

    private String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private String normalizeReason(String reason) {
        return reason == null || reason.isBlank() ? "平台运维跨租户只读查看" : reason.trim();
    }
}
