package com.fenglin.cloud.common.serviceauth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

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

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getServiceId() {
        return serviceId;
    }

    public void setServiceId(String serviceId) {
        this.serviceId = serviceId;
    }

    public String getAllowedCallers() {
        return allowedCallers;
    }

    public void setAllowedCallers(String allowedCallers) {
        this.allowedCallers = allowedCallers;
    }

    public long getTokenTtlSeconds() {
        return tokenTtlSeconds;
    }

    public void setTokenTtlSeconds(long tokenTtlSeconds) {
        this.tokenTtlSeconds = tokenTtlSeconds;
    }

    public long getClockSkewSeconds() {
        return clockSkewSeconds;
    }

    public void setClockSkewSeconds(long clockSkewSeconds) {
        this.clockSkewSeconds = clockSkewSeconds;
    }

    public List<String> allowedCallerList() {
        if (allowedCallers == null || allowedCallers.isBlank()) {
            return List.of("*");
        }
        return Arrays.stream(allowedCallers.split(","))
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
    }
}
