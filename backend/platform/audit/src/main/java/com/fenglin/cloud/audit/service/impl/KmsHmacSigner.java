package com.fenglin.cloud.audit.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import com.fenglin.cloud.audit.service.AuditSigner;
import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.crypto.SmCrypto;

/**
 * HMAC 签名器：密钥来自 KMS（本地文件/环境变量/云 KMS），支持 HMAC-SHA256 与 HMAC-SM3。
 */
public class KmsHmacSigner implements AuditSigner {

    private final KmsProvider kmsProvider;
    private final String algorithm;

    public KmsHmacSigner(KmsProvider kmsProvider, String algorithm) {
        this.kmsProvider = kmsProvider;
        this.algorithm = SmCrypto.ALGORITHM_HMAC_SM3.equalsIgnoreCase(algorithm)
                ? SmCrypto.ALGORITHM_HMAC_SM3 : "HMAC-SHA256";
    }

    @Override
    public String algorithm() {
        return algorithm;
    }

    @Override
    public String keyId() {
        return kmsProvider.activeKey().keyId();
    }

    @Override
    public String sign(byte[] data) {
        return kmsProvider.hmacHex(data, algorithm);
    }

    @Override
    public boolean verify(byte[] data, String signature) {
        if (signature == null) {
            return false;
        }
        return MessageDigest.isEqual(sign(data).getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
