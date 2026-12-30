package com.fenglin.cloud.integration.instance;

import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 实例 API DTO（contracts/connector.openapi.yaml Instance）。
 */
public final class InstanceDtos {

    private InstanceDtos() {
    }

    public record RateLimit(Integer maxRequestsPerSecond, Integer maxConcurrency, Integer burst) {
    }

    public record CreateRequest(String connectorCode, String name, String endpoint,
                                String authType, Map<String, Object> credential,
                                String networkProfile, RateLimit rateLimit, String timezone,
                                List<MappingDocument> mappings, List<String> tags) {
    }

    public record UpdateRequest(String name, String endpoint, String status,
                                String networkProfile, RateLimit rateLimit, String timezone,
                                List<String> tags) {
    }

    public record RotateRequest(String authType, Map<String, Object> credential,
                                Integer overlapMinutes) {
    }

    public record RotateResult(String credentialFingerprint, Instant rotatedAt,
                               Instant oldCredentialExpiresAt) {
    }

    public record HealthView(Instant lastCheckAt, String status, String message) {
    }

    public record InstanceView(String instanceId, String connectorCode, String name,
                               String endpoint, String status, String authType,
                               String credentialFingerprint, Instant credentialRotatedAt,
                               String networkProfile, RateLimit rateLimit, String timezone,
                               List<String> tags, HealthView health, Instant createdAt,
                               Instant updatedAt) {
    }

    public record ConnectionTestRequest(String objectCode, Integer dryRunLimit) {
    }

    public record Check(String name, boolean ok, String message) {
    }

    public record ConnectionTestResult(boolean ok, int latencyMs, List<Check> checks,
                                       Integer sampleCount) {
    }
}
