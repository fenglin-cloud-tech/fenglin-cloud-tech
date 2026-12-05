package com.fenglin.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.fenglin.search.config.SearchEmbeddingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI-16：向量索引定期全量对账。
 *
 * <p>增量游标只能发现新增/更新，无法感知软删除；本任务按 embedding 配置域遍历 ES 中的 tenant_id，
 * 拉取云智全量 doc_id 集合与 ES 文档集合比对，删除 ES 残留并回写 {@code ai_vector_index_meta}。
 * 拉取导出失败时不会执行删除，避免误清索引。
 */
@Component
public class SearchIndexReconcileJob {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexReconcileJob.class);
    private static final String DOMAIN_INTELLIGENCE = "intelligence";
    private static final int PAGE_SIZE = 200;
    private static final int ES_PAGE_SIZE = 500;

    private final ElasticsearchClient client;
    private final SearchEmbeddingProperties embeddingProperties;
    private final VectorIndexMetaClient vectorIndexMeta;
    private final RestClient restClient = RestClient.create();
    private final String indexPrefix;
    private final String intelligenceExportUrl;
    private final boolean enabled;

    public SearchIndexReconcileJob(ElasticsearchClient client,
                                   SearchEmbeddingProperties embeddingProperties,
                                   VectorIndexMetaClient vectorIndexMeta,
                                   @Value("${fenglin.search.index-prefix:hub}") String indexPrefix,
                                   @Value("${fenglin.search.intelligence-export-url:http://localhost:18102}") String intelligenceExportUrl,
                                   @Value("${fenglin.search.index-reconcile-enabled:true}") boolean enabled) {
        this.client = client;
        this.embeddingProperties = embeddingProperties;
        this.vectorIndexMeta = vectorIndexMeta;
        this.indexPrefix = indexPrefix;
        this.intelligenceExportUrl = intelligenceExportUrl.endsWith("/")
                ? intelligenceExportUrl.substring(0, intelligenceExportUrl.length() - 1) : intelligenceExportUrl;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${fenglin.search.index-reconcile-interval-ms:3600000}")
    public void scheduledRun() {
        if (!enabled) {
            return;
        }
        try {
            runOnce();
        } catch (RuntimeException ex) {
            log.error("向量索引对账失败", ex);
        }
    }

    /** @return 本次删除的 ES 残留文档数 */
    public int runOnce() {
        if (!embeddingProperties.isEnabled() || embeddingProperties.getIndexDomains() == null) {
            return 0;
        }
        int deleted = 0;
        for (String domain : embeddingProperties.getIndexDomains()) {
            if (!DOMAIN_INTELLIGENCE.equals(domain)) {
                log.debug("AI-16 对账暂只覆盖云智域，跳过 domain={}", domain);
                continue;
            }
            String index = indexPrefix + "_" + domain;
            if (!indexExists(index)) {
                continue;
            }
            for (long tenantId : tenants(index)) {
                try {
                    deleted += reconcileTenant(index, tenantId);
                } catch (RuntimeException ex) {
                    log.error("AI-16 对账失败：index={} tenant={}", index, tenantId, ex);
                }
            }
        }
        return deleted;
    }

    private int reconcileTenant(String index, long tenantId) {
        Set<String> exportIds = new HashSet<>(fetchExportDocIds(tenantId));
        List<String> esIds = esDocIds(index, tenantId);
        List<String> stale = new ArrayList<>();
        for (String docId : esIds) {
            if (!exportIds.contains(docId)) {
                stale.add(docId);
            }
        }
        if (!stale.isEmpty()) {
            deleteDocs(index, stale);
            log.info("AI-16 对账清理 {} 个残留文档：index={} tenant={}", stale.size(), index, tenantId);
        }
        refresh(index);
        long vectorCount = count(index, tenantId);
        Map<String, Object> params = new HashMap<>();
        params.put("last_mode", "RECONCILE");
        params.put("changed_docs", stale.size());
        vectorIndexMeta.upsert(tenantId, index, vectorCount, "READY", params);
        log.info("AI-16 对账完成：index={} tenant={} export={} indexed={} deleted={}",
                index, tenantId, exportIds.size(), vectorCount, stale.size());
        return stale.size();
    }

    private List<Long> tenants(String index) {
        try {
            SearchResponse<Void> response = client.search(s -> s.index(index).size(0)
                    .aggregations("tenants", a -> a.terms(t -> t.field("tenant_id").size(1000))), Void.class);
            Aggregate aggregate = response.aggregations().get("tenants");
            if (aggregate == null || !aggregate.isLterms()) {
                return List.of();
            }
            List<Long> tenants = new ArrayList<>();
            aggregate.lterms().buckets().array().forEach(bucket -> tenants.add(bucket.key()));
            return tenants;
        } catch (IOException ex) {
            throw new IllegalStateException("读取索引租户失败: " + ex.getMessage(), ex);
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> fetchExportDocIds(long tenantId) {
        List<String> ids = new ArrayList<>();
        Long cursor = null;
        for (int page = 0; page < 1000; page++) {
            String uri = intelligenceExportUrl + "/internal/search-export?limit=" + PAGE_SIZE
                    + (cursor == null ? "" : "&cursor=" + cursor);
            Map<String, Object> body;
            try {
                body = restClient.get().uri(uri)
                        .header("X-Tenant-Id", String.valueOf(tenantId))
                        .header("X-Client-Type", "SYSTEM")
                        .retrieve()
                        .body(Map.class);
            } catch (RuntimeException ex) {
                throw new IllegalStateException("云智全量检索导出失败: " + ex.getMessage(), ex);
            }
            Map<String, Object> data = body == null ? null : (Map<String, Object>) body.get("data");
            if (data == null) {
                break;
            }
            Object items = data.get("items");
            if (items instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Object docId = map.get("doc_id");
                        if (docId != null) {
                            ids.add(String.valueOf(docId));
                        }
                    }
                }
            }
            Object next = data.get("next_cursor");
            if (!Boolean.TRUE.equals(data.get("has_more")) || next == null) {
                break;
            }
            cursor = parseLong(next);
        }
        return ids;
    }

    /** 平台统一将 Long 序列化为字符串，游标 id 需兼容数字与字符串两种形态。 */
    private long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private List<String> esDocIds(String index, long tenantId) {
        List<String> ids = new ArrayList<>();
        List<FieldValue> after = null;
        try {
            while (true) {
                final List<FieldValue> searchAfter = after;
                SearchResponse<Void> response = client.search(s -> {
                    s.index(index).size(ES_PAGE_SIZE)
                            .query(q -> q.term(t -> t.field("tenant_id").value(tenantId)))
                            .source(src -> src.fetch(false))
                            .sort(so -> so.field(f -> f.field("doc_id").order(SortOrder.Asc)));
                    if (searchAfter != null) {
                        s.searchAfter(searchAfter);
                    }
                    return s;
                }, Void.class);
                List<Hit<Void>> hits = response.hits().hits();
                for (Hit<Void> hit : hits) {
                    ids.add(hit.id());
                }
                if (hits.size() < ES_PAGE_SIZE) {
                    break;
                }
                after = hits.get(hits.size() - 1).sort();
                if (after == null || after.isEmpty()) {
                    break;
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("读取索引文档失败: " + ex.getMessage(), ex);
        }
        return ids;
    }

    private void deleteDocs(String index, List<String> ids) {
        try {
            BulkRequest.Builder builder = new BulkRequest.Builder();
            for (String id : ids) {
                builder.operations(op -> op.delete(d -> d.index(index).id(id)));
            }
            client.bulk(builder.build());
        } catch (IOException ex) {
            throw new IllegalStateException("删除索引残留失败: " + ex.getMessage(), ex);
        }
    }

    private boolean indexExists(String index) {
        try {
            return client.indices().exists(e -> e.index(index)).value();
        } catch (IOException ex) {
            log.warn("AI-16 检查索引是否存在失败：index={} error={}", index, ex.getMessage());
            return false;
        }
    }

    private void refresh(String index) {
        try {
            client.indices().refresh(r -> r.index(index));
        } catch (IOException ex) {
            log.warn("AI-16 刷新索引失败：index={} error={}", index, ex.getMessage());
        }
    }

    private long count(String index, long tenantId) {
        try {
            return client.count(c -> c.index(index)
                    .query(q -> q.term(t -> t.field("tenant_id").value(tenantId)))).count();
        } catch (IOException ex) {
            throw new IllegalStateException("统计索引文档失败: " + ex.getMessage(), ex);
        }
    }
}
