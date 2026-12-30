package com.fenglin.cloud.suite.bundle;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.suite.config.SuiteFactoryProperties;

/**
 * 套件目录投影同步（设计 01 §2.1 P1 双写阶段 / §7.2 事件消费的过渡实现）。
 *
 * <p>生产由 Kafka 事件 {@code fl.suite.bundle.published.v1} 驱动 fl-mid-tenant 更新
 * {@code suite_catalog_projection}；本类在未接事件总线的私有化/单机部署下提供
 * 同语义的内部 API 同步。失败只告警，不影响制品发布事务。</p>
 */
@Component
public class TenantProjectionNotifier {

    private static final Logger log = LoggerFactory.getLogger(TenantProjectionNotifier.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SuiteFactoryProperties properties;

    public TenantProjectionNotifier(SuiteFactoryProperties properties) {
        this.properties = properties;
    }

    /**
     * 同步相关数据，入参依次为row 入参、状态、replacement 入参。
     *
     * @param row row 入参
     *
     * @param status 状态
     *
     * @param replacement replacement 入参
     */
    public void sync(SuiteArtifactRepository.VersionRow row, String status, String replacement) {
        String baseUrl = properties.getTenantBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("suiteCode", row.suiteCode());
        body.put("version", row.version());
        body.put("manifest", parse(row.manifestJson()));
        body.put("configSchema", row.configSchemaJson() == null
                ? null : parse(row.configSchemaJson()));
        body.put("checksum", row.checksum());
        body.put("signatureKeyId", row.signatureKeyId());
        body.put("status", status);
        body.put("replacement", replacement);
        try {
            RestClient.create(baseUrl)
                    .post()
                    .uri("/api/internal/suites/catalog-projection")
                    .header("Content-Type", "application/json")
                    .body(MAPPER.writeValueAsString(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (JsonProcessingException ex) {
            log.warn("套件目录投影同步失败（将由事件补偿）：{}-{}，原因={}",
                    row.suiteCode(), row.version(), ex.getMessage());
        }
    }

    private static Object parse(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }
}
