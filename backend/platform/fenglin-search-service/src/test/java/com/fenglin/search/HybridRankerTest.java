package com.fenglin.search;

import com.fenglin.search.config.HybridProperties;
import com.fenglin.search.service.HybridRanker;
import com.fenglin.search.service.RankedDoc;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PLAT-26 二期：融合排序与降级路径单测（纯内存，不依赖 ES）。
 */
class HybridRankerTest {

    @Test
    void fusesBothChannelsWithWeightedRrf() {
        List<RankedDoc> keyword = List.of(doc("A", 5), doc("B", 4), doc("C", 3));
        List<RankedDoc> vector = List.of(doc("C", 0.9), doc("A", 0.8));

        List<RankedDoc> fused = HybridRanker.fuse(keyword, vector, 1.0d, 1.0d, 60);

        // A 出现在两路（关键词第1、向量第2），C 出现在两路（关键词第3、向量第1），B 只在关键词
        assertThat(ids(fused)).containsExactly("A", "C", "B");
        assertThat(fused.get(0).score()).isGreaterThan(fused.get(1).score());
        assertThat(fused.get(1).score()).isGreaterThan(fused.get(2).score());
    }

    @Test
    void vectorWeightCanPromoteVectorTopHit() {
        List<RankedDoc> keyword = List.of(doc("A", 5), doc("B", 4), doc("C", 3));
        List<RankedDoc> vector = List.of(doc("C", 0.9), doc("A", 0.8));

        List<RankedDoc> fused = HybridRanker.fuse(keyword, vector, 1.0d, 3.0d, 60);

        assertThat(ids(fused)).containsExactly("C", "A", "B");
    }

    @Test
    void degradesToKeywordWhenVectorChannelThrows() {
        HybridRanker ranker = new HybridRanker(new HybridProperties());
        List<RankedDoc> keyword = List.of(doc("A", 5), doc("B", 4));

        List<RankedDoc> result = ranker.rank(keyword, () -> {
            throw new IllegalStateException("embedding service down");
        }, 0, 10);

        assertThat(ids(result)).containsExactly("A", "B");
        // 降级时保留关键词通道原始得分
        assertThat(result.get(0).score()).isEqualTo(5d);
    }

    @Test
    void degradesToKeywordWhenVectorChannelEmpty() {
        HybridRanker ranker = new HybridRanker(new HybridProperties());
        List<RankedDoc> keyword = List.of(doc("A", 5), doc("B", 4));

        List<RankedDoc> result = ranker.rank(keyword, List::of, 0, 10);

        assertThat(ids(result)).containsExactly("A", "B");
    }

    @Test
    void slicesAfterFusionForPagination() {
        HybridRanker ranker = new HybridRanker(new HybridProperties());
        List<RankedDoc> keyword = List.of(doc("A", 5), doc("B", 4), doc("C", 3));
        List<RankedDoc> vector = List.of(doc("C", 0.9), doc("A", 0.8));

        List<RankedDoc> page2 = ranker.rank(keyword, () -> vector, 2, 1);

        assertThat(ids(page2)).containsExactly("B");
    }

    private static RankedDoc doc(String id, double score) {
        return new RankedDoc(id, "title-" + id, null, score);
    }

    private static List<String> ids(List<RankedDoc> docs) {
        return docs.stream().map(RankedDoc::docId).toList();
    }
}
