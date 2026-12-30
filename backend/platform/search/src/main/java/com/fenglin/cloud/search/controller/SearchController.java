package com.fenglin.cloud.search.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.service.SearchAcl;
import com.fenglin.cloud.search.service.SearchAclResolver;
import com.fenglin.cloud.search.service.SearchQueryService;

/**
 * 统一搜索对外接口，契约见 docs/design-any/contracts/search.openapi.yaml。
 * 所有查询强制四层 ACL：租户 / 单元 / 数据范围 / 权限码。
 */
@Tag(name = "统一搜索 · Search")
@RestController
@RequestMapping({"/api/v1/search", "/api/search"})
public class SearchController {

    private final SearchQueryService queryService;
    private final SearchAclResolver aclResolver;

    public SearchController(SearchQueryService queryService, SearchAclResolver aclResolver) {
        this.queryService = queryService;
        this.aclResolver = aclResolver;
    }

    @GetMapping
    @RequirePermission({"search:read"})
    public ApiResponse<SearchDtos.SearchResult> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String types,
            @RequestParam(required = false) String appId,
            @RequestParam(required = false) String filters,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Integer timeoutMs,
            @RequestParam(required = false) String tenantId,
            HttpServletRequest request) {
        SearchAcl acl = aclResolver.resolve(request);
        return ApiResponse.ok(queryService.search(acl, q, types, appId, filters, sort, page, size,
                timeoutMs, tenantId));
    }

    @GetMapping("/suggest")
    @RequirePermission({"search:read"})
    public ApiResponse<SearchDtos.SuggestResult> suggest(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String types,
            @RequestParam(required = false) String tenantId,
            HttpServletRequest request) {
        SearchAcl acl = aclResolver.resolve(request);
        return ApiResponse.ok(queryService.suggest(acl, q, limit, types, tenantId));
    }

    @GetMapping("/facets")
    @RequirePermission({"search:read"})
    public ApiResponse<SearchDtos.FacetResult> facets(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String types,
            @RequestParam(required = false) String facetFields,
            @RequestParam(required = false) String filters,
            HttpServletRequest request) {
        SearchAcl acl = aclResolver.resolve(request);
        return ApiResponse.ok(queryService.facets(acl, q, types, facetFields, filters));
    }
}
