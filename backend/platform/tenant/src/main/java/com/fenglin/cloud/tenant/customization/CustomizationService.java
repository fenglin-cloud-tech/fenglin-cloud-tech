package com.fenglin.cloud.tenant.customization;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.AppliedOverride;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationDraft;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationList;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.CustomizationView;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.EffectiveConfig;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.ValidationView;
import com.fenglin.cloud.tenant.suite.IdempotencyRepository;

/**
 * 六类租户自定义（FIELD/MENU/FLOW/REPORT/DICTIONARY/FLAG）的全生命周期：
 * 草稿（唯一）→ 发布（版本 +1）→ 回滚（生成新版本，历史不删）。
 * 配置分层与 configHash 由 {@link SuiteConfigAssembler} 统一给出。
 */
@Service
public class CustomizationService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> OBJECT_TYPES = List.of("FIELD", "MENU", "FLOW", "REPORT",
            "DICTIONARY", "FLAG");

    private final CustomizationRepository repository;
    private final SuiteCatalogProjectionRepository projectionRepository;
    private final SuiteCustomizationValidator validator;
    private final SuiteConfigAssembler assembler;
    private final DomainEventPublisher events;
    private final AuditClient auditClient;
    private final IdempotencyRepository idempotency;
    private final JdbcTemplate jdbc;
    private static final long CACHE_TTL_MILLIS = 60_000L;
    private final Map<String, CachedConfig> cache = new ConcurrentHashMap<>();

    private record CachedConfig(SuiteConfigAssembler.Assembled assembled, long expiresAt) {
        boolean valid() {
            return System.currentTimeMillis() < expiresAt;
        }
    }

    public CustomizationService(CustomizationRepository repository,
                                SuiteCatalogProjectionRepository projectionRepository,
                                SuiteCustomizationValidator validator,
                                SuiteConfigAssembler assembler,
                                DomainEventPublisher events, AuditClient auditClient,
                                IdempotencyRepository idempotency, JdbcTemplate jdbc) {
        this.repository = repository;
        this.projectionRepository = projectionRepository;
        this.validator = validator;
        this.assembler = assembler;
        this.events = events;
        this.auditClient = auditClient;
        this.idempotency = idempotency;
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 查询

    /**
     * 查询列表相关数据，入参依次为租户标识、objectType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param objectType objectType 入参
     *
     * @return 相关数据
     */
    public CustomizationList list(String tenantId, String objectType) {
        assertTenantAccess(tenantId);
        String filter = objectType == null || objectType.isBlank() ? null
                : normalizeObjectType(objectType);
        List<CustomizationView> items = repository.list(tenantId, filter).stream()
                .map(this::view).toList();
        return new CustomizationList(items);
    }

    /**
     * 获取相关数据，入参依次为租户标识、租户定制。
     *
     * @param tenantId 租户标识
     *
     * @param customizationId 租户定制
     *
     * @return 相关数据
     */
    public CustomizationView get(String tenantId, String customizationId) {
        assertTenantAccess(tenantId);
        return view(require(tenantId, customizationId));
    }

    // ---------------------------------------------------------------- 草稿

    @Transactional
    public CustomizationView create(String tenantId, CustomizationDraft draft,
                                    String idempotencyKey, String requestHash) {
        assertTenantAccess(tenantId);
        Validated validated = validateDraft(tenantId, draft);
        if (idempotency.begin(tenantId, "SUITE_CUSTOMIZATION_CREATE", idempotencyKey,
                requestHash) == null) {
            return replay(tenantId, "SUITE_CUSTOMIZATION_CREATE", idempotencyKey, requestHash);
        }
        if (repository.findDraft(tenantId, validated.suiteCode(), validated.objectType())
                .isPresent()) {
            throw SuiteFactoryErrors.conflict("同一对象只允许一份草稿，保存即覆盖，发布后生成新版本");
        }
        int version = repository.maxVersion(tenantId, validated.suiteCode(),
                validated.objectType()) + 1;
        String customizationId = "cst_" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 20);
        Instant now = Instant.now();
        CustomizationRepository.Row row = new CustomizationRepository.Row(customizationId,
                tenantId, validated.suiteCode(), validated.objectType(), draft.targetUnitCode(),
                "DRAFT", version, null, json(validated.payload()), json(validation(true)),
                draft.description(), TenantContext.userId(), TenantContext.userId(), now, now);
        repository.insert(row);
        idempotency.complete(tenantId, "SUITE_CUSTOMIZATION_CREATE", idempotencyKey,
                customizationId, "CREATED");
        audit("SUITE_CUSTOMIZATION_CREATE", tenantId, customizationId,
                "新建自定义草稿：" + validated.objectType() + " v" + version);
        return view(row);
    }

    @Transactional
    public CustomizationView update(String tenantId, String customizationId,
                                    CustomizationDraft draft, String idempotencyKey,
                                    String requestHash) {
        assertTenantAccess(tenantId);
        CustomizationRepository.Row row = require(tenantId, customizationId);
        if (!"DRAFT".equals(row.status())) {
            throw SuiteFactoryErrors.conflict("已发布版本只读，修正需新建草稿");
        }
        if (idempotency.begin(tenantId, "SUITE_CUSTOMIZATION_UPDATE", idempotencyKey,
                requestHash) == null) {
            return replay(tenantId, "SUITE_CUSTOMIZATION_UPDATE", idempotencyKey, requestHash);
        }
        Validated validated = validateDraft(tenantId, draft);
        if (!row.objectType().equals(validated.objectType())
                || !row.suiteCode().equals(validated.suiteCode())) {
            throw SuiteFactoryErrors.conflict("更新草稿不得变更 objectType / suiteCode");
        }
        repository.updateDraft(customizationId, json(validated.payload()),
                json(validation(true)), draft.description(), TenantContext.userId(), Instant.now());
        idempotency.complete(tenantId, "SUITE_CUSTOMIZATION_UPDATE", idempotencyKey,
                customizationId, "UPDATED");
        audit("SUITE_CUSTOMIZATION_UPDATE", tenantId, customizationId, "更新自定义草稿");
        return get(tenantId, customizationId);
    }

    // ---------------------------------------------------------------- 发布

    @Transactional
    public CustomizationView publish(String tenantId, String customizationId,
                                     String idempotencyKey, String requestHash) {
        assertTenantAccess(tenantId);
        CustomizationRepository.Row row = require(tenantId, customizationId);
        if (!"DRAFT".equals(row.status())) {
            throw SuiteFactoryErrors.conflict("只有草稿可以发布，当前状态：" + row.status());
        }
        if (idempotency.begin(tenantId, "SUITE_CUSTOMIZATION_PUBLISH", idempotencyKey,
                requestHash) == null) {
            return replay(tenantId, "SUITE_CUSTOMIZATION_PUBLISH", idempotencyKey, requestHash);
        }
        SuiteCatalogProjectionRepository.ProjectionRow projection =
                resolveProjection(row.suiteCode(), null);
        List<String> errors = validator.validate(row.objectType(), payload(row.payloadJson()),
                parse(projection.manifestJson()), parse(projection.configSchemaJson()));
        if (!errors.isEmpty()) {
            throw SuiteFactoryErrors.validationFailed("配置校验不通过：" + String.join("；", errors));
        }
        Instant now = Instant.now();
        repository.markPublished(customizationId, now, TenantContext.userId());
        repository.insertHistory(new CustomizationRepository.HistoryRow(
                "csh_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                customizationId, tenantId, row.suiteCode(), row.objectType(), row.version(),
                "PUBLISHED", row.payloadJson(), json(validation(true)), "发布 v" + row.version(),
                now, TenantContext.userId(), now));
        invalidate(tenantId, row.suiteCode());
        String configHash = effective(tenantId, row.suiteCode(), projection.version()).configHash();
        emitChanged("fl.tenant.config.changed.v1", "fl.tenant.config.changed.v1", tenantId,
                row.suiteCode(), row.objectType(), customizationId, row.version(), configHash, null);
        idempotency.complete(tenantId, "SUITE_CUSTOMIZATION_PUBLISH", idempotencyKey,
                customizationId, "PUBLISHED");
        audit("SUITE_CUSTOMIZATION_PUBLISH", tenantId, customizationId,
                "发布自定义：" + row.objectType() + " v" + row.version() + "，configHash=" + configHash);
        return get(tenantId, customizationId);
    }

    // ---------------------------------------------------------------- 回滚

    @Transactional
    public CustomizationView rollback(String tenantId, String customizationId, int targetVersion,
                                      String reason, String idempotencyKey, String requestHash) {
        assertTenantAccess(tenantId);
        CustomizationRepository.Row row = require(tenantId, customizationId);
        if (targetVersion < 1) {
            throw SuiteFactoryErrors.manifestInvalid("targetVersion 必须 >= 1");
        }
        if (idempotency.begin(tenantId, "SUITE_CUSTOMIZATION_ROLLBACK", idempotencyKey,
                requestHash) == null) {
            return replay(tenantId, "SUITE_CUSTOMIZATION_ROLLBACK", idempotencyKey, requestHash);
        }
        if (repository.findDraft(tenantId, row.suiteCode(), row.objectType()).isPresent()) {
            throw SuiteFactoryErrors.conflict("存在待发布草稿，请先发布或放弃后再回滚");
        }
        String payloadJson = null;
        if (row.version() == targetVersion && "PUBLISHED".equals(row.status())) {
            payloadJson = row.payloadJson();
        } else {
            payloadJson = repository.historyVersion(tenantId, row.suiteCode(), row.objectType(),
                    targetVersion).map(CustomizationRepository.HistoryRow::payloadJson)
                    .orElse(null);
        }
        if (payloadJson == null) {
            throw SuiteFactoryErrors.conflict("目标版本不存在，无法回滚：v" + targetVersion);
        }
        int newVersion = repository.maxVersion(tenantId, row.suiteCode(), row.objectType()) + 1;
        String newId = "cst_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Instant now = Instant.now();
        String summary = "回滚到 v" + targetVersion + (reason == null ? "" : "：" + reason);
        CustomizationRepository.Row created = new CustomizationRepository.Row(newId, tenantId,
                row.suiteCode(), row.objectType(), row.targetUnitCode(), "PUBLISHED", newVersion,
                now, payloadJson, json(validation(true)), summary, TenantContext.userId(),
                TenantContext.userId(), now, now);
        repository.insert(created);
        repository.insertHistory(new CustomizationRepository.HistoryRow(
                "csh_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                newId, tenantId, row.suiteCode(), row.objectType(), newVersion, "PUBLISHED",
                payloadJson, json(validation(true)), summary, now, TenantContext.userId(), now));
        invalidate(tenantId, row.suiteCode());
        SuiteCatalogProjectionRepository.ProjectionRow projection =
                resolveProjection(row.suiteCode(), null);
        String configHash = effective(tenantId, row.suiteCode(), projection.version()).configHash();
        emitChanged("fl.tenant.config.rollback.v1", "fl.tenant.config.rollback.v1", tenantId,
                row.suiteCode(), row.objectType(), newId, newVersion, configHash,
                Map.of("fromVersion", row.version(), "toVersion", targetVersion,
                        "reason", reason == null ? "" : reason));
        idempotency.complete(tenantId, "SUITE_CUSTOMIZATION_ROLLBACK", idempotencyKey, newId,
                "PUBLISHED");
        audit("SUITE_CUSTOMIZATION_ROLLBACK", tenantId, newId, summary);
        return get(tenantId, newId);
    }

    // ---------------------------------------------------------------- 生效配置

    /**
     * 处理配置，入参依次为租户标识、套件编码、版本号。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 配置
     */
    public EffectiveConfig effectiveConfig(String tenantId, String suiteCode, String version) {
        return effective(tenantId, suiteCode, version);
    }

    /**
     * 已发布覆盖层（私有导出用）：objectType → payload。
     */
    public Map<String, Object> publishedOverrides(String tenantId, String suiteCode,
                                                  String version) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (CustomizationRepository.Row row : repository.latestPublished(tenantId, suiteCode)) {
            result.put(row.objectType(), payload(row.payloadJson()));
        }
        return result;
    }

    private EffectiveConfig effective(String tenantId, String suiteCode, String version) {
        SuiteCatalogProjectionRepository.ProjectionRow projection =
                projectionRepository.find(suiteCode, version)
                        .orElseGet(() -> resolveProjection(suiteCode, version));
        String cacheKey = tenantId + "|" + suiteCode + "|" + version;
        CachedConfig cached = cache.get(cacheKey);
        SuiteConfigAssembler.Assembled assembled = cached != null && cached.valid()
                ? cached.assembled() : null;
        if (assembled == null) {
            List<SuiteConfigAssembler.PublishedOverride> overrides = new ArrayList<>();
            for (CustomizationRepository.Row row : repository.latestPublished(tenantId, suiteCode)) {
                overrides.add(new SuiteConfigAssembler.PublishedOverride(row.customizationId(),
                        row.objectType(), row.version(), payload(row.payloadJson())));
            }
            Map<String, String> grayFlags = grayFlags(tenantId, suiteCode);
            assembled = assembler.assemble(projection.manifestJson(),
                    projection.configSchemaJson(), overrides, grayFlags);
            cache.put(cacheKey, new CachedConfig(assembled,
                    System.currentTimeMillis() + CACHE_TTL_MILLIS));
        }
        List<AppliedOverride> applied = assembled.applied().stream()
                .map(item -> new AppliedOverride(item.customizationId(), item.objectType(),
                        item.version()))
                .toList();
        return new EffectiveConfig(tenantId, suiteCode, version, assembled.configHash(),
                assembled.config(), applied);
    }

    private Map<String, String> grayFlags(String tenantId, String suiteCode) {
        Map<String, String> flags = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT flag_key, enabled FROM tenant_feature_flag
                         WHERE tenant_id = ? AND (suite_code = ? OR source = 'MANUAL')
                        """,
                rs -> {
                    flags.put(rs.getString("flag_key"), Boolean.toString(rs.getBoolean("enabled")));
                }, tenantId, suiteCode);
        return flags;
    }

    // ---------------------------------------------------------------- 校验与工具

    private record Validated(String suiteCode, String objectType, Map<String, Object> payload) {
    }

    private Validated validateDraft(String tenantId, CustomizationDraft draft) {
        if (draft == null) {
            throw SuiteFactoryErrors.manifestInvalid("请求体不能为空");
        }
        String objectType = normalizeObjectType(draft.objectType());
        if (draft.suiteCode() == null || draft.suiteCode().isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("suiteCode 为必填");
        }
        if (draft.payload() == null || draft.payload().isEmpty()) {
            throw SuiteFactoryErrors.manifestInvalid("payload 为必填");
        }
        assertTenantExists(tenantId);
        SuiteCatalogProjectionRepository.ProjectionRow projection =
                resolveProjection(draft.suiteCode(), null);
        List<String> errors = validator.validate(objectType, draft.payload(),
                parse(projection.manifestJson()), parse(projection.configSchemaJson()));
        if (!errors.isEmpty()) {
            throw SuiteFactoryErrors.validationFailed("配置校验不通过：" + String.join("；", errors));
        }
        return new Validated(draft.suiteCode(), objectType, draft.payload());
    }

    private SuiteCatalogProjectionRepository.ProjectionRow resolveProjection(String suiteCode,
                                                                            String version) {
        if (version != null && !version.isBlank()) {
            return projectionRepository.find(suiteCode, version)
                    .orElseThrow(() -> ApiException.notFound(
                            "套件版本投影不存在：" + suiteCode + "@" + version));
        }
        return projectionRepository.latestPublished(suiteCode)
                .orElseThrow(() -> ApiException.notFound("套件目录投影不存在：" + suiteCode));
    }

    private void assertTenantExists(String tenantId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM tenant WHERE tenant_id = ?",
                Integer.class, tenantId);
        if (count == null || count == 0) {
            throw ApiException.notFound("租户不存在：" + tenantId);
        }
    }

    /** 租户隔离：非平台运维角色只能访问路径中的本租户。 */
    private void assertTenantAccess(String tenantId) {
        String current = TenantContext.tenantId();
        if (current == null || current.isBlank()) {
            if (!TenantContext.isPlatformOperator()) {
                throw ApiException.forbidden("缺少租户上下文");
            }
            return;
        }
        if (!current.equals(tenantId) && !TenantContext.isPlatformOperator()) {
            throw ApiException.forbidden("禁止跨租户访问自定义配置");
        }
    }

    private CustomizationRepository.Row require(String tenantId, String customizationId) {
        CustomizationRepository.Row row = repository.find(customizationId)
                .orElseThrow(() -> ApiException.notFound("自定义不存在：" + customizationId));
        if (!row.tenantId().equals(tenantId)) {
            throw ApiException.notFound("自定义不存在：" + customizationId);
        }
        return row;
    }

    private static String normalizeObjectType(String objectType) {
        if (objectType == null) {
            throw SuiteFactoryErrors.manifestInvalid("objectType 为必填");
        }
        String value = objectType.trim().toUpperCase(Locale.ROOT);
        if (!OBJECT_TYPES.contains(value)) {
            throw SuiteFactoryErrors.manifestInvalid("objectType 只能是 " + OBJECT_TYPES);
        }
        return value;
    }

    private CustomizationView view(CustomizationRepository.Row row) {
        ValidationView validation = parseValidation(row.validationJson());
        return new CustomizationView(row.customizationId(), row.tenantId(), row.objectType(),
                row.suiteCode(), row.status(), row.version(),
                row.effectiveAt() == null ? null : row.effectiveAt().toString(),
                payload(row.payloadJson()), validation, row.createdBy(),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    private void emitChanged(String topic, String eventType, String tenantId, String suiteCode,
                             String objectType, String customizationId, int version,
                             String configHash, Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("suiteCode", suiteCode);
        body.put("objectType", objectType);
        body.put("customizationId", customizationId);
        body.put("version", version);
        body.put("configHash", configHash);
        if (extra != null) {
            body.putAll(extra);
        }
        events.publish(topic, eventType, body);
    }

    private CustomizationView replay(String tenantId, String scope, String idempotencyKey,
                                     String requestHash) {
        IdempotencyRepository.Record existing = idempotency.find(tenantId, scope, idempotencyKey)
                .orElseThrow(() -> SuiteFactoryErrors.conflict("幂等键状态丢失，请稍后重试"));
        if (!existing.requestHash().equals(requestHash)) {
            throw SuiteFactoryErrors.conflict("相同 Idempotency-Key 的请求内容不一致");
        }
        if (existing.resourceId() == null || existing.resourceId().isBlank()) {
            throw SuiteFactoryErrors.conflict("请求正在处理中，请稍后重试");
        }
        return get(tenantId, existing.resourceId());
    }

    private void invalidate(String tenantId, String suiteCode) {
        cache.keySet().removeIf(key -> key.startsWith(tenantId + "|" + suiteCode + "|"));
    }

    private void audit(String action, String tenantId, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "suite_customization",
                objectId, "SUCCESS", detail, TenantContext.requestId(), null, Instant.now()));
    }

    private static Map<String, Object> payload(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("配置 JSON 序列化失败", ex);
        }
    }

    private static ValidationView validation(boolean passed) {
        return new ValidationView(passed, List.of());
    }

    private static ValidationView parseValidation(String json) {
        if (json == null || json.isBlank()) {
            return new ValidationView(true, List.of());
        }
        try {
            return MAPPER.readValue(json, ValidationView.class);
        } catch (JsonProcessingException ex) {
            return new ValidationView(true, List.of());
        }
    }
}
