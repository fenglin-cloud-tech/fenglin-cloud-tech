package com.fenglin.cloud.common.security;

import java.util.List;
import java.util.Locale;

/**
 * 部署密钥基线：禁止内置默认值，缺失或强度不足时启动即失败（fail-fast）。
 *
 * <p>密钥来源优先级：环境变量 / 挂载文件（K8s Secret、Vault Agent、KMS 注入）。
 * 轮换流程见 {@code docs/compliance/05-技术加固/密钥与配置项清单.md}。</p>
 */
public final class SecretPolicy {

    /** 已知的仓库历史默认值/演示值，出现即视为泄露，禁止用于任何非测试环境。 */
    private static final List<String> FORBIDDEN_FRAGMENTS = List.of(
            "fenglin-cloud-hub-p0-dev-secret-change-me",
            "fenglin_p0",
            "admin@12345",
            "user@12345",
            "change-me",
            "changeme");

    /** 过于常见、可被字典命中的弱值（完全相等才拒绝）。 */
    private static final List<String> WEAK_VALUES = List.of(
            "password",
            "passwd",
            "secret",
            "123456",
            "12345678",
            "123456789",
            "admin",
            "root",
            "default",
            "qwerty");

    private SecretPolicy() {
    }

    /**
     * 必填密钥校验。
     *
     * @param envName   环境变量/配置项名，用于错误信息定位
     * @param value     实际值，允许为空以触发明确的缺失报错
     * @param minLength 最小字符数
     */
    public static String require(String envName, String value, int minLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("安全配置缺失：" + envName + " 未配置。"
                    + "请通过环境变量或挂载文件注入（生产禁止内置默认值）。"
                    + "参考 docs/compliance/05-技术加固/密钥与配置项清单.md");
        }
        return validate(envName, value, minLength);
    }

    /**
     * 强度校验：长度、字符多样性、拒绝历史默认值与弱值。
     */
    public static String validate(String envName, String value, int minLength) {
        String secret = value.trim();
        if (secret.length() < minLength) {
            throw new IllegalArgumentException("安全配置不合规：" + envName + " 长度不足 "
                    + minLength + " 个字符（当前 " + secret.length() + "）。");
        }
        String lower = secret.toLowerCase(Locale.ROOT);
        for (String forbidden : FORBIDDEN_FRAGMENTS) {
            if (lower.contains(forbidden)) {
                throw new IllegalArgumentException("安全配置不合规：" + envName
                        + " 命中已知默认值/演示值，必须轮换后再启动。");
            }
        }
        if (WEAK_VALUES.contains(lower)) {
            throw new IllegalArgumentException("安全配置不合规：" + envName
                    + " 属于常见弱值，必须更换。");
        }
        if (secret.chars().distinct().count() < 8) {
            throw new IllegalArgumentException("安全配置不合规：" + envName
                    + " 字符多样性不足（至少 8 种不同字符），疑似弱密钥。");
        }
        return secret;
    }
}
