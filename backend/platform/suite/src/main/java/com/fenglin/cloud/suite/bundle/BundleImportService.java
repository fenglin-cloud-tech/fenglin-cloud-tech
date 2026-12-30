package com.fenglin.cloud.suite.bundle;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DryRunView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ImportRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ImportTaskView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.StageView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UnitDiff;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationError;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationReport;
import com.fenglin.cloud.suite.market.MarketRepository;

/**
 * 套件导入流水线（设计 01 §4.1）：FORMAT → SIGNATURE → SCHEMA → DEPENDENCY → CONFLICT → SANDBOX。
 * 任一步失败即终止，逐段落 stages_json 供前端按步展示；成功仅代表「可发布」，不自动上架。
 */
@Service
public class BundleImportService {

    private static final Logger log = LoggerFactory.getLogger(BundleImportService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> STAGES = List.of("FORMAT", "SIGNATURE", "SCHEMA",
            "DEPENDENCY", "CONFLICT", "SANDBOX");

    private final SuiteFactoryProperties properties;
    private final SuiteArtifactRepository repository;
    private final MarketRepository marketRepository;
    private final SuiteStorage storage;
    private final ManifestValidator manifestValidator;
    private final BundleValidationService validationService;
    private final ArtifactCrypto crypto;
    private final DryRunService dryRunService;
    private final SuiteIdempotencyRepository idempotency;
    private final ThreadPoolTaskExecutor executor;

    public BundleImportService(SuiteFactoryProperties properties,
                               SuiteArtifactRepository repository,
                               MarketRepository marketRepository,
                               SuiteStorage storage,
                               ManifestValidator manifestValidator,
                               BundleValidationService validationService,
                               ArtifactCrypto crypto,
                               DryRunService dryRunService,
                               SuiteIdempotencyRepository idempotency,
                               @Qualifier("suiteImportExecutor")
                               ThreadPoolTaskExecutor executor) {
        this.properties = properties;
        this.repository = repository;
        this.marketRepository = marketRepository;
        this.storage = storage;
        this.manifestValidator = manifestValidator;
        this.validationService = validationService;
        this.crypto = crypto;
        this.dryRunService = dryRunService;
        this.idempotency = idempotency;
        this.executor = executor;
    }

    // ---------------------------------------------------------------- 入口

    /**
     * 启动相关数据，入参依次为请求体、幂等密钥。
     *
     * @param request 请求体
     *
     * @param idempotencyKey 幂等密钥
     *
     * @return 相关数据
     */
    public ImportTaskView start(ImportRequest request, String idempotencyKey) {
        if (request == null || request.uploadId() == null || request.uploadId().isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("缺少 uploadId");
        }
        String channel = request.channel() == null || request.channel().isBlank()
                ? "GA" : request.channel().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("GA", "BETA", "INTERNAL").contains(channel)) {
            throw SuiteFactoryErrors.manifestInvalid("通道非法：" + channel);
        }
        SuiteArtifactRepository.UploadRow upload = repository.findUpload(request.uploadId())
                .orElseThrow(() -> ApiException.notFound("上传记录不存在：" + request.uploadId()));
        if (!"UPLOADED".equals(upload.status())) {
            throw SuiteFactoryErrors.conflict("上传尚未完成，不能导入：" + request.uploadId());
        }
        if (upload.expiresAt() != null && upload.expiresAt().isBefore(Instant.now())) {
            throw SuiteFactoryErrors.conflict("上传已过期，请重新申请上传 URL");
        }
        String hash = Jcs.sha256Hex(Jcs.canonicalize(Map.of(
                "uploadId", request.uploadId(),
                "channel", channel,
                "submitForReview", Boolean.TRUE.equals(request.submitForReview()),
                "dryRunTenantId", request.dryRunTenantId() == null ? "" : request.dryRunTenantId())));
        Optional<SuiteIdempotencyRepository.Record> existing =
                idempotency.begin(null, "suite-import", idempotencyKey, hash);
        if (existing.isPresent()) {
            String resourceId = existing.get().resourceId();
            if (resourceId == null || resourceId.isBlank()) {
                throw SuiteFactoryErrors.conflict("导入任务正在处理中，请稍后查询");
            }
            return repository.findImport(resourceId).map(this::view)
                    .orElseThrow(() -> SuiteFactoryErrors.conflict("幂等记录指向的导入任务已不存在"));
        }
        String importId = "imp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        SuiteArtifactRepository.ImportRow row = new SuiteArtifactRepository.ImportRow(importId,
                request.uploadId(), null, null, channel, "PENDING", request.dryRunTenantId(),
                Boolean.TRUE.equals(request.submitForReview()), stagesJson(initialStages()),
                null, null, TenantContext.userId(), Instant.now(), null);
        repository.insertImport(row);
        idempotency.complete(null, "suite-import", idempotencyKey, importId, "ACCEPTED");
        dispatch(importId);
        return repository.findImport(importId).map(this::view)
                .orElseThrow(() -> new IllegalStateException("导入任务创建后查询失败"));
    }

    private void dispatch(String importId) {
        if ("SYNC".equalsIgnoreCase(properties.getImport().getMode())) {
            execute(importId);
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    execute(importId);
                } catch (RuntimeException ex) {
                    log.error("套件导入任务异常：{}", importId, ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            repository.updateImport(importId, null, null, "FAILED", stagesJson(initialStages()),
                    null, "{\"code\":\"FL130108\",\"message\":\"导入并发达上限\"}", Instant.now());
            throw SuiteFactoryErrors.tooManyRequests("导入并发达上限，请按 Retry-After 重试");
        }
    }

    // ---------------------------------------------------------------- 执行

    /**
     * 执行相关数据，入参依次为导入。
     *
     * @param importId 导入
     */
    public void execute(String importId) {
        SuiteArtifactRepository.ImportRow task = repository.findImport(importId)
                .orElseThrow(() -> new IllegalStateException("导入任务不存在：" + importId));
        List<StageView> stages = initialStages();
        SuiteArtifactRepository.UploadRow upload = repository.findUpload(task.uploadId())
                .orElse(null);
        repository.updateImport(importId, null, null, "VALIDATING", stagesJson(stages), null,
                null, null);
        if (upload == null) {
            finishFailure(importId, stages, 0, "FL130101", "上传记录不存在", null);
            return;
        }
        byte[] bytes;
        FlSuiteArchive.Archive archive;
        int index = 0;

        // 1 FORMAT
        long start = System.currentTimeMillis();
        try {
            bytes = storage.read(Path.of(upload.storedPath()));
            if (bytes.length != upload.sizeBytes()
                    || !Jcs.sha256Hex(bytes).equals(upload.sha256())) {
                throw SuiteFactoryErrors.manifestInvalid("上传内容与登记的 size/sha256 不一致");
            }
            archive = FlSuiteArchive.open(bytes, properties.getMaxArchiveBytes(),
                    properties.getMaxUncompressedBytes(), properties.getMaxConfigFileBytes());
            stages.set(index, passed("FORMAT", "解包与白名单校验通过", start));
        } catch (RuntimeException ex) {
            finishFailure(importId, stages, index, codeOf(ex), ex.getMessage(), null);
            return;
        }
        index++;

        // 2 SIGNATURE
        start = System.currentTimeMillis();
        try {
            List<ValidationError> errors = verifyChecksums(archive);
            if (!errors.isEmpty()) {
                throw SuiteFactoryErrors.signatureInvalid(errors.get(0).message());
            }
            crypto.verify(archive.manifest(), archive.signatureText());
            stages.set(index, passed("SIGNATURE", "摘要重算与验签通过", start));
        } catch (RuntimeException ex) {
            finishFailure(importId, stages, index, "FL130102", ex.getMessage(), archive);
            return;
        }
        index++;

        // 3 SCHEMA
        start = System.currentTimeMillis();
        ValidationReport report = manifestValidator.validate(archive.manifest());
        if (!report.passed()) {
            stages.set(index, failed("SCHEMA", errorsSummary(report.errors()), start));
            finishFailure(importId, stages, index, firstCode(report.errors()), firstMessage(report.errors()), archive);
            return;
        }
        stages.set(index, passed("SCHEMA", "清单结构与 configSchema 校验通过", start));
        index++;

        JsonNode manifest = archive.manifest();
        String suiteCode = manifest.path("suite").path("code").asText();
        String version = manifest.path("suite").path("version").asText();

        // 4 DEPENDENCY
        start = System.currentTimeMillis();
        List<ValidationError> dependencyErrors = errorsOnly(
                validationService.validateDependencies(manifest));
        if (!dependencyErrors.isEmpty()) {
            stages.set(index, failed("DEPENDENCY", errorsSummary(dependencyErrors), start));
            finishFailure(importId, stages, index, firstCode(dependencyErrors),
                    firstMessage(dependencyErrors), archive);
            return;
        }
        stages.set(index, passed("DEPENDENCY", "平台/单元/套件依赖闭合", start));
        index++;

        // 5 CONFLICT
        start = System.currentTimeMillis();
        String checksum = manifest.path("checksum").path("value").asText();
        List<ValidationError> conflictErrors = errorsOnly(
                validationService.detectConflicts(manifest, suiteCode, version, checksum,
                        upload.sha256()));
        if (!conflictErrors.isEmpty()) {
            stages.set(index, failed("CONFLICT", errorsSummary(conflictErrors), start));
            finishFailure(importId, stages, index, firstCode(conflictErrors),
                    firstMessage(conflictErrors), archive);
            return;
        }
        stages.set(index, passed("CONFLICT", "版本/菜单/权限/开关/主数据冲突检测通过", start));
        index++;

        // 6 SANDBOX
        start = System.currentTimeMillis();
        DryRunView dryRun;
        try {
            dryRun = dryRunService.run(archive, suiteCode, version, task.dryRunTenantId(), null);
            dryRunService.requireSuccess(dryRun);
            stages.set(index, passed("SANDBOX", "沙箱试装通过（菜单/角色/主数据/KPI/样例）", start));
        } catch (RuntimeException ex) {
            stages.set(index, failed("SANDBOX", ex.getMessage(), start));
            finishFailure(importId, stages, index, "FL130105", ex.getMessage(), archive);
            return;
        }

        try {
            persist(importId, task, upload, archive, suiteCode, version, checksum);
            UnitDiff diff = validationService.unitDiff(manifest, suiteCode, version);
            ValidationReport success = ValidationReport.ok(diff);
            repository.updateImport(importId, suiteCode, version, "SUCCEEDED",
                    stagesJson(stages), json(success), null, Instant.now());
        } catch (RuntimeException ex) {
            log.error("套件导入落库失败：{}", importId, ex);
            finishFailure(importId, stages, STAGES.size() - 1, codeOf(ex), ex.getMessage(), archive);
        }
    }

    private void persist(String importId, SuiteArtifactRepository.ImportRow task,
                         SuiteArtifactRepository.UploadRow upload,
                         FlSuiteArchive.Archive archive, String suiteCode, String version,
                         String checksum) {
        JsonNode manifest = archive.manifest();
        String channel = task.channel();
        Optional<SuiteArtifactRepository.VersionRow> existing =
                repository.findVersion(suiteCode, version);
        if (existing.isPresent()) {
            if (!existing.get().checksum().equals(checksum)
                    || !existing.get().artifactSha256().equals(upload.sha256())) {
                throw SuiteFactoryErrors.conflict("版本已存在且内容不同：" + version);
            }
            marketRepository.findEntry(suiteCode, version).orElseGet(
                    () -> createEntry(manifest, suiteCode, version));
            return;
        }
        JsonNode suite = manifest.path("suite");
        JsonNode contents = manifest.path("contents");
        String configSchema = contents.path("configSchema").isMissingNode() ? null
                : Jcs.canonicalize(contents.path("configSchema"));
        repository.insertVersion(new SuiteArtifactRepository.VersionRow(suiteCode, version,
                channel, "VALIDATED", Jcs.canonicalize(manifest), configSchema, checksum,
                upload.sha256(), manifest.path("signature").path("keyId").asText(null),
                manifest.path("signature").path("algorithm").asText(null),
                manifest.path("signature").path("value").asText(null),
                upload.storedPath(), upload.sizeBytes(),
                manifest.path("platform").path("minVersion").asText(null),
                manifest.path("platform").path("maxVersion").asText(null),
                contents.path("units").size(), contents.path("menus").size(), importId,
                null, null, null, Instant.now()));
        repository.deleteObjects(suiteCode, version);
        indexObjects(suiteCode, version, contents);
        Instant now = Instant.now();
        String latest = repository.listVersions(suiteCode).stream()
                .map(SuiteArtifactRepository.VersionRow::version)
                .max(BundleLifecycleService::compare).orElse(version);
        repository.upsertBundle(new SuiteArtifactRepository.BundleRow(suiteCode,
                suite.path("name").asText(suiteCode), suite.path("industryCode").asText(""),
                manifest.path("publisher").path("publisherId").asText(
                        manifest.path("suite").path("owner").asText("platform")),
                "ACTIVE", latest, "PUBLIC", suite.path("positioning").asText(null), now, now));
        MarketRepository.EntryRow entry = marketRepository.findEntry(suiteCode, version)
                .orElseGet(() -> createEntry(manifest, suiteCode, version));
        if (task.submitForReview() && "VALIDATED".equals(entry.status())) {
            marketRepository.updateEntryStatus(entry.entryId(), "REVIEWING", entry.visibility(), null);
            marketRepository.insertReview(new MarketRepository.ReviewRow(
                    "rev_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                    entry.entryId(), suiteCode, version, "TECH_REVIEW", "PENDING",
                    null, null, "{}", "导入后自动提交评审", Instant.now(), null));
        }
    }

    private MarketRepository.EntryRow createEntry(JsonNode manifest, String suiteCode,
                                                  String version) {
        JsonNode suite = manifest.path("suite");
        String entryId = "ent_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        MarketRepository.EntryRow entry = new MarketRepository.EntryRow(entryId, suiteCode,
                version, suite.path("name").asText(suiteCode),
                suite.path("industryCode").asText(""), "FREE", null,
                manifest.path("publisher").path("certified").asBoolean(false),
                "PUBLIC", "VALIDATED", 0, null, null, Instant.now(), Instant.now());
        marketRepository.insertEntry(entry);
        return entry;
    }

    private void indexObjects(String suiteCode, String version, JsonNode contents) {
        contents.path("menus").forEach(menu -> repository.insertObject(suiteCode, version, "MENU",
                menu.path("menuId").asText(), Jcs.canonicalize(menu)));
        contents.path("roles").forEach(role -> repository.insertObject(suiteCode, version, "ROLE",
                role.path("roleCode").asText(), Jcs.canonicalize(role)));
        contents.path("kpis").forEach(kpi -> repository.insertObject(suiteCode, version, "KPI",
                kpi.path("kpiCode").asText(), Jcs.canonicalize(kpi)));
        contents.path("masterData").forEach(row -> repository.insertObject(suiteCode, version,
                "MASTER_DATA", row.path("dataSet").asText() + "#"
                        + row.path("naturalKey").asText(), Jcs.canonicalize(row)));
        contents.path("samples").forEach(sample -> repository.insertObject(suiteCode, version,
                "SAMPLE", sample.path("docType").asText() + "#" + sample.path("sampleCode").asText(),
                Jcs.canonicalize(sample)));
        contents.path("featureFlags").forEach(flag -> repository.insertObject(suiteCode, version,
                "FLAG", flag.path("flagKey").asText(), Jcs.canonicalize(flag)));
        contents.path("units").forEach(unit -> repository.insertObject(suiteCode, version, "UNIT",
                unit.path("unitCode").asText(), Jcs.canonicalize(unit)));
    }

    // ---------------------------------------------------------------- 校验细节

    private List<ValidationError> verifyChecksums(FlSuiteArchive.Archive archive) {
        List<ValidationError> errors = new ArrayList<>();
        Map<String, String> declared = archive.declaredChecksums();
        List<String> payload = archive.payloadPaths();
        for (String path : payload) {
            String expected = declared.get(path);
            if (expected == null) {
                errors.add(new ValidationError("FL130102", path, "checksums.sha256 缺少文件：" + path,
                        "ERROR"));
                continue;
            }
            String actual = Jcs.sha256Hex(archive.file(path));
            if (!actual.equals(expected)) {
                errors.add(new ValidationError("FL130102", path, "文件校验和不符：" + path,
                        "ERROR"));
            }
        }
        declared.keySet().stream().filter(path -> !payload.contains(path))
                .forEach(path -> errors.add(new ValidationError("FL130102", path,
                        "checksums.sha256 含多余条目：" + path, "ERROR")));
        JsonNode fileChecksums = archive.manifest().path("checksum").path("fileChecksums");
        for (String path : archive.contentPaths()) {
            String expected = fileChecksums.path(path).asText(null);
            if (expected == null) {
                errors.add(new ValidationError("FL130102", path,
                        "manifest.fileChecksums 缺少文件：" + path, "ERROR"));
            } else if (!expected.equals(Jcs.sha256Hex(archive.file(path)))) {
                errors.add(new ValidationError("FL130102", path,
                        "文件校验和不符：" + path, "ERROR"));
            }
        }
        fileChecksums.fieldNames().forEachRemaining(path -> {
            if (!archive.contentPaths().contains(path)) {
                errors.add(new ValidationError("FL130102", path,
                        "manifest.fileChecksums 含多余条目：" + path, "ERROR"));
            }
        });
        return errors;
    }

    private void finishFailure(String importId, List<StageView> stages, int failedIndex,
                               String code, String message, FlSuiteArchive.Archive archive) {
        if (failedIndex >= 0 && failedIndex < stages.size()) {
            StageView current = stages.get(failedIndex);
            if (!"FAILED".equals(current.status())) {
                stages.set(failedIndex, new StageView(current.stage(), "FAILED", message,
                        current.durationMs()));
            }
        }
        for (int i = failedIndex + 1; i < stages.size(); i++) {
            stages.set(i, new StageView(stages.get(i).stage(), "SKIPPED", "前序步骤失败", 0L));
        }
        String suiteCode = archive == null ? null
                : archive.manifest().path("suite").path("code").asText(null);
        String version = archive == null ? null
                : archive.manifest().path("suite").path("version").asText(null);
        ValidationReport report = new ValidationReport(false,
                List.of(new ValidationError(code, stages.get(Math.max(failedIndex, 0)).stage(),
                        message, "ERROR")), List.of(), null);
        repository.updateImport(importId, suiteCode, version, "FAILED", stagesJson(stages),
                json(report), json(Map.of("code", code, "message", message)), Instant.now());
    }

    // ---------------------------------------------------------------- 视图

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public ImportTaskView view(SuiteArtifactRepository.ImportRow row) {
        return new ImportTaskView(row.importId(), row.suiteCode(), row.version(), row.status(),
                parseStages(row.stagesJson()), parseReport(row.reportJson()),
                row.startedAt() == null ? null : row.startedAt().toString(),
                row.finishedAt() == null ? null : row.finishedAt().toString());
    }

    /**
     * 获取相关数据，入参依次为导入。
     *
     * @param importId 导入
     *
     * @return 相关数据
     */
    public ImportTaskView get(String importId) {
        return repository.findImport(importId).map(this::view)
                .orElseThrow(() -> ApiException.notFound("导入任务不存在：" + importId));
    }

    private static List<StageView> initialStages() {
        List<StageView> stages = new ArrayList<>();
        for (String stage : STAGES) {
            stages.add(new StageView(stage, "PENDING", null, 0L));
        }
        return stages;
    }

    private static StageView passed(String stage, String message, long start) {
        return new StageView(stage, "PASSED", message, System.currentTimeMillis() - start);
    }

    private static StageView failed(String stage, String message, long start) {
        return new StageView(stage, "FAILED", message, System.currentTimeMillis() - start);
    }

    private static List<ValidationError> errorsOnly(List<ValidationError> errors) {
        return errors.stream().filter(item -> !"WARNING".equals(item.severity())).toList();
    }

    private static String errorsSummary(List<ValidationError> errors) {
        return errors.stream().filter(item -> !"WARNING".equals(item.severity()))
                .map(ValidationError::message).limit(5)
                .reduce((left, right) -> left + "；" + right).orElse("校验失败");
    }

    private static String firstCode(List<ValidationError> errors) {
        return errors.stream().filter(item -> !"WARNING".equals(item.severity()))
                .map(ValidationError::code).findFirst().orElse("FL130101");
    }

    private static String firstMessage(List<ValidationError> errors) {
        return errors.stream().filter(item -> !"WARNING".equals(item.severity()))
                .map(ValidationError::message).findFirst().orElse("校验失败");
    }

    private static String codeOf(RuntimeException ex) {
        return ex instanceof ApiException api ? api.getCode() : "FL130101";
    }

    private static String stagesJson(List<StageView> stages) {
        return json(stages);
    }

    private static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("导入任务 JSON 序列化失败", ex);
        }
    }

    private static List<StageView> parseStages(String json) {
        if (json == null || json.isBlank()) {
            return initialStages();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return initialStages();
        }
    }

    private static ValidationReport parseReport(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, ValidationReport.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }
}
