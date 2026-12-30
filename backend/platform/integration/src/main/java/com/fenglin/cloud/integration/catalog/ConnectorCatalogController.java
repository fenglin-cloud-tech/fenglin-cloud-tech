package com.fenglin.cloud.integration.catalog;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.integration.catalog.CatalogDtos.CatalogDetail;
import com.fenglin.cloud.integration.catalog.CatalogDtos.CatalogItem;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.Paged;

/**
 * 连接器目录 API（契约 Catalog 2 个 operation）。
 */
@Tag(name = "集成中台 · ConnectorCatalog")
@RestController
@RequestMapping({"/api/v1/admin/connectors/catalog", "/api/admin/connectors/catalog"})
@RequirePermission({"admin.connector.read"})
public class ConnectorCatalogController {

    private final ConnectorCatalogService service;

    public ConnectorCatalogController(ConnectorCatalogService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Paged<CatalogItem>> list(
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String protocol,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.list(domain, protocol, direction,
                Pages.page(page, 1), Pages.size(size, 20)));
    }

    /**
     * 处理明细，入参依次为连接器编码。
     *
     * @param connectorCode 连接器编码
     *
     * @return 明细
     */
    @GetMapping("/{connectorCode}")
    public ApiResponse<CatalogDetail> detail(@PathVariable String connectorCode) {
        return ApiResponse.ok(service.detail(connectorCode));
    }
}
