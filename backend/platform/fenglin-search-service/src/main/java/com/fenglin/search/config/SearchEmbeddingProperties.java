package com.fenglin.search.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * PLAT-26 二期：检索向量化配置。
 *
 * <p>向量来源结论（详见交付报告）：
 * 现有库中只有 {@code ai_knowledge_base.embedding_model} 这类“模型名占位”，
 * {@code ai_document_chunk.vector_id} 也未存真实向量，因此向量必须现算。
 * 生产路径为 provider=http —— 调用 OpenAI 兼容的 {@code POST /embeddings} 接口
 * （模型由 {@code model} 指定，维度必须与 {@code dimensions} 一致）；
 * 本地/测试路径为 provider=local —— 确定性字符 n-gram + 领域同义词归一 + 特征哈希，
 * 仅作离线占位，不代表真实语义模型效果。
 */
@Component
@ConfigurationProperties(prefix = "fenglin.search.embedding")
public class SearchEmbeddingProperties {

    /** 关闭后检索退化为纯关键词，索引也不再写入向量。 */
    private boolean enabled = true;

    /** local | http。local 为离线确定性占位实现。 */
    private String provider = "local";

    /** provider=http 时使用的 OpenAI 兼容 embeddings 完整地址，例如 http://host/v1/embeddings。 */
    private String endpoint = "";

    /** 传给模型的 embedding 模型名。 */
    private String model = "bge-large-zh";

    /** 向量维度，必须与索引 mapping 的 dense_vector dims 一致。 */
    private int dimensions = 256;

    /** 单次 embedding 请求超时（毫秒），超时即视为不可用并降级。 */
    private int timeoutMs = 3000;

    /** 批量调用时每批文本数。 */
    private int batchSize = 32;

    /** 单条文本参与嵌入的最大字符数，控制成本。 */
    private int maxChars = 1000;

    /** 哪些索引域写入向量；默认仅云智分块（PLAT-26 二期目标域）。 */
    private List<String> indexDomains = List.of("intelligence");

    /** AI-15：AI 中台内部计量接口；为空则不计量。 */
    private String meteringUrl = "http://localhost:18094/internal/ai/metering/embedding";

    /** AI-15：计量上报超时（毫秒），超时只记 WARN，不阻断检索。 */
    private int meteringTimeoutMs = 1500;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public void setDimensions(int dimensions) {
        this.dimensions = dimensions;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getMaxChars() {
        return maxChars;
    }

    public void setMaxChars(int maxChars) {
        this.maxChars = maxChars;
    }

    public List<String> getIndexDomains() {
        return indexDomains;
    }

    public void setIndexDomains(List<String> indexDomains) {
        this.indexDomains = indexDomains;
    }

    public boolean indexesDomain(String domain) {
        return indexDomains != null && indexDomains.contains(domain);
    }

    public String getMeteringUrl() {
        return meteringUrl;
    }

    public void setMeteringUrl(String meteringUrl) {
        this.meteringUrl = meteringUrl;
    }

    public int getMeteringTimeoutMs() {
        return meteringTimeoutMs;
    }

    public void setMeteringTimeoutMs(int meteringTimeoutMs) {
        this.meteringTimeoutMs = meteringTimeoutMs;
    }
}
