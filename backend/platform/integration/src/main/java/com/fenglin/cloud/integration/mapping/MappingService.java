package com.fenglin.cloud.integration.mapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.mapping.MappingDtos.MappingPreview;
import com.fenglin.cloud.integration.mapping.MappingDtos.PreviewRequest;
import com.fenglin.cloud.integration.mapping.MappingDtos.PreviewRow;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingError;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingModels.ValidationResult;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.IntegrationErrors;
import com.fenglin.cloud.integration.support.Json;

/**
 * 映射服务：保存即新版本草稿；校验通过后激活（契约无独立 activate，validate 承担发布语义）。
 */
@Service
public class MappingService {

    private final MappingRepository repository;
    private final MappingValidator validator;
    private final MappingEngine engine;
    private final InstanceRepository instanceRepository;
    private final ObjectProvider<MappingSampleProvider> sampleProvider;
    private final AuditClient auditClient;
    private final Json json;

    public MappingService(MappingRepository repository, MappingValidator validator,
                          MappingEngine engine, InstanceRepository instanceRepository,
                          ObjectProvider<MappingSampleProvider> sampleProvider,
                          AuditClient auditClient, Json json) {
        this.repository = repository;
        this.validator = validator;
        this.engine = engine;
        this.instanceRepository = instanceRepository;
        this.sampleProvider = sampleProvider;
        this.auditClient = auditClient;
        this.json = json;
    }

    /**
     * 保存相关数据，入参依次为实例、编码、文档。
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @param document 文档
     *
     * @return 相关数据
     */
    @Transactional
    public MappingDocument save(String instanceId, String objectCode, MappingDocument document) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = requireInstance(tenantId, instanceId);
        MappingDocument normalized = new MappingDocument(objectCode, document.direction(),
                document.version(), document.mode(), document.idempotencyKey(), document.rules(),
                document.defaults(), document.postConditions());
        requireDirection(normalized.direction());
        ValidationResult validation = validator.validate(normalized, instance.connectorCode());
        if (!validation.passed()) {
            throw IntegrationErrors.invalidMapping(describe(validation));
        }
        int version = repository.nextVersion(instanceId, objectCode, normalized.direction());
        MappingDocument versioned = normalized.withVersion(version);
        repository.insert(tenantId, instanceId, versioned,
                Hashing.sha256(json.canonical(versioned)), TenantContext.userId());
        audit("connector.mapping.save", instanceId + "/" + objectCode,
                "direction=" + versioned.direction() + ",version=" + version);
        return versioned;
    }

    /** 创建实例时写入首个生效映射（版本 1，直接 ACTIVE）。 */
    @Transactional
    public MappingDocument saveInitial(String instanceId, String connectorCode,
                                       MappingDocument document) {
        String tenantId = TenantContext.requireTenantId();
        requireDirection(document.direction());
        ValidationResult validation = validator.validate(document, connectorCode);
        if (!validation.passed()) {
            throw IntegrationErrors.invalidMapping(describe(validation));
        }
        int version = repository.nextVersion(instanceId, document.objectCode(),
                document.direction());
        MappingDocument versioned = document.withVersion(version);
        String mappingId = repository.insert(tenantId, instanceId, versioned,
                Hashing.sha256(json.canonical(versioned)), TenantContext.userId());
        repository.activate(tenantId, new MappingRepository.MappingRow(mappingId, tenantId,
                instanceId, versioned.objectCode(), versioned.direction(), version, "DRAFT",
                versioned, null));
        return versioned;
    }

    /**
     * 处理相关数据，入参依次为实例、编码、direction 入参。
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @param direction direction 入参
     *
     * @return 相关数据
     */
    public MappingDocument active(String instanceId, String objectCode, String direction) {
        String tenantId = TenantContext.requireTenantId();
        String resolved = direction == null || direction.isBlank() ? "INBOUND"
                : direction.trim().toUpperCase();
        return repository.findActive(tenantId, instanceId, objectCode, resolved)
                .map(MappingRepository.MappingRow::document)
                .orElseThrow(() -> ApiException.notFound(
                        "映射不存在或未生效：" + objectCode + "/" + resolved));
    }

    /**
     * 校验相关数据，入参依次为实例、编码、direction 入参。
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @param direction direction 入参
     *
     * @return 相关数据
     */
    public ValidationResult validate(String instanceId, String objectCode, String direction) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = requireInstance(tenantId, instanceId);
        String resolved = direction == null || direction.isBlank() ? "INBOUND"
                : direction.trim().toUpperCase();
        requireDirection(resolved);
        MappingRepository.MappingRow row = repository
                .findLatest(tenantId, instanceId, objectCode, resolved)
                .orElseThrow(() -> ApiException.notFound(
                        "映射不存在：" + objectCode + "/" + resolved));
        ValidationResult result = validator.validate(row.document(), instance.connectorCode());
        if (result.passed()) {
            repository.activate(tenantId, row);
            audit("connector.mapping.activate", instanceId + "/" + objectCode,
                    "direction=" + resolved + ",version=" + row.version());
        }
        return result;
    }

    /**
     * 处理相关数据，入参依次为实例、编码、请求体。
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public MappingPreview preview(String instanceId, String objectCode, PreviewRequest request) {
        String tenantId = TenantContext.requireTenantId();
        String direction = request.direction() == null || request.direction().isBlank()
                ? "INBOUND" : request.direction().trim().toUpperCase();
        MappingRepository.MappingRow row = repository
                .findLatest(tenantId, instanceId, objectCode, direction)
                .or(() -> repository.findActive(tenantId, instanceId, objectCode, direction))
                .orElseThrow(() -> ApiException.notFound(
                        "映射不存在：" + objectCode + "/" + direction));
        int limit = request.limit() == null ? 20 : Math.min(20, Math.max(1, request.limit()));
        List<Map<String, Object>> samples = request.sample() == null || request.sample().isEmpty()
                ? fetchSamples(tenantId, instanceId, objectCode, limit)
                : request.sample().subList(0, Math.min(limit, request.sample().size()));

        List<PreviewRow> rows = new ArrayList<>();
        int mapped = 0;
        int failed = 0;
        for (Map<String, Object> sample : samples) {
            MappingResult result = engine.apply(row.document(), sample, tenantId);
            if (result.errors().isEmpty()) {
                mapped++;
            } else {
                failed++;
            }
            rows.add(new PreviewRow(sample, result.target(),
                    result.errors().stream().map(MappingError::reason).toList()));
        }
        return new MappingPreview(samples.size(), mapped, failed, rows);
    }

    private List<Map<String, Object>> fetchSamples(String tenantId, String instanceId,
                                                   String objectCode, int limit) {
        MappingSampleProvider provider = sampleProvider.getIfAvailable();
        if (provider == null) {
            return List.of();
        }
        return provider.fetch(tenantId, instanceId, objectCode, limit);
    }

    private InstanceRepository.InstanceRow requireInstance(String tenantId, String instanceId) {
        return instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
    }

    private void requireDirection(String direction) {
        if (!"INBOUND".equals(direction) && !"OUTBOUND".equals(direction)) {
            throw IntegrationErrors.invalidMapping("direction 只能是 INBOUND / OUTBOUND");
        }
    }

    private String describe(ValidationResult result) {
        return result.errors().stream().findFirst()
                .map(error -> (error.sourcePath() == null ? "" : error.sourcePath() + " ")
                        + (error.targetField() == null ? "" : error.targetField() + " ")
                        + error.reason()).orElse("映射校验未通过");
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "connector_mapping", objectId, "SUCCESS", detail));
    }
}
