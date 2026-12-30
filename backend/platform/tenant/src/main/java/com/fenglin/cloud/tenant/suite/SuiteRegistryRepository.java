package com.fenglin.cloud.tenant.suite;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 套件定义表写入：启动加载时把 YAML 内容镜像为平台级定义记录。
 * 同一 {@code suiteCode+version} 重复加载按内容覆盖（内容包替换场景），其它版本保持只读。
 */
@Repository
public class SuiteRegistryRepository {

    private final JdbcTemplate jdbc;

    public SuiteRegistryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 保存相关数据，入参依次为definition 入参。
     *
     * @param definition definition 入参
     */
    @Transactional
    public void save(SuiteDefinition definition) {
        Timestamp now = Timestamp.from(Instant.now());
        String manifest = SuiteJson.canonical(SuiteCatalogLoader.manifestOf(definition));
        int updated = jdbc.update("""
                        UPDATE suite_package SET suite_name = ?, industry_code = ?, vendor = ?,
                               latest_version = ?, description = ?, min_platform_version = ?,
                               source_path = ?, updated_by = 'suite-loader', updated_at = ?
                        WHERE suite_code = ?
                        """,
                definition.suiteName(), definition.industryCode(), definition.vendor(),
                definition.version(), definition.description(), definition.minPlatformVersion(),
                definition.sourcePath(), now, definition.suiteCode());
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO suite_package (suite_code, suite_name, industry_code, vendor,
                                status, latest_version, description, min_platform_version,
                                source_path, created_by, created_at, updated_by, updated_at)
                            VALUES (?, ?, ?, ?, 'PUBLISHED', ?, ?, ?, ?, 'suite-loader', ?, 'suite-loader', ?)
                            """,
                    definition.suiteCode(), definition.suiteName(), definition.industryCode(),
                    definition.vendor(), definition.version(), definition.description(),
                    definition.minPlatformVersion(), definition.sourcePath(), now, now);
        }

        int versionUpdated = jdbc.update("""
                        UPDATE suite_package_version SET manifest_json = ?, checksum = ?,
                               status = 'PUBLISHED', published_at = COALESCE(published_at, ?),
                               published_by = COALESCE(published_by, 'suite-loader')
                        WHERE suite_code = ? AND version = ?
                        """,
                manifest, definition.checksum(), now,
                definition.suiteCode(), definition.version());
        if (versionUpdated == 0) {
            jdbc.update("""
                            INSERT INTO suite_package_version (suite_code, version, manifest_json,
                                checksum, status, published_at, published_by, created_at)
                            VALUES (?, ?, ?, ?, 'PUBLISHED', ?, 'suite-loader', ?)
                            """,
                    definition.suiteCode(), definition.version(), manifest,
                    definition.checksum(), now, now);
        }

        jdbc.update("DELETE FROM suite_unit WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.Unit unit : definition.units()) {
            jdbc.update("""
                            INSERT INTO suite_unit (suite_code, version, unit_code, unit_name,
                                app_ids, required, default_enabled, config_json, sort_order)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), unit.unitCode(),
                    unit.unitName(), SuiteJson.canonical(unit.appIds()), unit.required(),
                    unit.defaultEnabled(), SuiteJson.canonical(unit.config()), unit.sortOrder());
        }

        jdbc.update("DELETE FROM suite_menu WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.Menu menu : definition.menus()) {
            jdbc.update("""
                            INSERT INTO suite_menu (suite_code, version, menu_id, parent_id, name,
                                app_id, entry_path, permission_code, feature_flag, sort_order)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), menu.menuId(), menu.parentId(),
                    menu.name(), menu.appId(), menu.entryPath(), menu.permissionCode(),
                    menu.featureFlag(), menu.sortOrder());
        }

        jdbc.update("DELETE FROM suite_role_template WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.Role role : definition.roles()) {
            jdbc.update("""
                            INSERT INTO suite_role_template (suite_code, version, role_code,
                                role_name, role_type, permissions_json, data_scope_json, description)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), role.roleCode(),
                    role.roleName(), role.roleType(), SuiteJson.canonical(role.permissions()),
                    SuiteJson.canonical(role.dataScope()), role.description());
        }

        jdbc.update("DELETE FROM suite_kpi_template WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.Kpi kpi : definition.kpis()) {
            jdbc.update("""
                            INSERT INTO suite_kpi_template (suite_code, version, kpi_code, name,
                                formula, dataset_code, dimensions_json, target_json, permission_code)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), kpi.kpiCode(), kpi.name(),
                    kpi.formula(), kpi.datasetCode(), SuiteJson.canonical(kpi.dimensions()),
                    SuiteJson.canonical(kpi.target()), kpi.permissionCode());
        }

        jdbc.update("DELETE FROM suite_master_data WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.MasterData row : definition.masterData()) {
            jdbc.update("""
                            INSERT INTO suite_master_data (suite_code, version, data_set,
                                natural_key, row_json, owner_domain, apply_order)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), row.dataSet(),
                    row.naturalKey(), SuiteJson.canonical(row.row()), row.ownerDomain(),
                    row.applyOrder());
        }

        jdbc.update("DELETE FROM suite_sample_document WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.SampleDocument document : definition.sampleDocuments()) {
            jdbc.update("""
                            INSERT INTO suite_sample_document (suite_code, version, doc_type,
                                sample_code, unit_code, doc_json, scenario)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), document.docType(),
                    document.sampleCode(), document.unitCode(),
                    SuiteJson.canonical(document.document()), document.scenario());
        }

        jdbc.update("DELETE FROM suite_feature_flag WHERE suite_code = ? AND version = ?",
                definition.suiteCode(), definition.version());
        for (SuiteDefinition.FeatureFlag flag : definition.featureFlags()) {
            jdbc.update("""
                            INSERT INTO suite_feature_flag (suite_code, version, flag_key,
                                default_value, value_type, unit_code, description)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """,
                    definition.suiteCode(), definition.version(), flag.flagKey(),
                    flag.defaultValue(), flag.valueType(), flag.unitCode(), flag.description());
        }
    }
}
