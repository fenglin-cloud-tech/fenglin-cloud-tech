package com.fenglin.search.service;

import com.fenglin.search.config.HybridProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * PLAT-26 二期：关键词通道与向量通道的融合排序。
 *
 * <p>融合算法为加权 RRF（Reciprocal Rank Fusion）：
 * {@code score = kwWeight / (rrfK + rankKw) + vecWeight / (rrfK + rankVec)}，
 * rank 从 1 开始，仅对出现过的通道累加。权重与 rrfK 均由配置控制。
 *
 * <p>降级：向量通道返回 null/空或抛异常时，直接返回关键词通道分页结果（原始 BM25 分），
 * 保证向量/模型不可用不影响检索可用性。
 */
@Component
public class HybridRanker {

    private static final Logger log = LoggerFactory.getLogger(HybridRanker.class);

    private final HybridProperties properties;

    public HybridRanker(HybridProperties properties) {
        this.properties = properties;
    }

    /**
     * 融合排序并按分页切分。
     *
     * @param keyword       关键词通道候选（已按 BM25 排序）
     * @param vectorChannel 向量通道候选提供方，可能抛异常表示不可用
     * @param offset        分页偏移
     * @param size          页大小
     */
    public List<RankedDoc> rank(List<RankedDoc> keyword, Supplier<List<RankedDoc>> vectorChannel,
                                int offset, int size) {
        List<RankedDoc> vector = null;
        try {
            vector = vectorChannel.get();
        } catch (RuntimeException ex) {
            log.warn("向量通道不可用，降级纯关键词检索：{}", ex.getMessage());
        }
        if (vector == null || vector.isEmpty()) {
            return slice(keyword, offset, size);
        }
        List<RankedDoc> fused = fuse(keyword, vector, properties.getKeywordWeight(),
                properties.getVectorWeight(), properties.getRrfK());
        return slice(fused, offset, size);
    }

    /** 纯函数：加权 RRF 融合，便于单测。 */
    public static List<RankedDoc> fuse(List<RankedDoc> keyword, List<RankedDoc> vector,
                                       double keywordWeight, double vectorWeight, int rrfK) {
        Map<String, RankedDoc> metas = new LinkedHashMap<>();
        Map<String, Double> scores = new LinkedHashMap<>();
        accumulate(keyword, keywordWeight, rrfK, metas, scores);
        accumulate(vector, vectorWeight, rrfK, metas, scores);
        return scores.entrySet().stream()
                .sorted((left, right) -> Double.compare(right.getValue(), left.getValue()))
                .map(entry -> {
                    RankedDoc meta = metas.get(entry.getKey());
                    return new RankedDoc(meta.docId(), meta.title(), meta.highlight(),
                            round(entry.getValue()));
                })
                .toList();
    }

    private static void accumulate(List<RankedDoc> docs, double weight, int rrfK,
                                   Map<String, RankedDoc> metas, Map<String, Double> scores) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        for (int i = 0; i < docs.size(); i++) {
            RankedDoc doc = docs.get(i);
            String key = keyOf(doc);
            if (key == null) {
                continue;
            }
            metas.putIfAbsent(key, doc);
            scores.merge(key, weight / (rrfK + i + 1d), Double::sum);
        }
    }

    private static String keyOf(RankedDoc doc) {
        if (doc == null) {
            return null;
        }
        return doc.docId() != null ? doc.docId() : doc.title();
    }

    public static List<RankedDoc> slice(List<RankedDoc> docs, int offset, int size) {
        if (docs == null || docs.isEmpty() || offset >= docs.size()) {
            return List.of();
        }
        int from = Math.max(offset, 0);
        int to = Math.min(from + Math.max(size, 1), docs.size());
        return docs.subList(from, to);
    }

    private static double round(double value) {
        return Math.round(value * 10000d) / 10000d;
    }
}
