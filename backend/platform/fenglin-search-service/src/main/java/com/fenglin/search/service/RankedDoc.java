package com.fenglin.search.service;

/**
 * 检索命中的统一中间表示（关键词通道与向量通道共用）。
 *
 * @param docId     文档 ID
 * @param title     标题
 * @param highlight 高亮片段（仅关键词通道可能提供）
 * @param score     通道原始得分（关键词为 BM25，向量为余弦相似度；融合后为 RRF 分）
 */
public record RankedDoc(String docId, String title, String highlight, double score) {
}
