package com.fenglin.cloud.iam.mfa;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;

/**
 * TOTP 绑定、激活、校验与恢复码管理。恢复码以 BCrypt 摘要存储，一次性使用。
 */
@Service
public class MfaService {

    private static final int RECOVERY_CODE_COUNT = 8;
    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    private final MfaCredentialRepository repository;
    private final TotpService totpService;
    private final PasswordEncoder passwordEncoder;
    private final MfaProperties properties;
    private final TotpSecretCipher secretCipher;
    private final SecureRandom random = new SecureRandom();

    public MfaService(MfaCredentialRepository repository, TotpService totpService,
                      PasswordEncoder passwordEncoder, MfaProperties properties,
                      TotpSecretCipher secretCipher) {
        this.repository = repository;
        this.totpService = totpService;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.secretCipher = secretCipher;
    }

    /**
     * 处理相关数据，入参依次为用户标识、username 入参。
     *
     * @param userId 用户标识
     *
     * @param username username 入参
     *
     * @return 相关数据
     */
    public EnrollResult enroll(String userId, String username) {
        repository.find(userId).filter(c -> "ACTIVE".equals(c.status())).ifPresent(c -> {
            throw ApiException.badRequest("该账号已绑定动态口令，如需重置请先解绑");
        });
        String secret = totpService.generateSecret();
        List<String> recoveryCodes = generateRecoveryCodes();
        String hashed = recoveryCodes.stream()
                .map(code -> passwordEncoder.encode(normalize(code)))
                .reduce((a, b) -> a + "," + b)
                .orElse("");
        repository.savePending(userId, secretCipher.encrypt(secret), hashed);
        return new EnrollResult(secret,
                totpService.otpauthUri(properties.getIssuer(), username, secret), recoveryCodes);
    }

    /**
     * 处理相关数据，入参依次为用户标识、编码。
     *
     * @param userId 用户标识
     *
     * @param code 编码
     */
    public void activate(String userId, String code) {
        MfaCredentialRepository.Credential credential = repository.find(userId)
                .orElseThrow(() -> ApiException.badRequest("尚未开始绑定动态口令"));
        if ("ACTIVE".equals(credential.status())) {
            throw ApiException.badRequest("该账号已绑定动态口令");
        }
        if (!totpService.verify(secretCipher.decrypt(credential.secret()), code,
                Instant.now().getEpochSecond())) {
            throw ApiException.unauthorized("动态验证码无效");
        }
        repository.activate(userId);
    }

    /**
     * 核验相关数据，入参依次为用户标识、编码。
     *
     * @param userId 用户标识
     *
     * @param code 编码
     *
     * @return 相关数据
     */
    public Verification verify(String userId, String code) {
        MfaCredentialRepository.Credential credential = repository.find(userId).orElse(null);
        if (credential == null || !"ACTIVE".equals(credential.status())) {
            return Verification.NOT_ENROLLED;
        }
        if (totpService.verify(secretCipher.decrypt(credential.secret()), code,
                Instant.now().getEpochSecond())) {
            repository.touch(userId);
            return Verification.TOTP;
        }
        if (consumeRecoveryCode(userId, credential.recoveryCodes(), code)) {
            return Verification.RECOVERY;
        }
        return Verification.FAILED;
    }

    /**
     * 停用相关数据，入参依次为用户标识、编码。
     *
     * @param userId 用户标识
     *
     * @param code 编码
     */
    public void disable(String userId, String code) {
        Verification verification = verify(userId, code);
        if (!verification.success()) {
            throw ApiException.unauthorized("动态验证码无效，无法解绑");
        }
        repository.delete(userId);
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Status status(String userId) {
        return repository.find(userId)
                .map(c -> new Status(true, "ACTIVE".equals(c.status()), remainingRecoveryCodes(c)))
                .orElse(new Status(false, false, 0));
    }

    public boolean enabled() {
        return properties.isEnabled();
    }

    private boolean consumeRecoveryCode(String userId, String stored, String input) {
        if (stored == null || stored.isBlank() || input == null || input.isBlank()) {
            return false;
        }
        String normalized = normalize(input);
        List<String> hashes = new ArrayList<>(Arrays.asList(stored.split(",")));
        for (int i = 0; i < hashes.size(); i++) {
            if (passwordEncoder.matches(normalized, hashes.get(i))) {
                hashes.remove(i);
                repository.updateRecoveryCodes(userId, String.join(",", hashes));
                return true;
            }
        }
        return false;
    }

    private int remainingRecoveryCodes(MfaCredentialRepository.Credential credential) {
        if (credential.recoveryCodes() == null || credential.recoveryCodes().isBlank()) {
            return 0;
        }
        return (int) Arrays.stream(credential.recoveryCodes().split(","))
                .filter(code -> code != null && !code.isBlank()).count();
    }

    private List<String> generateRecoveryCodes() {
        List<String> codes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            StringBuilder builder = new StringBuilder(10);
            for (int j = 0; j < 10; j++) {
                if (j == 5) {
                    builder.append('-');
                }
                builder.append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]);
            }
            codes.add(builder.toString());
        }
        return codes;
    }

    private static String normalize(String code) {
        return code.replace("-", "").replace(" ", "").toUpperCase();
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record EnrollResult(String secret, String otpauthUri, List<String> recoveryCodes) {
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record Status(boolean enrolled, boolean active, int recoveryCodesLeft) {
    }

    /**
     * 身份与权限枚举，限定字段取值集合。
     */
    public enum Verification {
        TOTP(true, false), RECOVERY(true, true), FAILED(false, false), NOT_ENROLLED(false, false);

        private final boolean success;
        private final boolean recovery;

        Verification(boolean success, boolean recovery) {
            this.success = success;
            this.recovery = recovery;
        }

        public boolean success() {
            return success;
        }

        public boolean recovery() {
            return recovery;
        }
    }
}
