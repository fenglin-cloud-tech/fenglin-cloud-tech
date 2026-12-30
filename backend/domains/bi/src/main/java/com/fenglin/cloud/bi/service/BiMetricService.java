package com.fenglin.cloud.bi.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.bi.dao.BiRepository;
import com.fenglin.cloud.bi.dto.BiDtos.Asset;
import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.GlossaryRequest;
import com.fenglin.cloud.bi.dto.BiDtos.GlossaryTerm;
import com.fenglin.cloud.bi.dto.BiDtos.Lineage;
import com.fenglin.cloud.bi.dto.BiDtos.LineageEdge;
import com.fenglin.cloud.bi.dto.BiDtos.LineageGraph;
import com.fenglin.cloud.bi.dto.BiDtos.LineageNode;
import com.fenglin.cloud.bi.dto.BiDtos.LineageRequest;
import com.fenglin.cloud.bi.dto.BiDtos.Metric;
import com.fenglin.cloud.bi.dto.BiDtos.MetricPage;
import com.fenglin.cloud.bi.dto.BiDtos.MetricRequest;
import com.fenglin.cloud.bi.dto.BiDtos.MetricVersion;
import com.fenglin.cloud.bi.dto.BiDtos.QualityCheck;
import com.fenglin.cloud.bi.dto.BiDtos.QualityRule;
import com.fenglin.cloud.bi.dto.BiDtos.QualityRuleRequest;
import com.fenglin.cloud.bi.event.BiTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 指标与数据资产：指标目录与口径版本、血缘、数据资产、质量规则与业务术语表。
 *
 * <p>指标公式/口径变化时版本号递增、写入版本台账并发布
 * {@code fl.bi.metric.changed.v1}；质量规则校验失败发布
 * {@code fl.bi.quality.failed.v1}。</p>
 */
@Service
public class BiMetricService {

    private static final TypeReference<Map<String, Object>> ROW_TYPE = new TypeReference<>() {
    };
    private static final Set<String> SEVERITIES = Set.of("HIGH", "MEDIUM", "LOW");
    private static final Set<String> RULE_STATUSES = Set.of("ENABLED", "DISABLED");
    private static final Set<String> GLOSSARY_STATUSES = Set.of("DRAFT", "ACTIVE", "DEPRECATED");

    private final BiRepository repository;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public BiMetricService(BiRepository repository, ObjectMapper objectMapper,
                           DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 指标

    public MetricPage metrics(String keyword, String domain, String status, String page,
                              String size) {
        String tenantId = BiSupport.requireTenant();
        int currentPage = BiSupport.page(page);
        int pageSize = BiSupport.size(size);
        List<Metric> items = repository.findMetrics(tenantId, keyword, domain, status, pageSize,
                        (currentPage - 1) * pageSize).stream()
                .map(metric -> detailOf(tenantId, metric)).toList();
        int total = repository.countMetrics(tenantId, keyword, domain, status);
        return new MetricPage(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    public Metric metric(String metricId) {
        String tenantId = BiSupport.requireTenant();
        return detailOf(tenantId, requireMetric(tenantId, metricId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Metric createMetric(MetricRequest request) {
        String tenantId = BiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("指标内容不能为空");
        }
        String code = BiSupport.trimToNull(request.code());
        if (code == null) {
            code = "MET-" + LocalDate.now(ZoneOffset.UTC).toString().replace("-", "")
                    + "-" + BiSupport.id("").replace("_", "").substring(0, 6).toUpperCase();
        }
        if (repository.findMetricByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("指标编码已存在：" + code);
        }
        String datasetId = resolveDatasetId(tenantId, request.sourceDatasetId(), request.dimensions());
        String ownerId = request.ownerId() == null ? BiSupport.operatorId() : request.ownerId();
        Metric metric = new Metric(BiSupport.id("mtc"), code,
                BiSupport.requireText(request.name(), "name"),
                BiSupport.enumValue(request.domain(), Set.of("CRM", "FIN", "HCM", "SCM", "PM", "GRC",
                        "OAC", "OTHER"), "domain", "FIN"),
                BiSupport.enumValue(request.type(), BiSupport.METRIC_TYPES, "type", "ATOMIC"),
                BiSupport.requireText(request.formula(), "formula"),
                BiSupport.requireText(request.caliber(), "caliber"), request.unit(), datasetId,
                request.dimensions() == null ? List.of() : request.dimensions(),
                BiSupport.enumValue(request.status(), BiSupport.METRIC_STATUSES, "status", "ACTIVE"),
                1, ownerId,
                request.ownerName() == null ? BiSupport.operatorName() : request.ownerName(),
                BiSupport.trimToNull(request.description()), Instant.now().toString(),
                Instant.now().toString(), List.of(), List.of());
        repository.insertMetric(tenantId, metric);
        repository.insertMetricVersion(tenantId, metric.id(), 1, metric.formula(), metric.caliber(),
                BiSupport.trimToNull(request.changeNote()) == null ? "初始版本"
                        : request.changeNote(), BiSupport.operatorId());
        publishMetricChanged(tenantId, metric, "CREATED");
        audit("BI_METRIC_CREATE", "bi_metric", metric.id(),
                "新建指标「" + metric.name() + "」版本 1");
        return detailOf(tenantId, requireMetric(tenantId, metric.id()));
    }

    /**
     * 更新相关数据，入参依次为metricId 入参、请求体。
     *
     * @param metricId metricId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Metric updateMetric(String metricId, MetricRequest request) {
        String tenantId = BiSupport.requireTenant();
        Metric existing = requireMetric(tenantId, metricId);
        if (request == null) {
            throw ApiException.badRequest("指标内容不能为空");
        }
        String formula = request.formula() == null ? existing.formula()
                : BiSupport.requireText(request.formula(), "formula");
        String caliber = request.caliber() == null ? existing.caliber()
                : BiSupport.requireText(request.caliber(), "caliber");
        boolean caliberChanged = !formula.equals(existing.formula())
                || !caliber.equals(existing.caliber());
        int version = caliberChanged ? existing.version() + 1 : existing.version();
        String code = request.code() == null ? existing.code()
                : BiSupport.requireText(request.code(), "code");
        if (!code.equals(existing.code()) && repository.findMetricByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("指标编码已存在：" + code);
        }
        String datasetId = request.sourceDatasetId() == null ? existing.sourceDatasetId()
                : resolveDatasetId(tenantId, request.sourceDatasetId(), request.dimensions());
        Metric updated = new Metric(existing.id(), code,
                request.name() == null ? existing.name()
                        : BiSupport.requireText(request.name(), "name"),
                request.domain() == null ? existing.domain()
                        : BiSupport.enumValue(request.domain(), Set.of("CRM", "FIN", "HCM", "SCM",
                        "PM", "GRC", "OAC", "OTHER"), "domain", existing.domain()),
                request.type() == null ? existing.type()
                        : BiSupport.enumValue(request.type(), BiSupport.METRIC_TYPES, "type",
                        existing.type()),
                formula, caliber,
                request.unit() == null ? existing.unit() : request.unit(), datasetId,
                request.dimensions() == null ? existing.dimensions() : request.dimensions(),
                request.status() == null ? existing.status()
                        : BiSupport.enumValue(request.status(), BiSupport.METRIC_STATUSES, "status",
                        existing.status()),
                version,
                request.ownerId() == null ? existing.ownerId() : request.ownerId(),
                request.ownerName() == null ? existing.ownerName() : request.ownerName(),
                request.description() == null ? existing.description() : request.description(),
                existing.createdAt(), Instant.now().toString(), existing.versions(),
                existing.lineage());
        repository.updateMetric(tenantId, updated);
        if (caliberChanged) {
            repository.insertMetricVersion(tenantId, updated.id(), version, formula, caliber,
                    BiSupport.trimToNull(request.changeNote()) == null ? "口径变更"
                            : request.changeNote(), BiSupport.operatorId());
            publishMetricChanged(tenantId, updated, "UPDATED");
        }
        audit("BI_METRIC_UPDATE", "bi_metric", updated.id(),
                "更新指标「" + updated.name() + "」，版本 " + version);
        return detailOf(tenantId, requireMetric(tenantId, updated.id()));
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    public List<MetricVersion> metricVersions(String metricId) {
        String tenantId = BiSupport.requireTenant();
        Metric metric = requireMetric(tenantId, metricId);
        return repository.findMetricVersions(tenantId, metric.id());
    }

    // ---------------------------------------------------------------- 血缘

    /**
     * 新增相关数据，入参依次为metricId 入参、请求体。
     *
     * @param metricId metricId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Lineage addLineage(String metricId, LineageRequest request) {
        String tenantId = BiSupport.requireTenant();
        Metric metric = requireMetric(tenantId, metricId);
        if (request == null) {
            throw ApiException.badRequest("血缘内容不能为空");
        }
        String type = BiSupport.enumValue(request.upstreamType(),
                BiSupport.LINEAGE_UPSTREAM_TYPES, "upstreamType", null);
        String requestedId = BiSupport.requireText(request.upstreamId(), "upstreamId");
        String requestedName = BiSupport.requireText(request.upstreamName(), "upstreamName");
        String resolvedId;
        String resolvedName;
        if ("METRIC".equals(type)) {
            Metric upstream = repository.findMetric(tenantId, requestedId)
                    .or(() -> repository.findMetricByCode(tenantId, requestedId))
                    .orElseThrow(() -> ApiException.notFound("上游指标不存在：" + requestedId));
            if (upstream.id().equals(metric.id())) {
                throw ApiException.badRequest("指标不能依赖自身");
            }
            resolvedId = upstream.id();
            resolvedName = requestedName;
        } else if ("DATASET".equals(type)) {
            Dataset dataset = repository.findDataset(tenantId, requestedId)
                    .or(() -> repository.findDatasetByCode(tenantId, requestedId))
                    .orElseThrow(() -> ApiException.notFound("上游数据集不存在：" + requestedId));
            resolvedId = dataset.id();
            resolvedName = requestedName;
        } else {
            Asset asset = repository.findAsset(tenantId, requestedId)
                    .or(() -> repository.findAssetByCode(tenantId, requestedId))
                    .orElseThrow(() -> ApiException.notFound("上游数据资产不存在：" + requestedId));
            resolvedId = asset.id();
            resolvedName = requestedName;
        }
        if (repository.lineageExists(tenantId, metric.id(), type, resolvedId)) {
            throw BiSupport.conflict("该上游已存在于指标血缘中");
        }
        Lineage lineage = new Lineage(BiSupport.id("lin"), type, resolvedId, resolvedName,
                "DERIVES_FROM");
        repository.insertLineage(tenantId, metric.id(), lineage);
        audit("BI_METRIC_LINEAGE_ADD", "bi_metric_lineage", lineage.id(),
                "指标「" + metric.name() + "」新增上游 " + type + ":" + resolvedName);
        return lineage;
    }

    /**
     * 处理相关数据，入参依次为metricId 入参。
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    public LineageGraph lineageGraph(String metricId) {
        String tenantId = BiSupport.requireTenant();
        Metric metric = requireMetric(tenantId, metricId);
        List<Lineage> lineage = repository.findLineage(tenantId, metric.id());
        List<LineageNode> nodes = new ArrayList<>();
        List<LineageEdge> edges = new ArrayList<>();
        nodes.add(new LineageNode(metric.id(), "METRIC", metric.name()));
        for (Lineage item : lineage) {
            nodes.add(new LineageNode(item.upstreamId(), item.upstreamType(),
                    item.upstreamName()));
            edges.add(new LineageEdge(item.upstreamId(), metric.id(), item.relationType()));
        }
        return new LineageGraph(metric.id(), metric.name(), nodes, edges);
    }

    // ---------------------------------------------------------------- 数据资产

    /**
     * 处理相关数据，入参依次为检索关键字、领域、assetType 入参。
     *
     * @param keyword 检索关键字
     *
     * @param domain 领域
     *
     * @param assetType assetType 入参
     *
     * @return 相关数据
     */
    public List<Asset> assets(String keyword, String domain, String assetType) {
        String tenantId = BiSupport.requireTenant();
        return repository.findAssets(tenantId, keyword, domain, assetType);
    }

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    public Asset asset(String assetId) {
        String tenantId = BiSupport.requireTenant();
        return repository.findAsset(tenantId, assetId)
                .or(() -> repository.findAssetByCode(tenantId, assetId))
                .orElseThrow(() -> ApiException.notFound("数据资产不存在：" + assetId));
    }

    /**
     * 处理相关数据，入参依次为assetId 入参、状态。
     *
     * @param assetId assetId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<QualityRule> qualityRules(String assetId, String status) {
        String tenantId = BiSupport.requireTenant();
        String resolvedAssetId = null;
        if (assetId != null && !assetId.isBlank()) {
            resolvedAssetId = asset(assetId).id();
        }
        return repository.findQualityRules(tenantId, resolvedAssetId, status);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public QualityRule createQualityRule(QualityRuleRequest request) {
        String tenantId = BiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("质量规则内容不能为空");
        }
        Asset asset = asset(request.assetId());
        String datasetId = request.datasetId() == null ? null
                : repository.findDataset(tenantId, request.datasetId())
                .or(() -> repository.findDatasetByCode(tenantId, request.datasetId()))
                .orElseThrow(() -> ApiException.notFound(
                        "质量规则数据集不存在：" + request.datasetId())).id();
        if (datasetId != null && request.fieldCode() != null) {
            List<DatasetField> fields = repository.findFields(tenantId, datasetId);
            boolean exists = fields.stream()
                    .anyMatch(field -> field.fieldCode().equals(request.fieldCode()));
            if (!exists) {
                throw ApiException.badRequest("质量规则字段不存在：" + request.fieldCode());
            }
        }
        String code = BiSupport.trimToNull(request.code());
        if (code == null) {
            code = "QR-" + BiSupport.id("").replace("_", "").substring(0, 8).toUpperCase();
        }
        if (repository.findQualityRuleByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("质量规则编码已存在：" + code);
        }
        QualityRule rule = new QualityRule(BiSupport.id("qr"), asset.id(), asset.name(), datasetId,
                null, code, BiSupport.requireText(request.name(), "name"),
                BiSupport.enumValue(request.ruleType(), BiSupport.QUALITY_RULE_TYPES, "ruleType",
                        null),
                BiSupport.trimToNull(request.fieldCode()), request.expression(), request.threshold(),
                BiSupport.enumValue(request.severity(), SEVERITIES, "severity", "MEDIUM"), "ENABLED",
                null, null, 0);
        repository.insertQualityRule(tenantId, rule);
        audit("BI_QUALITY_RULE_CREATE", "bi_quality_rule", rule.id(),
                "新建质量规则「" + rule.name() + "」");
        return repository.findQualityRule(tenantId, rule.id()).orElse(rule);
    }

    /**
     * 校验相关数据，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public QualityCheck checkQualityRule(String ruleId) {
        String tenantId = BiSupport.requireTenant();
        QualityRule rule = repository.findQualityRule(tenantId, ruleId)
                .or(() -> repository.findQualityRuleByCode(tenantId, ruleId))
                .orElseThrow(() -> ApiException.notFound("质量规则不存在：" + ruleId));
        if (!"ENABLED".equals(rule.status())) {
            throw BiSupport.conflict("质量规则已停用，不能执行校验");
        }
        if (rule.datasetId() == null) {
            throw ApiException.badRequest("质量规则未关联数据集，无法校验：" + rule.code());
        }
        Dataset dataset = repository.findDataset(tenantId, rule.datasetId())
                .orElseThrow(() -> ApiException.notFound("质量规则数据集不存在"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String json : repository.findRowJson(tenantId, dataset.id(),
                BiSupport.MAX_QUERY_LIMIT * 10)) {
            try {
                rows.add(objectMapper.readValue(json, ROW_TYPE));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("分析快照行解析失败", ex);
            }
        }
        int failed = countFailures(rule, dataset, rows);
        String result = failed == 0 ? "PASS" : "FAIL";
        Instant checkedAt = Instant.now();
        QualityCheck check = new QualityCheck(BiSupport.id("qck"), rule.id(), result, rows.size(),
                failed, messageOf(rule, result, failed), checkedAt.toString());
        repository.insertQualityCheck(tenantId, check);
        repository.updateQualityResult(tenantId, rule.id(), result, checkedAt, failed);
        if ("FAIL".equals(result)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("ruleId", rule.id());
            payload.put("ruleCode", rule.code());
            payload.put("ruleName", rule.name());
            payload.put("assetId", rule.assetId());
            payload.put("assetName", rule.assetName());
            payload.put("datasetId", dataset.id());
            payload.put("datasetCode", dataset.code());
            payload.put("ruleType", rule.ruleType());
            payload.put("fieldCode", rule.fieldCode());
            payload.put("severity", rule.severity());
            payload.put("totalRows", rows.size());
            payload.put("failedRows", failed);
            payload.put("checkedAt", checkedAt.toString());
            eventPublisher.publish(BiTopics.QUALITY_FAILED, BiTopics.QUALITY_FAILED, payload);
        }
        audit("BI_QUALITY_RULE_CHECK", "bi_quality_rule", rule.id(),
                "校验质量规则「" + rule.name() + "」，结果 " + result + "，失败行 " + failed);
        return check;
    }

    /**
     * 处理相关数据，入参依次为ruleId 入参、limit 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<QualityCheck> qualityChecks(String ruleId, Integer limit) {
        String tenantId = BiSupport.requireTenant();
        QualityRule rule = repository.findQualityRule(tenantId, ruleId)
                .or(() -> repository.findQualityRuleByCode(tenantId, ruleId))
                .orElseThrow(() -> ApiException.notFound("质量规则不存在：" + ruleId));
        return repository.findQualityChecks(tenantId, rule.id(),
                BiSupport.intValue(limit, 20, "limit", 1, 100));
    }

    // ---------------------------------------------------------------- 术语表

    /**
     * 处理相关数据，入参依次为检索关键字、领域。
     *
     * @param keyword 检索关键字
     *
     * @param domain 领域
     *
     * @return 相关数据
     */
    public List<GlossaryTerm> glossary(String keyword, String domain) {
        String tenantId = BiSupport.requireTenant();
        return repository.findGlossary(tenantId, keyword, domain);
    }

    /**
     * 处理相关数据，入参依次为termId 入参。
     *
     * @param termId termId 入参
     *
     * @return 相关数据
     */
    public GlossaryTerm glossaryTerm(String termId) {
        String tenantId = BiSupport.requireTenant();
        return repository.findGlossaryTerm(tenantId, termId)
                .or(() -> repository.findGlossaryByCode(tenantId, termId))
                .orElseThrow(() -> ApiException.notFound("业务术语不存在：" + termId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public GlossaryTerm createGlossaryTerm(GlossaryRequest request) {
        String tenantId = BiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("术语内容不能为空");
        }
        String code = BiSupport.trimToNull(request.code());
        if (code == null) {
            code = "GLO-" + BiSupport.id("").replace("_", "").substring(0, 8).toUpperCase();
        }
        if (repository.findGlossaryByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("术语编码已存在：" + code);
        }
        GlossaryTerm term = new GlossaryTerm(BiSupport.id("glo"), code,
                BiSupport.requireText(request.term(), "term"),
                BiSupport.requireText(request.definition(), "definition"),
                BiSupport.trimToNull(request.domain()),
                request.synonyms() == null ? List.of() : request.synonyms(),
                BiSupport.trimToNull(request.relatedMetricCode()),
                request.ownerName() == null ? BiSupport.operatorName() : request.ownerName(),
                BiSupport.enumValue(request.status(), GLOSSARY_STATUSES, "status", "ACTIVE"),
                Instant.now().toString(), Instant.now().toString());
        repository.insertGlossary(tenantId, term);
        audit("BI_GLOSSARY_CREATE", "bi_glossary_term", term.id(),
                "新建业务术语「" + term.term() + "」");
        return term;
    }

    // ---------------------------------------------------------------- 内部

    private int countFailures(QualityRule rule, Dataset dataset, List<Map<String, Object>> rows) {
        String field = rule.fieldCode();
        return switch (rule.ruleType()) {
            case "NOT_NULL" -> (int) rows.stream()
                    .filter(row -> isBlank(row.get(field))).count();
            case "UNIQUE" -> {
                long distinct = rows.stream().map(row -> String.valueOf(row.get(field)))
                        .distinct().count();
                yield (int) (rows.size() - distinct);
            }
            case "RANGE" -> {
                BigDecimal min = expressionNumber(rule.expression(), "min");
                BigDecimal max = expressionNumber(rule.expression(), "max");
                yield (int) rows.stream().filter(row -> {
                    Object value = row.get(field);
                    if (value == null) {
                        return true;
                    }
                    BigDecimal number = BiSupport.decimal(value);
                    return (min != null && number.compareTo(min) < 0)
                            || (max != null && number.compareTo(max) > 0);
                }).count();
            }
            case "REGEX" -> {
                Pattern pattern = Pattern.compile(rule.expression() == null ? ".*"
                        : rule.expression());
                yield (int) rows.stream().filter(row -> {
                    Object value = row.get(field);
                    return value != null && !pattern.matcher(String.valueOf(value)).matches();
                }).count();
            }
            case "FRESHNESS" -> {
                long hours;
                try {
                    hours = rule.threshold() == null ? 24
                            : Long.parseLong(rule.threshold().trim());
                } catch (NumberFormatException ex) {
                    throw ApiException.badRequest("FRESHNESS 阈值必须为小时数");
                }
                if (dataset.lastSyncedAt() == null) {
                    yield rows.size();
                }
                Instant syncedAt = Instant.parse(dataset.lastSyncedAt());
                yield Duration.between(syncedAt, Instant.now()).toHours() > hours ? rows.size() : 0;
            }
            default -> 0;
        };
    }

    private BigDecimal expressionNumber(String expression, String key) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(expression);
            JsonNode value = node.get(key);
            return value == null || value.isNull() ? null : value.decimalValue();
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("RANGE 表达式必须为 JSON，如 {\"min\":0,\"max\":100}");
        }
    }

    private boolean isBlank(Object value) {
        return value == null || String.valueOf(value).isBlank();
    }

    private String messageOf(QualityRule rule, String result, int failed) {
        if ("PASS".equals(result)) {
            return "质量规则「" + rule.name() + "」校验通过";
        }
        return "质量规则「" + rule.name() + "」校验失败，不合规行数 " + failed;
    }

    private void publishMetricChanged(String tenantId, Metric metric, String changeType) {
        int lineageCount = repository.findLineage(tenantId, metric.id()).size();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("metricId", metric.id());
        payload.put("metricCode", metric.code());
        payload.put("metricName", metric.name());
        payload.put("domain", metric.domain());
        payload.put("version", metric.version());
        payload.put("changeType", changeType);
        payload.put("formula", metric.formula());
        payload.put("caliber", metric.caliber());
        payload.put("ownerId", metric.ownerId());
        payload.put("ownerName", metric.ownerName());
        payload.put("sourceDatasetId", metric.sourceDatasetId());
        payload.put("dimensions", metric.dimensions());
        payload.put("lineageCount", lineageCount);
        payload.put("changedBy", BiSupport.operatorId());
        payload.put("changedAt", Instant.now().toString());
        eventPublisher.publish(BiTopics.METRIC_CHANGED, BiTopics.METRIC_CHANGED, payload);
    }

    private Metric detailOf(String tenantId, Metric metric) {
        return new Metric(metric.id(), metric.code(), metric.name(), metric.domain(), metric.type(),
                metric.formula(), metric.caliber(), metric.unit(), metric.sourceDatasetId(),
                metric.dimensions(), metric.status(), metric.version(), metric.ownerId(),
                metric.ownerName(), metric.description(), metric.createdAt(), metric.updatedAt(),
                repository.findMetricVersions(tenantId, metric.id()),
                repository.findLineage(tenantId, metric.id()));
    }

    private Metric requireMetric(String tenantId, String metricId) {
        return repository.findMetric(tenantId, metricId)
                .or(() -> repository.findMetricByCode(tenantId, metricId))
                .orElseThrow(() -> ApiException.notFound("指标不存在：" + metricId));
    }

    private String resolveDatasetId(String tenantId, String datasetId, List<String> dimensions) {
        if (datasetId == null || datasetId.isBlank()) {
            return null;
        }
        Dataset dataset = repository.findDataset(tenantId, datasetId)
                .or(() -> repository.findDatasetByCode(tenantId, datasetId))
                .orElseThrow(() -> ApiException.notFound("指标数据集不存在：" + datasetId));
        if (dimensions != null && !dimensions.isEmpty()) {
            List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
            Set<String> available = new LinkedHashSet<>();
            fields.stream().filter(field -> "DIMENSION".equals(field.role()))
                    .forEach(field -> available.add(field.fieldCode()));
            for (String dimension : dimensions) {
                if (!available.contains(dimension)) {
                    throw ApiException.badRequest("指标维度不属于数据集：" + dimension);
                }
            }
        }
        return dataset.id();
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
