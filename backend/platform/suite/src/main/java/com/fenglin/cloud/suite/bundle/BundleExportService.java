package com.fenglin.cloud.suite.bundle;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ExportRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ExportView;

/**
 * 制品导出（设计 01 §4.4）：标准导出复用原签名；私有导出合并租户覆盖后由平台重签名。
 * 产物落存储，下载 URL 24 小时有效，下载行为写审计。
 */
@Service
public class BundleExportService {

    private static final Logger log = LoggerFactory.getLogger(BundleExportService.class);

    private final JdbcTemplate jdbc;
    private final SuiteArtifactRepository repository;
    private final BundleLifecycleService lifecycle;
    private final SuiteStorage storage;
    private final SuiteFactoryProperties properties;
    private final ArtifactCrypto crypto;
    private final TenantOverrideClient overrideClient;
    private final SuiteIdempotencyRepository idempotency;
    private final AuditClient auditClient;
    private final ThreadPoolTaskExecutor executor;

    public BundleExportService(JdbcTemplate jdbc, SuiteArtifactRepository repository,
                               BundleLifecycleService lifecycle, SuiteStorage storage,
                               SuiteFactoryProperties properties, ArtifactCrypto crypto,
                               TenantOverrideClient overrideClient,
                               SuiteIdempotencyRepository idempotency,
                               AuditClient auditClient,
                               @Qualifier("suiteImportExecutor") ThreadPoolTaskExecutor executor) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.lifecycle = lifecycle;
        this.storage = storage;
        this.properties = properties;
        this.crypto = crypto;
        this.overrideClient = overrideClient;
        this.idempotency = idempotency;
        this.auditClient = auditClient;
        this.executor = executor;
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record ExportRow(String exportId, String suiteCode, String version, String tenantId,
                            String mode, boolean includeMasterData, boolean includeSamples,
                            boolean sign, String status, String artifactPath, String sha256,
                            Instant expiresAt, String createdBy, Instant createdAt,
                            Instant finishedAt, String error) {
    }

    public ExportView export(String suiteCode, String version, ExportRequest request,
                             String idempotencyKey) {
        lifecycle.requireVersion(suiteCode, version);
        String tenantId = request == null ? null : blankToNull(request.tenantId());
        boolean includeMasterData = request == null || request.includeMasterData() == null
                || Boolean.TRUE.equals(request.includeMasterData());
        boolean includeSamples = request != null && Boolean.TRUE.equals(request.includeSamples());
        boolean sign = request == null || request.sign() == null
                || Boolean.TRUE.equals(request.sign());
        String mode = tenantId == null ? "STANDARD" : "PRIVATE";
        String hash = Jcs.sha256Hex(Jcs.canonicalize(Map.of("suiteCode", suiteCode,
                "version", version, "tenantId", tenantId == null ? "" : tenantId,
                "mode", mode, "includeMasterData", includeMasterData,
                "includeSamples", includeSamples, "sign", sign)));
        Optional<SuiteIdempotencyRepository.Record> existing =
                idempotency.begin(null, "suite-export", idempotencyKey, hash);
        if (existing.isPresent()) {
            String resourceId = existing.get().resourceId();
            if (resourceId == null || resourceId.isBlank()) {
                throw SuiteFactoryErrors.conflict("导出任务正在处理中，请稍后查询");
            }
            return find(resourceId).map(this::view)
                    .orElseThrow(() -> SuiteFactoryErrors.conflict("幂等记录指向的导出任务已不存在"));
        }
        String exportId = "exp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        jdbc.update("""
                INSERT INTO suite_export_task (export_id, suite_code, version, tenant_id, mode,
                    include_master_data, include_samples, sign, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                """, exportId, suiteCode, version, tenantId, mode, includeMasterData,
                includeSamples, sign, TenantContext.userId(), Timestamp.from(Instant.now()));
        idempotency.complete(null, "suite-export", idempotencyKey, exportId, "ACCEPTED");
        try {
            if ("SYNC".equalsIgnoreCase(properties.getImport().getMode())) {
                execute(exportId);
            } else {
                executor.execute(() -> execute(exportId));
            }
        } catch (RejectedExecutionException ex) {
            markFailed(exportId, "导出并发达上限");
            throw SuiteFactoryErrors.tooManyRequests("导出并发达上限，请稍后重试");
        }
        return find(exportId).map(this::view).orElseThrow();
    }

    /**
     * 执行相关数据，入参依次为exportId 入参。
     *
     * @param exportId exportId 入参
     */
    public void execute(String exportId) {
        ExportRow row = find(exportId)
                .orElseThrow(() -> new IllegalStateException("导出任务不存在：" + exportId));
        try {
            SuiteArtifactRepository.VersionRow version = lifecycle.requireVersion(
                    row.suiteCode(), row.version());
            FlSuiteArchive.Archive archive = lifecycle.readArchive(version);
            Map<String, byte[]> payload = new LinkedHashMap<>();
            for (String path : archive.payloadPaths()) {
                payload.put(path, archive.file(path));
            }
            boolean unchanged = row.tenantId() == null && row.includeMasterData()
                    && row.includeSamples();
            byte[] output;
            if (row.sign() && unchanged) {
                // 标准导出：制品原样，复用原签名。
                output = storage.read(Path.of(version.artifactPath()));
            } else {
                Map<String, Object> overrides = row.tenantId() == null ? null
                        : overrideClient.overrides(row.tenantId(), row.suiteCode(), row.version());
                FlSuiteWriter.Signer signer = null;
                if (row.sign()) {
                    SuiteFactoryProperties.ExportSigning signing = properties.getExportSigning();
                    if (signing.getKeyId() == null || signing.getKeyId().isBlank()
                            || signing.getPrivateKey() == null || signing.getPrivateKey().isBlank()) {
                        throw SuiteFactoryErrors.signatureInvalid(
                                "重签名导出需要配置导出签名密钥（fl.suite.export-signing.*）");
                    }
                    signer = new FlSuiteWriter.Signer(signing.getAlgorithm(), signing.getKeyId(),
                            signing.getPrivateKey());
                }
                output = FlSuiteWriter.write(archive.manifest(), payload,
                        row.includeMasterData(), row.includeSamples(), overrides, row.sign(),
                        signer, crypto);
            }
            String sha256 = Jcs.sha256Hex(output);
            Path path = storage.writeExport(exportId, output);
            Instant expiresAt = Instant.now().plusSeconds(properties.getExportTtlSeconds());
            jdbc.update("""
                    UPDATE suite_export_task SET status = 'SUCCEEDED', artifact_path = ?,
                        sha256 = ?, expires_at = ?, finished_at = ? WHERE export_id = ?
                    """, path.toString(), sha256, Timestamp.from(expiresAt),
                    Timestamp.from(Instant.now()), exportId);
            auditClient.record(new AuditEvent(null, null, TenantContext.userId(),
                    TenantContext.userName(), TenantContext.clientId(), "SUITE_EXPORT",
                    "suite_bundle", row.suiteCode() + "@" + row.version(), "SUCCESS",
                    "导出套件包：mode=" + row.mode() + "，tenantId=" + row.tenantId()
                            + "，sha256=" + sha256, TenantContext.requestId(), null,
                    Instant.now()));
        } catch (RuntimeException ex) {
            log.warn("套件导出失败：{}，原因={}", exportId, ex.getMessage());
            markFailed(exportId, ex.getMessage());
        }
    }

    /**
     * 下载相关数据，入参依次为exportId 入参。
     *
     * @param exportId exportId 入参
     *
     * @return 相关数据
     */
    public byte[] download(String exportId) {
        ExportRow row = find(exportId)
                .orElseThrow(() -> ApiException.notFound("导出任务不存在：" + exportId));
        if (!"SUCCEEDED".equals(row.status()) || row.artifactPath() == null) {
            throw SuiteFactoryErrors.conflict("导出尚未完成：" + row.status());
        }
        if (row.expiresAt() != null && row.expiresAt().isBefore(Instant.now())) {
            throw SuiteFactoryErrors.conflict("下载 URL 已过期（有效期 24 小时）");
        }
        auditClient.record(AuditEvent.of("SUITE_EXPORT_DOWNLOAD", "suite_bundle",
                row.suiteCode() + "@" + row.version(),
                "SUCCESS", "导出包下载：exportId=" + exportId));
        return storage.read(Path.of(row.artifactPath()));
    }

    /**
     * 查询相关数据，入参依次为exportId 入参。
     *
     * @param exportId exportId 入参
     *
     * @return 相关数据
     */
    public Optional<ExportRow> find(String exportId) {
        return jdbc.query("""
                        SELECT export_id, suite_code, version, tenant_id, mode,
                               include_master_data, include_samples, sign, status, artifact_path,
                               sha256, expires_at, created_by, created_at, finished_at, error
                          FROM suite_export_task WHERE export_id = ?
                        """,
                (rs, i) -> new ExportRow(rs.getString("export_id"), rs.getString("suite_code"),
                        rs.getString("version"), rs.getString("tenant_id"), rs.getString("mode"),
                        rs.getBoolean("include_master_data"), rs.getBoolean("include_samples"),
                        rs.getBoolean("sign"), rs.getString("status"),
                        rs.getString("artifact_path"), rs.getString("sha256"),
                        toInstant(rs.getTimestamp("expires_at")), rs.getString("created_by"),
                        toInstant(rs.getTimestamp("created_at")),
                        toInstant(rs.getTimestamp("finished_at")), rs.getString("error")),
                exportId).stream().findFirst();
    }

    private ExportView view(ExportRow row) {
        String downloadUrl = "SUCCEEDED".equals(row.status())
                ? properties.getPublicBaseUrl() + "/api/admin/suite-bundles/exports/"
                + row.exportId() + "/download"
                : null;
        return new ExportView(row.exportId(), row.status(), downloadUrl, row.sha256(),
                row.expiresAt() == null ? null : row.expiresAt().toString());
    }

    private void markFailed(String exportId, String message) {
        jdbc.update("""
                UPDATE suite_export_task SET status = 'FAILED', error = ?, finished_at = ?
                 WHERE export_id = ?
                """, message == null ? "" : message.substring(0, Math.min(message.length(), 900)),
                Timestamp.from(Instant.now()), exportId);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
