package com.fenglin.cloud.tenant.customization;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 套件目录投影仓储（fl_mid_tenant.suite_catalog_projection，any-01 §2.1 V125）。
 */
@Repository
public class SuiteCatalogProjectionRepository {

    private final JdbcTemplate jdbc;

    public SuiteCatalogProjectionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 投影记录，作为租户平台域内部传递的数据载体。
     */
    public record ProjectionRow(String suiteCode, String version, String manifestJson,
                                String configSchemaJson, String checksum, String signatureKeyId,
                                String status, String replacement, Instant syncedAt) {
    }

    /**
     * 查询相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Optional<ProjectionRow> find(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                               signature_key_id, status, replacement, synced_at
                          FROM suite_catalog_projection
                         WHERE suite_code = ? AND version = ?
                        """, mapper(), suiteCode, version).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为套件编码。
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public Optional<ProjectionRow> latestPublished(String suiteCode) {
        return jdbc.query("""
                        SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                               signature_key_id, status, replacement, synced_at
                          FROM suite_catalog_projection
                         WHERE suite_code = ? AND status IN ('PUBLISHED', 'DEPRECATED')
                         ORDER BY synced_at DESC
                        """, mapper(), suiteCode).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为套件编码。
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public List<ProjectionRow> list(String suiteCode) {
        return jdbc.query("""
                SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                       signature_key_id, status, replacement, synced_at
                  FROM suite_catalog_projection WHERE suite_code = ? ORDER BY synced_at
                """, mapper(), suiteCode);
    }

    /**
     * 查询相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Optional<String> findStatus(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT status FROM suite_catalog_projection
                         WHERE suite_code = ? AND version = ?
                        """, (rs, i) -> rs.getString("status"), suiteCode, version)
                .stream().findFirst();
    }

    /**
     * 保存相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void upsert(ProjectionRow row) {
        int updated = jdbc.update("""
                UPDATE suite_catalog_projection
                   SET manifest_json = ?, config_schema_json = ?, checksum = ?,
                       signature_key_id = ?, status = ?, replacement = ?, synced_at = ?
                 WHERE suite_code = ? AND version = ?
                """, row.manifestJson(), row.configSchemaJson(), row.checksum(),
                row.signatureKeyId(), row.status(), row.replacement(),
                Timestamp.from(row.syncedAt()), row.suiteCode(), row.version());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO suite_catalog_projection (suite_code, version, manifest_json,
                        config_schema_json, checksum, signature_key_id, status, replacement,
                        synced_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.suiteCode(), row.version(), row.manifestJson(), row.configSchemaJson(),
                    row.checksum(), row.signatureKeyId(), row.status(), row.replacement(),
                    Timestamp.from(row.syncedAt()));
        }
    }

    private static RowMapper<ProjectionRow> mapper() {
        return (rs, i) -> new ProjectionRow(rs.getString("suite_code"), rs.getString("version"),
                rs.getString("manifest_json"), rs.getString("config_schema_json"),
                rs.getString("checksum"), rs.getString("signature_key_id"),
                rs.getString("status"), rs.getString("replacement"),
                toInstant(rs.getTimestamp("synced_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
