package com.fenglin.cloud.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 网关权益校验配置：路径前缀 → 必需单元编码（逗号分隔）。
 */
@ConfigurationProperties(prefix = "fl.gateway.entitlement")
public class EntitlementProperties {

    private boolean enabled = true;
    private String tenantUri = "http://localhost:8082";
    private long cacheTtlMs = 60000;
    private long maxStaleMs = 300000;
    private long timeoutMs = 800;
    /** key 为路径前缀（如 /api/mom/），value 为单元编码 CSV（如 P2-01,P2-02）。 */
    private Map<String, String> routes = new LinkedHashMap<>();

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

    public long getMaxStaleMs() {
        return maxStaleMs;
    }

    public void setMaxStaleMs(long maxStaleMs) {
        this.maxStaleMs = maxStaleMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public Map<String, String> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, String> routes) {
        this.routes = routes;
    }

    public List<String> requiredUnits(String path) {
        String matched = null;
        for (String prefix : routes.keySet()) {
            if (path.startsWith(prefix) && (matched == null || prefix.length() > matched.length())) {
                matched = prefix;
            }
        }
        if (matched == null) {
            return List.of();
        }
        String value = routes.get(matched);
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(value.split(",")).map(String::trim)
                .filter(item -> !item.isEmpty()).toList();
    }
}
