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

    public record Dataset(String id, String code, String name, String sourceDomain,
                          String description, String syncMode, String syncOwner,
                          String lastSyncedAt, int rowCount, String status, String ownerId,
                          String ownerName, List<DatasetField> fields,
                          SemanticModel semanticModel) {
    }

    public record DatasetField(String id, String fieldCode, String name, String role,
                               String dataType, String semanticType, String unit, int sortOrder,
                               String description) {
    }

    public record DatasetPreview(String datasetId, String datasetCode, List<DatasetField> fields,
                                 List<Map<String, Object>> rows, int totalRows) {
    }

    public record SemanticModel(String id, String datasetId, String name, String description,
                                String status, JsonNode dimensions, JsonNode measures,
                                JsonNode relationships, int version, String updatedAt) {
    }

    public record SemanticModelRequest(@NotBlank String name, String description, String status,
                                       JsonNode dimensions, JsonNode measures,
                                       JsonNode relationships) {
    }

    // ---------------------------------------------------------------- 查询构建

    public record QueryMeasure(String field, String aggregation, String alias, String label) {
    }

    public record QueryFilter(String field, String operator, List<String> values) {
    }

    public record QuerySort(String field, String direction) {
    }

    public record QuerySpec(List<String> dimensions, List<QueryMeasure> measures,
                            List<QueryFilter> filters, List<QuerySort> sorts, Integer limit) {
    }

    public record QueryColumn(String field, String label, String role, String dataType) {
    }

    public record QueryResult(String datasetId, String datasetCode, List<QueryColumn> columns,
                              List<Map<String, Object>> rows, Map<String, Object> totals,
                              int rowCount, long elapsedMs) {
    }

    // ---------------------------------------------------------------- 自助分析与报表

    public record Report(String id, String code, String name, String datasetId, String datasetCode,
                         String semanticModelId, String description, QuerySpec definition,
                         String status, List<String> tags, int version, String ownerId,
                         String ownerName, String createdBy, String createdAt, String updatedAt) {
    }

    public record ReportPage(List<Report> items, int total, int page, int size) {
    }

    public record ReportRequest(@NotBlank String code, @NotBlank String name, String datasetId, String semanticModelId,
                                String description, QuerySpec definition, String status,
                                List<String> tags, String ownerId, String ownerName) {
    }

    public record ReportExecution(String reportId, String reportName, String runId,
                                  QueryResult result, String generatedAt) {
    }

    public record CsvExport(String fileName, String content, String runId, int rowCount) {
    }

    public record ReportRun(String id, String reportId, String scheduleId, String runNo,
                            String triggerType, String format, String status, int rowCount,
                            int columnCount, String generatedBy, String generatedAt) {
    }

    public record ScheduleRequest(@NotBlank String name, String frequency, String cron, String format,
                                  List<String> recipients) {
    }

    public record Schedule(String id, String reportId, String name, String frequency, String cron,
                           String format, List<String> recipients, String status,
                           String nextRunAt, String lastRunAt, String lastRunStatus,
                           String createdAt) {
    }

    // ---------------------------------------------------------------- 驾驶舱

    public record Dashboard(String id, String code, String name, String description, String status,
                            JsonNode layout, JsonNode filters, int refreshIntervalSec, int version,
                            String ownerId, String ownerName, String lastRefreshedAt,
                            String publishedAt, String publishedBy, String createdAt,
                            String updatedAt, List<Widget> widgets) {
    }

    public record Widget(String id, String code, String title, String type, String datasetId,
                         String datasetCode, String dimension, String measure, String aggregation,
                         String unit, int x, int y, int w, int h, JsonNode config, JsonNode drill,
                         int sortOrder) {
    }

    public record WidgetRequest(String code, String title, String type, String datasetId,
                                String dimension, String measure, String aggregation, String unit,
                                Integer x, Integer y, Integer w, Integer h, JsonNode config,
                                JsonNode drill, Integer sortOrder) {
    }

    public record DashboardRequest(@NotBlank String code, @NotBlank String name, String description,
                                   JsonNode layout, JsonNode filters, Integer refreshIntervalSec,
                                   String ownerId, String ownerName,
                                   List<WidgetRequest> widgets) {
    }

    public record DashboardVersion(String id, String dashboardId, int versionNo,
                                   JsonNode snapshot, String changeNote, String publishedBy,
                                   String publishedAt) {
    }

    public record WidgetValue(String widgetId, String widgetCode, String title, String type,
                              Object value, String unit, JsonNode drill,
                              List<Map<String, Object>> rows) {
    }

    public record DashboardRefresh(String dashboardId, String refreshedAt,
                                   List<WidgetValue> widgets) {
    }

    // ---------------------------------------------------------------- 指标与数据资产

    public record Metric(String id, String code, String name, String domain, String type,
                         String formula, String caliber, String unit, String sourceDatasetId,
                         List<String> dimensions, String status, int version, String ownerId,
                         String ownerName, String description, String createdAt,
                         String updatedAt, List<MetricVersion> versions, List<Lineage> lineage) {
    }

    public record MetricVersion(String id, String versionNo, String formula, String caliber,
                                String changeNote, String changedBy, String changedAt) {
    }

    public record MetricRequest(@NotBlank String code, @NotBlank String name, String domain, String type,
                                @NotBlank String formula, @NotBlank String caliber, String unit,
                                String sourceDatasetId, List<String> dimensions, String status,
                                String ownerId, String ownerName, String description,
                                String changeNote) {
    }

    public record MetricPage(List<Metric> items, int total, int page, int size) {
    }

    public record Lineage(String id, String upstreamType, String upstreamId, String upstreamName,
                          String relationType) {
    }

    public record LineageRequest(String upstreamType, @NotBlank String upstreamId, @NotBlank String upstreamName,
                                 String relationType) {
    }

    public record LineageNode(String id, String type, String name) {
    }

    public record LineageEdge(String from, String to, String relation) {
    }

    public record LineageGraph(String metricId, String metricName, List<LineageNode> nodes,
                               List<LineageEdge> edges) {
    }

    public record Asset(String id, String code, String name, String assetType, String domain,
                        String sourceSystem, String tableName, String fieldName, String dataType,
                        String description, String ownerId, String ownerName, String sensitivity,
                        String status, long rowCount, String lastSyncedAt, String createdAt,
                        String updatedAt) {
    }

    public record QualityRule(String id, String assetId, String assetName, String datasetId,
                              String datasetCode, String code, String name, String ruleType,
                              String fieldCode, String expression, String threshold,
                              String severity, String status, String lastResult,
                              String lastCheckedAt, int failCount) {
    }

    public record QualityRuleRequest(String assetId, String datasetId, String code, @NotBlank String name,
                                     String ruleType, String fieldCode, String expression,
                                     String threshold, String severity) {
    }

    public record QualityCheck(String id, String ruleId, String result, int totalRows,
                               int failedRows, String message, String checkedAt) {
    }

    public record GlossaryTerm(String id, String code, String term, String definition,
                               String domain, List<String> synonyms, String relatedMetricCode,
                               String ownerName, String status, String createdAt,
                               String updatedAt) {
    }

    public record GlossaryRequest(String code, @NotBlank String term, @NotBlank String definition, String domain,
                                  List<String> synonyms, String relatedMetricCode,
                                  String ownerName, String status) {
    }
}
