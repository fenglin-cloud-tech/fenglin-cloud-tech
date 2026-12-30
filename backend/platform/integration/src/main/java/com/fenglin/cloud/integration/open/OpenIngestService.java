package com.fenglin.cloud.integration.open;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.instance.AuthType;
import com.fenglin.cloud.integration.instance.CredentialCipher;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.mapping.MappingEngine;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingError;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingRepository;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.sync.LoopSuppressor;
import com.fenglin.cloud.integration.sync.SyncRecordRepository;
import com.fenglin.cloud.integration.webhook.WebhookService;

/**
 * 开放入站端点（设计 02 §11.2）：HMAC-SHA256 签名 + ±5 分钟时间窗 + nonce 去重，
 * PUSH 接入（POS 交易、OA 审批结果、设备事件）按幂等键去重。
 */
@Service
public class OpenIngestService {

    private final InstanceRepository instanceRepository;
    private final CredentialCipher credentialCipher;
    private final ConnectorCatalogRepository catalogRepository;
    private final MappingRepository mappingRepository;
    private final MappingEngine mappingEngine;
    private final SyncRecordRepository recordRepository;
    private final LoopSuppressor loopSuppressor;
    private final WebhookService webhookService;
    private final JdbcTemplate jdbc;
    private final IntegrationProperties properties;
    private final Json json;
    private final Clock clock;

    public OpenIngestService(InstanceRepository instanceRepository,
                             CredentialCipher credentialCipher,
                             ConnectorCatalogRepository catalogRepository,
                             MappingRepository mappingRepository, MappingEngine mappingEngine,
                             SyncRecordRepository recordRepository, LoopSuppressor loopSuppressor,
                             WebhookService webhookService, JdbcTemplate jdbc,
                             IntegrationProperties properties, Json json, Clock clock) {
        this.instanceRepository = instanceRepository;
        this.credentialCipher = credentialCipher;
        this.catalogRepository = catalogRepository;
        this.mappingRepository = mappingRepository;
        this.mappingEngine = mappingEngine;
        this.recordRepository = recordRepository;
        this.loopSuppressor = loopSuppressor;
        this.webhookService = webhookService;
        this.jdbc = jdbc;
        this.properties = properties;
        this.json = json;
        this.clock = clock;
    }

    public Map<String, Object> ingest(String instanceId, String timestampHeader, String nonce,
                                      String signature, String body) {
        InstanceRepository.InstanceRow instance = instanceRepository.findById(instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        if (!AuthType.HMAC_SHA256.name().equalsIgnoreCase(instance.authType())) {
            throw new ApiException("FL100401", "入站端点仅支持 HMAC_SHA256 认证的实例",
                    HttpStatus.UNAUTHORIZED);
        }
        long timestamp = parseTimestamp(timestampHeader);
        long now = Instant.now(clock).getEpochSecond();
        if (Math.abs(now - timestamp) > properties.getSecurity().getIngestWindowSeconds()) {
            throw new ApiException("FL100401", "签名时间窗超出 ±"
                    + properties.getSecurity().getIngestWindowSeconds() + " 秒",
                    HttpStatus.UNAUTHORIZED);
        }
        if (nonce == null || nonce.trim().length() < 8 || nonce.trim().length() > 80) {
            throw new ApiException("FL100401", "缺少合法 nonce", HttpStatus.UNAUTHORIZED);
        }
        Map<String, Object> credential = decrypt(instance);
        String secret = String.valueOf(credential.get("hmacSecret"));
        String canonical = timestamp + "." + nonce.trim() + "." + body;
        String expected = hmacHex(secret, canonical);
        if (!Hashing.constantTimeEquals(expected, signature)) {
            throw new ApiException("FL100401", "入站签名校验失败", HttpStatus.UNAUTHORIZED);
        }
        rememberNonce(instanceId, nonce.trim());

        TenantContext.set(TenantContext.requestId(), instance.tenantId(), "connector-ingest",
                "inbound-connector", Set.of(), Set.of(), "fl-mid-integration");

        ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                .orElseThrow(() -> ApiException.notFound("连接器目录缺失"));
        JsonNode root = json.read(body);
        List<JsonNode> records = new ArrayList<>();
        if (root.path("records").isArray()) {
            root.path("records").forEach(records::add);
        } else {
            records.add(root);
        }
        int accepted = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (JsonNode node : records) {
            String objectCode = node.path("objectCode").asText(null);
            String externalId = node.path("externalId").asText(null);
            if (objectCode == null || externalId == null) {
                failed++;
                errors.add("记录缺少 objectCode / externalId");
                continue;
            }
            MappingRepository.MappingRow mapping = mappingRepository
                    .findActive(instance.tenantId(), instanceId, objectCode, "INBOUND")
                    .orElse(null);
            if (mapping == null) {
                failed++;
                errors.add(objectCode + " 缺少生效的 INBOUND 映射");
                continue;
            }
            Map<String, Object> data = node.path("data").isObject()
                    ? json.mapper().convertValue(node.path("data"), Map.class) : Map.of();
            MappingResult mapped = mappingEngine.apply(mapping.document(), data,
                    instance.tenantId());
            if (!mapped.errors().isEmpty()) {
                failed++;
                errors.add(objectCode + "/" + externalId + "："
                        + mapped.errors().stream().map(MappingError::reason)
                                .reduce((a, b) -> a + "; " + b).orElse("映射失败"));
                continue;
            }
            int version = Math.max(1, node.path("version").asInt(1));
            Instant updatedAt = parseInstant(node.path("updatedAt").asText(null));
            String origin = node.path("origin").asText("EXTERNAL");
            String sourceEventId = node.path("sourceEventId").asText(null);
            String payload = json.canonical(mapped.target());
            String hash = Hashing.sha256(payload);
            if (loopSuppressor.suppressed(instance.tenantId(), instanceId, objectCode,
                    externalId, sourceEventId, hash)) {
                skipped++;
                continue;
            }
            var existing = recordRepository.find(instance.tenantId(), instanceId, objectCode,
                    externalId);
            if (existing.isPresent() && version < existing.get().version()) {
                throw new ApiException("FL140106",
                        "版本回退：externalId=" + externalId + "，当前版本 "
                                + existing.get().version() + "，入站版本 " + version,
                        HttpStatus.CONFLICT);
            }
            if (existing.isPresent() && version == existing.get().version()
                    && hash.equals(existing.get().contentHash())) {
                skipped++;
                continue;
            }
            recordRepository.upsert(instance.tenantId(), instanceId, objectCode, externalId,
                    version, hash, payload, false, origin, updatedAt, null);
            accepted++;
            try {
                webhookService.enqueueEvent(instance.tenantId(), instanceId,
                        definition.connectorCode(), objectCode, externalId,
                        existing.isPresent() ? "updated" : "created", version,
                        Instant.now(clock), mapping.version(), origin, null, mapped.target());
            } catch (RuntimeException ignored) {
                // Webhook 入队失败不影响入站写入
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", accepted);
        result.put("skipped", skipped);
        result.put("failed", failed);
        result.put("errors", errors);
        return result;
    }

    private Map<String, Object> decrypt(InstanceRepository.InstanceRow instance) {
        String cipher = instance.credentialCipher();
        if (cipher == null || cipher.isBlank()) {
            return Map.of();
        }
        try {
            return credentialCipher.decrypt(instance.instanceId(), cipher);
        } catch (RuntimeException ex) {
            throw new ApiException("FL100401", "入站凭据不可用", HttpStatus.UNAUTHORIZED);
        }
    }

    private void rememberNonce(String instanceId, String nonce) {
        Instant now = Instant.now(clock);
        jdbc.update("DELETE FROM ingest_nonce WHERE expires_at < ?", Timestamp.from(now));
        try {
            jdbc.update("""
                            INSERT INTO ingest_nonce (instance_id, nonce, created_at, expires_at)
                            VALUES (?, ?, ?, ?)
                            """, instanceId, nonce, Timestamp.from(now),
                    Timestamp.from(now.plus(Duration.ofMinutes(10))));
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL100409", "nonce 已使用（疑似重放攻击）", HttpStatus.CONFLICT);
        }
    }

    private long parseTimestamp(String value) {
        try {
            return Long.parseLong(value == null ? "" : value.trim());
        } catch (NumberFormatException ex) {
            throw new ApiException("FL100401", "缺少或非法 X-FL-Timestamp", HttpStatus.UNAUTHORIZED);
        }
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(value);
        } catch (RuntimeException ex) {
            try {
                return LocalDateTime.parse(value.replace(' ', 'T'))
                        .atZone(ZoneId.of("Asia/Shanghai")).toInstant();
            } catch (RuntimeException ignored) {
                return Instant.now();
            }
        }
    }

    private static String hmacHex(String secret, String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(
                    mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("HMAC 计算失败", ex);
        }
    }
}
