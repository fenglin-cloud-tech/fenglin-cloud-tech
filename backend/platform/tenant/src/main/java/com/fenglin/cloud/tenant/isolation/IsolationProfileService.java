package com.fenglin.cloud.tenant.isolation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.rls.TenantRoute;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.BackupInfo;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.DbRouteView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.IsolationProfileView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationDetailView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationList;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.MigrationView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.PageInfo;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.PagedRoutes;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.Quotas;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.StepView;
import com.fenglin.cloud.tenant.isolation.IsolationDtos.VerificationView;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.BackupRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.InstanceRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.MigrationRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.RouteRow;
import com.fenglin.cloud.tenant.isolation.IsolationRepository.TenantRow;

/**
 * 隔离档案与路由查询（契约 Isolation / Route 标签）。
 */
@Service
public class IsolationProfileService {

    private final IsolationRepository repository;
    private final IsolationProperties properties;
    private final ObjectMapper objectMapper;

    public IsolationProfileService(IsolationRepository repository,
                                   IsolationProperties properties, ObjectMapper objectMapper) {
        this.repository = repository;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public IsolationProfileView profile(String tenantId) {
        TenantRow tenant = repository.findTenant(tenantId)
                .orElseThrow(() -> IsolationErrors.routeNotFound("租户不存在：" + tenantId));
        List<RouteRow> activeRoutes = repository.findActiveRoutes(tenantId);
        RouteRow route = activeRoutes.stream()
                .filter(item -> item.databaseName().equals(properties.getL1DatabaseName()))
                .findFirst()
                .orElse(activeRoutes.isEmpty() ? null : activeRoutes.get(0));
        InstanceRow instance = route != null && route.level() >= TenantRoute.LEVEL_L2
                ? repository.findActiveInstances(null).stream()
                .filter(item -> item.clusterCode().equals(route.clusterCode()))
                .findFirst().orElse(null)
                : null;
        String level = IsolationCapacityService.levelName(tenant.isolationLevel());
        String status = switch (tenant.status()) {
            case "ACTIVE" -> "ACTIVE";
            case "MIGRATING" -> "MIGRATING";
            default -> "DEGRADED";
        };
        Quotas quotas = new Quotas(route == null ? null : route.maxPoolSize(),
                instance == null ? null : instance.maxStorageGb(),
                route == null ? null : switch (route.level()) {
                    case TenantRoute.LEVEL_L1 -> 1_000;
                    case TenantRoute.LEVEL_L2 -> 2_000;
                    default -> 500;
                });
        BackupRow latest = repository.findLatestVerifiedBackup(tenantId).orElse(null);
        BackupInfo backup = new BackupInfo(backupPolicy(tenant.isolationLevel()),
                properties.getBackupRetentionDays(),
                latest == null || latest.verifiedAt() == null ? null
                        : latest.verifiedAt().toString());
        return new IsolationProfileView(tenant.tenantId(), tenant.tenantCode(), level, status,
                route == null ? null : route.clusterCode(),
                route == null ? null : route.dataRegion(),
                route == null ? null : route.routeId(),
                route == null ? null : route.schemaName(),
                instance == null ? null : instance.instanceCode(),
                null, quotas, backup,
                route == null ? Instant.now().toString() : route.updatedAt().toString());
    }

    public PagedRoutes listRoutes(String level, String clusterCode, int page, int size) {
        Integer numericLevel = level == null || level.isBlank() ? null
                : IsolationCapacityService.parseLevel(level);
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<RouteRow> rows = repository.listRoutes(numericLevel, clusterCode,
                (safePage - 1) * safeSize, safeSize);
        long total = repository.countRoutes(numericLevel, clusterCode);
        return new PagedRoutes(rows.stream().map(this::routeView).toList(),
                new PageInfo(safePage, safeSize, total));
    }

    public DbRouteView resolveRoute(String tenantId, String databaseName) {
        if (tenantId == null || tenantId.isBlank()) {
            throw IsolationErrors.routeNotFound("缺少租户标识（X-FL-Tenant）");
        }
        List<RouteRow> routes = repository.findActiveRoutes(tenantId);
        Optional<RouteRow> match = routes.stream()
                .filter(item -> databaseName == null || databaseName.isBlank()
                        || item.databaseName().equals(databaseName))
                .findFirst();
        return match.map(this::routeView).orElseThrow(() ->
                IsolationErrors.routeNotFound("租户路由不存在：" + tenantId));
    }

    public DbRouteView routeView(RouteRow route) {
        return new DbRouteView(route.routeId(), route.tenantId(),
                IsolationCapacityService.levelName(route.level()), route.clusterCode(),
                route.databaseName(), route.schemaName(), route.shardKey(),
                route.dsnSecretRef(), route.maxPoolSize(), route.status(), route.version(),
                route.updatedAt().toString());
    }

    public MigrationView migrationView(MigrationRow row) {
        return new MigrationView(row.migrationId(), row.tenantId(),
                IsolationCapacityService.levelName(row.fromLevel()),
                IsolationCapacityService.levelName(row.targetLevel()), row.strategy(),
                row.status(), row.currentStep(), row.progressPercent(), null,
                row.createdAt().toString(),
                row.rollbackDeadline() == null ? null : row.rollbackDeadline().toString());
    }

    public MigrationList migrationList(List<MigrationRow> rows, int page, int size, long total) {
        return new MigrationList(rows.stream().map(this::migrationView).toList(),
                new PageInfo(page, size, total));
    }

    public MigrationDetailView migrationDetail(MigrationRow row) {
        List<StepView> steps = repository.findSteps(row.migrationId()).stream()
                .map(step -> new StepView(step.stepCode(), step.status(),
                        step.startedAt() == null ? null : step.startedAt().toString(),
                        step.finishedAt() == null ? null : step.finishedAt().toString(),
                        step.message()))
                .toList();
        return new MigrationDetailView(row.migrationId(), row.tenantId(),
                IsolationCapacityService.levelName(row.fromLevel()),
                IsolationCapacityService.levelName(row.targetLevel()), row.strategy(),
                row.status(), row.currentStep(), row.progressPercent(), null,
                row.createdAt().toString(),
                row.rollbackDeadline() == null ? null : row.rollbackDeadline().toString(),
                steps, verification(row.verificationJson()), row.confirmToken(),
                row.rollbackDeadline() == null ? null : row.rollbackDeadline().toString(),
                row.lastError(), row.sourceRouteId(), row.targetRouteId(), row.backupId());
    }

    private VerificationView verification(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            return new VerificationView(node.path("tablesChecked").asInt(0),
                    node.path("rowCountDiff").asLong(0),
                    node.path("checksumMismatch").asInt(0),
                    node.path("sampleRate").asDouble(0), node.path("passed").asBoolean(false));
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    static String backupPolicy(int level) {
        return switch (level) {
            case TenantRoute.LEVEL_L2, TenantRoute.LEVEL_L3 -> "PHYSICAL_PITR";
            case TenantRoute.LEVEL_L1 -> "DEDICATED_LOGICAL";
            default -> "SHARED_LOGICAL";
        };
    }
}
