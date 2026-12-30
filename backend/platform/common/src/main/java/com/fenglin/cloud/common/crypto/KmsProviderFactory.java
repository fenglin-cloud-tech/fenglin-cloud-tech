package com.fenglin.cloud.common.crypto;

import java.nio.file.Path;

/**
 * KmsProvider 工厂：按配置选择本地文件 / 环境变量 / 云 KMS 适配。
 *
 * <p>云 KMS / 私有化 HSM 的接入点固定为 {@link KmsProvider}：
 * 新增实现后在此注册即可，业务代码不感知后端差异。
 * 适配约定（AWS KMS / 阿里云 KMS / 华为云 KMS / PKCS#11 密码机）：</p>
 * <ul>
 *   <li>{@code encrypt/decrypt} 对应 Encrypt/Decrypt API，密文需保留远端 KeyId 与版本；</li>
 *   <li>{@code rotate} 对应 CreateKeyVersion / 新建 CMK，旧版本保留 Enabled 以解历史密文；</li>
 *   <li>{@code hmacHex} 优先使用远端 GenerateMac；不支持时回落本地派生密钥并在文档中注明。</li>
 * </ul>
 */
public final class KmsProviderFactory {

    private KmsProviderFactory() {
    }

    public static KmsProvider create(String provider, String keyFile, String inlineKey,
                                     String bootstrapSalt) {
        String selected = provider == null || provider.isBlank() ? "local" : provider.trim();
        if ("cloud".equalsIgnoreCase(selected) || "hsm".equalsIgnoreCase(selected)) {
            throw new IllegalArgumentException("KMS 后端 " + selected
                    + " 尚未接入：请实现 com.fenglin.cloud.common.crypto.KmsProvider 并在 "
                    + "KmsProviderFactory 注册；适配清单见 "
                    + "docs/compliance/05-技术加固/密钥与国密实施方案.md");
        }
        Path file = keyFile == null || keyFile.isBlank() ? null : Path.of(keyFile.trim());
        return new LocalKmsProvider(file, inlineKey, bootstrapSalt);
    }
}
