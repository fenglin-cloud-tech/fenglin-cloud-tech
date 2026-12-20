package com.fenglin.cloud.rls;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 数据面路由配置（前缀 {@code fl.tenancy.routing}）。
 */
public class TenantRoutingProperties {

    private boolean enabled;
    private int cacheTtlSeconds = 60;
    private int cacheMaxEntries = 10_000;
    private int globalConnectionBudget = 200;
    private int l1MaxConcurrentPerTenant = 10;
    private int l2MaxConcurrentPerTenant = 20;
    private Duration acquireTimeout = Duration.ofSeconds(2);
    private int l2MaxPools = 50;
    private Duration l2IdleTimeout = Duration.ofMinutes(30);
    private int l2PoolMaxSize = 20;
    /**
     * 私有化/测试环境的 DSN 引用映射：key 为 dsn_secret_ref，value 为 DSN。
     * 生产应使用 KMS/Vault 实现 {@link SecretResolver}，不得把密码写入 values.yaml。
     */
    private Map<String, String> secrets = new LinkedHashMap<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    public void setCacheTtlSeconds(int cacheTtlSeconds) {
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    public int getCacheMaxEntries() {
        return cacheMaxEntries;
    }

    public void setCacheMaxEntries(int cacheMaxEntries) {
        this.cacheMaxEntries = cacheMaxEntries;
    }

    public int getGlobalConnectionBudget() {
        return globalConnectionBudget;
    }

    public void setGlobalConnectionBudget(int globalConnectionBudget) {
        this.globalConnectionBudget = globalConnectionBudget;
    }

    public int getL1MaxConcurrentPerTenant() {
        return l1MaxConcurrentPerTenant;
    }

    public void setL1MaxConcurrentPerTenant(int l1MaxConcurrentPerTenant) {
        this.l1MaxConcurrentPerTenant = l1MaxConcurrentPerTenant;
    }

    public int getL2MaxConcurrentPerTenant() {
        return l2MaxConcurrentPerTenant;
    }

    public void setL2MaxConcurrentPerTenant(int l2MaxConcurrentPerTenant) {
        this.l2MaxConcurrentPerTenant = l2MaxConcurrentPerTenant;
    }

    public Duration getAcquireTimeout() {
        return acquireTimeout;
    }

    public void setAcquireTimeout(Duration acquireTimeout) {
        this.acquireTimeout = acquireTimeout;
    }

    public int getL2MaxPools() {
        return l2MaxPools;
    }

    public void setL2MaxPools(int l2MaxPools) {
        this.l2MaxPools = l2MaxPools;
    }

    public Duration getL2IdleTimeout() {
        return l2IdleTimeout;
    }

    public void setL2IdleTimeout(Duration l2IdleTimeout) {
        this.l2IdleTimeout = l2IdleTimeout;
    }

    public int getL2PoolMaxSize() {
        return l2PoolMaxSize;
    }

    public void setL2PoolMaxSize(int l2PoolMaxSize) {
        this.l2PoolMaxSize = l2PoolMaxSize;
    }

    public Map<String, String> getSecrets() {
        return secrets;
    }

    public void setSecrets(Map<String, String> secrets) {
        this.secrets = secrets;
    }
}
