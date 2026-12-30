package com.fenglin.cloud.tenant.suite;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.tenant.suite.SuiteDtos.FeatureFlagView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.KpiView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.MasterDataView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.MenuView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.Page;
import com.fenglin.cloud.tenant.suite.SuiteDtos.ReloadResult;
import com.fenglin.cloud.tenant.suite.SuiteDtos.RoleView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.SampleDocumentView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.SuiteDetail;
import com.fenglin.cloud.tenant.suite.SuiteDtos.SuiteSummary;
import com.fenglin.cloud.tenant.suite.SuiteDtos.UnitView;
import com.fenglin.cloud.tenant.suite.SuiteDtos.VersionView;

/**
 * 套件目录 API：列表、详情与单元矩阵（设计 04 §2.1.2）。
 */
@Tag(name = "租户 · SuiteCatalog")
@RestController
@RequestMapping({"/api/v1/admin/suites", "/api/admin/suites"})
public class SuiteCatalogController {

    private final SuiteCatalog catalog;
    private final SuiteCatalogLoader loader;

    public SuiteCatalogController(SuiteCatalog catalog, SuiteCatalogLoader loader) {
        this.catalog = catalog;
        this.loader = loader;
    }

    @GetMapping
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<Page<SuiteSummary>> list(
            @RequestParam(required = false) String industryCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        int currentPage = Math.max(1, parseInt(page, 1));
        int pageSize = Math.min(100, Math.max(1, parseInt(size, 20)));
        String industry = normalize(industryCode);
        String statusFilter = normalize(status);
        String keywordFilter = normalize(keyword);

        List<SuiteSummary> filtered = catalog.latestAll().stream()
                .filter(definition -> industry == null
                        || industry.equalsIgnoreCase(definition.industryCode())
                        || industry.equalsIgnoreCase(definition.suiteCode()))
                .filter(definition -> statusFilter == null
                        || statusFilter.equalsIgnoreCase(definition.status()))
                .filter(definition -> keywordFilter == null
                        || definition.suiteCode().toLowerCase(Locale.ROOT).contains(keywordFilter)
                        || definition.suiteName().toLowerCase(Locale.ROOT).contains(keywordFilter)
                        || (definition.description() != null
                        && definition.description().toLowerCase(Locale.ROOT).contains(keywordFilter)))
                .map(this::summary)
                .toList();
        int total = filtered.size();
        int from = Math.min((currentPage - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        int pages = pageSize == 0 ? 0 : (int) Math.ceil((double) total / pageSize);
        return ApiResponse.ok(new Page<>(new ArrayList<>(filtered.subList(from, to)),
                total, currentPage, pageSize, pages));
    }

    @GetMapping("/unit-matrix")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<SuiteCatalog.UnitMatrix> unitMatrix(
            @RequestParam(required = false) String suiteCodes) {
        List<String> codes = suiteCodes == null || suiteCodes.isBlank()
                ? List.of()
                : Arrays.stream(suiteCodes.split(","))
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
        return ApiResponse.ok(catalog.matrix(codes));
    }

    @GetMapping("/{suiteCode}")
    @RequirePermission({"admin.suite.read"})
    public ApiResponse<SuiteDetail> detail(@PathVariable String suiteCode,
                                           @RequestParam(required = false) String version) {
        SuiteDefinition definition = catalog.find(suiteCode, version)
                .orElseThrow(() -> SuiteErrors.notFound("套件不存在：" + suiteCode
                        + (version == null ? "" : "，版本 " + version)));
        return ApiResponse.ok(detail(definition));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @PostMapping("/reload")
    @RequirePermission({"admin.suite.write"})
    public ApiResponse<ReloadResult> reload() {
        int loaded = loader.reload();
        return ApiResponse.ok(new ReloadResult(loaded, catalog.suiteCodes().size(),
                loader.resolvedCatalogDir()));
    }

    // ---------------------------------------------------------------- 映射

    private SuiteSummary summary(SuiteDefinition definition) {
        int required = (int) definition.units().stream().filter(SuiteDefinition.Unit::required).count();
        return new SuiteSummary(definition.suiteCode(), definition.suiteName(),
                definition.industryCode(), definition.version(), definition.status(),
                definition.description(), definition.minPlatformVersion(),
                definition.units().size(), required, definition.units().size() - required,
                catalog.versionsOf(definition.suiteCode()).stream()
                        .map(SuiteDefinition::version).toList());
    }

    private SuiteDetail detail(SuiteDefinition definition) {
        return new SuiteDetail(definition.suiteCode(), definition.suiteName(),
                definition.industryCode(), definition.version(), definition.status(),
                definition.description(), definition.vendor(), definition.minPlatformVersion(),
                definition.checksum(), definition.sourcePath(),
                new VersionView(definition.version(), definition.status(), definition.checksum(),
                        Instant.now().toString()),
                definition.units().stream().map(unit -> new UnitView(unit.unitCode(),
                        unit.unitName(), unit.appIds(), unit.required(), unit.defaultEnabled(),
                        unit.domain(), unit.officialCode(), unit.entryPath(), unit.config(),
                        unit.sortOrder())).toList(),
                definition.menus().stream().map(menu -> new MenuView(menu.menuId(), menu.parentId(),
                        menu.name(), menu.appId(), menu.entryPath(), menu.permissionCode(),
                        menu.featureFlag(), menu.sortOrder())).toList(),
                definition.roles().stream().map(role -> new RoleView(role.roleCode(), role.roleName(),
                        role.roleType(), role.permissions(), role.dataScope(),
                        role.description())).toList(),
                definition.kpis().stream().map(kpi -> new KpiView(kpi.kpiCode(), kpi.name(),
                        kpi.formula(), kpi.datasetCode(), kpi.dimensions(), kpi.target(),
                        kpi.permissionCode())).toList(),
                definition.masterData().stream().map(row -> new MasterDataView(row.dataSet(),
                        row.naturalKey(), row.ownerDomain(), row.row(), row.applyOrder())).toList(),
                definition.sampleDocuments().stream().map(document ->
                        new SampleDocumentView(document.docType(), document.sampleCode(),
                                document.unitCode(), document.scenario(), document.document()))
                        .toList(),
                definition.featureFlags().stream().map(flag -> new FeatureFlagView(flag.flagKey(),
                        flag.defaultValue(), flag.valueType(), flag.unitCode(),
                        flag.description())).toList());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("分页参数必须是整数：" + value);
        }
    }
}
