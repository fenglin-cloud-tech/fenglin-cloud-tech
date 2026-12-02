package com.fenglin.search.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * PLAT-26 二期：关键词 + 向量双路融合（RRF）参数，全部可配置。
 */
@Component
@ConfigurationProperties(prefix = "fenglin.search.hybrid")
public class HybridProperties {

    /** RRF 平滑常数，经验值 60。 */
    private int rrfK = 60;

    /** 关键词通道权重。 */
    private double keywordWeight = 1.0d;

    /** 向量通道权重。 */
    private double vectorWeight = 1.0d;

    /** 每路候选数 = size * candidateMultiplier。 */
    private int candidateMultiplier = 5;

    /** 向量召回 num_candidates（HNSW 探索候选数）。 */
    private int numCandidates = 200;

    /** 单路候选上限，防止深分页把候选放大过多。 */
    private int maxCandidates = 200;

    public int getRrfK() {
        return rrfK;
    }

    public void setRrfK(int rrfK) {
        this.rrfK = rrfK;
    }

    public double getKeywordWeight() {
        return keywordWeight;
    }

    public void setKeywordWeight(double keywordWeight) {
        this.keywordWeight = keywordWeight;
    }

    public double getVectorWeight() {
        return vectorWeight;
    }

    public void setVectorWeight(double vectorWeight) {
        this.vectorWeight = vectorWeight;
    }

    public int getCandidateMultiplier() {
        return candidateMultiplier;
    }

    public void setCandidateMultiplier(int candidateMultiplier) {
        this.candidateMultiplier = candidateMultiplier;
    }

    public int getNumCandidates() {
        return numCandidates;
    }

    public void setNumCandidates(int numCandidates) {
        this.numCandidates = numCandidates;
    }

    public int getMaxCandidates() {
        return maxCandidates;
    }

    public void setMaxCandidates(int maxCandidates) {
        this.maxCandidates = maxCandidates;
    }

    /** 依据请求页大小计算单路候选数。 */
    public int candidateSize(int size) {
        int raw = Math.max(size, 1) * Math.max(candidateMultiplier, 1);
        return Math.min(raw, Math.max(maxCandidates, size));
    }
}
