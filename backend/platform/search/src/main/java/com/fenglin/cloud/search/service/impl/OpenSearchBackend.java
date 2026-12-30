package com.fenglin.cloud.search.service.impl;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.service.SearchBackend;

/**
 * OpenSearch 2.x 适配器占位：与 {@link PostgresSearchBackend} 实现同一 {@link SearchBackend} 接口。
 *
 * <p>启用方式：{@code fl.search.backend=opensearch} + {@code fl.search.opensearch-url}。
 * 本期不引入 OpenSearch 客户端依赖（避免强制外部依赖），该实现用于保留适配边界：
 * 搜索引擎切换时只需在此实现 IK/pinyin 分析与索引模板，不改动上层 API 与 ACL 收敛逻辑。</p>
 */
@Component
@ConditionalOnProperty(name = "fl.search.backend", havingValue = "opensearch")
public class OpenSearchBackend implements SearchBackend {

    public OpenSearchBackend() {
        // 适配器保留：实现时注入 OpenSearch RestClient，索引命名 {indexFamily}-v{n}，查询强制注入 ACL filter
    }

    @Override
    public Hits search(Criteria criteria) {
        throw unavailable();
    }

    @Override
    public List<SearchDtos.SuggestItem> suggest(Suggest criteria) {
        throw unavailable();
    }

    @Override
    public FacetResult facets(Facet criteria) {
        throw unavailable();
    }

    @Override
    public long count(String tenantId, String type) {
        throw unavailable();
    }

    private static ApiException unavailable() {
        return new ApiException("FL150503",
                "OpenSearch 适配器未启用，请设置 fl.search.backend=postgres 或接入 OpenSearch 集群",
                HttpStatus.SERVICE_UNAVAILABLE);
    }
}
