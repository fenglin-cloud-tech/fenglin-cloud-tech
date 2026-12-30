package com.fenglin.cloud.bi.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.bi.dao.BiRepository;


/**
 * 刷新期数据集快照：同一数据集在短 TTL 内只解析一次，多个并发刷新共享同一份只读快照。
 *
 * <p>压测中 50 并发刷新各自载入并解析 1.2 万行 JSON，320 MB 堆直接 OOM。共享后
 * 每个数据集只保留一份解析结果（容量上限 {@value #MAX_ENTRIES} 个数据集），
 * 并发请求通过 {@link ConcurrentHashMap#compute} 等待同一个加载结果。</p>
 *
 * <p>PostgreSQL 部署下刷新聚合已下推到 SQL，不会走到本快照；自助分析查询
 * （{@code /api/bi/datasets/{id}/query}）在两种部署下都复用本快照，
 * 避免「每个请求解析 1 万行 JSON」把堆打爆（P4 50 并发 OOM 的根因）。</p>
 */
@Component
public class BiSnapshotCache {

    private static final long TTL_MILLIS = 5_000L;
    // 每个条目是一份 10,000 行的 Map 列表（≈15MB），把同时驻留的数据集数压到 8 个，
    // 保证「快照总量 ≤ 120MB」这条堆硬边界（BI 堆 512m），避免多数据集轮询时再次吃满堆。
    private static final int MAX_ENTRIES = 8;
    private static final int MAX_ROWS = BiSupport.MAX_QUERY_LIMIT * 10;

    private final BiRepository repository;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    public BiSnapshotCache(BiRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper.copy()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    public List<Map<String, Object>> rows(String tenantId, String datasetId) {
        long now = System.currentTimeMillis();
        String key = tenantId + '\u0001' + datasetId;
        Entry entry = entries.compute(key, (ignored, existing) ->
                existing != null && now - existing.loadedAt() < TTL_MILLIS
                        ? existing : new Entry(now, load(tenantId, datasetId)));
        if (entries.size() > MAX_ENTRIES) {
            entries.entrySet().removeIf(item -> now - item.getValue().loadedAt() >= TTL_MILLIS);
        }
        return entry.rows();
    }

    /** 测试用：当前持有的数据集快照数量。 */
    public int cachedDatasets() {
        return entries.size();
    }

    private List<Map<String, Object>> load(String tenantId, String datasetId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String json : repository.findRowJson(tenantId, datasetId, MAX_ROWS)) {
            try {
                rows.add(objectMapper.readValue(json, Map.class));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("分析快照行解析失败", ex);
            }
        }
        return List.copyOf(rows);
    }

    private record Entry(long loadedAt, List<Map<String, Object>> rows) {
    }
}
