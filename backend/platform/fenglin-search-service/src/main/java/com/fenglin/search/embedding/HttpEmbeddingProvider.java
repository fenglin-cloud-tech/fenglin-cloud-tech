package com.fenglin.search.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.search.config.SearchEmbeddingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PLAT-26 二期：OpenAI 兼容 {@code POST /embeddings} 的向量化实现（生产路径）。
 *
 * <p>请求体 {@code {"model": "...", "input": ["..."]}}，兼容两种响应：
 * OpenAI {@code data[].embedding} 与 Ollama 原生 {@code embeddings[][]}。
 * 任何异常/维度不符都返回空列表，触发检索侧关键词降级。
 */
@Component
@ConditionalOnProperty(prefix = "fenglin.search.embedding", name = "provider", havingValue = "http")
public class HttpEmbeddingProvider implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(HttpEmbeddingProvider.class);

    private final SearchEmbeddingProperties properties;
    private final ObjectMapper objectMapper;
    private final EmbeddingMeter embeddingMeter;
    private final HttpClient httpClient;

    public HttpEmbeddingProvider(SearchEmbeddingProperties properties, ObjectMapper objectMapper,
                                 EmbeddingMeter embeddingMeter) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.embeddingMeter = embeddingMeter;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(properties.getTimeoutMs(), 500)))
                .build();
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled()
                && properties.getEndpoint() != null
                && !properties.getEndpoint().isBlank();
    }

    @Override
    public int dimensions() {
        return properties.getDimensions();
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (!isEnabled() || texts == null || texts.isEmpty()) {
            return List.of();
        }
        int batchSize = Math.max(properties.getBatchSize(), 1);
        List<float[]> result = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += batchSize) {
            int end = Math.min(start + batchSize, texts.size());
            List<float[]> batch = embedBatch(texts.subList(start, end));
            if (batch.isEmpty()) {
                return List.of();
            }
            result.addAll(batch);
        }
        return result;
    }

    private List<float[]> embedBatch(List<String> batch) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", properties.getModel());
        body.put("input", batch);
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(properties.getEndpoint()))
                    .timeout(Duration.ofMillis(Math.max(properties.getTimeoutMs(), 500)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
        } catch (Exception ex) {
            log.warn("向量化请求构造失败，降级纯关键词：{}", ex.getMessage());
            return List.of();
        }
        List<float[]> vectors;
        Long usageTokens;
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                log.warn("向量化服务返回 {}，降级纯关键词", response.statusCode());
                return List.of();
            }
            JsonNode root = objectMapper.readTree(response.body());
            vectors = parse(root);
            usageTokens = usageTokens(root);
            if (vectors.size() != batch.size()) {
                log.warn("向量数量与文本数量不一致（{}/{}），降级纯关键词", vectors.size(), batch.size());
                return List.of();
            }
            for (float[] vector : vectors) {
                if (vector.length != properties.getDimensions()) {
                    log.warn("向量维度 {} 与配置 {} 不一致，降级纯关键词（如已切换模型需重建索引）",
                            vector.length, properties.getDimensions());
                    return List.of();
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("向量化调用被中断，降级纯关键词");
            return List.of();
        } catch (Exception ex) {
            log.warn("向量化服务不可用，降级纯关键词：{}", ex.getMessage());
            return List.of();
        }
        // 上游 usage 优先；无 usage 时由计量组件按字符估算。超配额会从这里抛出，不降级。
        embeddingMeter.record(properties.getModel(), batch, usageTokens);
        return vectors;
    }

    private List<float[]> parse(JsonNode root) {
        List<float[]> vectors = new ArrayList<>();
        JsonNode data = root.path("data");
        if (data.isArray()) {
            for (JsonNode item : data) {
                vectors.add(toVector(item.path("embedding")));
            }
            return vectors;
        }
        JsonNode embeddings = root.path("embeddings");
        if (embeddings.isArray()) {
            for (JsonNode item : embeddings) {
                vectors.add(toVector(item));
            }
        }
        return vectors;
    }

    /** OpenAI 兼容响应优先取 usage.prompt_tokens，其次 total_tokens；Ollama 原生响应无 usage。 */
    private Long usageTokens(JsonNode root) {
        JsonNode usage = root.path("usage");
        if (!usage.isObject()) {
            return null;
        }
        JsonNode prompt = usage.path("prompt_tokens");
        if (prompt.isNumber()) {
            return prompt.asLong();
        }
        JsonNode total = usage.path("total_tokens");
        return total.isNumber() ? total.asLong() : null;
    }

    private float[] toVector(JsonNode node) {
        float[] vector = new float[node.size()];
        for (int i = 0; i < node.size(); i++) {
            vector[i] = (float) node.get(i).asDouble();
        }
        return normalize(vector);
    }

    /** 归一化，保证余弦相似度与向量长度无关。 */
    private float[] normalize(float[] vector) {
        double norm = 0d;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm <= 0d) {
            return vector;
        }
        float scale = (float) (1d / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= scale;
        }
        return vector;
    }
}
