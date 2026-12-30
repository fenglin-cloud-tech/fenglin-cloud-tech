package com.fenglin.cloud.rls.service;

/**
 * DSN 密钥解析：{@code dsn_secret_ref} 只存引用，运行时由 KMS/Vault/文件解析。
 * 解析结果不得写入日志或接口响应。
 */
@FunctionalInterface
public interface SecretResolver {

    /**
     * 解析密文引用得到可直连的 JDBC DSN。
     *
     * @return JDBC DSN（含账号信息时由驱动自行处理）；无法解析返回 null
     */
    String resolve(String secretRef);
}
