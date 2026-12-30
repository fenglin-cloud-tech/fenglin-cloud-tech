package com.fenglin.cloud.tenant.suite;

import java.util.List;
import java.util.Map;

/**
 * 套件版本定义（不可变快照）。由 {@code industry-suites/<suite>/suite.yaml} 与配套
 * {@code menus.yaml / roles.yaml / kpis.yaml / master-data/*} 解析得到。
 */
public record SuiteDefinition(
                              String suiteCode,
                              String suiteName,
                              String industryCode,
                              String version,
                              String description,
                              String vendor,
                              String minPlatformVersion,
                              String status,
                              String sourcePath,
                              String checksum,
                              List<Unit> units,
                              List<Menu> menus,
                              List<Role> roles,
                              List<Kpi> kpis,
                              List<MasterData> masterData,
                              List<SampleDocument> sampleDocuments,
                              List<FeatureFlag> featureFlags) {

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Unit(String unitCode, String unitName, List<String> appIds,
                       boolean required, boolean defaultEnabled,
                       Map<String, Object> config, int sortOrder,
                       String domain, String officialCode, String entryPath,
                       List<String> permissions) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Menu(String menuId, String parentId, String name, String appId,
                       String entryPath, String permissionCode, String featureFlag,
                       int sortOrder) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Role(String roleCode, String roleName, String roleType,
                       List<String> permissions, Map<String, Object> dataScope,
                       String description) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Kpi(String kpiCode, String name, String formula, String datasetCode,
                      List<String> dimensions, Map<String, Object> target,
                      String permissionCode) {
    }

    /**
     * 主数据数据记录，作为租户平台域内部传递的数据载体。
     */
    public record MasterData(String dataSet, String naturalKey, String ownerDomain,
                             Map<String, Object> row, int applyOrder) {
    }

    /**
     * 文档记录，作为租户平台域内部传递的数据载体。
     */
    public record SampleDocument(String docType, String sampleCode, String unitCode,
                                 Map<String, Object> document, String scenario) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record FeatureFlag(String flagKey, String defaultValue, String valueType,
                              String unitCode, String description) {
    }

    public List<String> unitCodes() {
        return units.stream().map(Unit::unitCode).toList();
    }

    public List<String> requiredUnitCodes() {
        return units.stream().filter(Unit::required).map(Unit::unitCode).toList();
    }

    public List<String> appIds() {
        return units.stream().flatMap(unit -> unit.appIds().stream()).distinct().toList();
    }

    /**
     * 处理相关数据，入参依次为编码。
     *
     * @param unitCode 编码
     *
     * @return 相关数据
     */
    public Unit unit(String unitCode) {
        return units.stream().filter(unit -> unit.unitCode().equals(unitCode))
                .findFirst().orElse(null);
    }
}
