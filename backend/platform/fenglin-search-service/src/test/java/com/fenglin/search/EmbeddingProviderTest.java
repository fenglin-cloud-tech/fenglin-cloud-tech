package com.fenglin.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.search.config.SearchEmbeddingProperties;
import com.fenglin.search.embedding.EmbeddingMeter;
import com.fenglin.search.embedding.HttpEmbeddingProvider;
import com.fenglin.search.embedding.LocalHashEmbeddingProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * PLAT-26 二期：向量化提供方单测（离线确定性 + HTTP 降级）。
 */
class EmbeddingProviderTest {

    @Test
    void localProviderIsDeterministicAndNormalized() {
        SearchEmbeddingProperties properties = localProperties(128);
        LocalHashEmbeddingProvider provider = new LocalHashEmbeddingProvider(properties,
                new EmbeddingMeter(properties, new ObjectMapper()));

        float[] first = provider.embed(List.of("差旅报销标准")).get(0);
        float[] second = provider.embed(List.of("差旅报销标准")).get(0);

        assertThat(first).hasSize(128);
        assertThat(first).containsExactly(second);
        assertThat(l2Norm(first)).isCloseTo(1.0d, within(1e-4));
    }

    @Test
    void localProviderBridgesDomainSynonyms() {
        SearchEmbeddingProperties properties = localProperties(1024);
        LocalHashEmbeddingProvider provider = new LocalHashEmbeddingProvider(properties,
                new EmbeddingMeter(properties, new ObjectMapper()));

        float[] query = provider.embed(List.of("出差费用上限")).get(0);
        float[] relevant = provider.embed(List.of("差旅报销标准说明")).get(0);
        float[] unrelated = provider.embed(List.of("招聘面试安排")).get(0);

        assertThat(cosine(query, relevant)).isGreaterThan(cosine(query, unrelated));
    }

    @Test
    void httpProviderDegradesToEmptyWhenEndpointDown() {
        SearchEmbeddingProperties properties = new SearchEmbeddingProperties();
        properties.setProvider("http");
        properties.setEndpoint("http://127.0.0.1:1/v1/embeddings");
        properties.setTimeoutMs(500);
        properties.setDimensions(8);
        HttpEmbeddingProvider provider = new HttpEmbeddingProvider(properties, new ObjectMapper(),
                new EmbeddingMeter(properties, new ObjectMapper()));

        // 不可用时不抛异常，返回空列表，交由检索侧降级
        assertThat(provider.embed(List.of("差旅报销"))).isEmpty();
    }

    @Test
    void httpProviderParsesOpenAiShapeAndNormalizes() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/embeddings", exchange -> {
            exchange.getRequestBody().readAllBytes();
            String body = "{\"model\":\"stub\",\"data\":[{\"embedding\":[3.0,4.0,0.0,0.0]}]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            SearchEmbeddingProperties properties = new SearchEmbeddingProperties();
            properties.setProvider("http");
            properties.setEndpoint("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/embeddings");
            properties.setTimeoutMs(2000);
            properties.setDimensions(4);
            HttpEmbeddingProvider provider = new HttpEmbeddingProvider(properties, new ObjectMapper(),
                    new EmbeddingMeter(properties, new ObjectMapper()));

            List<float[]> vectors = provider.embed(List.of("差旅报销"));

            assertThat(vectors).hasSize(1);
            assertThat(vectors.get(0)[0]).isCloseTo(0.6f, within(1e-4f));
            assertThat(vectors.get(0)[1]).isCloseTo(0.8f, within(1e-4f));
        } finally {
            server.stop(0);
        }
    }

    private static SearchEmbeddingProperties localProperties(int dimensions) {
        SearchEmbeddingProperties properties = new SearchEmbeddingProperties();
        properties.setProvider("local");
        properties.setDimensions(dimensions);
        return properties;
    }

    private static double l2Norm(float[] vector) {
        double sum = 0d;
        for (float value : vector) {
            sum += value * value;
        }
        return Math.sqrt(sum);
    }

    private static double cosine(float[] left, float[] right) {
        double dot = 0d;
        for (int i = 0; i < left.length; i++) {
            dot += left[i] * right[i];
        }
        return dot / (l2Norm(left) * l2Norm(right));
    }
}
