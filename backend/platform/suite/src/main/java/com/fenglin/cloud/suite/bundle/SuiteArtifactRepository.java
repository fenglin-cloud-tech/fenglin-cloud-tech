package com.fenglin.cloud.suite.bundle;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 制品库仓储：套件、版本、内容对象、上传、导入任务、试装结果。
 */
@Repository
public class SuiteArtifactRepository {

    private final JdbcTemplate jdbc;

    public SuiteArtifactRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 套件包记录，作为套件域内部传递的数据载体。
     */
    public record BundleRow(String suiteCode, String suiteName, String industryCode,
                            String publisherId, String status, String latestVersion,
                            String visibility, String description, Instant createdAt,
                            Instant updatedAt) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record VersionRow(String suiteCode, String version, String channel, String status,
                             String manifestJson, String configSchemaJson, String checksum,
                             String artifactSha256, String signatureKeyId, String signatureAlgorithm,
                             String signatureValue, String artifactPath, long artifactSize,
                             String minPlatformVersion, String maxPlatformVersion, int unitCount,
                             int menuCount, String importId, Instant publishedAt,
                             String publishedBy, Instant recalledAt, Instant createdAt) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record UploadRow(String uploadId, String fileName, long sizeBytes, String sha256,
                            String storedPath, String status, String createdBy, Instant createdAt,
                            Instant expiresAt) {
    }

    /**
     * 导入记录，作为套件域内部传递的数据载体。
     */
    public record ImportRow(String importId, String uploadId, String suiteCode, String version,
                            String channel, String status, String dryRunTenantId,
                            boolean submitForReview, String stagesJson, String reportJson,
                            String errorJson, String createdBy, Instant startedAt,
                            Instant finishedAt) {
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record DryRunRow(String dryRunId, String suiteCode, String version, String tenantId,
                            String status, String stepsJson, String menuPreviewJson,
                            Instant createdAt, Instant finishedAt) {
    }

    // ---------------------------------------------------------------- suite_bundle

    /**
     * 保存套件包，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void upsertBundle(BundleRow row) {
        int updated = jdbc.update("""
                UPDATE suite_bundle SET suite_name = ?, industry_code = ?, publisher_id = ?,
                    status = ?, latest_version = ?, visibility = ?, description = ?, updated_at = ?
                 WHERE suite_code = ?
                """, row.suiteName(), row.industryCode(), row.publisherId(), row.status(),
                row.latestVersion(), row.visibility(), row.description(),
                Timestamp.from(row.updatedAt()), row.suiteCode());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO suite_bundle (suite_code, suite_name, industry_code, publisher_id,
                        status, latest_version, visibility, description, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.suiteCode(), row.suiteName(), row.industryCode(), row.publisherId(),
                    row.status(), row.latestVersion(), row.visibility(), row.description(),
                    Timestamp.from(row.createdAt()), Timestamp.from(row.updatedAt()));
        }
    }

    /**
     * 查询套件包，入参依次为套件编码。
     *
     * @param suiteCode 套件编码
     *
     * @return 套件包
     */
    public Optional<BundleRow> findBundle(String suiteCode) {
        return jdbc.query("""
                        SELECT suite_code, suite_name, industry_code, publisher_id, status,
                               latest_version, visibility, description, created_at, updated_at
                          FROM suite_bundle WHERE suite_code = ?
                        """, bundleMapper(), suiteCode).stream().findFirst();
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    public List<BundleRow> listBundles() {
        return jdbc.query("""
                SELECT suite_code, suite_name, industry_code, publisher_id, status,
                       latest_version, visibility, description, created_at, updated_at
                  FROM suite_bundle ORDER BY suite_code
                """, bundleMapper());
    }

    /**
     * 更新相关数据，入参依次为套件编码、latestVersion 入参、updatedAt 入参。
     *
     * @param suiteCode 套件编码
     *
     * @param latestVersion latestVersion 入参
     *
     * @param updatedAt updatedAt 入参
     */
    public void updateLatest(String suiteCode, String latestVersion, Instant updatedAt) {
        jdbc.update("UPDATE suite_bundle SET latest_version = ?, updated_at = ?"
                + " WHERE suite_code = ?", latestVersion, Timestamp.from(updatedAt), suiteCode);
    }

    // ---------------------------------------------------------------- suite_bundle_version

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertVersion(VersionRow row) {
        jdbc.update("""
                INSERT INTO suite_bundle_version (suite_code, version, channel, status,
                    manifest_json, config_schema_json, checksum, artifact_sha256,
                    signature_key_id, signature_algorithm, signature_value, artifact_path,
                    artifact_size, min_platform_version, max_platform_version, unit_count,
                    menu_count, import_id, published_at, published_by, recalled_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.suiteCode(), row.version(), row.channel(), row.status(),
                row.manifestJson(), row.configSchemaJson(), row.checksum(), row.artifactSha256(),
                row.signatureKeyId(),
                row.signatureAlgorithm(), row.signatureValue(), row.artifactPath(),
                row.artifactSize(), row.minPlatformVersion(), row.maxPlatformVersion(),
                row.unitCount(), row.menuCount(), row.importId(), timestamp(row.publishedAt()),
                row.publishedBy(), timestamp(row.recalledAt()), timestamp(row.createdAt()));
    }

    public void updateVersionStatus(String suiteCode, String version, String status,
                                    Instant publishedAt, String publishedBy, Instant recalledAt) {
        jdbc.update("""
                UPDATE suite_bundle_version
                   SET status = ?, published_at = COALESCE(?, published_at),
                       published_by = COALESCE(?, published_by),
                       recalled_at = COALESCE(?, recalled_at)
                 WHERE suite_code = ? AND version = ?
                """, status, timestamp(publishedAt), publishedBy, timestamp(recalledAt),
                suiteCode, version);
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
    public Optional<VersionRow> findVersion(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT suite_code, version, channel, status, manifest_json,
                               config_schema_json, checksum, artifact_sha256, signature_key_id,
                               signature_algorithm,
                               signature_value, artifact_path, artifact_size, min_platform_version,
                               max_platform_version, unit_count, menu_count, import_id,
                               published_at, published_by, recalled_at, created_at
                          FROM suite_bundle_version
                         WHERE suite_code = ? AND version = ?
                        """, versionMapper(), suiteCode, version).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为套件编码。
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public List<VersionRow> listVersions(String suiteCode) {
        return jdbc.query("""
                SELECT suite_code, version, channel, status, manifest_json, config_schema_json,
                       checksum, artifact_sha256, signature_key_id, signature_algorithm,
                       signature_value,
                       artifact_path, artifact_size, min_platform_version, max_platform_version,
                       unit_count, menu_count, import_id, published_at, published_by, recalled_at,
                       created_at
                  FROM suite_bundle_version WHERE suite_code = ? ORDER BY created_at
                """, versionMapper(), suiteCode);
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    public List<VersionRow> listPublishedVersions() {
        return jdbc.query("""
                SELECT suite_code, version, channel, status, manifest_json, config_schema_json,
                       checksum, artifact_sha256, signature_key_id, signature_algorithm,
                       signature_value,
                       artifact_path, artifact_size, min_platform_version, max_platform_version,
                       unit_count, menu_count, import_id, published_at, published_by, recalled_at,
                       created_at
                  FROM suite_bundle_version WHERE status IN ('PUBLISHED', 'DEPRECATED', 'REVOKED')
                """, versionMapper());
    }

    // ---------------------------------------------------------------- suite_bundle_object

    /**
     * 删除相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     */
    public void deleteObjects(String suiteCode, String version) {
        jdbc.update("DELETE FROM suite_bundle_object WHERE suite_code = ? AND version = ?",
                suiteCode, version);
    }

    public void insertObject(String suiteCode, String version, String objectType, String objectKey,
                             String payloadJson) {
        jdbc.update("""
                INSERT INTO suite_bundle_object (suite_code, version, object_type, object_key,
                    payload_json, checksum)
                VALUES (?, ?, ?, ?, ?, ?)
                """, suiteCode, version, objectType, objectKey, payloadJson,
                Jcs.sha256Hex(payloadJson));
    }

    /**
     * 处理相关数据，入参依次为套件编码、版本号、objectType 入参。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @param objectType objectType 入参
     *
     * @return 相关数据
     */
    public List<String> objectKeys(String suiteCode, String version, String objectType) {
        return jdbc.queryForList("""
                SELECT object_key FROM suite_bundle_object
                 WHERE suite_code = ? AND version = ? AND object_type = ? ORDER BY object_key
                """, String.class, suiteCode, version, objectType);
    }

    /**
     * 处理密钥，入参依次为套件编码、objectType 入参、密钥。
     *
     * @param suiteCode 套件编码
     *
     * @param objectType objectType 入参
     *
     * @param objectKey 密钥
     *
     * @return 密钥
     */
    public boolean objectKeyExists(String suiteCode, String objectType, String objectKey) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM suite_bundle_object
                 WHERE suite_code = ? AND object_type = ? AND object_key = ?
                """, Integer.class, suiteCode, objectType, objectKey);
        return count != null && count > 0;
    }

    // ---------------------------------------------------------------- suite_upload

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertUpload(UploadRow row) {
        jdbc.update("""
                INSERT INTO suite_upload (upload_id, file_name, size_bytes, sha256, stored_path,
                    status, created_by, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.uploadId(), row.fileName(), row.sizeBytes(), row.sha256(),
                row.storedPath(), row.status(), row.createdBy(), timestamp(row.createdAt()),
                timestamp(row.expiresAt()));
    }

    /**
     * 处理相关数据，入参依次为uploadId 入参、storedPath 入参。
     *
     * @param uploadId uploadId 入参
     *
     * @param storedPath storedPath 入参
     */
    public void markUploaded(String uploadId, String storedPath) {
        jdbc.update("UPDATE suite_upload SET status = 'UPLOADED', stored_path = ?"
                + " WHERE upload_id = ?", storedPath, uploadId);
    }

    /**
     * 查询相关数据，入参依次为uploadId 入参。
     *
     * @param uploadId uploadId 入参
     *
     * @return 相关数据
     */
    public Optional<UploadRow> findUpload(String uploadId) {
        return jdbc.query("""
                        SELECT upload_id, file_name, size_bytes, sha256, stored_path, status,
                               created_by, created_at, expires_at
                          FROM suite_upload WHERE upload_id = ?
                        """, (rs, i) -> new UploadRow(rs.getString("upload_id"),
                        rs.getString("file_name"), rs.getLong("size_bytes"),
                        rs.getString("sha256"), rs.getString("stored_path"),
                        rs.getString("status"), rs.getString("created_by"),
                        instant(rs, "created_at"), instant(rs, "expires_at")),
                uploadId).stream().findFirst();
    }

    // ---------------------------------------------------------------- suite_import_task

    /**
     * 写入导入，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertImport(ImportRow row) {
        jdbc.update("""
                INSERT INTO suite_import_task (import_id, upload_id, suite_code, version, channel,
                    status, dry_run_tenant_id, submit_for_review, stages_json, report_json,
                    error_json, created_by, started_at, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.importId(), row.uploadId(), row.suiteCode(), row.version(), row.channel(),
                row.status(), row.dryRunTenantId(), row.submitForReview(), row.stagesJson(),
                row.reportJson(), row.errorJson(), row.createdBy(), timestamp(row.startedAt()),
                timestamp(row.finishedAt()));
    }

    public void updateImport(String importId, String suiteCode, String version, String status,
                             String stagesJson, String reportJson, String errorJson,
                             Instant finishedAt) {
        jdbc.update("""
                UPDATE suite_import_task
                   SET suite_code = ?, version = ?, status = ?, stages_json = ?, report_json = ?,
                       error_json = ?, finished_at = ?
                 WHERE import_id = ?
                """, suiteCode, version, status, stagesJson, reportJson, errorJson,
                timestamp(finishedAt), importId);
    }

    /**
     * 查询导入，入参依次为导入。
     *
     * @param importId 导入
     *
     * @return 导入
     */
    public Optional<ImportRow> findImport(String importId) {
        return jdbc.query("""
                        SELECT import_id, upload_id, suite_code, version, channel, status,
                               dry_run_tenant_id, submit_for_review, stages_json, report_json,
                               error_json, created_by, started_at, finished_at
                          FROM suite_import_task WHERE import_id = ?
                        """, importMapper(), importId).stream().findFirst();
    }

    // ---------------------------------------------------------------- suite_dry_run

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertDryRun(DryRunRow row) {
        jdbc.update("""
                INSERT INTO suite_dry_run (dry_run_id, suite_code, version, tenant_id, status,
                    steps_json, menu_preview_json, created_at, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.dryRunId(), row.suiteCode(), row.version(), row.tenantId(), row.status(),
                row.stepsJson(), row.menuPreviewJson(), timestamp(row.createdAt()),
                timestamp(row.finishedAt()));
    }

    /**
     * 查询相关数据，入参依次为dryRunId 入参。
     *
     * @param dryRunId dryRunId 入参
     *
     * @return 相关数据
     */
    public Optional<DryRunRow> findDryRun(String dryRunId) {
        return jdbc.query("""
                        SELECT dry_run_id, suite_code, version, tenant_id, status, steps_json,
                               menu_preview_json, created_at, finished_at
                          FROM suite_dry_run WHERE dry_run_id = ?
                        """, (rs, i) -> new DryRunRow(rs.getString("dry_run_id"),
                        rs.getString("suite_code"), rs.getString("version"),
                        rs.getString("tenant_id"), rs.getString("status"),
                        rs.getString("steps_json"), rs.getString("menu_preview_json"),
                        instant(rs, "created_at"), instant(rs, "finished_at")),
                dryRunId).stream().findFirst();
    }

    // ---------------------------------------------------------------- 映射

    private static RowMapper<BundleRow> bundleMapper() {
        return (rs, i) -> new BundleRow(rs.getString("suite_code"), rs.getString("suite_name"),
                rs.getString("industry_code"), rs.getString("publisher_id"),
                rs.getString("status"), rs.getString("latest_version"), rs.getString("visibility"),
                rs.getString("description"), instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static RowMapper<VersionRow> versionMapper() {
        return (rs, i) -> new VersionRow(rs.getString("suite_code"), rs.getString("version"),
                rs.getString("channel"), rs.getString("status"), rs.getString("manifest_json"),
                rs.getString("config_schema_json"), rs.getString("checksum"),
                rs.getString("artifact_sha256"), rs.getString("signature_key_id"), rs.getString("signature_algorithm"),
                rs.getString("signature_value"), rs.getString("artifact_path"),
                rs.getLong("artifact_size"), rs.getString("min_platform_version"),
                rs.getString("max_platform_version"), rs.getInt("unit_count"),
                rs.getInt("menu_count"), rs.getString("import_id"),
                instant(rs, "published_at"), rs.getString("published_by"),
                instant(rs, "recalled_at"), instant(rs, "created_at"));
    }

    private static RowMapper<ImportRow> importMapper() {
        return (rs, i) -> new ImportRow(rs.getString("import_id"), rs.getString("upload_id"),
                rs.getString("suite_code"), rs.getString("version"), rs.getString("channel"),
                rs.getString("status"), rs.getString("dry_run_tenant_id"),
                rs.getBoolean("submit_for_review"), rs.getString("stages_json"),
                rs.getString("report_json"), rs.getString("error_json"),
                rs.getString("created_by"), instant(rs, "started_at"),
                instant(rs, "finished_at"));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
