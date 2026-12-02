package com.fenglin.search.embedding;

import java.util.List;

/**
 * PLAT-26 二期：文本向量化提供方。
 *
 * <p>约定：{@link #embed(List)} 成功时返回与入参等长的向量列表，向量已做 L2 归一；
 * 关闭、不可用或调用失败时返回空列表（不抛异常），由调用方降级为纯关键词检索。
 */
public interface EmbeddingProvider {

    /** 是否启用向量化。 */
    boolean isEnabled();

    /** 向量维度，必须与 ES dense_vector mapping 一致。 */
    int dimensions();

    /** 批量向量化；失败返回空列表。 */
    List<float[]> embed(List<String> texts);
}
