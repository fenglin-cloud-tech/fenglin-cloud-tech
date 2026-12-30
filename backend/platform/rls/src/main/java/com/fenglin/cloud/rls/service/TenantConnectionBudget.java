package com.fenglin.cloud.rls.service;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fenglin.cloud.rls.dto.TenantRoute;

/**
 * 连接预算与租户并发保护（设计 04 §2.2、05 §2.2）。
 *
 * <ul>
 *   <li>L1：共享池下每租户并发上限默认 10，防止单租户占满池；</li>
 *   <li>L2：独立池每租户并发上限默认 20；</li>
 *   <li>全局：每服务连接预算（默认 200）作为最后一道闸门。</li>
 * </ul>
 *
 * <p>取不到预算时抛出 SQLException（SQLState {@code FL108}），上层转换为
 * FL170108 / HTTP 503，禁止无限等待拖垮线程池。</p>
 */
public class TenantConnectionBudget {

    public static final String CAPACITY_SQL_STATE = "FL108";

    private final int globalMax;
    private final Semaphore global;
    private final int l1PerTenant;
    private final int l2PerTenant;
    private final Duration acquireTimeout;
    private final Map<String, Semaphore> perRoute = new ConcurrentHashMap<>();

    public TenantConnectionBudget(int globalMax, int l1PerTenant, int l2PerTenant,
                                  Duration acquireTimeout) {
        this.globalMax = Math.max(1, globalMax);
        this.global = new Semaphore(this.globalMax, true);
        this.l1PerTenant = Math.max(1, l1PerTenant);
        this.l2PerTenant = Math.max(1, l2PerTenant);
        this.acquireTimeout = acquireTimeout == null ? Duration.ofSeconds(2) : acquireTimeout;
    }

    /**
     * 处理相关数据，入参依次为路由。
     *
     * @param route 路由
     *
     * @return 相关数据
     */
    public Permit acquire(TenantRoute route) throws SQLException {
        String key = route == null ? "platform" : route.routeId();
        int limit = route == null ? 4
                : route.level() == TenantRoute.LEVEL_L1 ? l1PerTenant
                : route.level() >= TenantRoute.LEVEL_L2 ? l2PerTenant : 8;
        if (route != null && route.maxPoolSize() > 0) {
            limit = Math.min(limit, route.maxPoolSize());
        }
        final int effectiveLimit = limit;
        Semaphore tenantSemaphore = perRoute.computeIfAbsent(key,
                k -> new Semaphore(effectiveLimit, true));
        long timeoutMillis = acquireTimeout.toMillis();
        try {
            if (!tenantSemaphore.tryAcquire(timeoutMillis, TimeUnit.MILLISECONDS)) {
                throw new SQLException("租户连接并发已达上限（" + limit + "），请稍后重试："
                        + key, CAPACITY_SQL_STATE);
            }
            if (!global.tryAcquire(timeoutMillis, TimeUnit.MILLISECONDS)) {
                tenantSemaphore.release();
                throw new SQLException("服务连接预算已耗尽（" + globalMax + "），请稍后重试",
                        CAPACITY_SQL_STATE);
            }
            return new Permit(tenantSemaphore, global);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new SQLException("等待连接预算被中断", CAPACITY_SQL_STATE, ex);
        }
    }

    public int availableGlobalPermits() {
        return global.availablePermits();
    }

    public int globalMax() {
        return globalMax;
    }

    /**
     * 处理相关数据，入参依次为路由。
     *
     * @param routeId 路由
     *
     * @return 相关数据
     */
    public int availableFor(String routeId) {
        Semaphore semaphore = perRoute.get(routeId);
        return semaphore == null ? -1 : semaphore.availablePermits();
    }

    /**
     * 行级安全域Permit组件。
     */
    public static final class Permit implements AutoCloseable {

        private final Semaphore tenantSemaphore;
        private final Semaphore global;
        private final AtomicBoolean released = new AtomicBoolean();

        private Permit(Semaphore tenantSemaphore, Semaphore global) {
            this.tenantSemaphore = tenantSemaphore;
            this.global = global;
        }

        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                tenantSemaphore.release();
                global.release();
            }
        }
    }
}
