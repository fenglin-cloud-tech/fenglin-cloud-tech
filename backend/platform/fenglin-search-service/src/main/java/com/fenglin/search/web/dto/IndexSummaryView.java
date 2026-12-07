package com.fenglin.search.web.dto;

/**
 * 检索索引概览：indexName 为去掉平台前缀后的逻辑索引名，与索引任务使用同一命名。
 */
public record IndexSummaryView(String indexName, String physicalName, String health, String status,
                               Long docsCount, String storeSize, String creationDate) {
}
