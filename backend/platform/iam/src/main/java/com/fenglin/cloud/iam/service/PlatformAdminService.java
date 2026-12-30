package com.fenglin.cloud.iam.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.crypto.KeyRotationService;
import com.fenglin.cloud.common.crypto.KmsKeyRef;
import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.dao.IamRepository;
import com.fenglin.cloud.iam.dto.PlatformConsoleDtos;

/**
 * 平台三员控制台服务：三个入口分别只接受对应角色，职责分离在服务端强制。
 *
 * <p>入口与角色：</p>
 * <ul>
 *   <li>{@code users}    → SYSTEM_ADMIN（账号、启停、角色授予）</li>
 *   <li>{@code security} → SECURITY_ADMIN（KMS 密钥轮换、安全策略）</li>
 *   <li>{@code audit}    → SECURITY_AUDITOR（审计检索/导出/锚定校验，由审计服务提供）</li>
 * </ul>
 */
@Service
public class PlatformAdminService {

    static final String PLATFORM_TENANT = "tnt_platform";
    static final String PLATFORM_TENANT_NAME = "丰麟云枢平台";
    private static final Set<String> POLICY_KEYS = Set.of(
            "mfa.required.for.platform.admins", "session.ttl.seconds",
            "audit.anchor.required", "password.min.length");

    private final JdbcTemplate jdbc;
    private final IamRepository repository;
    private final IamAccountService accountService;
    private final PasswordEncoder passwordEncoder;
    private final AuditClient auditClient;
    private final KeyRotationService keyRotationService;
    private final KmsProvider kmsProvider;

    public PlatformAdminService(JdbcTemplate jdbc, IamRepository repository,
                                IamAccountService accountService,
                                PasswordEncoder passwordEncoder, AuditClient auditClient,
                                KeyRotationService keyRotationService, KmsProvider kmsProvider) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
        this.auditClient = auditClient;
        this.keyRotationService = keyRotationService;
        this.kmsProvider = kmsProvider;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public PlatformConsoleDtos.EntryResponse entry() {
        requireAdminClient();
        Set<String> roles = new LinkedHashSet<>(TenantContext.roles());
        Set<String> permissions = TenantContext.permissions();
        String violation = PlatformRoles.separationViolation(permissions);
        return new PlatformConsoleDtos.EntryResponse(PlatformRoles.consoleEntries(permissions),
                List.copyOf(roles), violation == null, violation);
    }

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<PlatformConsoleDtos.PlatformUser> users(String keyword) {
        requireRole(PlatformRoles.SYSTEM_ADMIN);
        return repository.platformUsers(keyword).stream()
                .map(row -> new PlatformConsoleDtos.PlatformUser(row.userId(), row.username(),
                        row.displayName(), row.status(), row.roles(), row.tenantId()))
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PlatformConsoleDtos.CreatedUser createUser(PlatformConsoleDtos.CreateUserRequest request) {
        requireRole(PlatformRoles.SYSTEM_ADMIN);
        if (request == null || request.username() == null || request.username().isBlank()) {
            throw ApiException.badRequest("账号不能为空");
        }
        String role = normalizeRole(request.role());
        if (role == null) {
            throw ApiException.badRequest("平台角色只能是 "
                    + PlatformRoles.THREE_ADMIN_ROLES + " 之一");
        }
        String username = request.username().trim().toLowerCase();
        if (!username.matches("[a-z0-9._-]{3,40}")) {
            throw ApiException.badRequest("账号需为 3-40 位小写字母、数字、点、下划线或中划线");
        }
        if (repository.findUser(username).isPresent()) {
            throw ApiException.unprocessable("账号已存在：" + username);
        }
        String displayName = request.displayName() == null || request.displayName().isBlank()
                ? username : request.displayName().trim();
        String userId = "usr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        repository.insertUser(userId, username,
                passwordEncoder.encode(UUID.randomUUID().toString()), clip(displayName, 64),
                IamAccountService.STATUS_PENDING);
        repository.insertMembership(userId, PLATFORM_TENANT, PLATFORM_TENANT_NAME, role);
        IamAccountService.IssuedActivation activation = accountService.issueActivation(userId);
        audit("ADMIN_CONSOLE_USER_CREATE", userId,
                "创建平台管理员账号 " + username + "，角色=" + role + "（待激活）");
        return new PlatformConsoleDtos.CreatedUser(userId, username, displayName, role,
                IamAccountService.STATUS_PENDING, activation.rawToken(),
                activation.expiresAt().toString());
    }

    /**
     * 处理相关数据，入参依次为用户标识、请求体。
     *
     * @param userId 用户标识
     *
     * @param request 请求体
     */
    @Transactional
    public void assignRoles(String userId, PlatformConsoleDtos.AssignRolesRequest request) {
        requireRole(PlatformRoles.SYSTEM_ADMIN);
        IamRepository.Membership membership = repository.memberships(userId).stream()
                .filter(m -> PLATFORM_TENANT.equals(m.tenantId()))
                .findFirst()
                .orElseThrow(() -> ApiException.unprocessable("目标账号不是平台管理员"));
        List<String> roles = request == null || request.roles() == null ? List.of()
                : request.roles().stream().map(PlatformAdminService::normalizeRole)
                .filter(Objects::nonNull).distinct().toList();
        if (roles.isEmpty()) {
            throw ApiException.badRequest("至少保留一个平台角色；如需停用请使用停用接口");
        }
        Set<String> resulting = repository.permissions(roles);
        PlatformRoles.requireAssignable(resulting);
        repository.updateMembershipRoles(userId, PLATFORM_TENANT, String.join(",", roles));
        repository.bumpTokenVersion(userId);
        audit("ADMIN_CONSOLE_ROLE_ASSIGN", userId,
                "变更平台角色：" + membership.roles() + " → " + roles + "，令牌版本已自增");
    }

    /**
     * 停用相关数据，入参依次为用户标识、变更原因。
     *
     * @param userId 用户标识
     *
     * @param reason 变更原因
     */
    @Transactional
    public void disable(String userId, String reason) {
        requireRole(PlatformRoles.SYSTEM_ADMIN);
        if (userId != null && userId.equals(TenantContext.userId())) {
            throw ApiException.unprocessable("不能停用当前登录账号");
        }
        IamRepository.UserRow user = repository.findUserById(userId)
                .orElseThrow(() -> ApiException.notFound("账号不存在：" + userId));
        repository.updateStatus(userId, IamAccountService.STATUS_DISABLED);
        repository.bumpTokenVersion(userId);
        audit("ADMIN_CONSOLE_USER_DISABLE", userId,
                "停用平台账号 " + user.username() + "，令牌版本已自增，原因="
                        + (reason == null || reason.isBlank() ? "未填写" : reason.trim()));
    }

    /**
     * 手工解锁：清除失败计数与锁定窗口（锁定窗口到期也会在登录时自动解锁）。
     * 解锁动作写审计，与 AUTH_ACCOUNT_LOCKED 成对可追溯。
     */
    @Transactional
    public Map<String, Object> unlock(String userId, String reason) {
        requireRole(PlatformRoles.SYSTEM_ADMIN);
        IamRepository.UserRow user = repository.findUserById(userId)
                .orElseThrow(() -> ApiException.notFound("账号不存在：" + userId));
        repository.clearLock(userId);
        audit("ADMIN_CONSOLE_USER_UNLOCK", userId,
                "手工解锁账号 " + user.username() + "（清除失败计数与锁定窗口），原因="
                        + (reason == null || reason.isBlank() ? "未填写" : reason.trim()));
        return Map.of("status", "UNLOCKED", "username", user.username());
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<PlatformConsoleDtos.Policy> policies() {        requireRole(PlatformRoles.SECURITY_ADMIN);
        return jdbc.query("""
                        SELECT policy_key, policy_value, description, updated_at, updated_by
                        FROM platform_security_policy ORDER BY policy_key
                        """,
                (rs, i) -> new PlatformConsoleDtos.Policy(rs.getString("policy_key"),
                        rs.getString("policy_value"), rs.getString("description"),
                        rs.getTimestamp("updated_at") == null ? null
                                : rs.getTimestamp("updated_at").toInstant().toString(),
                        rs.getString("updated_by")));
    }

    /**
     * 更新策略，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 策略
     */
    @Transactional
    public PlatformConsoleDtos.Policy updatePolicy(PlatformConsoleDtos.UpdatePolicyRequest request) {
        requireRole(PlatformRoles.SECURITY_ADMIN);
        if (request == null || request.key() == null || !POLICY_KEYS.contains(request.key())) {
            throw ApiException.badRequest("不支持的安全策略项：" + POLICY_KEYS);
        }
        String value = request.value() == null ? "" : request.value().trim();
        if (value.isEmpty() || value.length() > 256) {
            throw ApiException.badRequest("策略值不能为空且不得超过 256 字符");
        }
        validatePolicyValue(request.key(), value);
        String previous = jdbc.query("SELECT policy_value FROM platform_security_policy"
                        + " WHERE policy_key = ?",
                (rs, i) -> rs.getString("policy_value"), request.key()).stream()
                .findFirst().orElse(null);
        int updated = jdbc.update("""
                UPDATE platform_security_policy SET policy_value = ?, updated_at = ?, updated_by = ?
                WHERE policy_key = ?
                """, value, Timestamp.from(Instant.now()), TenantContext.userId(), request.key());
        if (updated == 0) {
            throw ApiException.notFound("策略项不存在：" + request.key());
        }
        audit("ADMIN_CONSOLE_POLICY_UPDATE", request.key(),
                "安全策略变更：" + request.key() + " " + previous + " → " + value
                        + "，原因=" + (request.reason() == null ? "未填写" : request.reason()));
        return policies().stream().filter(item -> item.key().equals(request.key()))
                .findFirst().orElseThrow();
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<PlatformConsoleDtos.KeyInfo> keys() {        requireRole(PlatformRoles.SECURITY_ADMIN);
        KmsKeyRef active = kmsProvider.activeKey();
        return kmsProvider.keys().stream()
                .map(ref -> new PlatformConsoleDtos.KeyInfo(ref.keyId(), ref.algorithm(),
                        ref.status(), ref.createdAt().toString(),
                        ref.keyId().equals(active.keyId())))
                .toList();
    }

    /**
     * 处理密钥，入参依次为变更原因。
     *
     * @param reason 变更原因
     *
     * @return 密钥
     */
    public PlatformConsoleDtos.KeyInfo rotateKey(String reason) {
        requireRole(PlatformRoles.SECURITY_ADMIN);
        KmsKeyRef rotated = keyRotationService.rotate(reason, TenantContext.userId(),
                TenantContext.userName());
        audit("ADMIN_CONSOLE_KMS_ROTATE", rotated.keyId(),
                "通过安全控制台轮换 KMS 密钥到 " + rotated.keyId());
        return new PlatformConsoleDtos.KeyInfo(rotated.keyId(), rotated.algorithm(),
                rotated.status(), rotated.createdAt().toString(), true);
    }

    /**
     * 策略值按 key 做类型与范围校验：布尔项只接受 true/false，
     * 秒数/口令长度必须为整数且在安全区间内，避免把非法值写入策略表后影响登录链路。
     */
    private void validatePolicyValue(String key, String value) {
        switch (key) {
            case "mfa.required.for.platform.admins", "audit.anchor.required" -> {
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    throw ApiException.badRequest("策略 " + key + " 只能为 true 或 false");
                }
            }
            case "session.ttl.seconds" -> {
                int ttl = parsePolicyInt(key, value, "会话有效期");
                if (ttl < 60 || ttl > 86400) {
                    throw ApiException.badRequest("策略 " + key + " 需为 60-86400 的整数（秒）");
                }
            }
            case "password.min.length" -> {
                int min = parsePolicyInt(key, value, "口令最小长度");
                if (min < 8 || min > 64) {
                    throw ApiException.badRequest("策略 " + key + " 需为 8-64 的整数");
                }
            }
            default -> throw ApiException.badRequest("不支持的安全策略项：" + key);
        }
    }

    private int parsePolicyInt(String key, String value, String label) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("策略 " + key + " 的" + label + "需为整数：" + value);
        }
    }

    private void requireAdminClient() {
        if (!"fl-admin".equals(TenantContext.clientId())) {
            throw ApiException.forbidden("平台控制台仅允许管理端登录凭证访问");
        }
        if (PlatformRoles.platformRoles(TenantContext.roles()).isEmpty()
                && !TenantContext.roles().contains(PlatformRoles.PLATFORM_ADMIN)) {
            throw ApiException.forbidden("需要平台三员角色");
        }
    }

    private void requireRole(String role) {
        requireAdminClient();
        if (!TenantContext.roles().contains(role)) {
            throw ApiException.forbidden("该控制台仅允许 " + role + " 访问");
        }
    }

    private static String normalizeRole(String role) {
        if (role == null) {
            return null;
        }
        String normalized = role.trim().toUpperCase();
        return PlatformRoles.THREE_ADMIN_ROLES.contains(normalized) ? normalized : null;
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, null, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "platform_admin",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
