package com.fenglin.auth.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fenglin.auth.config.AuthErrorCode;
import com.fenglin.auth.config.AuthProperties;
import com.fenglin.auth.entity.AccountEntity;
import com.fenglin.auth.entity.MfaChallengeEntity;
import com.fenglin.auth.entity.MfaRecoveryCodeEntity;
import com.fenglin.auth.entity.TenantEntity;
import com.fenglin.auth.entity.UserEntity;
import com.fenglin.auth.mapper.AccountMapper;
import com.fenglin.auth.mapper.LoginSessionMapper;
import com.fenglin.auth.mapper.MfaChallengeMapper;
import com.fenglin.auth.mapper.MfaRecoveryCodeMapper;
import com.fenglin.auth.mapper.PermissionQueryMapper;
import com.fenglin.auth.mapper.RefreshTokenMapper;
import com.fenglin.auth.mapper.RevocationMapper;
import com.fenglin.auth.mapper.UserMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.tenant.TenantContext;
import com.nimbusds.jwt.JWTClaimsSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * OPEN-06 二期 P2-1：TOTP MFA 绑定、登录二步挑战、恢复码、关闭与管理员重置。
 *
 * <p>安全关键事件（绑定/关闭/重置/恢复码使用）为 HIGH，审计写入失败时抛
 * {@link BizException} 并由事务回滚；普通验证成功/失败为 MEDIUM，可降级为本地日志。</p>
 */
@Service
public class MfaService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String SESSION_KICKED = "KICKED";
    private static final String METHOD_TOTP = "TOTP";
    private static final String METHOD_RECOVERY = "RECOVERY_CODE";
    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789";
    private static final String MFA_SECRET_AAD_SUFFIX = ":hub_account:mfa_secret_enc";

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final MfaChallengeMapper challengeMapper;
    private final MfaRecoveryCodeMapper recoveryCodeMapper;
    private final LoginSessionMapper loginSessionMapper;
    private final RefreshTokenMapper refreshTokenMapper;
    private final RevocationMapper revocationMapper;
    private final PermissionQueryMapper permissionQueryMapper;
    private final PlatformAccessService platformAccessService;
    private final JwtTokenService jwtTokenService;
    private final JwtKeyProvider keyProvider;
    private final TotpService totpService;
    private final AuthProperties properties;
    private final AuditSink auditSink;
    private final ObjectProvider<AesGcmCipher> cipherProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public MfaService(UserMapper userMapper, AccountMapper accountMapper,
                      MfaChallengeMapper challengeMapper, MfaRecoveryCodeMapper recoveryCodeMapper,
                      LoginSessionMapper loginSessionMapper, RefreshTokenMapper refreshTokenMapper,
                      RevocationMapper revocationMapper, PermissionQueryMapper permissionQueryMapper,
                      PlatformAccessService platformAccessService, JwtTokenService jwtTokenService,
                      JwtKeyProvider keyProvider, TotpService totpService, AuthProperties properties,
                      AuditSink auditSink, ObjectProvider<AesGcmCipher> cipherProvider) {
        this.userMapper = userMapper;
        this.accountMapper = accountMapper;
        this.challengeMapper = challengeMapper;
        this.recoveryCodeMapper = recoveryCodeMapper;
        this.loginSessionMapper = loginSessionMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.revocationMapper = revocationMapper;
        this.permissionQueryMapper = permissionQueryMapper;
        this.platformAccessService = platformAccessService;
        this.jwtTokenService = jwtTokenService;
        this.keyProvider = keyProvider;
        this.totpService = totpService;
        this.properties = properties;
        this.auditSink = auditSink;
        this.cipherProvider = cipherProvider;
    }

    /** 登录口令校验通过后，若已绑定 MFA 则创建二步挑战。 */
    @Transactional(noRollbackFor = BizException.class)
    public MfaChallenge createLoginChallenge(TenantEntity tenant, UserEntity user, AccountEntity account,
                                             String clientType, String deviceId) {
        Instant now = Instant.now();
        if (account.getMfaLockedUntil() != null && account.getMfaLockedUntil().isAfter(now)) {
            audit(tenant.getId(), user.getId(), clientType, "MFA_LOCKED", "MEDIUM", "LOCKED", null);
            throw new BizException(AuthErrorCode.MFA_LOCKED);
        }
        if (account.getMfaSecretEnc() == null || account.getMfaSecretEnc().isBlank()) {
            return createEnrollmentChallenge(tenant, user, clientType, deviceId);
        }
        String challengeId = UUID.randomUUID().toString().replace("-", "");
        MfaChallengeEntity challenge = new MfaChallengeEntity();
        challenge.setId(IdWorker.getId());
        challenge.setTenantId(tenant.getId());
        challenge.setUserId(user.getId());
        challenge.setChallengeId(challengeId);
        challenge.setClientType(clientType);
        challenge.setDeviceId(deviceId);
        challenge.setExpiresAt(now.plus(properties.getMfa().getChallengeTtl()));
        challenge.setFailCount(0);
        challenge.setCreatedAt(now);
        challengeMapper.insert(challenge);

        JwtTokenService.IssuedToken token = jwtTokenService.mfaToken(tenant, user, clientType,
                challengeId, deviceId, JwtTokenService.USE_MFA_CHALLENGE,
                properties.getMfa().getChallengeTtl(), now);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("challenge_id", challengeId);
        detail.put("client_type", clientType);
        audit(tenant.getId(), user.getId(), clientType, "MFA_CHALLENGE_ISSUED", "MEDIUM", "TOTP", detail);
        return new MfaChallenge(token.token(), properties.getMfa().getChallengeTtl().toSeconds(), false);
    }

    /** 命中强制范围但尚未绑定：签发只允许绑定/确认的短期令牌。 */
    @Transactional(noRollbackFor = BizException.class)
    public MfaChallenge createEnrollmentChallenge(TenantEntity tenant, UserEntity user, String clientType,
                                                  String deviceId) {
        Instant now = Instant.now();
        JwtTokenService.IssuedToken token = jwtTokenService.mfaToken(tenant, user, clientType,
                null, deviceId, JwtTokenService.USE_MFA_ENROLL,
                properties.getMfa().getEnrollTokenTtl(), now);
        audit(tenant.getId(), user.getId(), clientType, "MFA_ENROLLMENT_REQUIRED", "MEDIUM", "NOT_BOUND", null);
        return new MfaChallenge(token.token(), properties.getMfa().getEnrollTokenTtl().toSeconds(), true);
    }

    /**
     * 强制范围判定：平台运维始终强制（enforced=true 时）；租户管理员/全员/高风险按生效时间 lazy 判定。
     */
    @Transactional(readOnly = true)
    public boolean requiresEnrollment(UserEntity user) {
        AuthProperties.Mfa mfa = properties.getMfa();
        if (!mfa.isEnforced() || user.getMfaEnabled() != null && user.getMfaEnabled() == 1) {
            return false;
        }
        if (platformAccessService.isActiveOperator(user.getId())) {
            return true;
        }
        Instant now = Instant.now();
        if (reached(mfa.getAllUsersEnforceFrom(), now)) {
            return true;
        }
        if (reached(mfa.getTenantAdminEnforceFrom(), now)
                && permissionQueryMapper.findRoleCodes(user.getId()).contains("TENANT_ADMIN")) {
            return true;
        }
        if (reached(mfa.getHighRiskEnforceFrom(), now)) {
            List<String> prefixes = mfa.getHighRiskPermissionPrefixes();
            if (prefixes != null && permissionQueryMapper.findPermissionCodes(user.getId()).stream()
                    .anyMatch(code -> prefixes.stream().anyMatch(code::startsWith))) {
                return true;
            }
        }
        return false;
    }

    /** 个人安全设置：查询当前账号 MFA 状态与剩余恢复码数量。 */
    @Transactional(readOnly = true)
    public MfaStatus status(String rawToken) {
        Principal principal = resolvePrincipal(rawToken, false, false);
        UserEntity user = requireActiveUser(principal);
        AccountEntity account = requireAccount(principal);
        Long remaining = recoveryCodeMapper.selectCount(Wrappers.<MfaRecoveryCodeEntity>lambdaQuery()
                .eq(MfaRecoveryCodeEntity::getTenantId, principal.tenantId())
                .eq(MfaRecoveryCodeEntity::getUserId, principal.userId())
                .eq(MfaRecoveryCodeEntity::getDeleted, 0)
                .isNull(MfaRecoveryCodeEntity::getUsedAt));
        return new MfaStatus(user.getMfaEnabled() != null && user.getMfaEnabled() == 1,
                remaining == null ? 0 : remaining, account.getMfaConfirmedAt());
    }

    /** 绑定第一步：生成 TOTP 密钥并加密落库，返回一次性的 otpauth URI。 */
    @Transactional(noRollbackFor = BizException.class)
    public Enrollment startEnrollment(String rawToken) {
        Principal principal = resolvePrincipal(rawToken, true, true);
        UserEntity user = requireActiveUser(principal);
        AccountEntity account = requireAccount(principal);
        if (user.getMfaEnabled() != null && user.getMfaEnabled() == 1) {
            throw new BizException(CommonErrorCode.CONFLICT, "MFA 已启用，请先关闭后再重新绑定");
        }
        String secret = totpService.generateSecret();
        String encrypted = cipher().encrypt(secret, principal.tenantId() + MFA_SECRET_AAD_SUFFIX);
        if (accountMapper.startMfaEnrollment(principal.tenantId(), principal.userId(), encrypted) == 0) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "账号不存在");
        }
        recoveryCodeMapper.softDeleteByUser(principal.tenantId(), principal.userId());
        audit(principal.tenantId(), principal.userId(), principal.clientType(),
                "MFA_ENROLL_STARTED", "MEDIUM", "TOTP", null);
        String issuer = properties.getIssuer();
        return new Enrollment(secret, totpService.otpauthUri(issuer, user.getUsername(), secret),
                issuer, user.getUsername());
    }

    /** 绑定第二步：校验 6 位码，启用 MFA 并返回 10 个一次性恢复码。 */
    @Transactional(noRollbackFor = BizException.class)
    public List<String> confirmEnrollment(String rawToken, String code) {
        Principal principal = resolvePrincipal(rawToken, true, true);
        UserEntity user = requireActiveUser(principal);
        AccountEntity account = requireAccount(principal);
        if (account.getMfaSecretEnc() == null || account.getMfaSecretEnc().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "请先调用绑定接口生成密钥");
        }
        String secret = cipher().decrypt(account.getMfaSecretEnc(), principal.tenantId() + MFA_SECRET_AAD_SUFFIX);
        TotpService.VerifyResult result = totpService.verify(secret, code,
                properties.getMfa().getStepWindow(), null, Instant.now().getEpochSecond());
        if (!result.valid()) {
            recordFailure(principal.tenantId(), principal.userId(), principal.clientType(), account, null);
        }
        userMapper.setMfaEnabled(principal.tenantId(), principal.userId(), 1);
        accountMapper.confirmMfa(principal.tenantId(), principal.userId(), result.step());
        recoveryCodeMapper.softDeleteByUser(principal.tenantId(), principal.userId());
        List<String> codes = generateRecoveryCodes(principal.tenantId(), principal.userId());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("method", METHOD_TOTP);
        detail.put("recovery_code_count", codes.size());
        auditStrict(principal.tenantId(), principal.userId(), principal.clientType(),
                "MFA_ENABLED", "HIGH", "TOTP", detail);
        return codes;
    }

    /**
     * 登录二步验证：校验挑战与 TOTP/恢复码，返回用于签发令牌的身份信息。
     * 失败计数必须落库（BizException 不回滚）；HIGH 审计失败通过 rollback-only 强制回滚。
     */
    @Transactional(noRollbackFor = BizException.class)
    public ChallengeVerified verifyLoginChallenge(String mfaToken, String code, String method) {
        JWTClaimsSet claims = keyProvider.verify(mfaToken, JwtTokenService.USE_MFA_CHALLENGE);
        long tenantId = longClaim(claims, "tenant_id");
        long userId = subject(claims);
        String clientType = stringClaim(claims, "client_type");
        String challengeId = stringClaim(claims, "challenge_id");
        String deviceId = stringClaim(claims, "device_id");
        TenantContext.set(tenantId, userId, clientType, null, false);

        MfaChallengeEntity challenge = challengeMapper.selectOne(Wrappers.<MfaChallengeEntity>lambdaQuery()
                .eq(MfaChallengeEntity::getTenantId, tenantId)
                .eq(MfaChallengeEntity::getChallengeId, challengeId));
        Instant now = Instant.now();
        if (challenge == null || challenge.getConsumedAt() != null) {
            throw new BizException(AuthErrorCode.MFA_REQUIRED, "MFA 挑战已失效，请重新登录");
        }
        if (challenge.getExpiresAt() == null || challenge.getExpiresAt().isBefore(now)) {
            throw new BizException(AuthErrorCode.MFA_REQUIRED, "MFA 挑战已过期，请重新登录");
        }
        if (challenge.getFailCount() != null && challenge.getFailCount() >= properties.getMfa().getMaxFailCount()) {
            throw new BizException(AuthErrorCode.MFA_LOCKED);
        }
        AccountEntity account = requireAccount(new Principal(tenantId, userId, clientType, null, null));
        if (account.getMfaLockedUntil() != null && account.getMfaLockedUntil().isAfter(now)) {
            throw new BizException(AuthErrorCode.MFA_LOCKED);
        }

        boolean recovery = isRecoveryCode(method, code);
        boolean verified;
        long lastStep = 0;
        if (recovery) {
            verified = consumeRecoveryCode(tenantId, userId, code);
        } else {
            String secret = decryptSecret(tenantId, account);
            TotpService.VerifyResult result = totpService.verify(secret, code,
                    properties.getMfa().getStepWindow(), account.getMfaLastStep(), now.getEpochSecond());
            verified = result.valid();
            lastStep = result.step();
        }
        if (!verified) {
            recordFailure(tenantId, userId, clientType, account, challengeId);
        }
        if (challengeMapper.consume(tenantId, challengeId) == 0) {
            throw new BizException(AuthErrorCode.MFA_REQUIRED, "MFA 挑战已被使用，请重新登录");
        }
        if (recovery) {
            accountMapper.recordMfaFailure(tenantId, userId, 0, null);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("method", METHOD_RECOVERY);
            detail.put("remaining_recovery_codes", remainingRecoveryCodes(tenantId, userId));
            auditStrict(tenantId, userId, clientType, "MFA_RECOVERY_USED", "HIGH", "RECOVERY_CODE", detail);
            return new ChallengeVerified(tenantId, userId, clientType, deviceId,
                    List.of("pwd", "recovery"), true);
        }
        accountMapper.markMfaSuccess(tenantId, userId, lastStep);
        audit(tenantId, userId, clientType, "MFA_VERIFIED", "MEDIUM", METHOD_TOTP, null);
        return new ChallengeVerified(tenantId, userId, clientType, deviceId,
                List.of("pwd", "totp"), false);
    }

    /** 关闭 MFA：必须用当前 TOTP/恢复码验证；关闭后递增令牌版本并吊销全部会话。 */
    @Transactional(noRollbackFor = BizException.class)
    public void disable(String rawToken, String code, String method) {
        Principal principal = resolvePrincipal(rawToken, false, false);
        UserEntity user = requireActiveUser(principal);
        if (user.getMfaEnabled() == null || user.getMfaEnabled() != 1) {
            throw new BizException(AuthErrorCode.MFA_NOT_ENABLED);
        }
        AccountEntity account = requireAccount(principal);
        verifyOwnedCode(principal, account, code, method);

        userMapper.setMfaEnabled(principal.tenantId(), principal.userId(), 0);
        accountMapper.clearMfa(principal.tenantId(), principal.userId());
        recoveryCodeMapper.softDeleteByUser(principal.tenantId(), principal.userId());
        userMapper.incrementTokenVersion(principal.tenantId(), principal.userId());
        loginSessionMapper.closeAllByUser(principal.tenantId(), principal.userId(), SESSION_KICKED);
        refreshTokenMapper.revokeAllByUser(principal.tenantId(), principal.userId());
        auditStrict(principal.tenantId(), principal.userId(), principal.clientType(),
                "MFA_DISABLED", "HIGH", "SELF_SERVICE", null);
    }

    /** 重新生成恢复码：需要当前 MFA 验证，旧批次全部作废。 */
    @Transactional(noRollbackFor = BizException.class)
    public List<String> regenerateRecoveryCodes(String rawToken, String code, String method) {
        Principal principal = resolvePrincipal(rawToken, false, false);
        UserEntity user = requireActiveUser(principal);
        if (user.getMfaEnabled() == null || user.getMfaEnabled() != 1) {
            throw new BizException(AuthErrorCode.MFA_NOT_ENABLED);
        }
        AccountEntity account = requireAccount(principal);
        verifyOwnedCode(principal, account, code, method);

        recoveryCodeMapper.softDeleteByUser(principal.tenantId(), principal.userId());
        List<String> codes = generateRecoveryCodes(principal.tenantId(), principal.userId());
        accountMapper.markRecoveryRegenerated(principal.tenantId(), principal.userId());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("recovery_code_count", codes.size());
        auditStrict(principal.tenantId(), principal.userId(), principal.clientType(),
                "MFA_RECOVERY_REGENERATED", "HIGH", "SELF_SERVICE", detail);
        return codes;
    }

    /** 管理员重置普通用户 MFA：清除密钥/恢复码、递增令牌版本并吊销全部会话。 */
    @Transactional(noRollbackFor = BizException.class)
    public boolean adminReset(long tenantId, long userId, long operatorId) {
        TenantContext.set(tenantId, userId, "SYSTEM", null, false);
        UserEntity user = userMapper.selectById(userId);
        if (user == null || !STATUS_ACTIVE.equals(user.getStatus())) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "用户不存在或不可用");
        }
        AccountEntity account = accountMapper.selectOne(Wrappers.<AccountEntity>lambdaQuery()
                .eq(AccountEntity::getTenantId, tenantId)
                .eq(AccountEntity::getUserId, userId)
                .eq(AccountEntity::getDeleted, 0));
        if (account == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "账号不存在");
        }
        boolean wasEnabled = user.getMfaEnabled() != null && user.getMfaEnabled() == 1
                || account.getMfaSecretEnc() != null;
        if (!wasEnabled) {
            return false;
        }
        userMapper.setMfaEnabled(tenantId, userId, 0);
        accountMapper.clearMfa(tenantId, userId);
        recoveryCodeMapper.softDeleteByUser(tenantId, userId);
        userMapper.incrementTokenVersion(tenantId, userId);
        loginSessionMapper.closeAllByUser(tenantId, userId, SESSION_KICKED);
        refreshTokenMapper.revokeAllByUser(tenantId, userId);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("operator_id", operatorId);
        detail.put("was_enabled", wasEnabled);
        auditStrict(tenantId, userId, "SYSTEM", "MFA_ADMIN_RESET", "HIGH", "ADMIN_RESET", detail);
        return wasEnabled;
    }

    private void verifyOwnedCode(Principal principal, AccountEntity account, String code, String method) {
        Instant now = Instant.now();
        if (account.getMfaLockedUntil() != null && account.getMfaLockedUntil().isAfter(now)) {
            throw new BizException(AuthErrorCode.MFA_LOCKED);
        }
        if (isRecoveryCode(method, code)) {
            if (!consumeRecoveryCode(principal.tenantId(), principal.userId(), code)) {
                recordFailure(principal.tenantId(), principal.userId(), principal.clientType(), account, null);
            }
            accountMapper.recordMfaFailure(principal.tenantId(), principal.userId(), 0, null);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("method", METHOD_RECOVERY);
            detail.put("remaining_recovery_codes", remainingRecoveryCodes(principal.tenantId(), principal.userId()));
            auditStrict(principal.tenantId(), principal.userId(), principal.clientType(),
                    "MFA_RECOVERY_USED", "HIGH", METHOD_RECOVERY, detail);
            return;
        }
        String secret = decryptSecret(principal.tenantId(), account);
        TotpService.VerifyResult result = totpService.verify(secret, code,
                properties.getMfa().getStepWindow(), account.getMfaLastStep(), now.getEpochSecond());
        if (!result.valid()) {
            recordFailure(principal.tenantId(), principal.userId(), principal.clientType(), account, null);
        }
        accountMapper.markMfaSuccess(principal.tenantId(), principal.userId(), result.step());
        audit(principal.tenantId(), principal.userId(), principal.clientType(),
                "MFA_VERIFIED", "MEDIUM", METHOD_TOTP, null);
    }

    private void recordFailure(long tenantId, long userId, String clientType, AccountEntity account,
                               String challengeId) {
        if (challengeId != null) {
            challengeMapper.incrementFailCount(tenantId, challengeId);
        }
        int failCount = (account.getMfaFailCount() == null ? 0 : account.getMfaFailCount()) + 1;
        boolean locked = failCount >= properties.getMfa().getMaxFailCount();
        Instant lockedUntil = locked ? Instant.now().plus(properties.getMfa().getLockDuration()) : null;
        accountMapper.recordMfaFailure(tenantId, userId, failCount, lockedUntil);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("fail_count", failCount);
        audit(tenantId, userId, clientType, "MFA_FAILED", "MEDIUM", "BAD_CODE", detail);
        if (locked) {
            audit(tenantId, userId, clientType, "MFA_LOCKED", "MEDIUM", "MAX_FAILURES", detail);
            throw new BizException(AuthErrorCode.MFA_LOCKED);
        }
        throw new BizException(AuthErrorCode.MFA_CODE_INVALID);
    }

    private boolean consumeRecoveryCode(long tenantId, long userId, String code) {
        String normalized = normalizeRecoveryCode(code);
        if (normalized == null) {
            return false;
        }
        return recoveryCodeMapper.markUsed(tenantId, userId, recoveryHash(tenantId, userId, normalized)) == 1;
    }

    private List<String> generateRecoveryCodes(long tenantId, long userId) {
        UUID batchId = UUID.randomUUID();
        List<String> plain = new ArrayList<>();
        int count = Math.max(properties.getMfa().getRecoveryCodeCount(), 1);
        for (int i = 0; i < count; i++) {
            String code = randomRecoveryCode();
            plain.add(code);
            MfaRecoveryCodeEntity entity = new MfaRecoveryCodeEntity();
            entity.setId(IdWorker.getId());
            entity.setTenantId(tenantId);
            entity.setUserId(userId);
            entity.setBatchId(batchId.toString());
            entity.setCodeHash(recoveryHash(tenantId, userId, normalizeRecoveryCode(code)));
            entity.setCreatedAt(Instant.now());
            entity.setDeleted(0);
            entity.setVersion(0);
            recoveryCodeMapper.insert(entity);
        }
        return plain;
    }

    private String randomRecoveryCode() {
        StringBuilder out = new StringBuilder(9);
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                out.append('-');
            }
            out.append(RECOVERY_ALPHABET.charAt(secureRandom.nextInt(RECOVERY_ALPHABET.length())));
        }
        return out.toString();
    }

    private String normalizeRecoveryCode(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        if (normalized.length() != 8) {
            return null;
        }
        for (char c : normalized.toCharArray()) {
            if (RECOVERY_ALPHABET.indexOf(c) < 0) {
                return null;
            }
        }
        return normalized;
    }

    private String recoveryHash(long tenantId, long userId, String normalizedCode) {
        String pepper = properties.getMfa().getRecoveryPepper();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((tenantId + ":" + userId + ":" + normalizedCode)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("恢复码哈希失败", e);
        }
    }

    private int remainingRecoveryCodes(long tenantId, long userId) {
        Long count = recoveryCodeMapper.selectCount(Wrappers.<MfaRecoveryCodeEntity>lambdaQuery()
                .eq(MfaRecoveryCodeEntity::getTenantId, tenantId)
                .eq(MfaRecoveryCodeEntity::getUserId, userId)
                .isNull(MfaRecoveryCodeEntity::getUsedAt)
                .eq(MfaRecoveryCodeEntity::getDeleted, 0));
        return count == null ? 0 : count.intValue();
    }

    private boolean isRecoveryCode(String method, String code) {
        if (METHOD_RECOVERY.equalsIgnoreCase(method)) {
            return true;
        }
        if (METHOD_TOTP.equalsIgnoreCase(method)) {
            return false;
        }
        String compact = code == null ? "" : code.replaceAll("[^A-Za-z0-9]", "");
        return compact.length() > 6 || compact.chars().anyMatch(Character::isLetter);
    }

    private String decryptSecret(long tenantId, AccountEntity account) {
        if (account.getMfaSecretEnc() == null || account.getMfaSecretEnc().isBlank()) {
            throw new BizException(AuthErrorCode.MFA_ENROLLMENT_REQUIRED);
        }
        return cipher().decrypt(account.getMfaSecretEnc(), tenantId + MFA_SECRET_AAD_SUFFIX);
    }

    private AesGcmCipher cipher() {
        AesGcmCipher cipher = cipherProvider.getIfAvailable();
        if (cipher == null) {
            throw new BizException(AuthErrorCode.MFA_UNAVAILABLE);
        }
        return cipher;
    }

    private Principal resolvePrincipal(String rawToken, boolean allowEnrollToken, boolean requireRecent) {
        JWTClaimsSet claims = keyProvider.verifySignature(rawToken);
        String use = (String) claims.getClaim("token_use");
        boolean access = JwtTokenService.USE_ACCESS.equals(use);
        if (!access && !(allowEnrollToken && JwtTokenService.USE_MFA_ENROLL.equals(use))) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌类型不支持 MFA 操作");
        }
        if (claims.getExpirationTime() == null || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌已过期");
        }
        if (Boolean.TRUE.equals(claims.getClaim("platform_ops"))) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "跨租户令牌不允许操作 MFA");
        }
        long tenantId = longClaim(claims, "tenant_id");
        long userId = subject(claims);
        String clientType = stringClaim(claims, "client_type");
        // 先落租户上下文，后续吊销表/账号表查询才能在 RLS 下命中本租户数据
        TenantContext.set(tenantId, userId, clientType, null, false);
        if (access && claims.getJWTID() != null) {
            Long revoked = revocationMapper.selectCount(Wrappers.<com.fenglin.auth.entity.RevocationEntity>lambdaQuery()
                    .eq(com.fenglin.auth.entity.RevocationEntity::getTenantId, tenantId)
                    .eq(com.fenglin.auth.entity.RevocationEntity::getJti, claims.getJWTID())
                    .eq(com.fenglin.auth.entity.RevocationEntity::getDeleted, 0));
            if (revoked != null && revoked > 0) {
                throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌已撤销");
            }
        }
        Instant issuedAt = claims.getIssueTime() == null ? null : claims.getIssueTime().toInstant();
        if (requireRecent && (issuedAt == null
                || issuedAt.isBefore(Instant.now().minus(properties.getMfa().getEnrollAuthWindow())))) {
            throw new BizException(AuthErrorCode.MFA_REQUIRED, "登录时间过久，请重新登录后再绑定 MFA");
        }
        return new Principal(tenantId, userId, clientType, issuedAt, claims.getJWTID());
    }

    private UserEntity requireActiveUser(Principal principal) {
        UserEntity user = userMapper.selectById(principal.userId());
        if (user == null || (user.getDeleted() != null && user.getDeleted() == 1)
                || !STATUS_ACTIVE.equals(user.getStatus())) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "用户不可用");
        }
        return user;
    }

    private AccountEntity requireAccount(Principal principal) {
        AccountEntity account = accountMapper.selectOne(Wrappers.<AccountEntity>lambdaQuery()
                .eq(AccountEntity::getTenantId, principal.tenantId())
                .eq(AccountEntity::getUserId, principal.userId())
                .eq(AccountEntity::getDeleted, 0));
        if (account == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "账号不可用");
        }
        return account;
    }

    private boolean reached(Instant from, Instant now) {
        return from != null && !now.isBefore(from);
    }

    private long subject(JWTClaimsSet claims) {
        try {
            return Long.parseLong(claims.getSubject());
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌缺少用户身份");
        }
    }

    private String stringClaim(JWTClaimsSet claims, String name) {
        try {
            return claims.getStringClaim(name);
        } catch (ParseException e) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌声明不合法: " + name);
        }
    }

    private long longClaim(JWTClaimsSet claims, String name) {
        try {
            Long value = claims.getLongClaim(name);
            if (value == null) {
                throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌缺少租户信息");
            }
            return value;
        } catch (ParseException e) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "令牌声明不合法: " + name);
        }
    }

    /**
     * HIGH 审计 fail-closed：发布失败时标记当前事务 rollback-only 再抛出。
     * 因为 MFA 写方法使用 noRollbackFor=BizException（失败计数需要落库），
     * 必须显式标记回滚，确保绑定/关闭/重置/恢复码消费不会在审计失败时生效。
     */
    private void auditStrict(long tenantId, long userId, String clientType, String action, String risk,
                             String reason, Map<String, Object> detail) {
        try {
            audit(tenantId, userId, clientType, action, risk, reason, detail);
        } catch (RuntimeException e) {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            }
            throw e;
        }
    }

    private void audit(long tenantId, long userId, String clientType, String action, String risk,
                       String reason, Map<String, Object> detail) {
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "AUTH_" + action,
                "auth",
                action,
                risk,
                tenantId,
                userId,
                clientType,
                RequestContext.requestId(),
                "AUTH",
                reason,
                Instant.now(),
                detail));
    }

    public record MfaChallenge(String mfaToken, long expiresIn, boolean enrollmentRequired) {
    }

    public record Enrollment(String secret, String otpauthUri, String issuer, String account) {
    }

    public record MfaStatus(boolean enabled, long recoveryCodesRemaining, Instant confirmedAt) {
    }

    public record ChallengeVerified(long tenantId, long userId, String clientType, String deviceId,
                                    List<String> amr, boolean recoveryUsed) {
    }

    private record Principal(long tenantId, long userId, String clientType, Instant issuedAt, String jti) {
    }
}
