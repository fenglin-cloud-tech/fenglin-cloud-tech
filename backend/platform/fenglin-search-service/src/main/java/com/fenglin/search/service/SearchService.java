package com.fenglin.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.search.config.HybridProperties;
import com.fenglin.search.embedding.EmbeddingProvider;
import com.fenglin.search.mapper.SearchQueryLogMapper;
import com.fenglin.search.web.dto.SearchGroup;
import com.fenglin.search.web.dto.SearchQueryRequest;
import com.fenglin.search.web.dto.SearchQueryResponse;
import com.fenglin.search.web.dto.SearchRecord;
import com.fenglin.search.web.dto.SuggestResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HUB-API-901/902：统一检索与全局建议。
 * 数据权限兜底：强制注入 tenant_id 与 secret_level 过滤；P2 尚无文档级数据权限模型，按租户+密级收敛。
 *
 * <p>PLAT-26 二期：{@code mode=HYBRID} 走“关键词召回 + 向量 knn 召回 + 加权 RRF 融合”；
 * 向量/模型不可用时自动降级为纯关键词，不返回 5xx。
 */
@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);
    static final Set<String> DOMAINS = Set.of("hub", "intelligence", "service");
    static final Set<String> MODES = Set.of("BM25", "HYBRID");

    private final ElasticsearchClient client;
    private final SearchQueryLogMapper queryLogMapper;
    private final String indexPrefix;
    private final EmbeddingProvider embeddingProvider;
    private final HybridRanker hybridRanker;
    private final HybridProperties hybridProperties;

    public SearchService(ElasticsearchClient client,
                         SearchQueryLogMapper queryLogMapper,
                         EmbeddingProvider embeddingProvider,
                         HybridRanker hybridRanker,
                         HybridProperties hybridProperties,
                         @Value("${fenglin.search.index-prefix:hub}") String indexPrefix) {
        this.client = client;
        this.queryLogMapper = queryLogMapper;
        this.embeddingProvider = embeddingProvider;
        this.hybridRanker = hybridRanker;
        this.hybridProperties = hybridProperties;
        this.indexPrefix = indexPrefix;
    }

    @Transactional
    public SearchQueryResponse query(SearchQueryRequest request, Long userId, int maxSecretLevel) {
        if (request == null || request.query() == null || request.query().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "检索关键词不能为空");
        }
        List<String> domains = normalizeDomains(request.domains());
        String mode = normalizeMode(request.mode());
        int page = request.page() == null || request.page() < 1 ? 1 : request.page();
        int size = request.size() == null ? 20 : Math.min(Math.max(request.size(), 1), 50);
        String keyword = request.query().trim();
        List<Long> kbIds = normalizeKbIds(request.kbIds());
        Long tenantId = TenantContext.requireTenantId();

        long start = System.nanoTime();
        int totalHits = 0;
        List<SearchGroup> groups = new ArrayList<>(domains.size());
        for (String domain : domains) {
            List<SearchRecord> records = new ArrayList<>();
            String index = indexPrefix + "_" + domain;
            if (indexExists(index)) {
                totalHits += searchByMode(index, keyword, tenantId, maxSecretLevel, mode, page, size, kbIds, records);
            }
            groups.add(new SearchGroup(domain, records));
        }
        int latencyMs = (int) ((System.nanoTime() - start) / 1_000_000);
        queryLogMapper.insert(IdWorker.getId(), tenantId, userId, keyword, String.join(",", domains),
                mode, totalHits, latencyMs);
        return new SearchQueryResponse(groups, latencyMs);
    }

    public SuggestResponse suggest(String query, Integer limit, int maxSecretLevel) {
        if (query == null || query.isBlank()) {
            return new SuggestResponse(List.of());
        }
        Long tenantId = TenantContext.requireTenantId();
        int max = limit == null ? 10 : Math.min(Math.max(limit, 1), 20);
        Set<String> suggestions = new LinkedHashSet<>();
        for (String domain : DOMAINS) {
            if (suggestions.size() >= max) {
                break;
            }
            String index = indexPrefix + "_" + domain;
            if (!indexExists(index)) {
                continue;
            }
            SearchRequest.Builder builder = new SearchRequest.Builder()
                    .index(index)
                    .size(max);
            String keyword = query.trim();
            builder.query(q -> q.bool(b -> b
                    .must(m -> m.matchPhrasePrefix(mp -> mp.field("title").query(keyword)))
                    .filter(f -> f.term(t -> t.field("tenant_id").value(tenantId)))
                    .filter(f -> f.range(r -> r.field("secret_level").lte(JsonData.of(maxSecretLevel))))));
            try {
                SearchResponse<Map> response = client.search(builder.build(), Map.class);
                for (Hit<Map> hit : response.hits().hits()) {
                    Object title = hit.source() == null ? null : hit.source().get("title");
                    if (title != null) {
                        suggestions.add(String.valueOf(title));
                    }
                    if (suggestions.size() >= max) {
                        break;
                    }
                }
            } catch (IOException | RuntimeException ex) {
                log.warn("检索建议查询失败：index={}", index, ex);
            }
        }
        return new SuggestResponse(suggestions.stream().limit(max).toList());
    }

    private int searchByMode(String index, String keyword, long tenantId, int maxSecretLevel,
                             String mode, int page, int size, List<Long> kbIds, List<SearchRecord> records) {
        if ("HYBRID".equals(mode) && embeddingProvider.isEnabled()) {
            return searchHybrid(index, keyword, tenantId, maxSecretLevel, page, size, kbIds, records);
        }
        KeywordResult result = keywordHits(index, keyword, tenantId, maxSecretLevel,
                (page - 1) * size, size, kbIds);
        records.addAll(result.docs().stream().map(this::toRecord).toList());
        return result.total();
    }

    /**
     * 混合检索：关键词召回 + 向量召回 + RRF 融合。
     * 任一向量环节失败（向量化不可用 / knn 报错）都退回纯关键词结果。
     */
    private int searchHybrid(String index, String keyword, long tenantId, int maxSecretLevel,
                             int page, int size, List<Long> kbIds, List<SearchRecord> records) {
        int candidate = hybridProperties.candidateSize(size);
        int offset = (page - 1) * size;
        KeywordResult keywordResult = keywordHits(index, keyword, tenantId, maxSecretLevel, 0, candidate, kbIds);

        float[] queryVector = queryVector(keyword);
        if (queryVector == null) {
            log.warn("向量化不可用，检索降级为纯关键词：index={}", index);
            addSlice(keywordResult.docs(), offset, size, records);
            return keywordResult.total();
        }
        List<RankedDoc> vectorDocs;
        try {
            vectorDocs = knnHits(index, queryVector, tenantId, maxSecretLevel, candidate, kbIds);
        } catch (IOException | RuntimeException ex) {
            log.warn("向量召回失败，检索降级为纯关键词：index={} error={}", index, ex.getMessage());
            addSlice(keywordResult.docs(), offset, size, records);
            return keywordResult.total();
        }
        List<RankedDoc> fused = hybridRanker.rank(keywordResult.docs(), () -> vectorDocs, offset, size);
        records.addAll(fused.stream().map(this::toRecord).toList());
        return Math.max(keywordResult.total(), fused.size());
    }

    private void addSlice(List<RankedDoc> docs, int offset, int size, List<SearchRecord> records) {
        records.addAll(HybridRanker.slice(docs, offset, size).stream().map(this::toRecord).toList());
    }

    private KeywordResult keywordHits(String index, String keyword, long tenantId, int maxSecretLevel,
                                      int from, int size, List<Long> kbIds) {
        SearchRequest.Builder builder = new SearchRequest.Builder()
                .index(index)
                .from(from)
                .size(size);
        builder.query(q -> q.bool(b -> {
            b.must(m -> m.multiMatch(mm -> mm.query(keyword).fields("title^2", "content")))
                    .filter(f -> f.term(t -> t.field("tenant_id").value(tenantId)))
                    .filter(f -> f.range(r -> r.field("secret_level").lte(JsonData.of(maxSecretLevel))));
            addKbFilter(b, kbIds);
            return b;
        }));
        builder.highlight(h -> h.fields("title", f -> f).fields("content", f -> f));
        try {
            SearchResponse<Map> response = client.search(builder.build(), Map.class);
            List<RankedDoc> docs = new ArrayList<>(response.hits().hits().size());
            for (Hit<Map> hit : response.hits().hits()) {
                docs.add(toRankedDoc(hit));
            }
            int total = response.hits().total() == null ? docs.size() : (int) response.hits().total().value();
            return new KeywordResult(docs, total);
        } catch (IOException | RuntimeException ex) {
            log.warn("统一检索失败：index={}", index, ex);
            return new KeywordResult(List.of(), 0);
        }
    }

    private List<RankedDoc> knnHits(String index, float[] queryVector, long tenantId,
                                    int maxSecretLevel, int k, List<Long> kbIds) throws IOException {
        List<Float> vector = new ArrayList<>(queryVector.length);
        for (float value : queryVector) {
            vector.add(value);
        }
        int numCandidates = Math.max(hybridProperties.getNumCandidates(), k);
        SearchRequest request = new SearchRequest.Builder()
                .index(index)
                .size(k)
                .knn(kn -> kn
                        .field("embedding")
                        .queryVector(vector)
                        .k(k)
                        .numCandidates(numCandidates)
                        .filter(f -> f.bool(b -> {
                            b.filter(f2 -> f2.term(t -> t.field("tenant_id").value(tenantId)))
                                    .filter(f2 -> f2.range(r -> r.field("secret_level")
                                            .lte(JsonData.of(maxSecretLevel))));
                            addKbFilter(b, kbIds);
                            return b;
                        })))
                .build();
        SearchResponse<Map> response = client.search(request, Map.class);
        List<RankedDoc> docs = new ArrayList<>(response.hits().hits().size());
        for (Hit<Map> hit : response.hits().hits()) {
            docs.add(toRankedDoc(hit));
        }
        return docs;
    }

    private float[] queryVector(String keyword) {
        List<float[]> vectors = embeddingProvider.embed(List.of(keyword));
        if (vectors.size() != 1 || vectors.get(0) == null
                || vectors.get(0).length != embeddingProvider.dimensions()) {
            return null;
        }
        return vectors.get(0);
    }

    private RankedDoc toRankedDoc(Hit<Map> hit) {
        Map<String, Object> source = hit.source();
        String highlight = firstHighlight(hit, "title");
        if (highlight == null) {
            highlight = firstHighlight(hit, "content");
        }
        return new RankedDoc(
                source == null ? null : String.valueOf(source.get("doc_id")),
                source == null ? null : String.valueOf(source.get("title")),
                highlight,
                hit.score() == null ? 0d : hit.score());
    }

    private SearchRecord toRecord(RankedDoc doc) {
        return new SearchRecord(doc.docId(), doc.title(), doc.highlight(),
                Math.round(doc.score() * 10000d) / 10000d);
    }

    private String firstHighlight(Hit<Map> hit, String field) {
        if (hit.highlight() == null) {
            return null;
        }
        List<String> fragments = hit.highlight().get(field);
        return fragments == null || fragments.isEmpty() ? null : fragments.get(0);
    }

    private boolean indexExists(String index) {
        try {
            return client.indices().exists(e -> e.index(index)).value();
        } catch (IOException | RuntimeException ex) {
            log.warn("索引存在性检查失败：index={}", index, ex);
            return false;
        }
    }

    String physicalIndex(long tenantId, String indexName) {
        return indexPrefix + "_" + tenantId + "_" + indexName;
    }

    /** 知识库范围过滤：仅保留正数 ID；为空表示不限制。 */
    private List<Long> normalizeKbIds(List<Long> kbIds) {
        if (kbIds == null || kbIds.isEmpty()) {
            return List.of();
        }
        return kbIds.stream().filter(id -> id != null && id > 0).distinct().toList();
    }

    /** ES 兜底路径下的知识库过滤：按索引中的 knowledge_base_id 收敛召回范围。 */
    private void addKbFilter(BoolQuery.Builder builder, List<Long> kbIds) {
        if (kbIds == null || kbIds.isEmpty()) {
            return;
        }
        List<FieldValue> values = new ArrayList<>(kbIds.size());
        for (Long id : kbIds) {
            values.add(FieldValue.of(id));
        }
        builder.filter(f -> f.terms(t -> t.field("knowledge_base_id").terms(tv -> tv.value(values))));
    }

    private List<String> normalizeDomains(List<String> domains) {
        if (domains == null || domains.isEmpty()) {
            return List.of("hub", "intelligence", "service");
        }
        List<String> normalized = domains.stream().map(domain -> domain == null ? "" : domain.trim().toLowerCase())
                .distinct().toList();
        for (String domain : normalized) {
            if (!DOMAINS.contains(domain)) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "不支持的检索域: " + domain);
            }
        }
        return normalized;
    }

    private String normalizeMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return "BM25";
        }
        String normalized = mode.trim().toUpperCase();
        if (!MODES.contains(normalized)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "不支持的检索模式: " + mode);
        }
        return normalized;
    }

    private record KeywordResult(List<RankedDoc> docs, int total) {
    }
}
