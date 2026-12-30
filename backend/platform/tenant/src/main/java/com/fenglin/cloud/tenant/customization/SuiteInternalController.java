package com.fenglin.cloud.tenant.customization;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.tenant.customization.CustomizationDtos.EffectiveConfig;

/**
 * 服务间内部 API（/api/internal/**，仅 mTLS + 服务令牌调用）：
 * 有效配置解析、租户覆盖读取、套件目录投影同步。
 */
@Tag(name = "租户 · SuiteInternal")
@RestController
@InternalEndpoint
public class SuiteInternalController {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final CustomizationService customizationService;
    private final SuiteCatalogProjectionRepository projectionRepository;

    public SuiteInternalController(CustomizationService customizationService,
                                   SuiteCatalogProjectionRepository projectionRepository) {
        this.customizationService = customizationService;
        this.projectionRepository = projectionRepository;
    }

    @GetMapping({
            "/api/v1/internal/suites/{suiteCode}/versions/{version}/effective-config",
            "/api/internal/suites/{suiteCode}/versions/{version}/effective-config"})
    public ApiResponse<EffectiveConfig> effectiveConfig(@PathVariable String suiteCode,
                                                        @PathVariable String version,
                                                        @RequestHeader("X-FL-Tenant") String tenantId) {
        if (suiteCode == null || version == null || tenantId == null || tenantId.isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("suiteCode/version/X-FL-Tenant 均为必填");
        }
        return ApiResponse.ok(customizationService.effectiveConfig(tenantId, suiteCode, version));
    }

    /** 私有导出：读取租户已发布覆盖层（不返回草稿）。 */
    @GetMapping({
            "/api/v1/internal/tenants/{tenantId}/suite-customizations/overrides",
            "/api/internal/tenants/{tenantId}/suite-customizations/overrides"})
    public ApiResponse<Map<String, Object>> overrides(@PathVariable String tenantId,
                                                      @RequestParam String suiteCode,
                                                      @RequestParam(required = false) String version) {
        return ApiResponse.ok(customizationService.publishedOverrides(tenantId, suiteCode, version));
    }

    /**
     * 套件目录投影同步（P1 双写过渡；生产由 fl.suite.bundle.published.v1 事件驱动）。
     */
    @PostMapping({"/api/v1/internal/suites/catalog-projection", "/api/internal/suites/catalog-projection"})
    public ApiResponse<Map<String, Object>> syncProjection(@Valid @RequestBody ProjectionSyncRequest request) {
        if (request == null || request.suiteCode() == null || request.version() == null
                || request.manifest() == null || request.checksum() == null) {
            throw SuiteFactoryErrors.manifestInvalid("suiteCode/version/manifest/checksum 均为必填");
        }
        String status = request.status() == null || request.status().isBlank()
                ? "PUBLISHED" : request.status();
        projectionRepository.upsert(new SuiteCatalogProjectionRepository.ProjectionRow(
                request.suiteCode(), request.version(), json(request.manifest()),
                request.configSchema() == null ? null : json(request.configSchema()),
                request.checksum(), request.signatureKeyId(), status, request.replacement(),
                Instant.now()));
        return ApiResponse.ok(Map.of("suiteCode", request.suiteCode(),
                "version", request.version(), "status", status));
    }

    private static String json(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("投影 JSON 序列化失败");
        }
    }

    /**
     * 投影同步请求体，字段与契约 schema 一一对应。
     */
    public record ProjectionSyncRequest(String suiteCode, String version, JsonNode manifest,
                                        JsonNode configSchema, String checksum,
                                        String signatureKeyId, String status, String replacement) {
    }
}
