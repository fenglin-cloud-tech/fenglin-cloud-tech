package com.fenglin.cloud.audit.service.impl;

import com.fenglin.cloud.audit.service.AuditSigner;
import com.fenglin.cloud.common.crypto.SmCrypto;

/**
 * SM2-SM3 签名器（国密）：私钥用于签名，公钥用于验签，均可从 KMS/密码机导入。
 *
 * <p>用于等保"密码技术应用"与密评场景；密钥对由 SM2 密码机或
 * {@code SmCrypto.generateKeyPair()} 生成，私钥仅注入审计服务。</p>
 */
public class Sm2AuditSigner implements AuditSigner {

    private final String privateKeyBase64;
    private final String publicKeyBase64;
    private final String keyId;

    public Sm2AuditSigner(String privateKeyBase64, String publicKeyBase64, String keyId) {
        if (privateKeyBase64 == null || privateKeyBase64.isBlank()
                || publicKeyBase64 == null || publicKeyBase64.isBlank()) {
            throw new IllegalArgumentException("SM2 签名已启用，但 FL_AUDIT_SM2_PRIVATE_KEY / "
                    + "FL_AUDIT_SM2_PUBLIC_KEY 未配置");
        }
        this.privateKeyBase64 = privateKeyBase64.trim();
        this.publicKeyBase64 = publicKeyBase64.trim();
        this.keyId = keyId == null || keyId.isBlank() ? "sm2" : keyId.trim();
    }

    @Override
    public String algorithm() {
        return SmCrypto.ALGORITHM_SM2;
    }

    @Override
    public String keyId() {
        return keyId;
    }

    @Override
    public String sign(byte[] data) {
        return SmCrypto.sm2Sign(data, privateKeyBase64);
    }

    @Override
    public boolean verify(byte[] data, String signature) {
        return signature != null && SmCrypto.sm2Verify(data, signature, publicKeyBase64);
    }
}
