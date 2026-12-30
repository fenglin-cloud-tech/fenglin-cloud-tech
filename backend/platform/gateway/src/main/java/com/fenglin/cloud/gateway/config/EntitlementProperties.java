package com.fenglin.cloud.gateway.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 网关权益校验配置（设计 04 §2.3.3）。
 *
 * <p>P5 的路径映射修复（最长前缀匹配、键含「/」用 [] 转义）与计费的
 * 缓存/陈旧窗口（cache-ttl-ms、max-stale-ms）在此合并。</p>
 */
@ConfigurationProperties(prefix = "fl.gateway.entitlement")
public class EntitlementProperties {

    private boolean enabled = true;
    private String tenantUri = "http://localhost:8082";
    private long cacheTtlMs = 60_000;
    /** 刷新失败时旧快照的最长可用时间，超过即 fail-closed。 */
    private long maxStaleMs = 300_000;
    private long timeoutMs = 800;
    /** 路由前缀 → 允许访问该前缀的单元（任一命中即放行，细粒度由域内 @RequireUnit 校验）。 */
    private Map<String, List<String>> routes = new LinkedHashMap<>();

    /**
     * 平台能力路由前缀：跨单元的统一能力（如统一搜索），不做订阅单元门禁，
     * 但仍注入 {@code X-FL-Units}／{@code X-FL-Data-Scope}，由下游按订阅与数据范围裁剪数据。
     */
    private List<String> platformPaths = new ArrayList<>(List.of("/api/search"));

    /** 平台能力路由判定，前缀语义与 {@link #requiredUnits(String)} 一致。 */
    public boolean isPlatformPath(String path) {
        if (path == null) {
            return false;
        }
        for (String key : platformPaths) {
            String prefix = normalizePrefix(key);
            if (prefix.isEmpty()) {
                continue;
            }
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    public List<String> getPlatformPaths() {
        return platformPaths;
    }

    /**
     * 处理平台，入参依次为平台。
     *
     * @param platformPaths 平台
     */
    public void setPlatformPaths(List<String> platformPaths) {
        this.platformPaths = platformPaths == null ? new ArrayList<>() : platformPaths;
    }

    /**
     * 最长前缀匹配：{@code /api/mom} 同时覆盖 {@code /api/mom} 与 {@code /api/mom/orders}，
     * 但不会误命中 {@code /api/momx}；配置键末尾的「/」按无「/」处理。
     */
    public List<String> requiredUnits(String path) {
        String matched = null;
        for (String key : routes.keySet()) {
            String prefix = normalizePrefix(key);
            if (prefix.isEmpty()) {
                continue;
            }
            boolean hit = path.equals(prefix) || path.startsWith(prefix + "/");
            if (hit && (matched == null || prefix.length() > matched.length())) {
                matched = prefix;
            }
        }
        if (matched == null) {
            return List.of();
        }
        for (Map.Entry<String, List<String>> entry : routes.entrySet()) {
            if (normalizePrefix(entry.getKey()).equals(matched)) {
                return entry.getValue() == null ? List.of() : entry.getValue();
            }
        }
        return List.of();
    }

    private static String normalizePrefix(String key) {
        if (key == null) {
            return "";
        }
        String value = key.trim();
        while (value.endsWith("/") && value.length() > 1) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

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

    public String getTenantUri() {
        return tenantUri;
    }

    /**
     * 处理租户，入参依次为租户。
     *
     * @param tenantUri 租户
     */
    public void setTenantUri(String tenantUri) {
        this.tenantUri = tenantUri;
    }

    public long getCacheTtlMs() {
        return cacheTtlMs;
    }

    /**
     * 处理缓存，入参依次为缓存。
     *
     * @param cacheTtlMs 缓存
     */
    public void setCacheTtlMs(long cacheTtlMs) {
        this.cacheTtlMs = cacheTtlMs;
    }

    public long getMaxStaleMs() {
        return maxStaleMs;
    }

    /**
     * 处理相关数据，入参依次为maxStaleMs 入参。
     *
     * @param maxStaleMs maxStaleMs 入参
     */
    public void setMaxStaleMs(long maxStaleMs) {
        this.maxStaleMs = maxStaleMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    /**
     * 处理相关数据，入参依次为timeoutMs 入参。
     *
     * @param timeoutMs timeoutMs 入参
     */
    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public Map<String, List<String>> getRoutes() {
        return routes;
    }

    /**
     * 处理相关数据，入参依次为routes 入参。
     *
     * @param routes routes 入参
     */
    public void setRoutes(Map<String, List<String>> routes) {
        this.routes = routes;
    }
}
