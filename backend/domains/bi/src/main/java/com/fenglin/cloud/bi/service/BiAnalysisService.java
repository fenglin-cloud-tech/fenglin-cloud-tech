package com.fenglin.cloud.bi.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.bi.dao.BiRepository;
import com.fenglin.cloud.bi.dto.BiDtos.CsvExport;
import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetPreview;
import com.fenglin.cloud.bi.dto.BiDtos.QueryColumn;
import com.fenglin.cloud.bi.dto.BiDtos.QueryFilter;
import com.fenglin.cloud.bi.dto.BiDtos.QueryMeasure;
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
import com.fenglin.cloud.bi.event.BiTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 自助分析与报表：数据集、语义层、查询构建、保存报表、CSV 导出与订阅/定时报表。
 *
 * <p>查询引擎只读分析快照，不向来源域回写；报表生成统一写入运行记录并发布
 * {@code fl.bi.report.generated.v1}（CSV 导出与定时订阅共用）。</p>
 */
@Service
public class BiAnalysisService {

    private static final TypeReference<List<QueryFilter>> FILTER_LIST = new TypeReference<>() {
    };

    private final BiRepository repository;
    private final BiQueryEngine queryEngine;
    private final BiSnapshotCache snapshotCache;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public BiAnalysisService(BiRepository repository, BiQueryEngine queryEngine,
                             BiSnapshotCache snapshotCache, ObjectMapper objectMapper,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.queryEngine = queryEngine;
        this.snapshotCache = snapshotCache;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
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
    public List<Dataset> datasets(String keyword) {
        String tenantId = BiSupport.requireTenant();
        return repository.findDatasets(tenantId, keyword).stream()
                .map(dataset -> detailOf(tenantId, dataset))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为datasetId 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @return 相关数据
     */
    public Dataset dataset(String datasetId) {
        String tenantId = BiSupport.requireTenant();
        Dataset dataset = requireDataset(tenantId, datasetId);
        return detailOf(tenantId, dataset);
    }

    /**
     * 处理相关数据，入参依次为datasetId 入参、limit 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public DatasetPreview preview(String datasetId, Integer limit) {
        String tenantId = BiSupport.requireTenant();
        Dataset dataset = requireDataset(tenantId, datasetId);
        int rows = BiSupport.intValue(limit, 20, "limit", 1, 100);
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        List<Map<String, Object>> items = new ArrayList<>();
        for (String json : repository.findRowJson(tenantId, dataset.id(), rows)) {
            try {
                items.add(objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
                }));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("分析快照行解析失败", ex);
            }
        }
        return new DatasetPreview(dataset.id(), dataset.code(), fields, items, dataset.rowCount());
    }

    /**
     * 处理模型，入参依次为datasetId 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @return 模型
     */
    public SemanticModel semanticModel(String datasetId) {
        String tenantId = BiSupport.requireTenant();
        Dataset dataset = requireDataset(tenantId, datasetId);
        return repository.findSemantic(tenantId, dataset.id())
                .orElseThrow(() -> ApiException.notFound("语义模型不存在：" + dataset.code()));
    }

    /**
     * 保存模型，入参依次为datasetId 入参、请求体。
     *
     * @param datasetId datasetId 入参
     *
     * @param request 请求体
     *
     * @return 模型
     */
    @Transactional
    public SemanticModel saveSemanticModel(String datasetId, SemanticModelRequest request) {
        String tenantId = BiSupport.requireTenant();
        Dataset dataset = requireDataset(tenantId, datasetId);
        if (request == null) {
            throw ApiException.badRequest("语义模型内容不能为空");
        }
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        Set<String> dimensions = textValues(request.dimensions(), "dimensions");
        Set<String> measures = textValues(request.measures(), "measures");
        for (String code : dimensions) {
            DatasetField field = findField(fields, code);
            if (field == null || !"DIMENSION".equals(field.role())) {
                throw ApiException.badRequest("语义模型维度非法：" + code);
            }
        }
        for (String code : measures) {
            DatasetField field = findField(fields, code);
            if (field == null || !"MEASURE".equals(field.role())) {
                throw ApiException.badRequest("语义模型度量非法：" + code);
            }
        }
        SemanticModel existing = repository.findSemantic(tenantId, dataset.id()).orElse(null);
        int version = existing == null ? 1 : existing.version() + 1;
        SemanticModel model = new SemanticModel(existing == null ? BiSupport.id("sem") : existing.id(),
                dataset.id(), BiSupport.requireText(request.name(), "name"),
                BiSupport.trimToNull(request.description()),
                BiSupport.enumValue(request.status(), Set.of("DRAFT", "ACTIVE", "ARCHIVED"),
                        "status", "ACTIVE"),
                request.dimensions(), request.measures(), request.relationships(), version,
                Instant.now().toString());
        if (existing == null) {
            repository.insertSemantic(tenantId, dataset.id(), model);
        } else {
            repository.updateSemantic(tenantId, dataset.id(), model);
        }
        audit("BI_SEMANTIC_SAVE", "bi_semantic_model", model.id(),
                "保存语义模型「" + model.name() + "」版本 " + version);
        return repository.findSemantic(tenantId, dataset.id()).orElse(model);
    }

    /**
     * 查询相关数据，入参依次为datasetId 入参、spec 入参。
     *
     * @param datasetId datasetId 入参
     *
     * @param spec spec 入参
     *
     * @return 相关数据
     */
    public QueryResult query(String datasetId, QuerySpec spec) {
        String tenantId = BiSupport.requireTenant();
        Dataset dataset = requireDataset(tenantId, datasetId);
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        // 自助分析查询改为复用「短 TTL 数据集快照」：
        // 证据（docs/perf/09 第 2 节）：原实现每个请求把 10,000 行 JSON 重新拉取并解析成 Map，
        // 50 并发 = 50 份副本，320MB 堆直接 OOM（日志 java.lang.OutOfMemoryError: Java heap space）。
        // 快照按 (租户, 数据集) 5 秒共享，内存与并发无关；查询语义不变（同一份只读行集合上计算）。
        return queryEngine.executeRows(dataset, fields,
                snapshotCache.rows(tenantId, dataset.id()), normalize(spec));
    }

    // ---------------------------------------------------------------- 报表

    /**
     * 处理相关数据，入参依次为检索关键字、状态、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public ReportPage reports(String keyword, String status, String page, String size) {
        String tenantId = BiSupport.requireTenant();
        int currentPage = BiSupport.page(page);
        int pageSize = BiSupport.size(size);
        List<Report> items = repository.findReports(tenantId, keyword, status, pageSize,
                (currentPage - 1) * pageSize);
        int total = repository.countReports(tenantId, keyword, status);
        return new ReportPage(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    public Report report(String reportId) {
        String tenantId = BiSupport.requireTenant();
        return requireReport(tenantId, reportId);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Report createReport(ReportRequest request) {
        String tenantId = BiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("报表内容不能为空");
        }
        Dataset dataset = requireDataset(tenantId, request.datasetId());
        QuerySpec definition = validateDefinition(tenantId, dataset, request.definition());
        String code = BiSupport.trimToNull(request.code());
        if (code == null) {
            code = "RPT-" + LocalDate.now(ZoneOffset.UTC).toString().replace("-", "")
                    + "-" + BiSupport.id("").replace("_", "").substring(0, 6).toUpperCase();
        }
        if (repository.findReportByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("报表编码已存在：" + code);
        }
        SemanticModel semantic = repository.findSemantic(tenantId, dataset.id()).orElse(null);
        Report report = new Report(BiSupport.id("rpt"), code,
                BiSupport.requireText(request.name(), "name"), dataset.id(), dataset.code(),
                request.semanticModelId() == null && semantic != null ? semantic.id()
                        : request.semanticModelId(),
                BiSupport.trimToNull(request.description()), definition,
                BiSupport.enumValue(request.status(), BiSupport.REPORT_STATUSES, "status", "SAVED"),
                request.tags() == null ? List.of() : request.tags(), 1,
                request.ownerId() == null ? BiSupport.operatorId() : request.ownerId(),
                request.ownerName() == null ? BiSupport.operatorName() : request.ownerName(),
                BiSupport.operatorId(), Instant.now().toString(), Instant.now().toString());
        repository.insertReport(tenantId, report);
        audit("BI_REPORT_CREATE", "bi_report", report.id(),
                "新建报表「" + report.name() + "」数据集 " + dataset.code());
        return requireReport(tenantId, report.id());
    }

    /**
     * 更新相关数据，入参依次为reportId 入参、请求体。
     *
     * @param reportId reportId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Report updateReport(String reportId, ReportRequest request) {
        String tenantId = BiSupport.requireTenant();
        Report existing = requireReport(tenantId, reportId);
        if (request == null) {
            throw ApiException.badRequest("报表内容不能为空");
        }
        Dataset dataset = request.datasetId() == null ? requireDataset(tenantId, existing.datasetId())
                : requireDataset(tenantId, request.datasetId());
        QuerySpec definition = request.definition() == null ? existing.definition()
                : validateDefinition(tenantId, dataset, request.definition());
        String code = request.code() == null ? existing.code()
                : BiSupport.requireText(request.code(), "code");
        if (!code.equals(existing.code()) && repository.findReportByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("报表编码已存在：" + code);
        }
        Report updated = new Report(existing.id(), code,
                request.name() == null ? existing.name() : BiSupport.requireText(request.name(), "name"),
                dataset.id(), dataset.code(),
                request.semanticModelId() == null ? existing.semanticModelId()
                        : request.semanticModelId(),
                request.description() == null ? existing.description() : request.description(),
                definition,
                request.status() == null ? existing.status()
                        : BiSupport.enumValue(request.status(), BiSupport.REPORT_STATUSES,
                        "status", existing.status()),
                request.tags() == null ? existing.tags() : request.tags(),
                existing.version() + 1,
                request.ownerId() == null ? existing.ownerId() : request.ownerId(),
                request.ownerName() == null ? existing.ownerName() : request.ownerName(),
                existing.createdBy(), existing.createdAt(), Instant.now().toString());
        repository.updateReport(tenantId, updated);
        audit("BI_REPORT_UPDATE", "bi_report", updated.id(),
                "更新报表「" + updated.name() + "」版本 " + updated.version());
        return requireReport(tenantId, reportId);
    }

    /**
     * 执行相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public ReportExecution runReport(String reportId) {
        return generate(reportId, "MANUAL", null, "JSON");
    }

    /**
     * 导出相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public CsvExport exportCsv(String reportId) {
        ReportExecution execution = generate(reportId, "EXPORT", null, "CSV");
        String fileName = BiSupport.safeFileName(execution.reportName(), "report")
                + "-" + LocalDate.now(ZoneOffset.UTC) + ".csv";
        return new CsvExport(fileName, toCsv(execution.result()), execution.runId(),
                execution.result().rowCount());
    }

    /**
     * 处理相关数据，入参依次为reportId 入参、limit 入参。
     *
     * @param reportId reportId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<ReportRun> runs(String reportId, Integer limit) {
        String tenantId = BiSupport.requireTenant();
        Report report = requireReport(tenantId, reportId);
        return repository.findRuns(tenantId, report.id(), BiSupport.intValue(limit, 20, "limit",
                1, 100));
    }

    // ---------------------------------------------------------------- 订阅与定时报表

    /**
     * 处理相关数据，入参依次为reportId 入参、请求体。
     *
     * @param reportId reportId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Schedule subscribe(String reportId, ScheduleRequest request) {
        String tenantId = BiSupport.requireTenant();
        Report report = requireReport(tenantId, reportId);
        if (request == null) {
            throw ApiException.badRequest("订阅内容不能为空");
        }
        String frequency = BiSupport.enumValue(request.frequency(),
                BiSupport.SCHEDULE_FREQUENCIES, "frequency", "DAILY");
        String format = BiSupport.enumValue(request.format(), Set.of("CSV"), "format", "CSV");
        String name = request.name() == null ? report.name() + "订阅"
                : BiSupport.requireText(request.name(), "name");
        Instant nextRun = nextRun(Instant.now(), frequency);
        Schedule schedule = new Schedule(BiSupport.id("sch"), report.id(), name, frequency,
                request.cron(), format,
                request.recipients() == null ? List.of() : request.recipients(), "ACTIVE",
                nextRun.toString(), null, null, Instant.now().toString());
        repository.insertSchedule(tenantId, schedule);
        audit("BI_REPORT_SUBSCRIBE", "bi_report_schedule", schedule.id(),
                "订阅报表「" + report.name() + "」，频率 " + frequency);
        return repository.findSchedule(tenantId, schedule.id()).orElse(schedule);
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    public List<Schedule> schedules(String reportId) {
        String tenantId = BiSupport.requireTenant();
        if (reportId == null || reportId.isBlank()) {
            return repository.findSchedules(tenantId, 100);
        }
        Report report = requireReport(tenantId, reportId);
        return repository.findSchedulesByReport(tenantId, report.id());
    }

    /**
     * 执行排班，入参依次为排班。
     *
     * @param scheduleId 排班
     *
     * @return 排班
     */
    @Transactional
    public ReportExecution runSchedule(String scheduleId) {
        String tenantId = BiSupport.requireTenant();
        Schedule schedule = repository.findSchedule(tenantId, scheduleId)
                .orElseThrow(() -> ApiException.notFound("订阅不存在：" + scheduleId));
        if ("CANCELLED".equals(schedule.status())) {
            throw BiSupport.conflict("订阅已取消，不能再次执行");
        }
        ReportExecution execution = generate(schedule.reportId(), "SCHEDULE", schedule.id(), "CSV");
        Instant lastRunAt = Instant.now();
        repository.updateScheduleRun(tenantId, schedule.id(), "ACTIVE", "SUCCESS", lastRunAt,
                nextRun(lastRunAt, schedule.frequency()));
        return execution;
    }

    /**
     * 取消排班，入参依次为排班。
     *
     * @param scheduleId 排班
     *
     * @return 排班
     */
    @Transactional
    public Schedule cancelSchedule(String scheduleId) {
        String tenantId = BiSupport.requireTenant();
        Schedule schedule = repository.findSchedule(tenantId, scheduleId)
                .orElseThrow(() -> ApiException.notFound("订阅不存在：" + scheduleId));
        if ("CANCELLED".equals(schedule.status())) {
            throw BiSupport.conflict("订阅已取消");
        }
        repository.cancelSchedule(tenantId, schedule.id());
        audit("BI_REPORT_UNSUBSCRIBE", "bi_report_schedule", schedule.id(),
                "取消报表订阅「" + schedule.name() + "」");
        return repository.findSchedule(tenantId, schedule.id()).orElse(schedule);
    }

    // ---------------------------------------------------------------- 内部

    private ReportExecution generate(String reportId, String triggerType, String scheduleId,
                                     String format) {
        String tenantId = BiSupport.requireTenant();
        Report report = requireReport(tenantId, reportId);
        Dataset dataset = requireDataset(tenantId, report.datasetId());
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        List<String> rows = repository.findRowJson(tenantId, dataset.id(),
                BiSupport.MAX_QUERY_LIMIT * 10);
        QueryResult result = queryEngine.execute(dataset, fields, rows, normalize(report.definition()));
        Instant now = Instant.now();
        String stamp = (now.toString().replaceAll("[^0-9]", "") + "00000000000000000")
                .substring(0, 17);
        String runNo = "RUN-" + stamp + "-"
                + BiSupport.id("").replace("_", "").substring(0, 4).toUpperCase();
        String runId = BiSupport.id("run");
        ReportRun run = new ReportRun(runId, report.id(), scheduleId, runNo, triggerType, format,
                "GENERATED", result.rowCount(), result.columns().size(), BiSupport.operatorId(),
                now.toString());
        repository.insertRun(tenantId, run);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reportId", report.id());
        payload.put("reportCode", report.code());
        payload.put("reportName", report.name());
        payload.put("runId", runId);
        payload.put("runNo", runNo);
        payload.put("datasetId", dataset.id());
        payload.put("datasetCode", dataset.code());
        payload.put("triggerType", triggerType);
        payload.put("format", format);
        payload.put("rowCount", result.rowCount());
        payload.put("columnCount", result.columns().size());
        payload.put("generatedBy", BiSupport.operatorId());
        payload.put("generatedAt", now.toString());
        eventPublisher.publish(BiTopics.REPORT_GENERATED, BiTopics.REPORT_GENERATED, payload);

        audit("BI_REPORT_GENERATED", "bi_report_run", runId,
                "生成报表「" + report.name() + "」，触发方式 " + triggerType
                        + "，行数 " + result.rowCount());
        return new ReportExecution(report.id(), report.name(), runId, result, now.toString());
    }

    private QuerySpec validateDefinition(String tenantId, Dataset dataset, QuerySpec definition) {
        QuerySpec resolved = normalize(definition);
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        // 复用查询引擎完成字段、聚合、筛选与排序的白名单校验。
        queryEngine.execute(dataset, fields, List.of(), resolved);
        return resolved;
    }

    private QuerySpec normalize(QuerySpec definition) {
        if (definition == null) {
            throw ApiException.badRequest("查询定义不能为空");
        }
        List<QueryMeasure> measures = definition.measures() == null ? List.of()
                : definition.measures();
        if (measures.isEmpty()) {
            throw ApiException.badRequest("查询定义至少包含一个度量");
        }
        return new QuerySpec(definition.dimensions() == null ? List.of() : definition.dimensions(),
                measures, definition.filters() == null ? List.of() : definition.filters(),
                definition.sorts() == null ? List.of() : definition.sorts(),
                definition.limit() == null ? 100 : definition.limit());
    }

    private String toCsv(QueryResult result) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        List<String> headers = result.columns().stream().map(QueryColumn::label).toList();
        builder.append(headers.stream().map(BiSupport::csvCell).reduce((a, b) -> a + "," + b)
                .orElse("")).append("\r\n");
        for (Map<String, Object> row : result.rows()) {
            List<String> cells = new ArrayList<>();
            for (QueryColumn column : result.columns()) {
                Object value = row.get(column.field());
                cells.add(value instanceof BigDecimal decimal
                        ? decimal.stripTrailingZeros().toPlainString() : BiSupport.csvCell(value));
            }
            builder.append(String.join(",", cells)).append("\r\n");
        }
        return builder.toString();
    }

    private Dataset detailOf(String tenantId, Dataset dataset) {
        List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
        SemanticModel semantic = repository.findSemantic(tenantId, dataset.id()).orElse(null);
        return new Dataset(dataset.id(), dataset.code(), dataset.name(), dataset.sourceDomain(),
                dataset.description(), dataset.syncMode(), dataset.syncOwner(),
                dataset.lastSyncedAt(), dataset.rowCount(), dataset.status(), dataset.ownerId(),
                dataset.ownerName(), fields, semantic);
    }

    private Dataset requireDataset(String tenantId, String datasetId) {
        if (datasetId == null || datasetId.isBlank()) {
            throw ApiException.badRequest("数据集不能为空");
        }
        return repository.findDataset(tenantId, datasetId)
                .or(() -> repository.findDatasetByCode(tenantId, datasetId))
                .orElseThrow(() -> ApiException.notFound("数据集不存在：" + datasetId));
    }

    private Report requireReport(String tenantId, String reportId) {
        return repository.findReport(tenantId, reportId)
                .orElseThrow(() -> ApiException.notFound("报表不存在：" + reportId));
    }

    private DatasetField findField(List<DatasetField> fields, String code) {
        return fields.stream().filter(field -> field.fieldCode().equals(code)).findFirst()
                .orElse(null);
    }

    private Set<String> textValues(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return Set.of();
        }
        if (!node.isArray()) {
            throw ApiException.badRequest(field + " 必须为数组");
        }
        Set<String> values = new LinkedHashSet<>();
        node.forEach(item -> values.add(item.asText()));
        return values;
    }

    private Instant nextRun(Instant from, String frequency) {
        return switch (frequency) {
            case "WEEKLY" -> from.plus(7, ChronoUnit.DAYS);
            case "MONTHLY" -> from.plus(30, ChronoUnit.DAYS);
            default -> from.plus(1, ChronoUnit.DAYS);
        };
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
