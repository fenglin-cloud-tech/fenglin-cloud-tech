package com.fenglin.cloud.bi;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;

/**
 * 数据域接口 DTO：字段命名与 ecosystem/contracts/openapi/bi.yaml 保持一致。
 */
public final class BiDtos {

    private BiDtos() {
    }

    // ---------------------------------------------------------------- 数据集与语义层

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Dataset(String id, String code, String name, String sourceDomain,
                          String description, String syncMode, String syncOwner,
                          String lastSyncedAt, int rowCount, String status, String ownerId,
                          String ownerName, List<DatasetField> fields,
                          SemanticModel semanticModel) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record DatasetField(String id, String fieldCode, String name, String role,
                               String dataType, String semanticType, String unit, int sortOrder,
                               String description) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record DatasetPreview(String datasetId, String datasetCode, List<DatasetField> fields,
                                 List<Map<String, Object>> rows, int totalRows) {
    }

    /**
     * 模型记录，作为经营分析域内部传递的数据载体。
     */
    public record SemanticModel(String id, String datasetId, String name, String description,
                                String status, JsonNode dimensions, JsonNode measures,
                                JsonNode relationships, int version, String updatedAt) {
    }

    /**
     * 模型请求体，字段与契约 schema 一一对应。
     */
    public record SemanticModelRequest(@NotBlank String name, String description, String status,
                                       JsonNode dimensions, JsonNode measures,
                                       JsonNode relationships) {
    }

    // ---------------------------------------------------------------- 查询构建

    /**
     * 查询记录，作为经营分析域内部传递的数据载体。
     */
    public record QueryMeasure(String field, String aggregation, String alias, String label) {
    }

    /**
     * 查询过滤器记录，作为经营分析域内部传递的数据载体。
     */
    public record QueryFilter(String field, String operator, List<String> values) {
    }

    /**
     * 查询记录，作为经营分析域内部传递的数据载体。
     */
    public record QuerySort(String field, String direction) {
    }

    /**
     * 查询记录，作为经营分析域内部传递的数据载体。
     */
    public record QuerySpec(List<String> dimensions, List<QueryMeasure> measures,
                            List<QueryFilter> filters, List<QuerySort> sorts, Integer limit) {
    }

    /**
     * 查询记录，作为经营分析域内部传递的数据载体。
     */
    public record QueryColumn(String field, String label, String role, String dataType) {
    }

    /**
     * 查询记录，作为经营分析域内部传递的数据载体。
     */
    public record QueryResult(String datasetId, String datasetCode, List<QueryColumn> columns,
                              List<Map<String, Object>> rows, Map<String, Object> totals,
                              int rowCount, long elapsedMs) {
    }

    // ---------------------------------------------------------------- 自助分析与报表

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Report(String id, String code, String name, String datasetId, String datasetCode,
                         String semanticModelId, String description, QuerySpec definition,
                         String status, List<String> tags, int version, String ownerId,
                         String ownerName, String createdBy, String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为经营分析域内部传递的数据载体。
     */
    public record ReportPage(List<Report> items, int total, int page, int size) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record ReportRequest(@NotBlank String code, @NotBlank String name, String datasetId, String semanticModelId,
                                String description, QuerySpec definition, String status,
                                List<String> tags, String ownerId, String ownerName) {
    }

    /**
     * 执行记录，作为经营分析域内部传递的数据载体。
     */
    public record ReportExecution(String reportId, String reportName, String runId,
                                  QueryResult result, String generatedAt) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record CsvExport(String fileName, String content, String runId, int rowCount) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record ReportRun(String id, String reportId, String scheduleId, String runNo,
                            String triggerType, String format, String status, int rowCount,
                            int columnCount, String generatedBy, String generatedAt) {
    }

    /**
     * 排班请求体，字段与契约 schema 一一对应。
     */
    public record ScheduleRequest(@NotBlank String name, String frequency, String cron, String format,
                                  List<String> recipients) {
    }

    /**
     * 排班记录，作为经营分析域内部传递的数据载体。
     */
    public record Schedule(String id, String reportId, String name, String frequency, String cron,
                           String format, List<String> recipients, String status,
                           String nextRunAt, String lastRunAt, String lastRunStatus,
                           String createdAt) {
    }

    // ---------------------------------------------------------------- 驾驶舱

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Dashboard(String id, String code, String name, String description, String status,
                            JsonNode layout, JsonNode filters, int refreshIntervalSec, int version,
                            String ownerId, String ownerName, String lastRefreshedAt,
                            String publishedAt, String publishedBy, String createdAt,
                            String updatedAt, List<Widget> widgets) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Widget(String id, String code, String title, String type, String datasetId,
                         String datasetCode, String dimension, String measure, String aggregation,
                         String unit, int x, int y, int w, int h, JsonNode config, JsonNode drill,
                         int sortOrder) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record WidgetRequest(String code, String title, String type, String datasetId,
                                String dimension, String measure, String aggregation, String unit,
                                Integer x, Integer y, Integer w, Integer h, JsonNode config,
                                JsonNode drill, Integer sortOrder) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record DashboardRequest(@NotBlank String code, @NotBlank String name, String description,
                                   JsonNode layout, JsonNode filters, Integer refreshIntervalSec,
                                   String ownerId, String ownerName,
                                   List<WidgetRequest> widgets) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record DashboardVersion(String id, String dashboardId, int versionNo,
                                   JsonNode snapshot, String changeNote, String publishedBy,
                                   String publishedAt) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record WidgetValue(String widgetId, String widgetCode, String title, String type,
                              Object value, String unit, JsonNode drill,
                              List<Map<String, Object>> rows) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record DashboardRefresh(String dashboardId, String refreshedAt,
                                   List<WidgetValue> widgets) {
    }

    // ---------------------------------------------------------------- 指标与数据资产

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Metric(String id, String code, String name, String domain, String type,
                         String formula, String caliber, String unit, String sourceDatasetId,
                         List<String> dimensions, String status, int version, String ownerId,
                         String ownerName, String description, String createdAt,
                         String updatedAt, List<MetricVersion> versions, List<Lineage> lineage) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record MetricVersion(String id, String versionNo, String formula, String caliber,
                                String changeNote, String changedBy, String changedAt) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record MetricRequest(@NotBlank String code, @NotBlank String name, String domain, String type,
                                @NotBlank String formula, @NotBlank String caliber, String unit,
                                String sourceDatasetId, List<String> dimensions, String status,
                                String ownerId, String ownerName, String description,
                                String changeNote) {
    }

    /**
     * 分页记录，作为经营分析域内部传递的数据载体。
     */
    public record MetricPage(List<Metric> items, int total, int page, int size) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Lineage(String id, String upstreamType, String upstreamId, String upstreamName,
                          String relationType) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record LineageRequest(String upstreamType, @NotBlank String upstreamId, @NotBlank String upstreamName,
                                 String relationType) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record LineageNode(String id, String type, String name) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record LineageEdge(String from, String to, String relation) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record LineageGraph(String metricId, String metricName, List<LineageNode> nodes,
                               List<LineageEdge> edges) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Asset(String id, String code, String name, String assetType, String domain,
                        String sourceSystem, String tableName, String fieldName, String dataType,
                        String description, String ownerId, String ownerName, String sensitivity,
                        String status, long rowCount, String lastSyncedAt, String createdAt,
                        String updatedAt) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record QualityRule(String id, String assetId, String assetName, String datasetId,
                              String datasetCode, String code, String name, String ruleType,
                              String fieldCode, String expression, String threshold,
                              String severity, String status, String lastResult,
                              String lastCheckedAt, int failCount) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record QualityRuleRequest(String assetId, String datasetId, String code, @NotBlank String name,
                                     String ruleType, String fieldCode, String expression,
                                     String threshold, String severity) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record QualityCheck(String id, String ruleId, String result, int totalRows,
                               int failedRows, String message, String checkedAt) {
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record GlossaryTerm(String id, String code, String term, String definition,
                               String domain, List<String> synonyms, String relatedMetricCode,
                               String ownerName, String status, String createdAt,
                               String updatedAt) {
    }

    /**
     * 经营分析请求体，字段与契约 schema 一一对应。
     */
    public record GlossaryRequest(String code, @NotBlank String term, @NotBlank String definition, String domain,
                                  List<String> synonyms, String relatedMetricCode,
                                  String ownerName, String status) {
    }
}
