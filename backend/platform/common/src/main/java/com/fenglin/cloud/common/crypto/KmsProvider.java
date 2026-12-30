package com.fenglin.cloud.common.crypto;

import java.util.List;

/**
 * 密钥管理抽象：所有需要"密钥托管 + 轮换"的字段加密与签名统一走本接口，
 * 便于从本地文件/环境变量平滑替换为云 KMS 或私有化 HSM。
 *
 * <p>实现约束：</p>
 * <ol>
 *   <li>密文必须自带密钥标识（{@code kms:v1:<keyId>:<payload>}），轮换后旧密文仍可解密；</li>
 *   <li>加密算法固定 AES-256-GCM，AAD 使用调用方上下文（如 {@code mfa-totp}），
 *       防止同一密文被跨用途重放；</li>
 *   <li>密钥材料不得出现在日志、异常消息与接口响应中。</li>
 * </ol>
 *
 * <p>云 KMS/HSM 适配：实现本接口并在 {@link #providerId()} 返回实际厂商标识；
 * 加解密走远端 API，{@link #activeKey()} 返回远端 KeyId/版本。适配清单见
 * {@code docs/compliance/05-技术加固/密钥与国密实施方案.md}。</p>
 */
public interface KmsProvider {

    /** 提供方标识：local-file / local-env / aws-kms / hsm-pkcs11 等。 */
    String providerId();

    /** 当前用于加密/签名的密钥标识与版本。 */
    KmsKeyRef activeKey();

    /** 已加载（含退役但未删除）的密钥，用于轮换审计与运维核对。 */
    List<KmsKeyRef> keys();

    /**
     * 加密明文。
     *
     * @param plaintext 明文，空值原样返回
     * @param context   用途上下文（AAD），同一密文只能在同一上下文下解密
     */
    String encrypt(String plaintext, String context);

    /** 解密 {@link #encrypt} 产出的密文；非本提供方格式视为调用方错误。 */
    String decrypt(String ciphertext, String context);

    /** 判断字符串是否为 KMS 密文。 */
    boolean isCiphertext(String value);

    /**
     * 轮换：生成新密钥版本并置为 active，旧版本保留为 RETIRED 供解密。
     *
     * @return 新密钥标识
     */
    KmsKeyRef rotate(String reason);

    /** 用当前密钥对数据做 HMAC（审计锚定签名等），返回十六进制摘要。 */
    String hmacHex(byte[] data, String algorithm);
}
