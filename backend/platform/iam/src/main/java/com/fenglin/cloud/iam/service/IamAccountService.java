package com.fenglin.cloud.iam.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.dao.IamAccountRepository;
import com.fenglin.cloud.iam.dao.IamRepository;
import com.fenglin.cloud.iam.dto.IamAccountDtos;

/**
 * 员工账号生命周期：HCM 入职时开通账号并绑定 employee_id，离职停用，调岗同步组织归属。
 *
 * <p>激活流程：开通时生成一次性激活令牌（只返回一次，库内仅保存 SHA-256 摘要，24 小时有效），
 * 员工凭令牌设置首个口令后账号转为 ACTIVE。停用/改密立即自增 token_version，
 * 网关按 token-status 即时拒绝旧令牌，不再等待访问令牌 TTL 自然过期。</p>
 */
@Service
public class IamAccountService {

    static final String STATUS_PENDING = "PENDING";
    static final String STATUS_ACTIVE = "ACTIVE";
    static final String STATUS_DISABLED = "DISABLED";
    static final Duration ACTIVATION_TTL = Duration.ofHours(24);
    /** 内部契约允许开通的角色：员工账号与租户管理员（租户开通自动建号）。 */
    static final Set<String> PROVISION_ROLES = Set.of("EMPLOYEE", "TENANT_ADMIN");

    private final IamAccountRepository repository;
    private final IamRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditClient auditClient;
    private final SeatQuotaService seatQuotaService;
    private final SecureRandom random = new SecureRandom();

    public IamAccountService(IamAccountRepository repository, IamRepository userRepository,
                             PasswordEncoder passwordEncoder, AuditClient auditClient,
                             SeatQuotaService seatQuotaService) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditClient = auditClient;
        this.seatQuotaService = seatQuotaService;
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public IamAccountDtos.AccountResponse provision(IamAccountDtos.ProvisionRequest request) {
        String tenantId = requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String bodyTenant = trim(request.tenantId());
        if (bodyTenant != null && !bodyTenant.equals(tenantId)) {
            throw ApiException.badRequest("请求租户与身份上下文不一致");
        }
        // 席位硬校验：控制面 seatQuota 生效，超限返回 FL120601
        seatQuotaService.enforce(tenantId);
        String employeeId = requireText(request.employeeId(), "employeeId");
        String displayName = requireText(request.displayName(), "displayName");
        String roleCode = request.roleCode() == null || request.roleCode().isBlank()
                ? "EMPLOYEE" : request.roleCode().trim().toUpperCase();
        if (!PROVISION_ROLES.contains(roleCode)) {
            throw ApiException.badRequest("roleCode 仅允许 " + PROVISION_ROLES);
        }
        if (repository.findBinding(tenantId, employeeId).isPresent()) {
            throw new ApiException("FL100409", "该员工已绑定 IAM 账号", HttpStatus.CONFLICT);
        }

        String username = uniqueUsername(request.username());
        String userId = "usr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        repository.insertUser(userId, username,
                passwordEncoder.encode(UUID.randomUUID().toString()), clip(displayName, 64),
                STATUS_PENDING);
        // 开通时由租户中台传入租户名称（IAM 不持有租户主数据）；缺省回退到既有 membership 或 tenantId
        String tenantName = trim(request.tenantName());
        repository.insertMembership(userId, tenantId,
                tenantName == null ? repository.tenantName(tenantId) : tenantName, roleCode);
        repository.insertBinding(userId, tenantId, employeeId, trim(request.departmentId()),
                trim(request.positionId()), STATUS_ACTIVE);
        ActivationToken token = issueActivationToken(userId);
        audit(tenantId, "IAM_ACCOUNT_PROVISION", userId,
                "为员工 " + employeeId + " 开通账号 " + username + "（角色 " + roleCode
                        + "，待激活，激活令牌有效期 24 小时）");
        return new IamAccountDtos.AccountResponse(userId, username, STATUS_PENDING, employeeId,
                token.rawToken(), token.expiresAt().toString(), roleCode);
    }

    /**
     * 按 employee_id 重新签发激活令牌：租户开通 Saga 重试时账号已存在，
     * 通过该入口补发激活链接，避免重复建号。
     */
    @Transactional
    public IamAccountDtos.ActivationTokenResponse reissueActivationByEmployee(String employeeId) {
        String tenantId = requireTenant();
        IamAccountRepository.Binding binding = repository
                .findBinding(tenantId, requireText(employeeId, "employeeId"))
                .orElseThrow(() -> ApiException.notFound("员工账号绑定不存在：" + employeeId));
        ActivationToken token = issueActivationToken(binding.userId());
        audit(tenantId, "IAM_ACCOUNT_ACTIVATION_REISSUE", binding.userId(),
                "按 employeeId=" + employeeId + " 重新签发激活令牌，有效期至 " + token.expiresAt());
        return new IamAccountDtos.ActivationTokenResponse(binding.userId(), token.rawToken(),
                token.expiresAt().toString());
    }

    /**
     * 重新签发激活令牌（原令牌立即失效），供 HCM 补发或运维协助。
     */
    @Transactional
    public IamAccountDtos.ActivationTokenResponse reissueActivation(String userId) {
        String tenantId = requireTenant();
        repository.findBindingByUser(tenantId, userId)
                .orElseThrow(() -> ApiException.notFound("员工账号绑定不存在：" + userId));
        ActivationToken token = issueActivationToken(userId);
        audit(tenantId, "IAM_ACCOUNT_ACTIVATION_REISSUE", userId,
                "重新签发激活令牌，旧令牌作废，有效期至 " + token.expiresAt());
        return new IamAccountDtos.ActivationTokenResponse(userId, token.rawToken(),
                token.expiresAt().toString());
    }

    /**
     * 一次性激活 + 首次改密：令牌用后即废，设置口令后账号转 ACTIVE，旧令牌版本全部失效。
     */
    @Transactional
    public void activate(String activationToken, String newPassword) {
        if (activationToken == null || activationToken.isBlank()) {
            throw ApiException.badRequest("激活令牌不能为空");
        }
        String tokenHash = sha256Hex(activationToken.trim());
        IamAccountRepository.ActivationToken token = repository.findActivationToken(tokenHash)
                .orElseThrow(() -> ApiException.unauthorized("激活令牌无效"));
        if (token.usedAt() != null) {
            audit(null, "IAM_ACCOUNT_ACTIVATE", token.userId(), "激活令牌重复使用，已拒绝");
            throw ApiException.unauthorized("激活令牌已使用，请重新申请");
        }
        if (token.expiresAt() == null || token.expiresAt().isBefore(Instant.now())) {
            audit(null, "IAM_ACCOUNT_ACTIVATE", token.userId(), "激活令牌已过期，已拒绝");
            throw ApiException.unauthorized("激活令牌已过期，请重新申请");
        }
        IamRepository.UserRow user = userRepository.findUserById(token.userId())
                .orElseThrow(() -> ApiException.unauthorized("账号不存在"));
        PasswordPolicy.validate(user.username(), newPassword);
        int consumed = repository.consumeActivationToken(tokenHash, Instant.now());
        if (consumed == 0) {
            throw ApiException.unauthorized("激活令牌已使用，请重新申请");
        }
        repository.updatePassword(user.id(), passwordEncoder.encode(newPassword));
        repository.updateUserStatus(user.id(), STATUS_ACTIVE);
        repository.updateBindingStatus(user.id(), STATUS_ACTIVE);
        audit(null, "IAM_ACCOUNT_ACTIVATE", user.id(),
                "账号 " + user.username() + " 激活完成并设置首个口令，历史令牌已吊销");
    }

    /**
     * 停用相关数据，入参依次为用户标识、变更原因。
     *
     * @param userId 用户标识
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public IamAccountDtos.AccountResponse disable(String userId, String reason) {
        String tenantId = requireTenant();
        IamAccountRepository.Binding binding = repository.findBindingByUser(tenantId, userId)
                .orElseThrow(() -> ApiException.notFound("员工账号绑定不存在：" + userId));
        repository.updateUserStatus(userId, STATUS_DISABLED);
        repository.updateBindingStatus(userId, STATUS_DISABLED);
        repository.bumpTokenVersion(userId);
        repository.invalidateActivationTokens(userId);
        audit(tenantId, "IAM_ACCOUNT_DISABLE", userId,
                "停用员工账号，令牌版本已自增（在线令牌即时失效），原因="
                        + (reason == null || reason.isBlank() ? "未填写" : reason.trim()));
        return new IamAccountDtos.AccountResponse(userId, null, STATUS_DISABLED,
                binding.employeeId(), null, null, null);
    }

    /**
     * 更新组织，入参依次为用户标识、请求体。
     *
     * @param userId 用户标识
     *
     * @param request 请求体
     *
     * @return 组织
     */
    @Transactional
    public IamAccountDtos.AccountResponse updateOrg(String userId, IamAccountDtos.OrgRequest request) {
        String tenantId = requireTenant();
        IamAccountRepository.Binding binding = repository.findBindingByUser(tenantId, userId)
                .orElseThrow(() -> ApiException.notFound("员工账号绑定不存在：" + userId));
        String departmentId = request == null ? null : trim(request.departmentId());
        String positionId = request == null ? null : trim(request.positionId());
        repository.updateBindingOrg(userId, departmentId, positionId);
        audit(tenantId, "IAM_ACCOUNT_ORG_UPDATE", userId,
                "同步员工账号组织归属，部门=" + departmentId + "，岗位=" + positionId);
        return new IamAccountDtos.AccountResponse(userId, null, binding.status(),
                binding.employeeId(), null, null, null);
    }

    private ActivationToken issueActivationToken(String userId) {
        IssuedActivation issued = issueActivation(userId);
        return new ActivationToken(issued.rawToken(), issued.expiresAt());
    }

    /**
     * 签发一次性激活令牌（旧令牌立即作废），供员工开通与平台三员账号创建共用。
     */
    @Transactional
    public IssuedActivation issueActivation(String userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(ACTIVATION_TTL);
        repository.invalidateActivationTokens(userId);
        repository.insertActivationToken(sha256Hex(raw), userId, expiresAt);
        return new IssuedActivation(raw, expiresAt);
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record IssuedActivation(String rawToken, Instant expiresAt) {
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }

    private String uniqueUsername(String seed) {
        String base = seed == null ? "" : seed.trim().toLowerCase()
                .replaceAll("[^a-z0-9._-]", "");
        if (base.isBlank()) {
            base = "user";
        }
        base = clip(base, 40);
        String candidate = base;
        int suffix = 1;
        while (repository.usernameExists(candidate)) {
            suffix++;
            candidate = clip(base, 36) + suffix;
        }
        return candidate;
    }

    private String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文，内部账号接口只允许服务间调用");
        }
        return tenantId;
    }

    private static String requireText(String value, String field) {
        String trimmed = trim(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + " 不能为空");
        }
        return trimmed;
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "iam_employee_account",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record ActivationToken(String rawToken, Instant expiresAt) {
    }
}
