package com.fenglin.cloud.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 网关权益过滤配置（设计 04 §2.3.3）。
 */
@ConfigurationProperties(prefix = "fl.gateway.entitlement")
public class EntitlementProperties {

    private boolean enabled = true;
    private String tenantUri = "http://localhost:8082";
    private long cacheTtlMs = 60_000;
    private long timeoutMs = 800;
    /** 路由前缀 → 允许访问该前缀的单元（任一命中即放行，细粒度由域内 @RequireUnit 校验）。 */
    private Map<String, List<String>> routes = new LinkedHashMap<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getTenantUri() {
        return tenantUri;
    }

    public void setTenantUri(String tenantUri) {
        this.tenantUri = tenantUri;
    }

    public long getCacheTtlMs() {
        return cacheTtlMs;
    }

    public void setCacheTtlMs(long cacheTtlMs) {
        this.cacheTtlMs = cacheTtlMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public Map<String, List<String>> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, List<String>> routes) {
        this.routes = routes;
    }
}
