package com.fenglin.cloud.bi.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.bi.dto.BiDtos.Asset;
import com.fenglin.cloud.bi.dto.BiDtos.CsvExport;
import com.fenglin.cloud.bi.dto.BiDtos.Dashboard;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardRefresh;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardRequest;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardVersion;
import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetPreview;
import com.fenglin.cloud.bi.dto.BiDtos.GlossaryRequest;
import com.fenglin.cloud.bi.dto.BiDtos.GlossaryTerm;
import com.fenglin.cloud.bi.dto.BiDtos.Lineage;
import com.fenglin.cloud.bi.dto.BiDtos.LineageGraph;
import com.fenglin.cloud.bi.dto.BiDtos.LineageRequest;
import com.fenglin.cloud.bi.dto.BiDtos.Metric;
import com.fenglin.cloud.bi.dto.BiDtos.MetricPage;
import com.fenglin.cloud.bi.dto.BiDtos.MetricRequest;
import com.fenglin.cloud.bi.dto.BiDtos.MetricVersion;
import com.fenglin.cloud.bi.dto.BiDtos.QualityCheck;
import com.fenglin.cloud.bi.dto.BiDtos.QualityRule;
import com.fenglin.cloud.bi.dto.BiDtos.QualityRuleRequest;
import com.fenglin.cloud.bi.dto.BiDtos.QueryResult;
import com.fenglin.cloud.bi.dto.BiDtos.QuerySpec;
import com.fenglin.cloud.bi.dto.BiDtos.Report;
import com.fenglin.cloud.bi.dto.BiDtos.ReportExecution;
import com.fenglin.cloud.bi.dto.BiDtos.ReportPage;
import com.fenglin.cloud.bi.dto.BiDtos.ReportRequest;
import com.fenglin.cloud.bi.dto.BiDtos.ReportRun;
import com.fenglin.cloud.bi.dto.BiDtos.Schedule;
import com.fenglin.cloud.bi.dto.BiDtos.ScheduleRequest;
import com.fenglin.cloud.bi.dto.BiDtos.SemanticModel;
import com.fenglin.cloud.bi.dto.BiDtos.SemanticModelRequest;
import com.fenglin.cloud.bi.service.BiAnalysisService;
import com.fenglin.cloud.bi.service.BiDashboardService;
import com.fenglin.cloud.bi.service.BiMetricService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 数据域对外接口，契约见 ecosystem/contracts/openapi/bi.yaml。
 * 权限点：bi:dashboard:read/write/publish、bi:report:read/write、bi:metric:read/write、
 * bi:asset:read。
 */
@Tag(name = "商业智能 · Bi")
@RestController
@RequestMapping({"/api/v1/bi", "/api/bi"})
public class BiController {

    private final BiDashboardService dashboardService;
    private final BiAnalysisService analysisService;
    private final BiMetricService metricService;
    private final AuditClient auditClient;

    public BiController(BiDashboardService dashboardService, BiAnalysisService analysisService,
                        BiMetricService metricService,
                        AuditClient auditClient) {
        this.dashboardService = dashboardService;
        this.analysisService = analysisService;
        this.metricService = metricService;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 数据集与语义层

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    @GetMapping("/datasets")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<List<Dataset>> datasets(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(analysisService.datasets(keyword));
    }

    /**
     * 处理相关数据，入参依次为datasetId 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/datasets/{datasetId}")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<Dataset> dataset(@PathVariable String datasetId) {
        return ApiResponse.ok(analysisService.dataset(datasetId));
    }

    @GetMapping("/datasets/{datasetId}/rows")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<DatasetPreview> datasetRows(@PathVariable String datasetId,
                                                   @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(analysisService.preview(datasetId, limit));
    }

    @PostMapping("/datasets/{datasetId}/query")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<QueryResult> query(@PathVariable String datasetId,
                                          @Valid @RequestBody QuerySpec request) {
        return ApiResponse.ok(analysisService.query(datasetId, request));
    }

    /**
     * 处理模型，入参依次为datasetId 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @return 模型
     */
    @GetMapping("/datasets/{datasetId}/semantic-model")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<SemanticModel> semanticModel(@PathVariable String datasetId) {
        return ApiResponse.ok(analysisService.semanticModel(datasetId));
    }

    @PutMapping("/datasets/{datasetId}/semantic-model")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<SemanticModel> saveSemanticModel(@PathVariable String datasetId,
                                                        @Valid @RequestBody SemanticModelRequest request) {
        return ApiResponse.ok(analysisService.saveSemanticModel(datasetId, request));
    }

    // ---------------------------------------------------------------- 报表

    @GetMapping("/reports")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<ReportPage> reports(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(analysisService.reports(keyword, status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/reports")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<Report> createReport(@Valid @RequestBody ReportRequest request) {
        return ApiResponse.ok(analysisService.createReport(request));
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/reports/{reportId}")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<Report> report(@PathVariable String reportId) {
        return ApiResponse.ok(analysisService.report(reportId));
    }

    @PutMapping("/reports/{reportId}")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<Report> updateReport(@PathVariable String reportId,
                                            @Valid @RequestBody ReportRequest request) {
        return ApiResponse.ok(analysisService.updateReport(reportId, request));
    }

    /**
     * 执行相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/reports/{reportId}/run")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<ReportExecution> runReport(@PathVariable String reportId) {
        return ApiResponse.ok(analysisService.runReport(reportId));
    }

    /**
     * 导出相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @GetMapping(value = "/reports/{reportId}/export", produces = "text/csv")
    @RequirePermission({"bi:report:read"})
    public ResponseEntity<byte[]> exportReport(@PathVariable String reportId) {
        CsvExport export = analysisService.exportCsv(reportId);
        // 报表导出属于数据出境类操作，必须留痕（BI 查询实现不改动，仅在控制层记录）
        auditClient.record(new AuditEvent(null,
                TenantContext.tenantId(),
                TenantContext.userId(),
                TenantContext.userName(),
                TenantContext.clientId(),
                "BI_REPORT_EXPORT", "bi_report", reportId, "SUCCESS",
                "导出报表 CSV：" + export.fileName() + "，字节数="
                        + export.content().getBytes(StandardCharsets.UTF_8).length,
                null, null, Instant.now()));
        String encoded = URLEncoder.encode(export.fileName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"report.csv\"; filename*=UTF-8''" + encoded)
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(export.content().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/reports/{reportId}/runs")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<List<ReportRun>> reportRuns(@PathVariable String reportId,
                                                   @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(analysisService.runs(reportId, limit));
    }

    @PostMapping("/reports/{reportId}/schedules")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<Schedule> subscribe(@PathVariable String reportId,
                                           @Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(analysisService.subscribe(reportId, request));
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/reports/{reportId}/schedules")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<List<Schedule>> reportSchedules(@PathVariable String reportId) {
        return ApiResponse.ok(analysisService.schedules(reportId));
    }

    @GetMapping("/schedules")
    @RequirePermission({"bi:report:read"})
    public ApiResponse<List<Schedule>> schedules() {
        return ApiResponse.ok(analysisService.schedules(null));
    }

    /**
     * 执行排班，入参依次为排班。
     *
     * @param scheduleId 排班
     *
     * @return 排班
     */
    @PostMapping("/schedules/{scheduleId}/run")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<ReportExecution> runSchedule(@PathVariable String scheduleId) {
        return ApiResponse.ok(analysisService.runSchedule(scheduleId));
    }

    /**
     * 取消排班，入参依次为排班。
     *
     * @param scheduleId 排班
     *
     * @return 排班
     */
    @PostMapping("/schedules/{scheduleId}/cancel")
    @RequirePermission({"bi:report:write"})
    public ApiResponse<Schedule> cancelSchedule(@PathVariable String scheduleId) {
        return ApiResponse.ok(analysisService.cancelSchedule(scheduleId));
    }

    // ---------------------------------------------------------------- 驾驶舱

    @GetMapping("/dashboards")
    @RequirePermission({"bi:dashboard:read"})
    public ApiResponse<List<Dashboard>> dashboards(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(dashboardService.dashboards(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/dashboards")
    @RequirePermission({"bi:dashboard:write"})
    public ApiResponse<Dashboard> createDashboard(@Valid @RequestBody DashboardRequest request) {
        return ApiResponse.ok(dashboardService.create(request));
    }

    /**
     * 处理相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/dashboards/{dashboardId}")
    @RequirePermission({"bi:dashboard:read"})
    public ApiResponse<Dashboard> dashboard(@PathVariable String dashboardId) {
        return ApiResponse.ok(dashboardService.dashboard(dashboardId));
    }

    @PutMapping("/dashboards/{dashboardId}")
    @RequirePermission({"bi:dashboard:write"})
    public ApiResponse<Dashboard> updateDashboard(@PathVariable String dashboardId,
                                                  @Valid @RequestBody DashboardRequest request) {
        return ApiResponse.ok(dashboardService.update(dashboardId, request));
    }

    /**
     * 发布相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/dashboards/{dashboardId}/publish")
    @RequirePermission({"bi:dashboard:publish"})
    public ApiResponse<Dashboard> publishDashboard(@PathVariable String dashboardId) {
        return ApiResponse.ok(dashboardService.publish(dashboardId));
    }

    /**
     * 刷新相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/dashboards/{dashboardId}/refresh")
    @RequirePermission({"bi:dashboard:read"})
    public ApiResponse<DashboardRefresh> refreshDashboard(@PathVariable String dashboardId) {
        return ApiResponse.ok(dashboardService.refresh(dashboardId));
    }

    /**
     * 处理相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/dashboards/{dashboardId}/versions")
    @RequirePermission({"bi:dashboard:read"})
    public ApiResponse<List<DashboardVersion>> dashboardVersions(@PathVariable String dashboardId) {
        return ApiResponse.ok(dashboardService.versions(dashboardId));
    }

    // ---------------------------------------------------------------- 指标

    @GetMapping("/metrics")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<MetricPage> metrics(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String domain,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(metricService.metrics(keyword, domain, status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/metrics")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<Metric> createMetric(@Valid @RequestBody MetricRequest request) {
        return ApiResponse.ok(metricService.createMetric(request));
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/metrics/{metricId}")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<Metric> metric(@PathVariable String metricId) {
        return ApiResponse.ok(metricService.metric(metricId));
    }

    @PutMapping("/metrics/{metricId}")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<Metric> updateMetric(@PathVariable String metricId,
                                            @Valid @RequestBody MetricRequest request) {
        return ApiResponse.ok(metricService.updateMetric(metricId, request));
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/metrics/{metricId}/versions")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<List<MetricVersion>> metricVersions(@PathVariable String metricId) {
        return ApiResponse.ok(metricService.metricVersions(metricId));
    }

    @PostMapping("/metrics/{metricId}/lineage")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<Lineage> addLineage(@PathVariable String metricId,
                                           @Valid @RequestBody LineageRequest request) {
        return ApiResponse.ok(metricService.addLineage(metricId, request));
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/metrics/{metricId}/lineage")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<LineageGraph> lineage(@PathVariable String metricId) {
        return ApiResponse.ok(metricService.lineageGraph(metricId));
    }

    // ---------------------------------------------------------------- 数据资产与质量

    @GetMapping("/assets")
    @RequirePermission({"bi:asset:read"})
    public ApiResponse<List<Asset>> assets(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String domain,
                                           @RequestParam(required = false) String assetType) {
        return ApiResponse.ok(metricService.assets(keyword, domain, assetType));
    }

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/assets/{assetId}")
    @RequirePermission({"bi:asset:read"})
    public ApiResponse<Asset> asset(@PathVariable String assetId) {
        return ApiResponse.ok(metricService.asset(assetId));
    }

    @GetMapping("/quality-rules")
    @RequirePermission({"bi:asset:read"})
    public ApiResponse<List<QualityRule>> qualityRules(
            @RequestParam(required = false) String assetId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(metricService.qualityRules(assetId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/quality-rules")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<QualityRule> createQualityRule(@Valid @RequestBody QualityRuleRequest request) {
        return ApiResponse.ok(metricService.createQualityRule(request));
    }

    /**
     * 校验相关数据，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/quality-rules/{ruleId}/check")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<QualityCheck> checkQualityRule(@PathVariable String ruleId) {
        return ApiResponse.ok(metricService.checkQualityRule(ruleId));
    }

    @GetMapping("/quality-rules/{ruleId}/checks")
    @RequirePermission({"bi:asset:read"})
    public ApiResponse<List<QualityCheck>> qualityChecks(@PathVariable String ruleId,
                                                         @RequestParam(required = false)
                                                         Integer limit) {
        return ApiResponse.ok(metricService.qualityChecks(ruleId, limit));
    }

    @GetMapping("/glossary")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<List<GlossaryTerm>> glossary(@RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String domain) {
        return ApiResponse.ok(metricService.glossary(keyword, domain));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/glossary")
    @RequirePermission({"bi:metric:write"})
    public ApiResponse<GlossaryTerm> createGlossaryTerm(@Valid @RequestBody GlossaryRequest request) {
        return ApiResponse.ok(metricService.createGlossaryTerm(request));
    }

    /**
     * 处理相关数据，入参依次为termId 入参。
     *
     * @param termId termId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/glossary/{termId}")
    @RequirePermission({"bi:metric:read"})
    public ApiResponse<GlossaryTerm> glossaryTerm(@PathVariable String termId) {
        return ApiResponse.ok(metricService.glossaryTerm(termId));
    }
}
