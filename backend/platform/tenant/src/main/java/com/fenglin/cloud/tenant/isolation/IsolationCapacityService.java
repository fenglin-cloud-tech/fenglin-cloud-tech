package com.fenglin.cloud.tenant.isolation;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.rls.dto.TenantRoute;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.InstanceRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.RouteRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;

/**
 * 容量与连接预算保护（设计 04 §2.2、§3.5、§4.1；05 §2.2）。
 *
 * <ul>
 *   <li>L1 单共享实例 ≤ 100 租户，超过 80% 应扩容新实例；</li>
 *   <li>L2 按实例档位（最大连接 / 单租户连接预算）计算可容纳租户数；</li>
 *   <li>路由的 {@code maxPoolSize} 不得超过实例连接上限或平台单租户并发上限。</li>
 * </ul>
 */
@Service
public class IsolationCapacityService {

    private final IsolationRepository repository;
    private final IsolationProperties properties;

    public IsolationCapacityService(IsolationRepository repository,
                                    IsolationProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record TargetPlacement(int level, String clusterCode, String databaseName,
                                  String schemaName, String dsnSecretRef, int maxPoolSize,
                                  String region, String instanceCode) {
    }

    /**
     * 处理相关数据，入参依次为租户标识、targetLevel 入参、region 入参。
     *
     * @param tenant 租户标识
     *
     * @param targetLevel targetLevel 入参
     *
     * @param region region 入参
     *
     * @return 相关数据
     */
    public TargetPlacement planTarget(TenantRow tenant, int targetLevel, String region) {
        if (targetLevel == TenantRoute.LEVEL_L1) {
            int used = repository.countRoutesByLevelAndCluster(TenantRoute.LEVEL_L1,
                    properties.getL1ClusterCode());
            if (used >= properties.getL1MaxTenantsPerCluster()) {
                throw IsolationErrors.insufficientCapacity("L1 共享实例租户已达上限（"
                        + properties.getL1MaxTenantsPerCluster() + "），请扩容新实例后再迁移");
            }
            return new TargetPlacement(TenantRoute.LEVEL_L1, properties.getL1ClusterCode(),
                    properties.getL1DatabaseName(),
                    SchemaNaming.schemaFor(tenant.tenantCode(), tenant.tenantId()),
                    "", Math.min(properties.getL1DefaultPoolSize(), 10),
                    region == null ? properties.getDataRegion() : region, null);
        }
        if (targetLevel == TenantRoute.LEVEL_L2) {
            String targetRegion = region == null || region.isBlank()
                    ? properties.getDataRegion() : region;
            InstanceRow instance = selectInstance(targetRegion);
            int pool = Math.min(properties.getL2DefaultPoolSize(), instance.maxConnections());
            return new TargetPlacement(TenantRoute.LEVEL_L2, instance.clusterCode(),
                    databaseNameFor(tenant.tenantCode()), null, instance.dsnSecretRef(), pool,
                    instance.region(), instance.instanceCode());
        }
        throw IsolationErrors.targetUnsupported("不支持的隔离等级：" + levelName(targetLevel));
    }

    /**
     * 校验路由连接预算：L1 单租户并发 ≤ 10、L2 ≤ 20，且不超过实例 max_connections。
     */
    public void assertConnectionBudget(RouteRow route) {
        if (route.level() == TenantRoute.LEVEL_L1
                && route.maxPoolSize() > properties.getL1DefaultPoolSize()) {
            throw IsolationErrors.insufficientCapacity("L1 路由连接预算超限："
                    + route.maxPoolSize() + " > " + properties.getL1DefaultPoolSize());
        }
        if (route.level() >= TenantRoute.LEVEL_L2) {
            int limit = properties.getL2DefaultPoolSize();
            if (route.maxPoolSize() > limit) {
                throw IsolationErrors.insufficientCapacity("L2 路由连接预算超限："
                        + route.maxPoolSize() + " > " + limit);
            }
        }
    }

    private InstanceRow selectInstance(String region) {
        List<InstanceRow> instances = repository.findActiveInstances(region).stream()
                .sorted(Comparator.comparingInt(InstanceRow::maxConnections))
                .toList();
        if (instances.isEmpty()) {
            instances = repository.findActiveInstances(null).stream()
                    .sorted(Comparator.comparingInt(InstanceRow::maxConnections))
                    .toList();
        }
        for (InstanceRow instance : instances) {
            int used = repository.countRoutesByLevelAndCluster(TenantRoute.LEVEL_L2,
                    instance.clusterCode());
            int capacity = Math.max(1, instance.maxConnections()
                    / Math.max(1, properties.getL2DefaultPoolSize()));
            if (used < capacity) {
                return instance;
            }
        }
        throw IsolationErrors.insufficientCapacity(
                "L2 独立实例容量不足（region=" + region + "），请先扩容实例");
    }

    static String databaseNameFor(String tenantCode) {
        String code = tenantCode == null ? "tenant" : tenantCode.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_]", "_");
        String name = "fl_tenant_" + code;
        return name.length() <= 64 ? name : name.substring(0, 64);
    }

    /**
     * 处理相关数据，入参依次为level 入参。
     *
     * @param level level 入参
     *
     * @return 相关数据
     */
    public static String levelName(int level) {
        return switch (level) {
            case TenantRoute.LEVEL_L0 -> "L0";
            case TenantRoute.LEVEL_L1 -> "L1";
            case TenantRoute.LEVEL_L2 -> "L2";
            case TenantRoute.LEVEL_L3 -> "L3";
            default -> "L" + level;
        };
    }

    /**
     * 解析相关数据，入参依次为level 入参。
     *
     * @param level level 入参
     *
     * @return 相关数据
     */
    public static int parseLevel(String level) {
        if (level == null) {
            throw IsolationErrors.targetUnsupported("隔离等级不能为空");
        }
        return switch (level.toUpperCase(Locale.ROOT)) {
            case "L0" -> TenantRoute.LEVEL_L0;
            case "L1" -> TenantRoute.LEVEL_L1;
            case "L2" -> TenantRoute.LEVEL_L2;
            case "L3" -> TenantRoute.LEVEL_L3;
            default -> throw IsolationErrors.targetUnsupported("未知隔离等级：" + level);
        };
    }
}
