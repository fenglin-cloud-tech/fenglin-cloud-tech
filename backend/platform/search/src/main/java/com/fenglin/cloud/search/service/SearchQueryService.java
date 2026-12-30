package com.fenglin.cloud.search.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.dto.SearchFilters;

/**
 * 查询编排：参数校验、深分页保护、超时降级（partial=true）、联想与聚合。
 * 所有分支都必须携带 {@link SearchAcl}，由 {@link SearchAclSql} 在数据库侧强制注入过滤。
 */
@Service
public class SearchQueryService {

    private static final Logger log = LoggerFactory.getLogger(SearchQueryService.class);
    private static final Pattern TYPE_PATTERN = Pattern.compile("^[a-z][a-z0-9_.]{2,63}$");
    private static final Set<String> SORTS = Set.of("RELEVANCE", "UPDATED_DESC", "CREATED_DESC");
    private static final Set<String> FACET_FIELDS =
            Set.of("type", "appId", "status", "ownerId", "updatedMonth", "tags");
    private static final List<String> DEFAULT_FACETS = List.of("type", "appId", "status");

    private final SearchBackend backend;
    private final SearchRepository repository;
    private final ObjectMapper objectMapper;
    private final int maxPageDepth;
    private final int defaultTimeoutMs;
    private final boolean forcedDegradation;

    public SearchQueryService(SearchBackend backend, SearchRepository repository,
                              ObjectMapper objectMapper,
                              @Value("${fl.search.max-page-depth:1000}") int maxPageDepth,
                              @Value("${fl.search.default-timeout-ms:800}") int defaultTimeoutMs,
                              @Value("${fl.search.test.forced-degradation:false}")
                              boolean forcedDegradation) {
        this.backend = backend;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.maxPageDepth = Math.max(1, maxPageDepth);
        this.defaultTimeoutMs = Math.max(100, defaultTimeoutMs);
        this.forcedDegradation = forcedDegradation;
    }

    public SearchDtos.SearchResult search(SearchAcl acl, String q, String types, String appId,
                                          String filters, String sort, Integer page, Integer size,
                                          Integer timeoutMs, String tenantParam) {
        requireTenantParam(acl, tenantParam);
        String query = requireQuery(q, 128);
        List<String> typeList = parseTypes(types);
        SearchFilters parsedFilters = SearchFilters.parse(objectMapper, filters);
        if (appId != null && !appId.isBlank()) {
            parsedFilters = new SearchFilters(parsedFilters.status(), parsedFilters.ownerId(),
                    parsedFilters.tags(), parsedFilters.dateFrom(), parsedFilters.dateTo(),
                    parsedFilters.amountMin(), parsedFilters.amountMax(), parsedFilters.unitCode(),
                    parsedFilters.orgId(), appId.trim());
        }
        int currentPage = page == null ? 1 : page;
        int pageSize = size == null ? 20 : size;
        if (currentPage < 1) {
            throw invalid("page 必须大于等于 1");
        }
        if (pageSize < 1 || pageSize > 50) {
            throw invalid("size 取值范围为 1-50");
        }
        int offset = (currentPage - 1) * pageSize;
        if (offset + pageSize > maxPageDepth) {
            throw new ApiException("FL150103",
                    "深分页超限（最多前 " + maxPageDepth + " 条），请缩小检索范围",
                    HttpStatus.BAD_REQUEST);
        }
        String resolvedSort = sort == null || sort.isBlank()
                ? "RELEVANCE" : sort.trim().toUpperCase(Locale.ROOT);
        if (!SORTS.contains(resolvedSort)) {
            throw invalid("sort 取值非法：" + sort);
        }
        int budget = timeoutMs == null ? defaultTimeoutMs : Math.max(100, Math.min(2000, timeoutMs));
        List<String> terms = SearchText.queryTerms(query);
        if (terms.isEmpty()) {
            throw invalid("q 不能为空");
        }
        List<String> effectiveTypes = typeList;

        long started = System.nanoTime();
        boolean partial = false;
        SearchBackend.Hits hits;
        SearchBackend.Criteria full = new SearchBackend.Criteria(acl, effectiveTypes,
                parsedFilters, query, terms, SearchBackend.Sort.valueOf(resolvedSort), pageSize,
                offset, false, parsedFilters.dateFrom());
        try {
            if (forcedDegradation) {
                partial = true;
                hits = degraded(acl, effectiveTypes, parsedFilters, query, terms,
                        SearchBackend.Sort.valueOf(resolvedSort), pageSize, offset);
            } else {
                hits = backend.search(full);
                long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
                if (elapsedMs > budget) {
                    partial = true;
                    hits = degraded(acl, effectiveTypes, parsedFilters, query, terms,
                            SearchBackend.Sort.valueOf(resolvedSort), pageSize, offset);
                }
            }
        } catch (DataAccessException ex) {
            log.warn("检索失败，降级为标题+近 90 天", ex);
            partial = true;
            hits = degraded(acl, effectiveTypes, parsedFilters, query, terms,
                    SearchBackend.Sort.valueOf(resolvedSort), pageSize, offset);
        }
        long took = Duration.ofNanos(System.nanoTime() - started).toMillis();
        recordTerm(acl, query);
        return new SearchDtos.SearchResult(hits.total(), partial, took, hits.items(),
                new SearchDtos.PageInfo(currentPage, pageSize, hits.total()), List.of());
    }

    public SearchDtos.SuggestResult suggest(SearchAcl acl, String q, Integer limit, String types,
                                            String tenantParam) {
        requireTenantParam(acl, tenantParam);
        String query = requireQuery(q, 64);
        int resolvedLimit = limit == null ? 8 : limit;
        if (resolvedLimit < 1 || resolvedLimit > 10) {
            throw invalid("limit 取值范围为 1-10");
        }
        if (!acl.usable()) {
            return new SearchDtos.SuggestResult(List.of());
        }
        return new SearchDtos.SuggestResult(backend.suggest(new SearchBackend.Suggest(
                acl, parseTypes(types), query, resolvedLimit)));
    }

    public SearchDtos.FacetResult facets(SearchAcl acl, String q, String types, String facetFields,
                                         String filters) {
        String query = requireQuery(q, 128);
        List<String> fields = parseFacets(facetFields);
        SearchFilters parsedFilters = SearchFilters.parse(objectMapper, filters);
        int total = 0;
        if (acl.usable()) {
            SearchBackend.FacetResult result = backend.facets(new SearchBackend.Facet(
                    acl, parseTypes(types), parsedFilters, SearchText.queryTerms(query), fields));
            return new SearchDtos.FacetResult(result.total(), result.facets());
        }
        Map<String, List<SearchDtos.FacetItem>> empty = new LinkedHashMap<>();
        for (String field : fields) {
            empty.put(field, List.of());
        }
        return new SearchDtos.FacetResult(total, empty);
    }

    private SearchBackend.Hits degraded(SearchAcl acl, List<String> types, SearchFilters filters,
                                        String query, List<String> terms, SearchBackend.Sort sort,
                                        int limit, int offset) {
        Instant updatedAfter = Instant.now().minus(Duration.ofDays(90));
        SearchBackend.Criteria titleOnly = new SearchBackend.Criteria(acl, types, filters, query,
                terms, sort, limit, offset, true, updatedAfter);
        return backend.search(titleOnly);
    }

    private static void requireTenantParam(SearchAcl acl, String tenantParam) {
        if (tenantParam != null && !tenantParam.isBlank()
                && !tenantParam.equals(acl.tenantId())) {
            throw new ApiException("FL150101", "请求租户与身份租户不一致",
                    HttpStatus.FORBIDDEN);
        }
    }

    private static String requireQuery(String q, int maxLength) {
        if (q == null || q.trim().isEmpty()) {
            throw invalid("q 不能为空");
        }
        String value = q.trim();
        if (value.length() > maxLength) {
            throw invalid("q 长度不能超过 " + maxLength);
        }
        return value;
    }

    private static List<String> parseTypes(String types) {
        if (types == null || types.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : types.split(",")) {
            String value = part.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (!TYPE_PATTERN.matcher(value).matches()) {
                throw invalid("types 取值非法：" + value);
            }
            values.add(value);
        }
        if (values.size() > 20) {
            throw invalid("types 最多 20 个");
        }
        return values;
    }

    private static List<String> parseFacets(String facetFields) {
        if (facetFields == null || facetFields.isBlank()) {
            return DEFAULT_FACETS;
        }
        List<String> fields = new ArrayList<>();
        for (String part : facetFields.split(",")) {
            String value = part.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (!FACET_FIELDS.contains(value)) {
                throw invalid("facetFields 取值非法：" + value);
            }
            fields.add(value);
        }
        if (fields.isEmpty()) {
            return DEFAULT_FACETS;
        }
        if (fields.size() > 6) {
            throw invalid("facetFields 最多 6 个");
        }
        return fields;
    }

    private void recordTerm(SearchAcl acl, String query) {
        try {
            if (acl != null && acl.tenantId() != null && query.length() <= 64) {
                repository.recordTerm(acl.tenantId(), query.toLowerCase(Locale.ROOT));
            }
        } catch (RuntimeException ex) {
            log.debug("热词统计失败（不影响检索）", ex);
        }
    }

    private static ApiException invalid(String message) {
        return new ApiException("FL150101", message, HttpStatus.BAD_REQUEST);
    }
}
