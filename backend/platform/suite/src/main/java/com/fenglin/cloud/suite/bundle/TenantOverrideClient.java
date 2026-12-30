package com.fenglin.cloud.suite.bundle;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.suite.config.SuiteFactoryProperties;

/**
 * 读取租户自定义覆盖（私有导出合并用）。
 *
 * <p>租户自定义的 SoR 在 fl-mid-tenant，套件服务不直连其库；通过内部 API 获取
 * 已发布的覆盖层（设计 01 §2.1 / §5.4）。未配置租户服务地址时返回空覆盖，
 * 用于单机/离线导出。</p>
 */
@Component
public class TenantOverrideClient {

    private static final Logger log = LoggerFactory.getLogger(TenantOverrideClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SuiteFactoryProperties properties;

    public TenantOverrideClient(SuiteFactoryProperties properties) {
        this.properties = properties;
    }

    /**
     * 处理相关数据，入参依次为租户标识、套件编码、版本号。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Map<String, Object> overrides(String tenantId, String suiteCode, String version) {
        String baseUrl = properties.getTenantBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            String body = RestClient.create(baseUrl)
                    .get()
                    .uri(uri -> uri.path("/api/internal/tenants/{tenantId}/suite-customizations/overrides")
                            .queryParam("suiteCode", suiteCode)
                            .queryParam("version", version)
                            .build(tenantId))
                    .retrieve()
                    .body(String.class);
            if (body == null || body.isBlank()) {
                return new LinkedHashMap<>();
            }
            Map<String, Object> wrapper = MAPPER.readValue(body, new TypeReference<>() {
            });
            Object data = wrapper.get("data");
            if (data instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();
                map.forEach((key, value) -> result.put(String.valueOf(key), value));
                return result;
            }
            return new LinkedHashMap<>();
        } catch (JsonProcessingException ex) {
            log.warn("读取租户覆盖失败：tenant={}，suite={}@{}，原因={}", tenantId, suiteCode,
                    version, ex.getMessage());
            return new LinkedHashMap<>();
        }
    }
}
