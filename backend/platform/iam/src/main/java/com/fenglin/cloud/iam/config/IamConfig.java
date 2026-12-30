package com.fenglin.cloud.iam.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.crypto.KeyRotationService;
import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.crypto.KmsProviderFactory;
import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.iam.mfa.MfaProperties;
/**
 * iam 装配配置：注册本模块运行时 Bean 与属性绑定。
 */
import com.fenglin.cloud.iam.mfa.TotpService;

/**
 * 身份与权限装配配置：注册运行时 Bean 并绑定身份配置项。
 */
@Configuration
@EnableConfigurationProperties({MfaProperties.class, IdentityProperties.class})
public class IamConfig {

    /** BCrypt cost 12：等保建议值，种子迁移中的 cost=10 摘要仍可正常校验。 */
    private static final int BCRYPT_COST = 12;

    @Bean
    public JwtService jwtService(@Value("${fl.jwt.secret:}") String secret,
                                 @Value("${fl.jwt.previous-secrets:}") String previousSecrets,
                                 @Value("${fl.jwt.ttl-seconds:1800}") long ttlSeconds) {
        return new JwtService(secret, ttlSeconds, splitSecrets(previousSecrets));
    }

    private static List<String> splitSecrets(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCRYPT_COST);
    }

    /**
     * 处理服务，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 服务
     */
    @Bean
    public TotpService totpService(MfaProperties properties) {
        return new TotpService(properties.getWindow());
    }

    /**
     * KMS：本地文件（FL_KMS_KEY_FILE）优先，其次环境变量（FL_KMS_KEY），
     * 本地开发可回落 FL_CRYPTO_SALT 派生；云 KMS/HSM 通过实现 KmsProvider 接入。
     */
    @Bean
    public KmsProvider kmsProvider(@Value("${fl.kms.provider:local}") String provider,
                                   @Value("${fl.kms.key-file:}") String keyFile,
                                   @Value("${fl.kms.key:}") String inlineKey,
                                   @Value("${fl.security.crypto-salt:}") String cryptoSalt) {
        return KmsProviderFactory.create(provider, keyFile, inlineKey, cryptoSalt);
    }

    @Bean
    public KeyRotationService keyRotationService(KmsProvider kmsProvider,
                                                 AuditClient auditClient) {
        return new KeyRotationService(kmsProvider, auditClient);
    }
}
