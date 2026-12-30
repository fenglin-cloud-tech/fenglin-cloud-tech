package com.fenglin.cloud.common.serviceauth;

import java.util.Arrays;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 服务间认证配置。
 *
 * <p>默认关闭以兼容本地 H2 开发；postgres / 生产编排（compose、k8s）必须置
 * {@code FL_SERVICE_AUTH_ENABLED=true} 并注入 {@code FL_SERVICE_AUTH_SECRET}（≥32 字符）。
 * 开启后 {@code /internal/**} 与 {@code /api/internal/**} 无有效服务令牌一律 401（fail-closed）。</p>
 */
@ConfigurationProperties(prefix = "fl.service-auth")
public class ServiceAuthProperties {

    private boolean enabled = false;
    /** 服务间共享签名密钥，禁止内置默认值。 */
    private String secret = "";
    /** 本服务标识，写入令牌作为调用方。 */
    private String serviceId = "fl-service";
    /** 允许调用本服务的调用方（逗号分隔，* 表示不限制，仅用于过渡）。 */
    private String allowedCallers = "*";
    private long tokenTtlSeconds = 60;
    private long clockSkewSeconds = 30;

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 处理相关数据，入参依次为enabled 入参。
     *
     * @param enabled enabled 入参
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSecret() {
        return secret;
    }

    /**
     * 处理密钥，入参依次为密钥。
     *
     * @param secret 密钥
     */
    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getServiceId() {
        return serviceId;
    }

    /**
     * 处理服务，入参依次为服务。
     *
     * @param serviceId 服务
     */
    public void setServiceId(String serviceId) {
        this.serviceId = serviceId;
    }

    public String getAllowedCallers() {
        return allowedCallers;
    }

    /**
     * 处理相关数据，入参依次为allowedCallers 入参。
     *
     * @param allowedCallers allowedCallers 入参
     */
    public void setAllowedCallers(String allowedCallers) {
        this.allowedCallers = allowedCallers;
    }

    public long getTokenTtlSeconds() {
        return tokenTtlSeconds;
    }

    /**
     * 处理令牌，入参依次为令牌。
     *
     * @param tokenTtlSeconds 令牌
     */
    public void setTokenTtlSeconds(long tokenTtlSeconds) {
        this.tokenTtlSeconds = tokenTtlSeconds;
    }

    public long getClockSkewSeconds() {
        return clockSkewSeconds;
    }

    /**
     * 处理相关数据，入参依次为clockSkewSeconds 入参。
     *
     * @param clockSkewSeconds clockSkewSeconds 入参
     */
    public void setClockSkewSeconds(long clockSkewSeconds) {
        this.clockSkewSeconds = clockSkewSeconds;
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<String> allowedCallerList() {
        if (allowedCallers == null || allowedCallers.isBlank()) {
            return List.of("*");
        }
        return Arrays.stream(allowedCallers.split(","))
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
    }
}
