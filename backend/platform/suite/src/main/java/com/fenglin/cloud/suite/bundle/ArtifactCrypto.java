package com.fenglin.cloud.suite.bundle;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.crypto.SmCrypto;

/**
 * 制品签名与验签（设计 01 §3.4）。
 *
 * <p>签名对象为 {@code sha256(JCS(manifest 去掉 signature))} 的十六进制摘要字符串的 UTF-8 字节；
 * 支持国密 SM2-SM3（默认）、Ed25519、RS256。验签前先校验密钥登记与吊销状态。</p>
 */
@Component
public class ArtifactCrypto {

    public static final String DEFAULT_ALGORITHM = "SM2-SM3";
    private static final Set<String> SUPPORTED = Set.of("SM2-SM3", "Ed25519", "RS256");

    private final TrustedKeyRepository trustedKeys;

    public ArtifactCrypto(TrustedKeyRepository trustedKeys) {
        this.trustedKeys = trustedKeys;
    }

    /**
     * 校验 manifest 的自校验和与分离签名。失败统一 FL130102（禁止重试，检查制品来源）。
     */
    public void verify(JsonNode manifest, String detachedSignature) {
        String declared = manifest.path("checksum").path("value").asText(null);
        String actual = Jcs.checksum(manifest);
        if (declared == null || !declared.equals(actual)) {
            throw SuiteFactoryErrors.signatureInvalid(
                    "清单校验和不符：声明=" + declared + "，实际=" + actual);
        }
        JsonNode signature = manifest.path("signature");
        String algorithm = signature.path("algorithm").asText(null);
        String keyId = signature.path("keyId").asText(null);
        String value = signature.path("value").asText(null);
        if (algorithm == null || !SUPPORTED.contains(algorithm)) {
            throw SuiteFactoryErrors.signatureInvalid("签名算法不支持：" + algorithm);
        }
        if (value == null || value.isBlank()) {
            throw SuiteFactoryErrors.signatureInvalid("签名值为空");
        }
        if (detachedSignature != null && !detachedSignature.isBlank()
                && !detachedSignature.equals(value.trim())) {
            throw SuiteFactoryErrors.signatureInvalid("manifest.sig 与清单内签名不一致");
        }
        trustedKeys.verifyUsable(keyId, algorithm);
        String publicKey = trustedKeys.find(keyId)
                .orElseThrow(() -> SuiteFactoryErrors.signatureInvalid("签名密钥未登记：" + keyId))
                .publicKey();
        if (!verifySignature(algorithm, actual, value, publicKey)) {
            throw SuiteFactoryErrors.signatureInvalid(
                    "验签失败：keyId=" + keyId + "，摘要=" + actual);
        }
    }

    /**
     * 处理相关数据，入参依次为digestHex 入参、algorithm 入参、密钥、密钥。
     *
     * @param digestHex digestHex 入参
     *
     * @param algorithm algorithm 入参
     *
     * @param keyId 密钥
     *
     * @param privateKeyBase64 密钥
     *
     * @return 相关数据
     */
    public String sign(String digestHex, String algorithm, String keyId, String privateKeyBase64) {
        if (keyId == null || keyId.isBlank() || privateKeyBase64 == null
                || privateKeyBase64.isBlank()) {
            throw SuiteFactoryErrors.signatureInvalid("导出签名需要配置签名密钥（keyId + 私钥）");
        }
        String normalized = algorithm == null || algorithm.isBlank()
                ? DEFAULT_ALGORITHM : algorithm;
        try {
            byte[] data = digestHex.getBytes(StandardCharsets.UTF_8);
            if ("SM2-SM3".equals(normalized)) {
                return SmCrypto.sm2Sign(data, privateKeyBase64);
            }
            Signature signature = Signature.getInstance(
                    "Ed25519".equals(normalized) ? "Ed25519" : "SHA256withRSA");
            signature.initSign(KeyFactory.getInstance(
                            "Ed25519".equals(normalized) ? "Ed25519" : "RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(
                            Base64.getDecoder().decode(privateKeyBase64))));
            signature.update(data);
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (InvalidKeyException | InvalidKeySpecException | NoSuchAlgorithmException | SignatureException ex) {
            throw SuiteFactoryErrors.signatureInvalid("签名失败：" + ex.getMessage());
        }
    }

    public boolean verifySignature(String algorithm, String digestHex, String signatureBase64,
                                   String publicKeyBase64) {
        try {
            byte[] data = digestHex.getBytes(StandardCharsets.UTF_8);
            if ("SM2-SM3".equals(algorithm)) {
                return SmCrypto.sm2Verify(data, signatureBase64, publicKeyBase64);
            }
            String keyAlgorithm = "Ed25519".equals(algorithm) ? "Ed25519" : "RSA";
            Signature signature = Signature.getInstance(
                    "Ed25519".equals(algorithm) ? "Ed25519" : "SHA256withRSA");
            signature.initVerify(KeyFactory.getInstance(keyAlgorithm)
                    .generatePublic(new X509EncodedKeySpec(
                            Base64.getDecoder().decode(publicKeyBase64))));
            signature.update(data);
            return signature.verify(Base64.getDecoder().decode(signatureBase64));
        } catch (InvalidKeyException | InvalidKeySpecException | NoSuchAlgorithmException | SignatureException ex) {
            return false;
        }
    }

    /**
     * 处理相关数据，入参依次为algorithm 入参。
     *
     * @param algorithm algorithm 入参
     *
     * @return 相关数据
     */
    public static boolean supports(String algorithm) {
        return algorithm != null && SUPPORTED.contains(algorithm);
    }
}
