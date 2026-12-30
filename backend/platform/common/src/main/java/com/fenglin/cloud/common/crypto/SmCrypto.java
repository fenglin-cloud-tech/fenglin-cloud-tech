package com.fenglin.cloud.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.bouncycastle.crypto.digests.SM3Digest;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/**
 * 国密算法工具（SM3 摘要 / HMAC-SM3 / SM2 签名验签）。
 *
 * <p>依赖 BouncyCastle（{@code org.bouncycastle:bcprov-jdk18on}，MIT 风格许可证，
 * 允许商业闭源分发，需在交付物中保留 LICENSE 与版本清单）。
 * 生产可另行切换为通过国密局认证的密码机/密码卡（JCA Provider 同名算法即可替换）。</p>
 */
public final class SmCrypto {

    public static final String ALGORITHM_SM3 = "SM3";
    public static final String ALGORITHM_HMAC_SM3 = "HMAC-SM3";
    public static final String ALGORITHM_SM2 = "SM2-SM3";
    private static final String BC = BouncyCastleProvider.PROVIDER_NAME;

    static {
        if (Security.getProvider(BC) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private SmCrypto() {
    }

    /**
     * 处理相关数据，入参依次为数据。
     *
     * @param data 数据
     *
     * @return 相关数据
     */
    public static String sm3Hex(byte[] data) {
        try {
            var digest = new SM3Digest();
            digest.update(data, 0, data.length);
            byte[] out = new byte[digest.getDigestSize()];
            digest.doFinal(out, 0);
            return HexFormat.of().formatHex(out);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("SM3 摘要计算失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为幂等键、数据。
     *
     * @param key 幂等键
     *
     * @param data 数据
     *
     * @return 相关数据
     */
    public static String hmacSm3Hex(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HMac-SM3", BC);
            mac.init(new SecretKeySpec(key, "HMac-SM3"));
            return HexFormat.of().formatHex(mac.doFinal(data));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SM3 计算失败", ex);
        }
    }

    /** 生成 SM2 密钥对，返回 PKCS#8 私钥与 X.509 公钥的 Base64。 */
    public static Sm2KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC", BC);
            generator.initialize(new ECGenParameterSpec("sm2p256v1"), new SecureRandom());
            KeyPair pair = generator.generateKeyPair();
            return new Sm2KeyPair(
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SM2 密钥对生成失败", ex);
        }
    }

    /** SM3withSM2 签名，返回 Base64（DER 编码）。 */
    public static String sm2Sign(byte[] data, String privateKeyBase64) {
        try {
            Signature signature = Signature.getInstance("SM3withSM2", BC);
            signature.initSign(privateKey(privateKeyBase64));
            signature.update(data);
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SM2 签名失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为数据、signatureBase64 入参、密钥。
     *
     * @param data 数据
     *
     * @param signatureBase64 signatureBase64 入参
     *
     * @param publicKeyBase64 密钥
     *
     * @return 相关数据
     */
    public static boolean sm2Verify(byte[] data, String signatureBase64, String publicKeyBase64) {
        try {
            Signature signature = Signature.getInstance("SM3withSM2", BC);
            signature.initVerify(publicKey(publicKeyBase64));
            signature.update(data);
            return signature.verify(Base64.getDecoder().decode(signatureBase64));
        } catch (GeneralSecurityException ex) {
            // 验签异常一律按验签不通过处理，异常细节不入日志（避免泄露密钥信息）
            return false;
        }
    }

    private static PrivateKey privateKey(String base64) throws GeneralSecurityException {
        KeyFactory factory = KeyFactory.getInstance("EC", BC);
        return factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    private static PublicKey publicKey(String base64) throws GeneralSecurityException {
        KeyFactory factory = KeyFactory.getInstance("EC", BC);
        return factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 密钥记录，作为公共平台域内部传递的数据载体。
     */
    public record Sm2KeyPair(String privateKeyBase64, String publicKeyBase64) {
    }
}
