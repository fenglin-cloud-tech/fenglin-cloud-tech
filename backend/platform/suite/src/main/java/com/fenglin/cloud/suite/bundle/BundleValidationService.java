package com.fenglin.cloud.suite.bundle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.suite.catalog.PlatformCatalog;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UnitDiff;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationError;

/**
 * 导入期依赖闭合与冲突检测（设计 01 §4.2）：与校验/签名分开，便于「补依赖后重试」。
 */
@Service
public class BundleValidationService {

    private static final Set<String> KNOWN_MODULES = Set.of("tenant.entitlement.v1",
            "search.index.v1", "integration.connector.v1", "audit.event.v1", "eventbus.outbox.v1",
            "workbench.todo.v1");

    private final SuiteFactoryProperties properties;
    private final PlatformCatalog catalog;
    private final SuiteArtifactRepository repository;

    public BundleValidationService(SuiteFactoryProperties properties, PlatformCatalog catalog,
                                   SuiteArtifactRepository repository) {
        this.properties = properties;
        this.catalog = catalog;
        this.repository = repository;
    }

    // ---------------------------------------------------------------- 依赖

    /**
     * 校验相关数据，入参依次为manifest 入参。
     *
     * @param manifest manifest 入参
     *
     * @return 相关数据
     */
    public List<ValidationError> validateDependencies(JsonNode manifest) {
        List<ValidationError> errors = new ArrayList<>();
        String platformVersion = properties.getPlatformVersion();
        String min = manifest.path("platform").path("minVersion").asText(null);
        String max = manifest.path("platform").path("maxVersion").asText(null);
        if (min != null && !satisfies(platformVersion, min, true)) {
            errors.add(error("FL130106", "platform.minVersion",
                    "套件要求平台 >= " + min + "，当前平台 " + platformVersion));
        }
        if (max != null && !satisfies(platformVersion, max, false)) {
            errors.add(error("FL130106", "platform.maxVersion",
                    "套件要求平台 <= " + max + "，当前平台 " + platformVersion));
        }
        for (JsonNode module : manifest.path("platform").path("requiredModules")) {
            if (!KNOWN_MODULES.contains(module.asText())) {
                errors.add(warning("platform.requiredModules",
                        "未登记的平台能力键（按警告处理）：" + module.asText()));
            }
        }
        for (JsonNode item : manifest.path("dependencies").path("units")) {
            String unitCode = item.path("unitCode").asText(null);
            String unitMin = item.path("minVersion").asText("0.0.0");
            if (unitCode == null || !catalog.hasUnit(unitCode)) {
                errors.add(error("FL130106", "dependencies.units",
                        "依赖单元不在平台单元目录：" + unitCode));
                continue;
            }
            if (!satisfies(platformVersion, unitMin, true)) {
                errors.add(error("FL130106", "dependencies.units",
                        "依赖单元 " + unitCode + " 需要平台能力 >= " + unitMin));
            }
        }
        for (JsonNode item : manifest.path("dependencies").path("suites")) {
            String suiteCode = item.path("suiteCode").asText(null);
            String range = item.path("versionRange").asText(null);
            List<SuiteArtifactRepository.VersionRow> versions = repository.listVersions(suiteCode);
            if (versions.isEmpty()) {
                errors.add(error("FL130106", "dependencies.suites",
                        "依赖套件未导入：" + suiteCode));
                continue;
            }
            boolean satisfied = versions.stream().anyMatch(row -> {
                try {
                    return SemVer.satisfies(row.version(), range);
                } catch (RuntimeException ex) {
                    return false;
                }
            });
            if (!satisfied) {
                errors.add(error("FL130106", "dependencies.suites",
                        "依赖套件 " + suiteCode + " 无满足 " + range + " 的已导入版本"));
            }
        }
        return errors;
    }

    private static boolean satisfies(String version, String required, boolean atLeast) {
        try {
            int comparison = SemVer.parse(version).compareTo(SemVer.parse(required));
            return atLeast ? comparison >= 0 : comparison <= 0;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ---------------------------------------------------------------- 冲突

    public List<ValidationError> detectConflicts(JsonNode manifest, String suiteCode, String version,
                                                 String checksum, String artifactSha256) {
        List<ValidationError> errors = new ArrayList<>();
        Optional<SuiteArtifactRepository.VersionRow> existing = repository.findVersion(suiteCode,
                version);
        if (existing.isPresent()) {
            SuiteArtifactRepository.VersionRow row = existing.get();
            boolean sameArtifact = row.checksum().equals(checksum)
                    && row.artifactSha256().equals(artifactSha256);
            if (sameArtifact) {
                // 完全相同制品的重复导入按幂等处理（上传重试/流水线重跑）。
            } else if (Set.of("PUBLISHED", "DEPRECATED", "REVOKED").contains(row.status())) {
                errors.add(error("FL130103", "suite.version",
                        "版本 " + version + " 已发布，制品不可变；修正必须发新补丁版本"));
            } else {
                errors.add(error("FL130103", "suite.version",
                        "版本 " + version + " 已存在且内容不同（checksum/制品摘要冲突）"));
            }
        }
        List<SuiteArtifactRepository.VersionRow> versions = repository.listVersions(suiteCode);
        versions.stream()
                .filter(row -> "PUBLISHED".equals(row.status()))
                .map(SuiteArtifactRepository.VersionRow::version)
                .max(BundleValidationService::compare)
                .ifPresent(latest -> {
                    try {
                        if (SemVer.parse(version).compareTo(SemVer.parse(latest)) < 0) {
                            errors.add(error("FL130103", "suite.version",
                                    "新版本 " + version + " 低于已发布版本 " + latest
                                            + "，版本号只增不改"));
                        }
                    } catch (RuntimeException ignored) {
                        // 格式问题已在 SCHEMA 阶段拦截
                    }
                });

        Set<String> currentMenus = new LinkedHashSet<>();
        manifest.path("contents").path("menus").forEach(menu -> currentMenus.add(
                menu.path("menuId").asText()));
        Optional<String> previous = versions.stream()
                .map(SuiteArtifactRepository.VersionRow::version)
                .filter(item -> compare(item, version) < 0)
                .max(BundleValidationService::compare);
        if (previous.isPresent()) {
            Set<String> previousMenus = new LinkedHashSet<>(
                    repository.objectKeys(suiteCode, previous.get(), "MENU"));
            Set<String> olderMenus = new LinkedHashSet<>();
            versions.stream()
                    .map(SuiteArtifactRepository.VersionRow::version)
                    .filter(item -> compare(item, previous.get()) < 0)
                    .forEach(item -> olderMenus.addAll(repository.objectKeys(suiteCode, item, "MENU")));
            for (String menuId : currentMenus) {
                if (olderMenus.contains(menuId) && !previousMenus.contains(menuId)) {
                    errors.add(error("FL130103", "contents.menus",
                            "菜单 ID 在历史版本删除后复用：" + menuId));
                }
            }
        }

        for (JsonNode menu : manifest.path("contents").path("menus")) {
            String permission = menu.path("permission").asText(null);
            if (permission != null && !permission.isBlank() && !catalog.hasPermission(permission)) {
                errors.add(error("FL130103", "contents.menus.permission",
                        "菜单引用未登记权限点（禁止新增权限点）：" + permission));
            }
        }
        for (JsonNode role : manifest.path("contents").path("roles")) {
            String roleCode = role.path("roleCode").asText(null);
            if (roleCode != null && !catalog.hasRole(roleCode)) {
                errors.add(error("FL130103", "contents.roles.roleCode",
                        "角色码未在平台登记，需白名单：" + roleCode));
            }
            for (JsonNode permission : role.path("permissions")) {
                if (!catalog.hasPermission(permission.asText())) {
                    errors.add(error("FL130103", "contents.roles.permissions",
                            "角色引用未登记权限点（禁止新增权限点）：" + permission.asText()));
                }
            }
        }
        Set<String> flagKeys = new LinkedHashSet<>();
        for (JsonNode flag : manifest.path("contents").path("featureFlags")) {
            String key = flag.path("flagKey").asText("");
            if (!flagKeys.add(key)) {
                errors.add(error("FL130103", "contents.featureFlags",
                        "功能开关重复：" + key));
            }
            boolean namespaced = key.startsWith("suite.") || key.startsWith("unit.")
                    || key.startsWith(suiteCode + ".");
            if (!namespaced) {
                errors.add(error("FL130103", "contents.featureFlags.flagKey",
                        "功能开关必须使用 suite./unit./" + suiteCode + ". 命名空间：" + key));
            }
        }
        Map<String, Integer> masterDataKeys = new LinkedHashMap<>();
        Map<String, Integer> applyOrders = new LinkedHashMap<>();
        for (JsonNode row : manifest.path("contents").path("masterData")) {
            String dataSet = row.path("dataSet").asText("") + "#" + row.path("naturalKey").asText("");
            masterDataKeys.merge(dataSet, 1, Integer::sum);
            String order = row.path("dataSet").asText("") + "@" + row.path("applyOrder").asInt();
            applyOrders.merge(order, 1, Integer::sum);
        }
        masterDataKeys.forEach((key, count) -> {
            if (count > 1) {
                errors.add(error("FL130103", "contents.masterData",
                        "主数据 dataSet + naturalKey 重复：" + key));
            }
        });
        applyOrders.forEach((key, count) -> {
            if (count > 1) {
                errors.add(warning("contents.masterData.applyOrder",
                        "同一数据集存在重复 applyOrder，导入顺序按文件名字典序兜底：" + key));
            }
        });
        return errors;
    }

    /**
     * 处理相关数据，入参依次为manifest 入参、套件编码、版本号。
     *
     * @param manifest manifest 入参
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public UnitDiff unitDiff(JsonNode manifest, String suiteCode, String version) {
        Set<String> current = new LinkedHashSet<>();
        manifest.path("contents").path("units").forEach(unit ->
                current.add(unit.path("unitCode").asText()));
        Optional<String> previous = repository.listVersions(suiteCode).stream()
                .map(SuiteArtifactRepository.VersionRow::version)
                .filter(item -> compare(item, version) < 0)
                .max(BundleValidationService::compare);
        if (previous.isEmpty()) {
            return new UnitDiff(List.copyOf(current), List.of(), List.of());
        }
        Set<String> before = new LinkedHashSet<>(
                repository.objectKeys(suiteCode, previous.get(), "UNIT"));
        List<String> added = current.stream().filter(item -> !before.contains(item)).toList();
        List<String> removed = before.stream().filter(item -> !current.contains(item)).toList();
        return new UnitDiff(added, removed, List.of());
    }

    private static int compare(String left, String right) {
        try {
            return SemVer.parse(left).compareTo(SemVer.parse(right));
        } catch (RuntimeException ex) {
            return left.compareTo(right);
        }
    }

    private static ValidationError error(String code, String path, String message) {
        return new ValidationError(code, path, message, "ERROR");
    }

    private static ValidationError warning(String path, String message) {
        return new ValidationError("FL130101", path, message, "WARNING");
    }
}
