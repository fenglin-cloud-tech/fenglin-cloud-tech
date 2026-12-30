package com.fenglin.cloud.audit.service;

/**
 * 审计锚定签名器：默认 HMAC-SHA256（密钥由 KMS 托管），
 * 可按国密要求切换为 SM2-SM3（非对称签名，验签只需公钥）。
 */
public interface AuditSigner {

    String algorithm();

    String keyId();

    String sign(byte[] data);

    boolean verify(byte[] data, String signature);
}
