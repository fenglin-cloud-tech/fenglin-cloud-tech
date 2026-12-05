package com.fenglin.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.mapping.Property;
import co.elastic.clients.elasticsearch._types.mapping.TypeMapping;
import co.elastic.clients.elasticsearch.indices.get_mapping.IndexMappingRecord;
import co.elastic.clients.json.JsonData;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.search.config.SearchEmbeddingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/**
 * AI-17 向量索引守卫：索引 {@code dense_vector} 维度与 embedding 模型标识必须与当前配置一致。
 *
 * <p>FULL 任务按当前配置删建 mapping 并写入模型标识，是受控重建入口；
 * INCREMENTAL 在创建/执行前校验，不一致直接拒绝写入并提示走 FULL 重建，避免写入错误维度。
 * 启动时也会扫描配置域索引，提前把需重建的索引暴露在日志里。
 */
@Component
public class IndexVectorGuard {

    private static final Logger log = LoggerFactory.getLogger(IndexVectorGuard.class);
    static final String META_MODEL = "embedding_model";
    static final String META_DIMENSIONS = "embedding_dimensions";
    static final String META_PROVIDER = "embedding_provider";
    private static final String EMBEDDING_FIELD = "embedding";

    private final ElasticsearchClient client;
    private final SearchEmbeddingProperties properties;
    private final String indexPrefix;

    public IndexVectorGuard(ElasticsearchClient client,
                            SearchEmbeddingProperties properties,
                            @Value("${fenglin.search.index-prefix:hub}") String indexPrefix) {
        this.client = client;
        this.properties = properties;
        this.indexPrefix = indexPrefix;
    }

    public String physicalIndex(String indexName) {
        return indexPrefix + "_" + indexName;
    }

    /**
     * INCREMENTAL 写入前校验：索引维度/模型与配置不一致时抛 409，并提示执行 FULL 重建。
     */
    public void assertWritable(String indexName) {
        if (!properties.isEnabled() || !properties.indexesDomain(indexName)) {
            return;
        }
        String physical = physicalIndex(indexName);
        String reason = mismatch(physical);
        if (reason != null) {
            throw new BizException(CommonErrorCode.CONFLICT,
                    "0008002 索引 " + physical + " 向量配置不一致（" + reason
                            + "），已拒绝写入；请执行 FULL 重建索引"
                            + "（POST /api/hub/v1/admin/search/index-tasks，task_type=FULL）");
        }
    }

    /** 返回不一致原因；null 表示一致、索引不存在、未启用向量或读取失败。 */
    public String mismatch(String physical) {
        try {
            if (!client.indices().exists(e -> e.index(physical)).value()) {
                return null;
            }
            IndexMappingRecord record = client.indices().getMapping(g -> g.index(physical)).get(physical);
            if (record == null) {
                return null;
            }
            return mismatch(record.mappings());
        } catch (IOException | RuntimeException ex) {
            log.warn("AI-17 读取索引 mapping 失败，跳过向量守卫：index={} error={}", physical, ex.getMessage());
            return null;
        }
    }

    /** 启动时校验配置域索引，提前暴露需要 FULL 重建的索引。 */
    @EventListener(ApplicationReadyEvent.class)
    public void verifyOnStartup() {
        if (!properties.isEnabled() || properties.getIndexDomains() == null) {
            return;
        }
        for (String domain : properties.getIndexDomains()) {
            String physical = physicalIndex(domain);
            String reason = mismatch(physical);
            if (reason != null) {
                log.warn("AI-17 索引 {} 与当前 embedding 配置不一致：{}；INCREMENTAL 写入将被拒绝，请执行 FULL 重建",
                        physical, reason);
            }
        }
    }

    private String mismatch(TypeMapping mapping) {
        Map<String, Property> fields = mapping.properties();
        Property embedding = fields == null ? null : fields.get(EMBEDDING_FIELD);
        if (embedding == null) {
            return "索引缺少 embedding 向量字段";
        }
        if (!embedding.isDenseVector()) {
            return "索引 embedding 字段不是 dense_vector";
        }
        String reason = "";
        int actualDims = embedding.denseVector().dims();
        int expectedDims = Math.max(properties.getDimensions(), 1);
        if (actualDims != expectedDims) {
            reason = "维度 索引=" + actualDims + " 配置=" + expectedDims;
        }
        String actualModel = metaValue(mapping, META_MODEL);
        String configuredModel = properties.getModel();
        if (actualModel != null && configuredModel != null && !actualModel.equals(configuredModel)) {
            reason = appendReason(reason, "模型 索引=" + actualModel + " 配置=" + configuredModel);
        }
        return reason.isEmpty() ? null : reason;
    }

    private String appendReason(String current, String next) {
        return current == null || current.isEmpty() ? next : current + "；" + next;
    }

    private String metaValue(TypeMapping mapping, String key) {
        Map<String, JsonData> meta = mapping.meta();
        JsonData value = meta == null ? null : meta.get(key);
        if (value == null) {
            return null;
        }
        try {
            return value.to(String.class);
        } catch (RuntimeException ex) {
            return String.valueOf(value.toJson());
        }
    }
}
