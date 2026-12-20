package com.fenglin.cloud.search;

import java.util.List;
import java.util.Map;

/**
 * 搜索接口出参：与 docs/design-any/contracts/search.openapi.yaml 的 schema 一一对应。
 */
public final class SearchDtos {

    private SearchDtos() {
    }

    public record PageInfo(int page, int size, int total) {
    }

    public record SearchHit(String type, String docId, String title, String titleHighlight,
                            String summary, List<String> highlights, String appId, String appName,
                            String ownerId, String orgId, String status, String updatedAt,
                            double score, String url, List<String> badges) {
    }

    public record SearchResult(Integer total, boolean partial, long took, List<SearchHit> items,
                               PageInfo page, List<String> failedTypes) {
    }

    public record SuggestItem(String text, String type, int count) {
    }

    public record SuggestResult(List<SuggestItem> items) {
    }

    public record FacetItem(String value, int count) {
    }

    public record FacetResult(int total, Map<String, List<FacetItem>> facets) {
    }

    public record Progress(int total, int done, int failed, double percent) {
    }

    public record IndexTask(String taskId, String mode, String status, String tenantId,
                            List<String> types, Progress progress, String targetAlias,
                            String startedAt, String finishedAt, String errorMessage) {
    }

    public record UpsertResult(boolean indexed, int version) {
    }
}
