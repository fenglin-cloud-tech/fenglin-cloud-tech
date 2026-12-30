package com.fenglin.cloud.search.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.dto.SearchFilters;

/**
 * 检索后端适配接口：默认实现为 PostgreSQL 全文检索（零外部依赖）；
 * OpenSearch 适配器实现同一接口，通过 {@code fl.search.backend=opensearch} 切换。
 */
public interface SearchBackend {

    Hits search(Criteria criteria);

    List<SearchDtos.SuggestItem> suggest(Suggest criteria);

    FacetResult facets(Facet criteria);

    long count(String tenantId, String type);

    record Criteria(SearchAcl acl, List<String> types, SearchFilters filters, String query,
                    List<String> terms, Sort sort, int limit, int offset, boolean titleOnly,
                    Instant updatedAfter) {
    }

    enum Sort {
        RELEVANCE, UPDATED_DESC, CREATED_DESC
    }

    record Suggest(SearchAcl acl, List<String> types, String query, int limit) {
    }

    record Facet(SearchAcl acl, List<String> types, SearchFilters filters, List<String> terms,
                 List<String> fields) {
    }

    record Hits(List<SearchDtos.SearchHit> items, int total) {
    }

    record FacetResult(int total, Map<String, List<SearchDtos.FacetItem>> facets) {
    }
}
