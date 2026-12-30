package com.fenglin.cloud.iam.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.JwtClaims;
import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.config.IdentityProperties;
import com.fenglin.cloud.iam.dao.IamRepository;
import com.fenglin.cloud.iam.dto.IamDtos;
import com.fenglin.cloud.iam.mfa.MfaProperties;
import com.fenglin.cloud.iam.mfa.MfaService;
/**
 * iam 业务服务。
 */
@Service
public class AuthService {

    private static final Set<String> CLIENTS = Set.of("fl-work", "fl-admin");

    /** 统一失败话术：账号不存在、口令错误、账号锁定三种情况返回同一提示，避免账号枚举。 */
    public static final String GENERIC_LOGIN_FAILURE = "用户名或密码错误";

    private final IamRepository repository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AuditClient auditClient;
    private final MfaService mfaService;
    private final MfaProperties mfaProperties;
    private final IdentityProperties identityProperties;
    private final TenantSubscriptionGuard subscriptionGuard;

    public AuthService(IamRepository repository, JwtService jwtService,
                       PasswordEncoder passwordEncoder, AuditClient auditClient,
                       MfaService mfaService, MfaProperties mfaProperties,
                       IdentityProperties identityProperties,
                       TenantSubscriptionGuard subscriptionGuard) {
        this.repository = repository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.auditClient = auditClient;
        this.mfaService = mfaService;
        this.mfaProperties = mfaProperties;
        this.identityProperties = identityProperties;
        this.subscriptionGuard = subscriptionGuard;
    }

    /**
     * 处理相关数据，入参依次为请求体、ip 入参。
     *
     * @param request 请求体
     *
     * @param ip ip 入参
     *
     * @return 相关数据
     */
    public IamDtos.LoginResponse login(IamDtos.LoginRequest request, String ip) {
        String clientId = (request.clientId() == null || request.clientId().isBlank())
                ? "fl-work" : request.clientId();
        if (!CLIENTS.contains(clientId)) {
            throw ApiException.badRequest("不支持的客户端标识：" + clientId);
        }
        if (request.username() == null || request.password() == null) {
            throw ApiException.badRequest("用户名与密码不能为空");
        }

        IamRepository.UserRow user = repository.findUser(request.username().trim()).orElse(null);
        if (user != null && "PENDING".equals(user.status())) {
            audit(null, user.id(), user.displayName(), clientId, "AUTH_LOGIN", "FAILURE",
                    "账号待激活，需使用一次性激活令牌设置口令", ip);
            throw ApiException.unauthorized("账号待激活，请使用激活令牌完成首次设置");
        }
        // 锁定窗口内直接拒绝：不校验口令、不区分对错，话术与“口令错误”完全一致。
        if (user != null && user.lockedNow()) {
            audit(null, user.id(), user.displayName(), clientId, "AUTH_LOGIN", "FAILURE",
                    "账号处于锁定窗口内，拒绝登录（锁定至 " + user.lockedUntil() + "）", ip);
            throw ApiException.unauthorized(GENERIC_LOGIN_FAILURE);
        }
        // 锁定到期后自动解锁，并在审计中留痕（锁定/解锁双向可追溯）。
        if (user != null && user.lockedUntil() != null && !user.lockedNow()) {
            repository.clearLock(user.id());
            audit(null, user.id(), user.displayName(), clientId, "AUTH_ACCOUNT_UNLOCKED", "SUCCESS",
                    "锁定窗口已到期，登录时自动解锁", ip);
            user = repository.findUserById(user.id()).orElse(user);
        }

        boolean authenticated = user != null
                && "ACTIVE".equals(user.status())
                && passwordEncoder.matches(request.password(), user.passwordHash());
        if (!authenticated) {
            if (user != null && "ACTIVE".equals(user.status())) {
                registerFailure(user, clientId, ip);
            }
            audit(null, user == null ? null : user.id(),
                    user == null ? request.username() : user.displayName(), clientId,
                    "AUTH_LOGIN", "FAILURE", "用户名或密码错误", ip);
            throw ApiException.unauthorized(GENERIC_LOGIN_FAILURE);
        }

        // 成功即清零失败计数，避免历史失败累积到下次误锁。
        if (user.failedLoginCount() > 0) {
            repository.resetFailedLogin(user.id());
        }

        // 口令通过后才补写操作人，供 RLS 的 app.user_id 会话变量使用（登录前尚无租户上下文）。
        TenantContext.setActor(user.id(), user.displayName(), clientId);

        boolean adminClient = "fl-admin".equals(clientId);
        Set<String> platformRoles = PlatformRoles.platformRoles(allRoles(user.id()));

        if (adminClient) {
            requireSeparationOfDuties(user, platformRoles, clientId, ip);
        }

        // 身份二次认证优先于口令到期/首次改密：改密令牌不能绕过 MFA（CE-03/CE-05 组合要求）。
        boolean mfaEnabledForAdmin = adminClient && mfaService.enabled();
        boolean mfaRequired = mfaEnabledForAdmin
                && (mfaProperties.isRequiredForAdmin()
                || (!platformRoles.isEmpty() && mfaProperties.isRequiredForPlatformRoles()));
        if (mfaEnabledForAdmin) {
            MfaService.Status status = mfaService.status(user.id());
            if (status.active()) {
                audit(null, user.id(), user.displayName(), clientId, "MFA_CHALLENGE", "SUCCESS",
                        "管理端登录需完成动态口令校验", ip);
                return challenge(user, clientId, false);
            }
            if (mfaRequired) {
                audit(null, user.id(), user.displayName(), clientId, "MFA_ENROLLMENT_REQUIRED",
                        "SUCCESS", "管理端强制绑定动态口令", ip);
                return challenge(user, clientId, true);
            }
        }

        if (passwordChangeRequired(user)) {
            return passwordChangeResponse(user, clientId, ip);
        }

        String enrollmentToken = mfaEnabledForAdmin
                ? jwtService.issueMfaChallenge(user.id(), user.displayName(), clientId,
                mfaProperties.getChallengeTtlSeconds())
                : null;
        return issueAccessToken(user, clientId, ip, enrollmentToken);
    }

    /**
     * MFA 二次认证：挑战令牌只用于换取正式访问令牌，不携带租户与权限。
     */
    public IamDtos.LoginResponse completeMfaLogin(String mfaToken, String code, String ip) {
        if (mfaToken == null || mfaToken.isBlank()) {
            throw ApiException.unauthorized("缺少 MFA 挑战令牌");
        }
        JwtService.MfaChallenge challenge;
        try {
            challenge = jwtService.parseMfaChallenge(mfaToken);
        } catch (RuntimeException ex) {
            throw ApiException.unauthorized("MFA 挑战令牌无效或已过期");
        }
        IamRepository.UserRow user = repository.findUserById(challenge.userId())
                .filter(u -> "ACTIVE".equals(u.status()))
                .orElseThrow(() -> ApiException.unauthorized("账号不可用"));

        // 挑战令牌通过后同样补写操作人：RLS 的 app.user_id 依赖该上下文，
        // 否则 PostgreSQL 下 tenant_membership 查询受策略过滤，平台管理员会被误判为无权限。
        TenantContext.setActor(user.id(), user.displayName(), challenge.clientId());

        if ("fl-admin".equals(challenge.clientId())) {
            requireSeparationOfDuties(user, PlatformRoles.platformRoles(allRoles(user.id())),
                    challenge.clientId(), ip);
        }

        MfaService.Verification verification = mfaService.verify(user.id(), code);
        if (!verification.success()) {
            audit(null, user.id(), user.displayName(), challenge.clientId(), "MFA_VERIFY",
                    "FAILURE", "动态验证码校验失败", ip);
            throw ApiException.unauthorized("动态验证码无效");
        }
        audit(null, user.id(), user.displayName(), challenge.clientId(),
                verification.recovery() ? "MFA_RECOVERY_USED" : "MFA_VERIFY", "SUCCESS",
                verification.recovery() ? "使用恢复码完成二次认证" : "动态口令校验通过", ip);

        // MFA 通过后才判断是否需要改密：确保改密环节不可能绕过第二因素。
        if (passwordChangeRequired(user)) {
            return passwordChangeResponse(user, challenge.clientId(), ip);
        }
        return issueAccessToken(user, challenge.clientId(), ip, null);
    }

    /**
     * 首次改密 / 主动改密 / 口令到期改密：使用受限改密令牌，校验旧口令与口令历史后写入新口令，
     * 自增 token_version 使旧会话立即失效。
     */
    public void changePassword(String ticketToken, String oldPassword, String newPassword,
                               String ip) {
        JwtService.PasswordChangeTicket ticket;
        try {
            ticket = jwtService.parsePasswordChange(ticketToken);
        } catch (RuntimeException ex) {
            throw ApiException.unauthorized("改密令牌无效或已过期");
        }
        IamRepository.UserRow user = repository.findUserById(ticket.userId())
                .filter(u -> "ACTIVE".equals(u.status()))
                .orElseThrow(() -> ApiException.unauthorized("账号不可用"));
        TenantContext.setActor(user.id(), user.displayName(), ticket.clientId());
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.passwordHash())) {
            audit(null, user.id(), user.displayName(), ticket.clientId(), "AUTH_PASSWORD_CHANGE",
                    "FAILURE", "旧口令校验失败", ip);
            throw ApiException.unauthorized("原口令不正确");
        }
        PasswordPolicy.validate(user.username(), newPassword);
        if (passwordEncoder.matches(newPassword, user.passwordHash())
                || matchesHistory(user.id(), newPassword)) {
            audit(null, user.id(), user.displayName(), ticket.clientId(), "AUTH_PASSWORD_CHANGE",
                    "FAILURE", "新口令命中最近 " + identityProperties.getPassword().getHistorySize()
                            + " 次历史，已拒绝", ip);
            throw ApiException.badRequest("新口令不得与最近 "
                    + identityProperties.getPassword().getHistorySize() + " 次使用过的口令相同");
        }
        repository.insertPasswordHistory(user.id(), user.passwordHash());
        repository.updatePassword(user.id(), passwordEncoder.encode(newPassword), false);
        repository.trimPasswordHistory(user.id(),
                identityProperties.getPassword().getHistorySize());
        audit(null, user.id(), user.displayName(), ticket.clientId(), "AUTH_PASSWORD_CHANGE",
                "SUCCESS", "口令已更新，历史令牌已吊销（token_version 自增）", ip);
    }

    /**
     * 网关调用：校验账号状态与令牌版本，实现停用/改密后的即时吊销。
     */
    public IamDtos.TokenStatusResponse tokenStatus(String userId, Integer tokenVersion) {
        IamRepository.UserRow user = userId == null ? null
                : repository.findUserById(userId).orElse(null);
        if (user == null) {
            return new IamDtos.TokenStatusResponse(false, -1, false, "账号不存在");
        }
        boolean active = "ACTIVE".equals(user.status());
        boolean versionMatched = tokenVersion == null || tokenVersion == user.tokenVersion();
        return new IamDtos.TokenStatusResponse(active && versionMatched, user.tokenVersion(),
                passwordChangeRequired(user), active ? null : "账号已停用");
    }

    /**
     * 网关调用：令牌吊销纪元（全部账号 token_version 之和）。版本只增不减，
     * 纪元变化即代表有账号被停用/改密/改角色，网关据此主动清空本地令牌状态缓存。
     */
    public IamDtos.TokenEpochResponse tokenEpoch() {
        return new IamDtos.TokenEpochResponse(repository.tokenEpoch());
    }

    /**
     * 处理租户，入参依次为租户标识、ip 入参。
     *
     * @param tenantId 租户标识
     *
     * @param ip ip 入参
     *
     * @return 租户
     */
    public IamDtos.SwitchTenantResponse switchTenant(String tenantId, String ip) {
        String userId = TenantContext.userId();
        if (userId == null) {
            throw ApiException.unauthorized("登录态缺失");
        }
        IamRepository.UserRow user = repository.findUserById(userId)
                .filter(u -> "ACTIVE".equals(u.status()))
                .orElseThrow(() -> ApiException.unauthorized("账号不可用"));
        IamRepository.Membership membership = repository.membership(userId, tenantId)
                .orElseThrow(() -> ApiException.forbidden("不属于该租户，禁止切换"));
        // 订阅状态拦截（拦截点 1）：停用租户仅管理员可进，冻结/过期租户拒绝进入
        boolean readOnly = subscriptionGuard.checkEntry(tenantId,
                new LinkedHashSet<>(membership.roles()));
        Set<String> permissions = new LinkedHashSet<>(repository.permissions(tenantId,
                membership.roles()));
        if (readOnly) {
            permissions.removeIf(permission -> !TenantSubscriptionGuard.isReadPermission(permission));
        }
        String token = jwtService.issue(new JwtClaims(userId, TenantContext.userName(), tenantId,
                TenantContext.clientId(), membership.roles(), List.copyOf(permissions),
                user.tokenVersion()));
        audit(tenantId, userId, TenantContext.userName(), TenantContext.clientId(),
                "AUTH_SWITCH_TENANT", "SUCCESS", "切换到租户 " + tenantId, ip);
        return new IamDtos.SwitchTenantResponse(token, jwtService.ttlSeconds(), tenantId,
                membership.roles(), List.copyOf(permissions));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public IamDtos.MeResponse me() {
        if (TenantContext.userId() == null) {
            throw ApiException.unauthorized("登录态缺失");
        }
        return new IamDtos.MeResponse(
                new IamDtos.UserView(TenantContext.userId(), "", TenantContext.userName()),
                TenantContext.tenantId(), TenantContext.clientId(),
                List.copyOf(TenantContext.roles()), List.copyOf(TenantContext.permissions()));
    }

    /**
     * 处理租户。
     *
     * @return 租户
     */
    public List<IamDtos.UserListItem> usersOfCurrentTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return repository.usersOfTenant(tenantId).stream()
                .map(u -> new IamDtos.UserListItem(u.id(), u.username(), u.displayName(),
                        u.status(), repository.memberships(u.id()).stream()
                        .filter(m -> m.tenantId().equals(tenantId))
                        .findFirst().map(IamRepository.Membership::roles).orElse(List.of())))
                .toList();
    }

    private Set<String> allRoles(String userId) {
        Set<String> roles = new LinkedHashSet<>();
        repository.memberships(userId).forEach(m -> roles.addAll(m.roles()));
        return roles;
    }

    /**
     * 登录失败计数：达到阈值写入锁定窗口并审计；未达阈值只累计，不改变对外话术。
     */
    private void registerFailure(IamRepository.UserRow user, String clientId, String ip) {
        int failures = repository.incrementFailedLogin(user.id());
        int maxFailures = identityProperties.getLogin().getMaxFailures();
        if (failures < maxFailures) {
            return;
        }
        Instant until = Instant.now().plus(Duration.ofMinutes(
                identityProperties.getLogin().getLockMinutes()));
        repository.lockUntil(user.id(), until);
        audit(null, user.id(), user.displayName(), clientId, "AUTH_ACCOUNT_LOCKED", "SUCCESS",
                "连续登录失败 " + failures + " 次，账号锁定至 " + until
                        + "（锁定窗口内一律拒绝登录）", ip);
    }

    /**
     * 是否需要改密：首次登录（管理员重置/初始口令）或超过最长使用期（默认 90 天）。
     */
    private boolean passwordChangeRequired(IamRepository.UserRow user) {
        if (user.mustChangePassword()) {
            return true;
        }
        if (user.passwordChangedAt() == null) {
            return true;
        }
        int maxAgeDays = identityProperties.getPassword().getMaxAgeDays();
        return user.passwordChangedAt()
                .plus(Duration.ofDays(maxAgeDays))
                .isBefore(Instant.now());
    }

    /** 只签发受限改密令牌（不能访问业务接口），并说明触发原因。 */
    private IamDtos.LoginResponse passwordChangeResponse(IamRepository.UserRow user,
                                                         String clientId, String ip) {
        boolean expired = !user.mustChangePassword() && user.passwordChangedAt() != null;
        String reason = expired
                ? "口令已超过最长使用期（" + identityProperties.getPassword().getMaxAgeDays()
                + " 天），需先完成改密"
                : "登录需先完成首次改密";
        audit(null, user.id(), user.displayName(), clientId, "AUTH_PASSWORD_CHANGE_REQUIRED",
                "SUCCESS", reason, ip);
        String ticket = jwtService.issuePasswordChange(user.id(), user.displayName(), clientId,
                mfaProperties.getChallengeTtlSeconds());
        return new IamDtos.LoginResponse(null, mfaProperties.getChallengeTtlSeconds(),
                new IamDtos.UserView(user.id(), user.username(), user.displayName()),
                List.of(), false, false, null, true, ticket);
    }

    private boolean matchesHistory(String userId, String rawPassword) {
        int depth = identityProperties.getPassword().getHistorySize();
        if (depth <= 0) {
            return false;
        }
        return repository.recentPasswordHashes(userId, depth).stream()
                .anyMatch(hash -> passwordEncoder.matches(rawPassword, hash));
    }

    /**
     * 三员职责分离：同一账号同时持有授权/策略变更与审计读取权限时拒绝进入管理端。
     */
    private void requireSeparationOfDuties(IamRepository.UserRow user, Set<String> platformRoles,
                                           String clientId, String ip) {
        if (platformRoles.isEmpty()) {
            return;
        }
        Set<String> roles = allRoles(user.id());
        Set<String> permissions = repository.permissions(List.copyOf(roles));
        String violation = PlatformRoles.separationViolation(permissions);
        if (violation != null) {
            audit(null, user.id(), user.displayName(), clientId, "ADMIN_SOD_VIOLATION", "FAILURE",
                    violation, ip);
            throw ApiException.forbidden(violation);
        }
    }

    private IamDtos.LoginResponse challenge(IamRepository.UserRow user, String clientId,
                                            boolean enrollmentRequired) {
        String mfaToken = jwtService.issueMfaChallenge(user.id(), user.displayName(), clientId,
                mfaProperties.getChallengeTtlSeconds());
        return new IamDtos.LoginResponse(null, mfaProperties.getChallengeTtlSeconds(),
                new IamDtos.UserView(user.id(), user.username(), user.displayName()),
                List.of(), true, enrollmentRequired, mfaToken, false, null);
    }

    private IamDtos.LoginResponse issueAccessToken(IamRepository.UserRow user, String clientId,
                                                   String ip, String enrollmentToken) {
        List<IamRepository.Membership> memberships = repository.memberships(user.id());
        Set<String> allRoles = new LinkedHashSet<>();
        memberships.forEach(m -> allRoles.addAll(m.roles()));
        // 登录拦截点：仅单一业务租户的账号在登录时校验订阅状态；多租户在切租户时校验。
        // 平台管理员（fl-admin）不受业务租户订阅状态影响。
        if (!"fl-admin".equals(clientId)) {
            List<IamRepository.Membership> businessMemberships = memberships.stream()
                    .filter(m -> !"tnt_platform".equals(m.tenantId()))
                    .toList();
            if (businessMemberships.size() == 1) {
                subscriptionGuard.checkEntry(businessMemberships.get(0).tenantId(),
                        new LinkedHashSet<>(businessMemberships.get(0).roles()));
            }
        }
        Set<String> adminRoles = new LinkedHashSet<>(PlatformRoles.platformRoles(allRoles));
        if (allRoles.contains(PlatformRoles.PLATFORM_ADMIN)) {
            adminRoles.add(PlatformRoles.PLATFORM_ADMIN);
        }
        if ("fl-admin".equals(clientId) && adminRoles.isEmpty()) {
            audit(null, user.id(), user.displayName(), clientId, "AUTH_LOGIN", "FAILURE",
                    "非平台管理员尝试登录管理端", ip);
            throw ApiException.forbidden("该账号无平台管理员权限");
        }

        List<String> roles = "fl-admin".equals(clientId) ? List.copyOf(adminRoles)
                : List.of();
        Set<String> permissions = roles.isEmpty() ? Set.of()
                : repository.permissions(roles);
        String token = jwtService.issue(new JwtClaims(user.id(), user.displayName(), null,
                clientId, roles, List.copyOf(permissions), user.tokenVersion()));

        List<IamDtos.TenantView> tenants = memberships.stream()
                .filter(m -> !"tnt_platform".equals(m.tenantId()))
                .map(m -> new IamDtos.TenantView(m.tenantId(), m.tenantName(), m.roles()))
                .toList();

        audit(null, user.id(), user.displayName(), clientId, "AUTH_LOGIN", "SUCCESS",
                "登录成功，平台角色=" + roles + "，可访问租户数=" + tenants.size(), ip);
        return new IamDtos.LoginResponse(token, jwtService.ttlSeconds(),
                new IamDtos.UserView(user.id(), user.username(), user.displayName()), tenants,
                false, false, enrollmentToken, false, null);
    }

    private void audit(String tenantId, String actorId, String actorName, String clientId,
                       String action, String result, String detail, String ip) {
        auditClient.record(new AuditEvent(null, tenantId, actorId, actorName, clientId,
                action, "session", null, result, detail, null, ip, Instant.now()));
    }
}
