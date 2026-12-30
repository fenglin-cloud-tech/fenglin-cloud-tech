package com.fenglin.cloud.integration.instance;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.instance.InstanceDtos.CreateRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.HealthView;
import com.fenglin.cloud.integration.instance.InstanceDtos.InstanceView;
import com.fenglin.cloud.integration.instance.InstanceDtos.RateLimit;
import com.fenglin.cloud.integration.instance.InstanceDtos.RotateRequest;
import com.fenglin.cloud.integration.instance.InstanceDtos.RotateResult;
import com.fenglin.cloud.integration.instance.InstanceDtos.UpdateRequest;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingService;
import com.fenglin.cloud.integration.support.Ids;
import com.fenglin.cloud.integration.support.IntegrationErrors;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages.PageInfo;
import com.fenglin.cloud.integration.support.Pages.Paged;

/**
 * 实例与凭据服务（设计 02 §3.4、§4）：
 * 创建时校验 endpoint / 认证 / 限流 / 映射，凭据信封加密且只写不读，轮换保留 10 分钟双活。
 */
@Service
public class InstanceService {

    private static final Duration ROTATION_GUARD = Duration.ofMinutes(10);
    private static final int MAX_TAGS = 20;
    private static final int MAX_TAG_LENGTH = 32;

    private final InstanceRepository repository;
    private final ConnectorCatalogRepository catalogRepository;
    private final CredentialCipher credentialCipher;
    private final EndpointPolicy endpointPolicy;
    private final MappingService mappingService;
    private final IntegrationProperties properties;
    private final AuditClient auditClient;
    private final Json json;
    private final Clock clock;

    public InstanceService(InstanceRepository repository,
                           ConnectorCatalogRepository catalogRepository,
                           CredentialCipher credentialCipher, EndpointPolicy endpointPolicy,
                           MappingService mappingService, IntegrationProperties properties,
                           AuditClient auditClient, Json json, Clock clock) {
        this.repository = repository;
        this.catalogRepository = catalogRepository;
        this.credentialCipher = credentialCipher;
        this.endpointPolicy = endpointPolicy;
        this.mappingService = mappingService;
        this.properties = properties;
        this.auditClient = auditClient;
        this.json = json;
        this.clock = clock;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public InstanceView create(CreateRequest request) {
        String tenantId = TenantContext.requireTenantId();
        if (request == null) {
            throw IntegrationErrors.invalidInstance("请求体不能为空");
        }
        String name = requireName(request.name());
        ConnectorDefinition definition = catalogRepository.find(request.connectorCode())
                .orElseThrow(() -> IntegrationErrors.invalidInstance(
                        "连接器不存在：" + request.connectorCode()));
        if ("DEPRECATED".equalsIgnoreCase(definition.status())) {
            throw IntegrationErrors.invalidInstance(
                    "连接器已下线，不可新建实例：" + request.connectorCode());
        }
        AuthType authType = AuthType.parse(request.authType());
        if (authType != AuthType.NONE && !definition.authTypes().contains(authType.name())) {
            throw IntegrationErrors.invalidInstance("连接器 " + definition.connectorCode()
                    + " 不支持认证方式：" + authType.name());
        }
        CredentialValidator.validate(authType, request.credential());
        String networkProfile = networkProfile(request.networkProfile());
        endpointPolicy.validateInstanceEndpoint(request.endpoint(), networkProfile);
        RateLimit rateLimit = normalizeRateLimit(request.rateLimit());
        String timezone = timezone(request.timezone());
        List<String> tags = normalizeTags(request.tags());
        if (request.mappings() == null || request.mappings().isEmpty()) {
            throw IntegrationErrors.invalidInstance("至少需要 1 个对象的字段映射");
        }
        long active = repository.countActive(tenantId);
        if (active >= properties.getQuota().getMaxInstances()) {
            throw IntegrationErrors.quotaExceeded("连接器实例配额已用尽（上限 "
                    + properties.getQuota().getMaxInstances() + "）");
        }

        Instant now = Instant.now(clock);
        String instanceId = Ids.newId("cin_");
        String cipher = credentialCipher.encrypt(instanceId, request.credential());
        String fingerprint = credentialCipher.fingerprint(request.credential());
        InstanceRepository.InstanceRow row = new InstanceRepository.InstanceRow(
                instanceId, tenantId, definition.connectorCode(), name, request.endpoint().trim(),
                authType.name(), cipher, fingerprint, null, null, null, null, networkProfile,
                json.write(rateLimit), timezone, json.write(tags), "ACTIVE", "UNKNOWN", null, null,
                now, now);
        try {
            repository.insert(row);
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL140101", "实例名称已存在：" + name,
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        for (MappingDocument mapping : request.mappings()) {
            if (definition.object(mapping.objectCode()) == null) {
                throw IntegrationErrors.invalidMapping("连接器未声明对象：" + mapping.objectCode());
            }
            mappingService.saveInitial(instanceId, definition.connectorCode(), mapping);
        }
        audit("connector.instance.create", instanceId,
                "connectorCode=" + definition.connectorCode() + ",authType=" + authType.name());
        return view(repository.find(tenantId, instanceId).orElseThrow());
    }

    /**
     * 查询列表相关数据，入参依次为状态、连接器编码、页码、每页条数。
     *
     * @param status 状态
     *
     * @param connectorCode 连接器编码
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Paged<InstanceView> list(String status, String connectorCode, int page, int size) {
        String tenantId = TenantContext.requireTenantId();
        List<InstanceView> items = repository
                .list(tenantId, status, connectorCode, (page - 1) * size, size)
                .stream().map(this::view).toList();
        return new Paged<>(items,
                new PageInfo(page, size, repository.count(tenantId, status, connectorCode)));
    }

    /**
     * 获取相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public InstanceView get(String instanceId) {
        return view(requireInstance(TenantContext.requireTenantId(), instanceId));
    }

    /**
     * 更新相关数据，入参依次为实例、请求体。
     *
     * @param instanceId 实例
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public InstanceView update(String instanceId, UpdateRequest request) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow current = requireInstance(tenantId, instanceId);
        if (request == null) {
            throw IntegrationErrors.invalidInstance("请求体不能为空");
        }
        String name = request.name() == null ? current.name() : requireName(request.name());
        String endpoint = request.endpoint() == null ? current.endpoint() : request.endpoint();
        String networkProfile = request.networkProfile() == null ? current.networkProfile()
                : networkProfile(request.networkProfile());
        endpointPolicy.validateInstanceEndpoint(endpoint, networkProfile);
        RateLimit rateLimit = request.rateLimit() == null ? rateLimitOf(current)
                : normalizeRateLimit(request.rateLimit());
        String timezone = request.timezone() == null ? current.timezone()
                : timezone(request.timezone());
        List<String> tags = request.tags() == null ? tagsOf(current) : normalizeTags(request.tags());
        String status = request.status() == null ? current.status() : request.status().toUpperCase();
        if (!List.of("ACTIVE", "PAUSED", "DISABLED").contains(status)) {
            throw IntegrationErrors.invalidInstance("status 只能是 ACTIVE / PAUSED / DISABLED");
        }
        repository.updateConfig(tenantId, instanceId, name, endpoint.trim(), networkProfile,
                json.write(rateLimit), timezone, json.write(tags), status, Instant.now(clock));
        audit("connector.instance.update", instanceId, "status=" + status);
        return view(repository.find(tenantId, instanceId).orElseThrow());
    }

    /**
     * 停用相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     */
    @Transactional
    public void disable(String instanceId) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow current = requireInstance(tenantId, instanceId);
        if ("DISABLED".equals(current.status())) {
            return;
        }
        repository.updateStatus(tenantId, instanceId, "DISABLED", Instant.now(clock));
        audit("connector.instance.disable", instanceId, "previousStatus=" + current.status());
    }

    /**
     * 处理相关数据，入参依次为实例、请求体。
     *
     * @param instanceId 实例
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RotateResult rotate(String instanceId, RotateRequest request) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow current = requireInstance(tenantId, instanceId);
        if (request == null || request.credential() == null) {
            throw IntegrationErrors.invalidInstance("轮换请求缺少 credential");
        }
        AuthType authType = AuthType.parse(
                request.authType() == null ? current.authType() : request.authType());
        ConnectorDefinition definition = catalogRepository.find(current.connectorCode())
                .orElseThrow(() -> IntegrationErrors.invalidInstance(
                        "连接器不存在：" + current.connectorCode()));
        if (authType != AuthType.NONE && !definition.authTypes().contains(authType.name())) {
            throw IntegrationErrors.invalidInstance(
                    "连接器不支持认证方式：" + authType.name());
        }
        CredentialValidator.validate(authType, request.credential());
        Instant now = Instant.now(clock);
        if (current.credentialRotatedAt() != null
                && now.isBefore(current.credentialRotatedAt().plus(ROTATION_GUARD))) {
            throw IntegrationErrors.credentialRotating("凭据轮换中：旧凭据双活窗口未结束");
        }
        int overlapMinutes = request.overlapMinutes() == null ? 10
                : Math.min(60, Math.max(0, request.overlapMinutes()));
        String cipher = credentialCipher.encrypt(instanceId, request.credential());
        String fingerprint = credentialCipher.fingerprint(request.credential());
        Instant oldExpires = now.plus(Duration.ofMinutes(overlapMinutes));
        repository.updateCredential(tenantId, instanceId, authType.name(), cipher, fingerprint,
                current.credentialCipher(), current.credentialFp(),
                overlapMinutes == 0 ? null : oldExpires, now);
        audit("connector.credential.rotate", instanceId,
                "authType=" + authType.name() + ",overlapMinutes=" + overlapMinutes);
        return new RotateResult(fingerprint, now, overlapMinutes == 0 ? null : oldExpires);
    }

    /**
     * 处理凭据，入参依次为实例。
     *
     * @param instance 实例
     *
     * @return 凭据
     */
    public Map<String, Object> credential(InstanceRepository.InstanceRow instance) {
        return credentialCipher.decrypt(instance.instanceId(), instance.credentialCipher());
    }

    /**
     * 处理实例，入参依次为租户标识、实例。
     *
     * @param tenantId 租户标识
     *
     * @param instanceId 实例
     *
     * @return 实例
     */
    public InstanceRepository.InstanceRow requireInstance(String tenantId, String instanceId) {
        return repository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
    }

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public InstanceView view(InstanceRepository.InstanceRow row) {
        return new InstanceView(row.instanceId(), row.connectorCode(), row.name(), row.endpoint(),
                row.status(), row.authType(), row.credentialFp(), row.credentialRotatedAt(),
                row.networkProfile(), rateLimitOf(row), row.timezone(), tagsOf(row),
                new HealthView(row.lastCheckAt(), row.healthStatus(), row.healthMessage()),
                row.createdAt(), row.updatedAt());
    }

    /**
     * 处理速率，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 速率
     */
    public RateLimit rateLimitOf(InstanceRepository.InstanceRow row) {
        if (row.rateLimitJson() == null || row.rateLimitJson().isBlank()) {
            return new RateLimit(20, 4, null);
        }
        return json.mapper().convertValue(json.read(row.rateLimitJson()), RateLimit.class);
    }

    /**
     * 处理相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 相关数据
     */
    public List<String> tagsOf(InstanceRepository.InstanceRow row) {
        if (row.tagsJson() == null || row.tagsJson().isBlank()) {
            return List.of();
        }
        return json.mapper().convertValue(json.read(row.tagsJson()),
                json.mapper().getTypeFactory().constructCollectionType(List.class, String.class));
    }

    private String requireName(String value) {
        if (value == null || value.isBlank()) {
            throw IntegrationErrors.invalidInstance("name 必填");
        }
        String name = value.trim();
        if (name.length() > 128) {
            throw IntegrationErrors.invalidInstance("name 长度不能超过 128");
        }
        return name;
    }

    private String networkProfile(String value) {
        String profile = value == null || value.isBlank() ? "PUBLIC" : value.trim().toUpperCase();
        if (!List.of("PUBLIC", "PRIVATE_VPC", "PROXY").contains(profile)) {
            throw IntegrationErrors.invalidInstance(
                    "networkProfile 只能是 PUBLIC / PRIVATE_VPC / PROXY");
        }
        return profile;
    }

    private String timezone(String value) {
        String zone = value == null || value.isBlank() ? "Asia/Shanghai" : value.trim();
        try {
            ZoneId.of(zone);
        } catch (RuntimeException ex) {
            throw IntegrationErrors.invalidInstance("timezone 非法：" + zone);
        }
        return zone;
    }

    private RateLimit normalizeRateLimit(RateLimit input) {
        int rps = input == null || input.maxRequestsPerSecond() == null
                ? 20 : input.maxRequestsPerSecond();
        int concurrency = input == null || input.maxConcurrency() == null
                ? 4 : input.maxConcurrency();
        Integer burst = input == null ? null : input.burst();
        if (rps < 1 || rps > 5000) {
            throw IntegrationErrors.invalidInstance("maxRequestsPerSecond 需在 1~5000");
        }
        if (concurrency < 1 || concurrency > 50) {
            throw IntegrationErrors.invalidInstance("maxConcurrency 需在 1~50");
        }
        if (burst != null && (burst < 1 || burst > 1000)) {
            throw IntegrationErrors.invalidInstance("burst 需在 1~1000");
        }
        return new RateLimit(rps, concurrency, burst);
    }

    private List<String> normalizeTags(List<String> input) {
        if (input == null) {
            return List.of();
        }
        if (input.size() > MAX_TAGS) {
            throw IntegrationErrors.invalidInstance("tags 数量不能超过 " + MAX_TAGS);
        }
        return input.stream().map(tag -> {
            if (tag == null || tag.isBlank() || tag.length() > MAX_TAG_LENGTH) {
                throw IntegrationErrors.invalidInstance(
                        "tag 非空且长度不能超过 " + MAX_TAG_LENGTH);
            }
            return tag.trim();
        }).toList();
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "connector_instance", objectId, "SUCCESS", detail));
    }
}
