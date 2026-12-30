package com.fenglin.cloud.audit.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fenglin.cloud.audit.service.AuditSigner;
import com.fenglin.cloud.audit.service.impl.KmsHmacSigner;
import com.fenglin.cloud.audit.service.impl.Sm2AuditSigner;
import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.crypto.KmsProviderFactory;

/**
 * 审计密码能力装配：哈希算法、锚定签名器与 KMS。
 *
 * <p>配置项：</p>
 * <ul>
 *   <li>{@code fl.audit.hash-algorithm=SHA-256|SM3}：新审计记录的链摘要算法（历史记录按自身算法校验）</li>
 *   <li>{@code fl.audit.signature.algorithm=HMAC-SHA256|HMAC-SM3|SM2-SM3}：日终锚定签名算法</li>
 *   <li>{@code FL_KMS_KEY_FILE} / {@code FL_KMS_KEY}：本地 KMS 密钥来源</li>
 *   <li>{@code FL_AUDIT_SM2_PRIVATE_KEY} / {@code FL_AUDIT_SM2_PUBLIC_KEY}：SM2 密钥对（Base64）</li>
 * </ul>
 */
@Configuration
public class AuditCryptoConfig {

    @Bean
    public KmsProvider kmsProvider(@Value("${fl.kms.provider:local}") String provider,
                                   @Value("${fl.kms.key-file:}") String keyFile,
                                   @Value("${fl.kms.key:}") String inlineKey,
                                   @Value("${fl.security.crypto-salt:}") String cryptoSalt) {
        return KmsProviderFactory.create(provider, keyFile, inlineKey, cryptoSalt);
    }

    @Bean
    public AuditSigner auditSigner(KmsProvider kmsProvider,
                                   @Value("${fl.audit.signature.algorithm:HMAC-SHA256}")
                                   String algorithm,
                                   @Value("${fl.audit.signature.sm2-private-key:}")
                                   String sm2PrivateKey,
                                   @Value("${fl.audit.signature.sm2-public-key:}")
                                   String sm2PublicKey,
                                   @Value("${fl.audit.signature.sm2-key-id:sm2-audit}")
                                   String sm2KeyId) {
        if (algorithm != null && algorithm.toUpperCase().startsWith("SM2")) {
            return new Sm2AuditSigner(sm2PrivateKey, sm2PublicKey, sm2KeyId);
        }
        return new KmsHmacSigner(kmsProvider, algorithm);
    }
}
