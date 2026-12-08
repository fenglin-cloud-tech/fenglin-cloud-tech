package com.fenglin.common.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fenglin.crypto")
public class FenglinCryptoProperties {

    /**
     * 当前数据密钥（Base64，32 字节）。生产环境必须由环境变量/密钥管理注入，禁止写入仓库。
     */
    private String dataKeyBase64;

    /**
     * 当前密钥标识，用于日志与轮换追踪，不写入密文。
     */
    private String keyId = "v1";

    /**
     * 上一代数据密钥（Base64，32 字节），用于轮换期间双读。
     */
    private String previousDataKeyBase64;

    /**
     * 上一代密钥标识。
     */
    private String previousKeyId;

    /**
     * 租户 DEK 缓存时长（秒），到期后重新读取 dek_cipher，默认 300 秒。
     */
    private long tenantDekCacheSeconds = 300;

    public String getDataKeyBase64() {
        return dataKeyBase64;
    }

    public void setDataKeyBase64(String dataKeyBase64) {
        this.dataKeyBase64 = dataKeyBase64;
    }

    public String getKeyId() {
        return keyId;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }

    public String getPreviousDataKeyBase64() {
        return previousDataKeyBase64;
    }

    public void setPreviousDataKeyBase64(String previousDataKeyBase64) {
        this.previousDataKeyBase64 = previousDataKeyBase64;
    }

    public String getPreviousKeyId() {
        return previousKeyId;
    }

    public void setPreviousKeyId(String previousKeyId) {
        this.previousKeyId = previousKeyId;
    }

    public long getTenantDekCacheSeconds() {
        return tenantDekCacheSeconds;
    }

    public void setTenantDekCacheSeconds(long tenantDekCacheSeconds) {
        this.tenantDekCacheSeconds = tenantDekCacheSeconds;
    }
}
