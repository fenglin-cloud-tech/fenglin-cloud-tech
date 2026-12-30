package com.fenglin.cloud.integration.instance;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;

/**
 * 实例 API DTO（contracts/connector.openapi.yaml Instance）。
 */
public final class InstanceDtos {

    private InstanceDtos() {
    }

    /**
     * 速率记录，作为集成平台域内部传递的数据载体。
     */
    public record RateLimit(Integer maxRequestsPerSecond, Integer maxConcurrency, Integer burst) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record CreateRequest(String connectorCode, String name, String endpoint,
                                String authType, Map<String, Object> credential,
                                String networkProfile, RateLimit rateLimit, String timezone,
                                List<MappingDocument> mappings, List<String> tags) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record UpdateRequest(String name, String endpoint, String status,
                                String networkProfile, RateLimit rateLimit, String timezone,
                                List<String> tags) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record RotateRequest(String authType, Map<String, Object> credential,
                                Integer overlapMinutes) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record RotateResult(String credentialFingerprint, Instant rotatedAt,
                               Instant oldCredentialExpiresAt) {
    }

    /**
     * 集成平台视图对象，仅承载对外展示字段。
     */
    public record HealthView(Instant lastCheckAt, String status, String message) {
    }

    /**
     * 实例视图对象，仅承载对外展示字段。
     */
    public record InstanceView(String instanceId, String connectorCode, String name,
                               String endpoint, String status, String authType,
                               String credentialFingerprint, Instant credentialRotatedAt,
                               String networkProfile, RateLimit rateLimit, String timezone,
                               List<String> tags, HealthView health, Instant createdAt,
                               Instant updatedAt) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record ConnectionTestRequest(String objectCode, Integer dryRunLimit) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record Check(String name, boolean ok, String message) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record ConnectionTestResult(boolean ok, int latencyMs, List<Check> checks,
                                       Integer sampleCount) {
    }
}
