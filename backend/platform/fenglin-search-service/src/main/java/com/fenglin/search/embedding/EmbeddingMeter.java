package com.fenglin.search.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.core.BizException;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.search.SearchErrorCode;
import com.fenglin.search.config.SearchEmbeddingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI-15：embedding 调用计量上报。
 *
 * <p>口径固定 {@code host_product=intelligence}、{@code capability=EMBEDDING}；
 * token 优先取上游 usage，缺失时按字符估算并在响应/日志标注 ESTIMATED。
 * 超配额（AI 中台返回 429）直接抛业务异常，禁止静默降级为关键词；
 * 计量服务不可用只记 WARN，不影响检索可用性。
 */
@Component
public class EmbeddingMeter {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingMeter.class);

    private final SearchEmbeddingProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public EmbeddingMeter(SearchEmbeddingProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        int timeout = Math.max(properties.getMeteringTimeoutMs(), 200);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * @param usageTokens 上游返回的 usage token 数；null 表示无 usage，按字符估算
     */
    public void record(String model, List<String> texts, Long usageTokens) {
        if (!properties.isEnabled() || properties.getMeteringUrl() == null
                || properties.getMeteringUrl().isBlank()) {
            return;
        }
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null || tenantId <= 0) {
            log.debug("缺少租户上下文，跳过 embedding 计量");
            return;
        }
        long tokenIn = usageTokens == null ? estimateTokens(texts) : Math.max(usageTokens, 0L);
        if (tokenIn <= 0) {
            return;
        }
        String tokenSource = usageTokens == null ? "ESTIMATED" : "USAGE";
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("token_in", tokenIn);
        body.put("token_source", tokenSource);
        try {
            restClient.post()
                    .uri(properties.getMeteringUrl())
                    .header("X-Tenant-Id", String.valueOf(tenantId))
                    .header("X-Client-Type", "SYSTEM")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("embedding 计量已上报：tenant={} model={} token_in={} source={}",
                    tenantId, model, tokenIn, tokenSource);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 429) {
                throw new BizException(SearchErrorCode.EMBEDDING_QUOTA_EXCEEDED,
                        "embedding 用量超出配额：" + errorMessage(ex));
            }
            log.warn("embedding 计量上报失败（AI 中台返回 {}）：tenant={} body={}",
                    ex.getStatusCode().value(), tenantId, ex.getResponseBodyAsString());
        } catch (RuntimeException ex) {
            log.warn("embedding 计量上报失败（AI 中台不可用）：tenant={} error={}", tenantId, ex.getMessage());
        }
    }

    private long estimateTokens(List<String> texts) {
        long chars = 0L;
        for (String text : texts) {
            chars += text == null ? 0 : text.length();
        }
        return Math.max(1L, chars / 4);
    }

    private String errorMessage(RestClientResponseException ex) {
        try {
            JsonNode root = objectMapper.readTree(ex.getResponseBodyAsString());
            String message = root.path("message").asText(null);
            return message == null || message.isBlank() ? ex.getStatusText() : message;
        } catch (Exception ignored) {
            return ex.getStatusText();
        }
    }
}
