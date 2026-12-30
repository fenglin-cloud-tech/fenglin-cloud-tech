package com.fenglin.cloud.suite.bundle;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.BundleListItem;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.BundlePage;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.BundleVersionView;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DeprecateRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.PageInfo;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.PublishRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UnitDiff;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationError;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationReport;
import com.fenglin.cloud.suite.market.MarketRepository;

/**
 * 制品生命周期：重新校验、发布、弃用/召回、列表。
 */
@Service
public class BundleLifecycleService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SuiteArtifactRepository repository;
    private final MarketRepository marketRepository;
    private final ManifestValidator manifestValidator;
    private final BundleValidationService validationService;
    private final ArtifactCrypto crypto;
    private final SuiteStorage storage;
    private final SuiteFactoryProperties properties;
    private final DomainEventPublisher events;
    private final TenantProjectionNotifier projectionNotifier;

    public BundleLifecycleService(SuiteArtifactRepository repository,
                                  MarketRepository marketRepository,
                                  ManifestValidator manifestValidator,
                                  BundleValidationService validationService,
                                  ArtifactCrypto crypto, SuiteStorage storage,
                                  SuiteFactoryProperties properties,
                                  DomainEventPublisher events,
                                  TenantProjectionNotifier projectionNotifier) {
        this.repository = repository;
        this.marketRepository = marketRepository;
        this.manifestValidator = manifestValidator;
        this.validationService = validationService;
        this.crypto = crypto;
        this.storage = storage;
        this.properties = properties;
        this.events = events;
        this.projectionNotifier = projectionNotifier;
    }

    // ---------------------------------------------------------------- 查询

    /**
     * 查询列表相关数据，入参依次为q 入参、渠道、状态、页码、每页条数。
     *
     * @param q q 入参
     *
     * @param channel 渠道
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public BundlePage listBundles(String q, String channel, String status, int page, int size) {
        String keyword = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        String channelFilter = channel == null || channel.isBlank() ? null : channel.trim();
        String statusFilter = status == null || status.isBlank() ? null : status.trim();
        List<BundleListItem> items = new ArrayList<>();
        for (SuiteArtifactRepository.BundleRow bundle : repository.listBundles()) {
            Optional<SuiteArtifactRepository.VersionRow> latest =
                    repository.findVersion(bundle.suiteCode(), bundle.latestVersion());
            if (latest.isEmpty()) {
                continue;
            }
            if (channelFilter != null && !channelFilter.equals(latest.get().channel())) {
                continue;
            }
            if (statusFilter != null && !statusFilter.equals(latest.get().status())) {
                continue;
            }
            if (keyword != null && !bundle.suiteCode().toLowerCase(Locale.ROOT).contains(keyword)
                    && !bundle.suiteName().toLowerCase(Locale.ROOT).contains(keyword)) {
                continue;
            }
            items.add(new BundleListItem(bundle.suiteCode(), bundle.suiteName(),
                    bundle.industryCode(), bundle.latestVersion(), latest.get().channel(),
                    latest.get().status(), 0));
        }
        int total = items.size();
        int from = Math.min((page - 1) * size, total);
        int to = Math.min(from + size, total);
        return new BundlePage(new ArrayList<>(items.subList(from, to)),
                new PageInfo(page, size, total));
    }

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public BundleVersionView view(SuiteArtifactRepository.VersionRow row) {
        return new BundleVersionView(row.suiteCode(), row.version(), row.channel(), row.status(),
                row.checksum(), row.signatureKeyId(), row.minPlatformVersion(), row.unitCount(),
                row.menuCount(), row.publishedAt() == null ? null : row.publishedAt().toString(),
                row.createdAt().toString());
    }

    /**
     * 处理相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public SuiteArtifactRepository.VersionRow requireVersion(String suiteCode, String version) {
        return repository.findVersion(suiteCode, version)
                .orElseThrow(() -> ApiException.notFound(
                        "套件版本不存在：" + suiteCode + "@" + version));
    }

    // ---------------------------------------------------------------- 重新校验

    /**
     * 处理相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public ValidationReport revalidate(String suiteCode, String version) {
        SuiteArtifactRepository.VersionRow row = requireVersion(suiteCode, version);
        FlSuiteArchive.Archive archive = readArchive(row);
        List<ValidationError> errors = new ArrayList<>();
        try {
            crypto.verify(archive.manifest(), archive.signatureText());
        } catch (RuntimeException ex) {
            errors.add(new ValidationError("FL130102", "signature",
                    ex.getMessage(), "ERROR"));
        }
        ValidationReport structure = manifestValidator.validate(archive.manifest());
        errors.addAll(structure.errors());
        errors.addAll(validationService.validateDependencies(archive.manifest()));
        errors.addAll(validationService.detectConflicts(archive.manifest(), suiteCode, version,
                row.checksum(), row.artifactSha256()));
        UnitDiff diff = validationService.unitDiff(archive.manifest(), suiteCode, version);
        return errors.isEmpty()
                ? ValidationReport.ok(diff)
                : new ValidationReport(false, List.copyOf(errors), List.of(), diff);
    }

    /**
     * 处理档案，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 档案
     */
    public FlSuiteArchive.Archive readArchive(SuiteArtifactRepository.VersionRow row) {
        byte[] bytes = storage.read(Path.of(row.artifactPath()));
        return FlSuiteArchive.open(bytes, properties.getMaxArchiveBytes(),
                properties.getMaxUncompressedBytes(), properties.getMaxConfigFileBytes());
    }

    // ---------------------------------------------------------------- 发布

    /**
     * 发布相关数据，入参依次为套件编码、版本号、请求体。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BundleVersionView publish(String suiteCode, String version, PublishRequest request) {
        SuiteArtifactRepository.VersionRow row = requireVersion(suiteCode, version);
        if ("PUBLISHED".equals(row.status())) {
            throw SuiteFactoryErrors.conflict("版本已发布，制品不可变：" + version);
        }
        if (request == null || request.reviewId() == null || request.reviewId().isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("发布必须关联评审通过记录 reviewId");
        }
        MarketRepository.ReviewRow review = marketRepository.findReview(request.reviewId())
                .orElseThrow(() -> SuiteFactoryErrors.reviewForbidden(
                        "评审记录不存在：" + request.reviewId()));
        if (!suiteCode.equals(review.suiteCode()) || !version.equals(review.version())) {
            throw SuiteFactoryErrors.reviewForbidden("评审记录与套件版本不匹配");
        }
        boolean rePublish = row.recalledAt() != null
                || "REVOKED".equals(row.status()) || "DEPRECATED".equals(row.status());
        if (rePublish) {
            if (!"SECURITY_REVIEW".equals(review.stage()) || !"APPROVED".equals(review.status())) {
                throw SuiteFactoryErrors.reviewForbidden("召回/弃用后重新发布必须关联安全评审通过记录");
            }
            Instant after = row.recalledAt() != null ? row.recalledAt() : row.publishedAt();
            if (after != null && review.decidedAt() != null && review.decidedAt().isBefore(after)) {
                throw SuiteFactoryErrors.reviewForbidden("安全评审必须发生在召回/弃用之后");
            }
        } else if (!"BUSINESS_REVIEW".equals(review.stage())
                || !"APPROVED".equals(review.status())) {
            throw SuiteFactoryErrors.reviewForbidden("发布需要商务评审通过记录");
        }
        MarketRepository.EntryRow entry = marketRepository.findEntry(suiteCode, version)
                .orElseThrow(() -> SuiteFactoryErrors.conflict("市场条目缺失，不能发布"));
        if (entry.pricing() == null || entry.pricing().isBlank()) {
            throw SuiteFactoryErrors.conflict("市场条目缺少定价口径，不能发布");
        }
        Instant now = Instant.now();
        repository.updateVersionStatus(suiteCode, version, "PUBLISHED", now,
                TenantContext.userId(), row.recalledAt());
        String latest = repository.listVersions(suiteCode).stream()
                .filter(item -> "PUBLISHED".equals(item.status()))
                .map(SuiteArtifactRepository.VersionRow::version)
                .max((left, right) -> compare(left, right))
                .orElse(version);
        repository.updateLatest(suiteCode, latest, now);
        marketRepository.updateEntryStatus(entry.entryId(), "PUBLISHED", "PUBLIC", now);

        JsonNode manifest = parse(row.manifestJson());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("suiteCode", suiteCode);
        payload.put("version", version);
        payload.put("checksum", row.checksum());
        payload.put("signatureKeyId", row.signatureKeyId());
        payload.put("units", unitCodes(manifest));
        payload.put("channel", row.channel());
        payload.put("publishedAt", now.toString());
        events.publish("fl.suite.bundle.published.v1", "fl.suite.bundle.published.v1", payload);
        projectionNotifier.sync(row, "PUBLISHED", null);
        return view(repository.findVersion(suiteCode, version).orElseThrow());
    }

    // ---------------------------------------------------------------- 弃用 / 召回

    /**
     * 处理相关数据，入参依次为套件编码、版本号、请求体。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public BundleVersionView deprecate(String suiteCode, String version, DeprecateRequest request) {
        SuiteArtifactRepository.VersionRow row = requireVersion(suiteCode, version);
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("弃用/召回必须填写原因");
        }
        boolean revoke = Boolean.TRUE.equals(request.revoke());
        if ("REVOKED".equals(row.status()) && !revoke) {
            throw SuiteFactoryErrors.conflict(
                    "已召回版本不可降级为弃用；恢复须重新安全评审后发布");
        }
        String target = revoke ? "REVOKED" : "DEPRECATED";
        if (!"PUBLISHED".equals(row.status()) && !"DEPRECATED".equals(row.status())
                && !"REVOKED".equals(row.status())) {
            throw SuiteFactoryErrors.conflict("只有已发布版本可以弃用/召回：" + row.status());
        }
        if (target.equals(row.status())) {
            return view(row);
        }
        Instant now = Instant.now();
        Instant recalledAt = revoke ? now : row.recalledAt();
        repository.updateVersionStatus(suiteCode, version, target, row.publishedAt(),
                row.publishedBy(), recalledAt);
        marketRepository.findEntry(suiteCode, version).ifPresent(entry -> {
            marketRepository.updateEntryStatus(entry.entryId(), target,
                    revoke ? "HIDDEN" : "PUBLIC", entry.listedAt());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("suiteCode", suiteCode);
            payload.put("version", version);
            payload.put("revoke", revoke);
            payload.put("replacement", request.replacement());
            payload.put("reason", request.reason());
            payload.put("deprecatedAt", now.toString());
            events.publish("fl.suite.bundle.deprecated.v1", "fl.suite.bundle.deprecated.v1", payload);
        });
        projectionNotifier.sync(repository.findVersion(suiteCode, version).orElseThrow(),
                target, request.replacement());
        return view(repository.findVersion(suiteCode, version).orElseThrow());
    }

    static int compare(String left, String right) {
        try {
            return SemVer.parse(left).compareTo(SemVer.parse(right));
        } catch (RuntimeException ex) {
            return left.compareTo(right);
        }
    }

    private static List<String> unitCodes(JsonNode manifest) {
        List<String> units = new ArrayList<>();
        manifest.path("contents").path("units")
                .forEach(unit -> units.add(unit.path("unitCode").asText()));
        return units;
    }

    static JsonNode parse(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("清单 JSON 解析失败", ex);
        }
    }

}
