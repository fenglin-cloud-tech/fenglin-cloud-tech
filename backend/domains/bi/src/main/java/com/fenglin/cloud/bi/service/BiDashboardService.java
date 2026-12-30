package com.fenglin.cloud.bi.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.bi.dao.BiRepository;
import com.fenglin.cloud.bi.dto.BiDtos.Dashboard;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardRefresh;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardRequest;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardVersion;
import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.QueryFilter;
import com.fenglin.cloud.bi.dto.BiDtos.Widget;
import com.fenglin.cloud.bi.dto.BiDtos.WidgetRequest;
import com.fenglin.cloud.bi.dto.BiDtos.WidgetValue;
import com.fenglin.cloud.bi.event.BiTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 经营分析驾驶舱：驾驶舱与 KPI/图表组件、布局、筛选、刷新与发布。
 *
 * <p>发布时固化版本快照并发布 {@code fl.bi.dashboard.published.v1}；
 * 已发布且无变更时重复发布直接返回当前版本，不重复写快照与事件。</p>
 */
@Service
public class BiDashboardService {

    private static final Logger log = LoggerFactory.getLogger(BiDashboardService.class);

    private static final TypeReference<List<QueryFilter>> FILTER_LIST = new TypeReference<>() {
    };

    /** 刷新排队等待上限（秒）：超过后返回 503，避免请求线程无限堆积。 */
    private static final long REFRESH_WAIT_SECONDS = 30L;

    /** 刷新结果缓存条目上限：按 (租户, 驾驶舱) 计，容量远大于真实看板数即可。 */
    private static final int REFRESH_CACHE_MAX_ENTRIES = 64;

    private final BiRepository repository;
    private final BiRefreshAggregator refreshAggregator;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final Semaphore refreshPermits;

    /**
     * 刷新结果短 TTL 缓存。
     *
     * <p>证据（docs/perf/09 第 2 节）：驾驶舱是「读多写少」的自动刷新场景——
     * 50 个用户同时打开同一看板时，50 个请求会被信号量串成 13 批，排队时间
     * 直接计入 P95。刷新结果在 TTL 内对同一 (租户, 驾驶舱) 是一致的只读快照，
     * 因此按短 TTL 复用：命中走缓存（可配置 {@code fl.bi.refresh.cache-seconds}，
     * 0 表示关闭、恢复逐请求实时聚合）。TTL 默认 5s，远小于看板最小刷新间隔 30s。</p>
     */
    private final Map<String, CachedRefresh> refreshCache = new ConcurrentHashMap<>();
    private final long refreshCacheTtlMillis;
    private final AtomicLong cacheHits = new AtomicLong();
    private final AtomicLong cacheMisses = new AtomicLong();

    public BiDashboardService(BiRepository repository, BiRefreshAggregator refreshAggregator,
                              ObjectMapper objectMapper, DomainEventPublisher eventPublisher,
                              AuditClient auditClient,
                              @Value("${fl.bi.refresh.max-concurrency:16}") int maxConcurrency,
                              @Value("${fl.bi.refresh.cache-seconds:5}") long cacheSeconds) {
        this.repository = repository;
        this.refreshAggregator = refreshAggregator;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.refreshPermits = new Semaphore(Math.max(1, maxConcurrency), true);
        this.refreshCacheTtlMillis = Math.max(0L, cacheSeconds) * 1000L;
    }

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Dashboard> dashboards(String keyword, String status) {
        String tenantId = BiSupport.requireTenant();
        return repository.findDashboards(tenantId, keyword, status).stream()
                .map(dashboard -> withWidgets(tenantId, dashboard))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    public Dashboard dashboard(String dashboardId) {
        String tenantId = BiSupport.requireTenant();
        return withWidgets(tenantId, requireDashboard(tenantId, dashboardId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dashboard create(DashboardRequest request) {
        String tenantId = BiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("驾驶舱内容不能为空");
        }
        String code = BiSupport.trimToNull(request.code());
        if (code == null) {
            code = "DSH-" + LocalDate.now(ZoneOffset.UTC).toString().replace("-", "")
                    + "-" + BiSupport.id("").replace("_", "").substring(0, 6).toUpperCase();
        }
        if (repository.findDashboardByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("驾驶舱编码已存在：" + code);
        }
        parseFilters(request.filters());
        List<Widget> widgets = buildWidgets(tenantId, request.widgets());
        Dashboard dashboard = new Dashboard(BiSupport.id("dsh"), code,
                BiSupport.requireText(request.name(), "name"),
                BiSupport.trimToNull(request.description()), "DRAFT", request.layout(),
                request.filters(),
                BiSupport.intValue(request.refreshIntervalSec(), 300, "refreshIntervalSec", 30,
                        3600), 0,
                request.ownerId() == null ? BiSupport.operatorId() : request.ownerId(),
                request.ownerName() == null ? BiSupport.operatorName() : request.ownerName(),
                null, null, null, Instant.now().toString(), Instant.now().toString(), widgets);
        repository.insertDashboard(tenantId, dashboard);
        for (Widget widget : widgets) {
            repository.insertWidget(tenantId, dashboard.id(), widget);
        }
        audit("BI_DASHBOARD_CREATE", "bi_dashboard", dashboard.id(),
                "新建驾驶舱「" + dashboard.name() + "」，组件 " + widgets.size() + " 个");
        return withWidgets(tenantId, requireDashboard(tenantId, dashboard.id()));
    }

    /**
     * 更新相关数据，入参依次为dashboardId 入参、请求体。
     *
     * @param dashboardId dashboardId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dashboard update(String dashboardId, DashboardRequest request) {
        String tenantId = BiSupport.requireTenant();
        Dashboard existing = requireDashboard(tenantId, dashboardId);
        if (request == null) {
            throw ApiException.badRequest("驾驶舱内容不能为空");
        }
        parseFilters(request.filters());
        List<Widget> widgets = request.widgets() == null ? null
                : buildWidgets(tenantId, request.widgets());
        String code = request.code() == null ? existing.code()
                : BiSupport.requireText(request.code(), "code");
        if (!code.equals(existing.code())
                && repository.findDashboardByCode(tenantId, code).isPresent()) {
            throw BiSupport.conflict("驾驶舱编码已存在：" + code);
        }
        Dashboard updated = new Dashboard(existing.id(), code,
                request.name() == null ? existing.name()
                        : BiSupport.requireText(request.name(), "name"),
                request.description() == null ? existing.description() : request.description(),
                "DRAFT",
                request.layout() == null ? existing.layout() : request.layout(),
                request.filters() == null ? existing.filters() : request.filters(),
                BiSupport.intValue(request.refreshIntervalSec() == null
                                ? existing.refreshIntervalSec() : request.refreshIntervalSec(),
                        300, "refreshIntervalSec", 30, 3600),
                existing.version(),
                request.ownerId() == null ? existing.ownerId() : request.ownerId(),
                request.ownerName() == null ? existing.ownerName() : request.ownerName(),
                existing.lastRefreshedAt(), existing.publishedAt(), existing.publishedBy(),
                existing.createdAt(), Instant.now().toString(),
                widgets == null ? existing.widgets() : widgets);
        repository.updateDashboard(tenantId, updated);
        if (widgets != null) {
            repository.deleteWidgets(tenantId, existing.id());
            for (Widget widget : widgets) {
                repository.insertWidget(tenantId, existing.id(), widget);
            }
        }
        audit("BI_DASHBOARD_UPDATE", "bi_dashboard", updated.id(),
                "更新驾驶舱「" + updated.name() + "」");
        return withWidgets(tenantId, requireDashboard(tenantId, existing.id()));
    }

    /**
     * 发布相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Dashboard publish(String dashboardId) {
        String tenantId = BiSupport.requireTenant();
        Dashboard dashboard = requireDashboard(tenantId, dashboardId);
        if ("PUBLISHED".equals(dashboard.status())) {
            // 已发布且无变更：幂等返回，不重复写版本快照与事件。
            return withWidgets(tenantId, dashboard);
        }
        List<Widget> widgets = repository.findWidgets(tenantId, dashboard.id());
        if (widgets.isEmpty()) {
            throw ApiException.badRequest("驾驶舱至少需要一个卡片/组件才能发布");
        }
        long kpiCount = widgets.stream().filter(widget -> "KPI".equals(widget.type())).count();
        if (kpiCount == 0) {
            throw ApiException.badRequest("驾驶舱发布前至少配置一个 KPI 卡片");
        }
        Instant now = Instant.now();
        int version = dashboard.version() + 1;
        Dashboard published = new Dashboard(dashboard.id(), dashboard.code(), dashboard.name(),
                dashboard.description(), "PUBLISHED", dashboard.layout(), dashboard.filters(),
                dashboard.refreshIntervalSec(), version, dashboard.ownerId(),
                dashboard.ownerName(), dashboard.lastRefreshedAt(), now.toString(),
                BiSupport.operatorId(), dashboard.createdAt(), now.toString(), widgets);
        repository.updateDashboard(tenantId, published);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("dashboardId", published.id());
        snapshot.put("code", published.code());
        snapshot.put("name", published.name());
        snapshot.put("version", version);
        snapshot.put("layout", published.layout());
        snapshot.put("filters", published.filters());
        snapshot.put("widgets", widgets);
        repository.insertDashboardVersion(tenantId,
                new DashboardVersion(BiSupport.id("dshv"), published.id(), version,
                        objectMapper.valueToTree(snapshot), "发布版本 " + version,
                        BiSupport.operatorId(), now.toString()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dashboardId", published.id());
        payload.put("code", published.code());
        payload.put("name", published.name());
        payload.put("version", version);
        payload.put("widgetCount", widgets.size());
        payload.put("kpiCount", kpiCount);
        payload.put("publishedBy", BiSupport.operatorId());
        payload.put("publishedAt", now.toString());
        payload.put("datasets", widgets.stream().map(Widget::datasetCode).distinct().toList());
        eventPublisher.publish(BiTopics.DASHBOARD_PUBLISHED, BiTopics.DASHBOARD_PUBLISHED,
                payload);

        audit("BI_DASHBOARD_PUBLISH", "bi_dashboard", published.id(),
                "发布驾驶舱「" + published.name() + "」版本 " + version + "，组件 " + widgets.size()
                        + " 个");
        return withWidgets(tenantId, published);
    }

    /**
     * 刷新驾驶舱组件值。命中短 TTL 缓存直接返回（不进信号量），未命中才排队执行聚合；
     * 聚合在 PostgreSQL 下推给 SQL，避免 50 并发各自载入全量数据集行导致 OOM。
     */
    public DashboardRefresh refresh(String dashboardId) {
        String tenantId = BiSupport.requireTenant();
        String cacheKey = tenantId + '\u0001' + dashboardId;
        long now = System.currentTimeMillis();
        if (refreshCacheTtlMillis > 0) {
            CachedRefresh cached = refreshCache.get(cacheKey);
            if (cached != null && now - cached.loadedAt() < refreshCacheTtlMillis) {
                recordCache(cacheHits, "hit");
                return cached.value();
            }
        }
        boolean acquired;
        try {
            acquired = refreshPermits.tryAcquire(REFRESH_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw ApiException.serviceUnavailable("刷新排队被中断，请稍后重试");
        }
        if (!acquired) {
            throw ApiException.serviceUnavailable("驾驶舱刷新并发已达上限，请稍后重试");
        }
        try {
            DashboardRefresh result = doRefresh(dashboardId);
            if (refreshCacheTtlMillis > 0) {
                recordCache(cacheMisses, "miss");
                refreshCache.put(cacheKey, new CachedRefresh(System.currentTimeMillis(), result));
                if (refreshCache.size() > REFRESH_CACHE_MAX_ENTRIES) {
                    long cutoff = System.currentTimeMillis() - refreshCacheTtlMillis;
                    refreshCache.entrySet().removeIf(item -> item.getValue().loadedAt() < cutoff);
                }
            }
            return result;
        } finally {
            refreshPermits.release();
        }
    }

    /** 缓存命中率写入日志（每 200 次刷新一条），用于压测后核对缓存是否真的起作用。 */
    private void recordCache(AtomicLong counter, String result) {
        long value = counter.incrementAndGet();
        long total = cacheHits.get() + cacheMisses.get();
        if (total % 200 == 0) {
            log.info("BI refresh cache {} 命中率={}%（hit={} miss={}, ttl={}ms, 并发={}）",
                    result, String.format("%.1f", cacheHits.get() * 100.0 / total),
                    cacheHits.get(), cacheMisses.get(), refreshCacheTtlMillis,
                    refreshPermits.availablePermits() == 0 ? "满" : "可用");
        }
    }

    private record CachedRefresh(long loadedAt, DashboardRefresh value) {
    }

    private DashboardRefresh doRefresh(String dashboardId) {
        String tenantId = BiSupport.requireTenant();
        Dashboard dashboard = requireDashboard(tenantId, dashboardId);
        List<Widget> widgets = repository.findWidgets(tenantId, dashboard.id());
        List<QueryFilter> dashboardFilters = parseFilters(dashboard.filters());
        List<WidgetValue> values = new ArrayList<>();
        // 同一次刷新内多个组件常引用同一数据集：字段元数据只查一次
        Map<String, List<DatasetField>> fieldCache = new HashMap<>();
        for (Widget widget : widgets) {
            Dataset dataset = repository.findDataset(tenantId, widget.datasetId())
                    .orElseThrow(() -> ApiException.notFound(
                            "组件引用的数据集不存在：" + widget.datasetId()));
            List<DatasetField> fields = fieldCache.computeIfAbsent(dataset.id(),
                    key -> repository.findFields(tenantId, key));
            Set<String> fieldCodes = new LinkedHashSet<>();
            fields.forEach(field -> fieldCodes.add(field.fieldCode()));
            List<QueryFilter> applicable = dashboardFilters.stream()
                    .filter(filter -> fieldCodes.contains(filter.field())).toList();
            boolean kpi = "KPI".equals(widget.type());
            String dimension = kpi || widget.dimension() == null ? null : widget.dimension();
            BiRefreshAggregator.Aggregate aggregate = refreshAggregator.aggregate(tenantId, dataset,
                    fields, applicable, dimension, widget.measure(), widget.aggregation(),
                    kpi ? 1 : 50);
            values.add(new WidgetValue(widget.id(), widget.code(), widget.title(), widget.type(),
                    kpi ? aggregate.total() : null, widget.unit(), widget.drill(),
                    kpi ? List.of() : aggregate.rows()));
        }
        Instant refreshedAt = Instant.now();
        repository.updateDashboardRefresh(tenantId, dashboard.id(), refreshedAt);
        return new DashboardRefresh(dashboard.id(), refreshedAt.toString(), values);
    }

    /**
     * 处理相关数据，入参依次为dashboardId 入参。
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    public List<DashboardVersion> versions(String dashboardId) {
        String tenantId = BiSupport.requireTenant();
        Dashboard dashboard = requireDashboard(tenantId, dashboardId);
        return repository.findDashboardVersions(tenantId, dashboard.id());
    }

    // ---------------------------------------------------------------- 内部

    private List<Widget> buildWidgets(String tenantId, List<WidgetRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }
        List<Widget> widgets = new ArrayList<>();
        Set<String> codes = new LinkedHashSet<>();
        int index = 0;
        for (WidgetRequest request : requests) {
            if (request == null) {
                throw ApiException.badRequest("组件定义不能为空");
            }
            String code = BiSupport.requireText(request.code(), "widget.code");
            if (!codes.add(code)) {
                throw ApiException.badRequest("组件编码重复：" + code);
            }
            String type = BiSupport.enumValue(request.type(), BiSupport.WIDGET_TYPES, "widget.type",
                    "KPI");
            Dataset dataset = repository.findDataset(tenantId, request.datasetId())
                    .or(() -> repository.findDatasetByCode(tenantId, request.datasetId()))
                    .orElseThrow(() -> ApiException.notFound(
                            "组件数据集不存在：" + request.datasetId()));
            List<DatasetField> fields = repository.findFields(tenantId, dataset.id());
            String measure = BiSupport.requireText(request.measure(), "widget.measure");
            DatasetField measureField = findField(fields, measure);
            if (measureField == null || !"MEASURE".equals(measureField.role())) {
                throw ApiException.badRequest("组件度量字段非法：" + measure);
            }
            String dimension = BiSupport.trimToNull(request.dimension());
            if ("KPI".equals(type) && dimension != null) {
                throw ApiException.badRequest("KPI 卡片不能设置维度：" + code);
            }
            if (!"KPI".equals(type)) {
                dimension = BiSupport.requireText(dimension, "widget.dimension");
                DatasetField dimensionField = findField(fields, dimension);
                if (dimensionField == null || !"DIMENSION".equals(dimensionField.role())) {
                    throw ApiException.badRequest("组件维度字段非法：" + dimension);
                }
            }
            int x = BiSupport.intValue(request.x(), 0, "widget.x", 0, 12);
            int y = BiSupport.intValue(request.y(), 0, "widget.y", 0, 1000);
            int w = BiSupport.intValue(request.w(), 3, "widget.w", 1, 12);
            int h = BiSupport.intValue(request.h(), 1, "widget.h", 1, 20);
            widgets.add(new Widget(BiSupport.id("wdg"), code,
                    BiSupport.requireText(request.title(), "widget.title"), type, dataset.id(),
                    dataset.code(), dimension, measure,
                    BiSupport.enumValue(request.aggregation(), BiSupport.AGGREGATIONS, "aggregation",
                            "SUM"),
                    request.unit(), x, y, w, h, request.config(), request.drill(),
                    BiSupport.intValue(request.sortOrder(), (index + 1) * 10, "widget.sortOrder", 1,
                            1000)));
            index++;
        }
        return widgets;
    }

    private Dashboard withWidgets(String tenantId, Dashboard dashboard) {
        return new Dashboard(dashboard.id(), dashboard.code(), dashboard.name(),
                dashboard.description(), dashboard.status(), dashboard.layout(),
                dashboard.filters(), dashboard.refreshIntervalSec(), dashboard.version(),
                dashboard.ownerId(), dashboard.ownerName(), dashboard.lastRefreshedAt(),
                dashboard.publishedAt(), dashboard.publishedBy(), dashboard.createdAt(),
                dashboard.updatedAt(), repository.findWidgets(tenantId, dashboard.id()));
    }

    private Dashboard requireDashboard(String tenantId, String dashboardId) {
        return repository.findDashboard(tenantId, dashboardId)
                .or(() -> repository.findDashboardByCode(tenantId, dashboardId))
                .orElseThrow(() -> ApiException.notFound("驾驶舱不存在：" + dashboardId));
    }

    private List<QueryFilter> parseFilters(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw ApiException.badRequest("filters 必须为筛选条件数组");
        }
        try {
            List<QueryFilter> filters = objectMapper.convertValue(node, FILTER_LIST);
            return filters == null ? List.of() : filters;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("filters 解析失败：" + ex.getMessage());
        }
    }

    private DatasetField findField(List<DatasetField> fields, String code) {
        Optional<DatasetField> field = fields.stream()
                .filter(item -> item.fieldCode().equals(code)).findFirst();
        return field.orElse(null);
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}
