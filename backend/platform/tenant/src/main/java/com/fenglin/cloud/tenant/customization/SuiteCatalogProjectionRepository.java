package com.fenglin.cloud.tenant.customization;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 套件目录投影仓储（fl_mid_tenant.suite_catalog_projection，any-01 §2.1 V125）。
 */
@Repository
public class SuiteCatalogProjectionRepository {

    private final JdbcTemplate jdbc;

    public SuiteCatalogProjectionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ProjectionRow(String suiteCode, String version, String manifestJson,
                                String configSchemaJson, String checksum, String signatureKeyId,
                                String status, String replacement, Instant syncedAt) {
    }

    public Optional<ProjectionRow> find(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                               signature_key_id, status, replacement, synced_at
                          FROM suite_catalog_projection
                         WHERE suite_code = ? AND version = ?
                        """, mapper(), suiteCode, version).stream().findFirst();
    }

    public Optional<ProjectionRow> latestPublished(String suiteCode) {
        return jdbc.query("""
                        SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                               signature_key_id, status, replacement, synced_at
                          FROM suite_catalog_projection
                         WHERE suite_code = ? AND status IN ('PUBLISHED', 'DEPRECATED')
                         ORDER BY synced_at DESC
                        """, mapper(), suiteCode).stream().findFirst();
    }

    public List<ProjectionRow> list(String suiteCode) {
        return jdbc.query("""
                SELECT suite_code, version, manifest_json, config_schema_json, checksum,
                       signature_key_id, status, replacement, synced_at
                  FROM suite_catalog_projection WHERE suite_code = ? ORDER BY synced_at
                """, mapper(), suiteCode);
    }

    public Optional<String> findStatus(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT status FROM suite_catalog_projection
                         WHERE suite_code = ? AND version = ?
                        """, (rs, i) -> rs.getString("status"), suiteCode, version)
                .stream().findFirst();
    }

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
