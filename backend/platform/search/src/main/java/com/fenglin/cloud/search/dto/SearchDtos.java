package com.fenglin.cloud.search.dto;

import java.util.List;
import java.util.Map;

/**
 * 搜索接口出参：与 docs/design-any/contracts/search.openapi.yaml 的 schema 一一对应。
 */
public final class SearchDtos {

    private SearchDtos() {
    }

    /**
     * 分页记录，作为统一搜索域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, int total) {
    }

    /**
     * 搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record SearchHit(String type, String docId, String title, String titleHighlight,
                            String summary, List<String> highlights, String appId, String appName,
                            String ownerId, String orgId, String status, String updatedAt,
                            double score, String url, List<String> badges) {
    }

    /**
     * 搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record SearchResult(Integer total, boolean partial, long took, List<SearchHit> items,
                               PageInfo page, List<String> failedTypes) {
    }

    /**
     * 项目记录，作为统一搜索域内部传递的数据载体。
     */
    public record SuggestItem(String text, String type, int count) {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record SuggestResult(List<SuggestItem> items) {
    }

    /**
     * 项目记录，作为统一搜索域内部传递的数据载体。
     */
    public record FacetItem(String value, int count) {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record FacetResult(int total, Map<String, List<FacetItem>> facets) {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record Progress(int total, int done, int failed, double percent) {
    }

    /**
     * 索引任务记录，作为统一搜索域内部传递的数据载体。
     */
    public record IndexTask(String taskId, String mode, String status, String tenantId,
                            List<String> types, Progress progress, String targetAlias,
                            String startedAt, String finishedAt, String errorMessage) {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record UpsertResult(boolean indexed, int version) {
    }
}
