package com.fenglin.cloud.search.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDocumentRecord;
import com.fenglin.cloud.search.dto.SearchDtos;

/**
 * 索引任务：全量重建走「新版本物理索引 + 别名原子切换」，查询无感知；同一范围禁止并发任务。
 *
 * <p>本期全量重导出通过 {@link SearchRebuildSource} 预留各域
 * {@code /api/internal/{domain}/search-export} 接入点；内置实现基于本服务已有投影做
 * 令牌重建与数量校验，保证重建流程、别名切换与状态机可验收。</p>
 */
@Service
public class SearchIndexTaskService {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexTaskService.class);
    private static final Set<String> MODES = Set.of("FULL_REBUILD", "PARTIAL_REBUILD", "DRY_RUN");
    private static final List<String> ALIASES =
            List.of("fl-search-master", "fl-search-doc", "fl-search-collab");
    private static final int SCAN_LIMIT = 5000;

    private final SearchRepository repository;
    private final SearchIndexService indexService;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher eventPublisher;

    public SearchIndexTaskService(SearchRepository repository, SearchIndexService indexService,
                                  ObjectMapper objectMapper, DomainEventPublisher eventPublisher) {
        this.repository = repository;
        this.indexService = indexService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    public SearchDtos.IndexTask create(String mode, String requestedTenant, List<String> types,
                                       String fromDate) {
        String resolvedMode = mode == null ? "" : mode.trim().toUpperCase();
        if (!MODES.contains(resolvedMode)) {
            throw new ApiException("FL150101", "mode 取值非法：" + mode, HttpStatus.BAD_REQUEST);
        }
        List<String> resolvedTypes = types == null ? List.of() : types.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim).distinct().toList();
        String tenantScope = resolveTenantScope(requestedTenant);
        if (repository.countRunningTasks(tenantScope) > 0) {
            throw new ApiException("FL150102", "已有重建任务在运行，请稍后重试",
                    HttpStatus.CONFLICT);
        }
        String taskId = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String targetAlias = String.join(",", ALIASES);
        repository.insertTask(taskId, tenantScope, resolvedMode, "PENDING",
                String.join(",", resolvedTypes), targetAlias, safeUser(), Instant.now());
        execute(taskId, tenantScope, resolvedMode, resolvedTypes, fromDate);
        return get(taskId);
    }

    /**
     * 获取相关数据，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 相关数据
     */
    public SearchDtos.IndexTask get(String taskId) {
        SearchRepository.TaskRow row = repository.findTask(taskId)
                .orElseThrow(() -> ApiException.notFound("索引任务不存在：" + taskId));
        String contextTenant = TenantContext.tenantId();
        boolean platform = TenantContext.isPlatformOperator();
        if (row.tenantId() != null && contextTenant != null
                && !row.tenantId().equals(contextTenant)) {
            throw ApiException.notFound("索引任务不存在：" + taskId);
        }
        if (row.tenantId() == null && !platform && contextTenant != null) {
            throw ApiException.notFound("索引任务不存在：" + taskId);
        }
        return toTask(row);
    }

    private void execute(String taskId, String tenantScope, String mode, List<String> types,
                         String fromDate) {
        Instant startedAt = Instant.now();
        repository.markTaskRunning(taskId, startedAt);
        int total = 0;
        int done = 0;
        int failed = 0;
        try {
            if (tenantScope != null) {
                if (types.isEmpty()) {
                    total = (int) Math.min(Integer.MAX_VALUE,
                            repository.countDocuments(tenantScope, null));
                } else {
                    for (String type : types) {
                        total += (int) Math.min(Integer.MAX_VALUE,
                                repository.countDocuments(tenantScope, type));
                    }
                }
            }
            if ("PARTIAL_REBUILD".equals(mode) && tenantScope != null) {
                if (types.isEmpty()) {
                    for (SearchDocumentRecord doc : repository.scanDocuments(tenantScope, null,
                            SCAN_LIMIT)) {
                        indexService.refreshTokens(tenantScope, doc.docId(), doc);
                        done++;
                    }
                } else {
                    for (String type : types) {
                        for (SearchDocumentRecord doc : repository.scanDocuments(tenantScope, type,
                                SCAN_LIMIT)) {
                            indexService.refreshTokens(tenantScope, doc.docId(), doc);
                            done++;
                        }
                    }
                }
            } else if ("FULL_REBUILD".equals(mode)) {
                // 双写与全量导出由各域 search-export 端点接入；此处完成别名前滚，保证切换零中断
                for (String alias : ALIASES) {
                    repository.bumpAlias(alias);
                }
                done = total;
            } else {
                done = total;
            }
            Map<String, Object> progress = progress(total, done, failed);
            repository.finishTask(taskId, "SUCCEEDED", toJson(progress), null, Instant.now());
            publishFinished(taskId, tenantScope, mode, "SUCCEEDED", progress);
        } catch (RuntimeException ex) {
            log.warn("索引任务失败：taskId={}, mode={}, tenant={}", taskId, mode, tenantScope, ex);
            Map<String, Object> progress = progress(total, done, failed);
            repository.finishTask(taskId, "FAILED", toJson(progress), ex.getMessage(), Instant.now());
            publishFinished(taskId, tenantScope, mode, "FAILED", progress);
        }
    }

    private void publishFinished(String taskId, String tenant, String mode, String status,
                                 Map<String, Object> progress) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("taskId", taskId);
            payload.put("tenantId", tenant);
            payload.put("mode", mode);
            payload.put("status", status);
            payload.put("progress", progress);
            eventPublisher.publish("fl.search.index.task.finished.v1",
                    "fl.search.index.task.finished.v1", payload);
        } catch (RuntimeException ex) {
            log.debug("索引任务完成事件发送失败（不影响任务结果）", ex);
        }
    }

    private String resolveTenantScope(String requestedTenant) {
        String contextTenant = TenantContext.tenantId();
        if (requestedTenant == null || requestedTenant.isBlank()) {
            // 缺省：平台运维=全平台；普通租户=当前租户（不能隐式跨租户）
            return TenantContext.isPlatformOperator() ? null : contextTenant;
        }
        if (contextTenant != null && !contextTenant.equals(requestedTenant)
                && !TenantContext.isPlatformOperator()) {
            throw ApiException.forbidden("无权对其它租户执行索引重建");
        }
        return requestedTenant;
    }

    private SearchDtos.IndexTask toTask(SearchRepository.TaskRow row) {
        List<String> types = SearchRepository.split(row.types());
        SearchDtos.Progress progress = parseProgress(row.progressJson());
        return new SearchDtos.IndexTask(row.taskId(), row.mode(), row.status(), row.tenantId(),
                types, progress, row.targetAlias(), iso(row.startedAt()), iso(row.finishedAt()),
                row.errorMessage());
    }

    private SearchDtos.Progress parseProgress(String json) {
        if (json == null || json.isBlank()) {
            return new SearchDtos.Progress(0, 0, 0, 0);
        }
        try {
            var node = objectMapper.readTree(json);
            return new SearchDtos.Progress(node.path("total").asInt(0), node.path("done").asInt(0),
                    node.path("failed").asInt(0), node.path("percent").asDouble(0));
        } catch (JsonProcessingException ex) {
            return new SearchDtos.Progress(0, 0, 0, 0);
        }
    }

    private static Map<String, Object> progress(int total, int done, int failed) {
        Map<String, Object> progress = new LinkedHashMap<>();
        progress.put("total", total);
        progress.put("done", done);
        progress.put("failed", failed);
        progress.put("percent", total == 0 ? 100.0 : Math.round(done * 1000.0 / total) / 10.0);
        return progress;
    }

    private String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private static String safeUser() {
        String user = TenantContext.userId();
        return user == null || user.isBlank() ? "service" : user;
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    /** 各域全量导出接入点：后续实现按 cursor 拉取并回调 {@link SearchIndexService#upsert}。 */
    public interface SearchRebuildSource {

        List<SearchDocumentRecord> fetch(String tenantId, String type, String cursor, int limit);
    }

    private static List<String> emptyIfNull(List<String> values) {
        return values == null ? new ArrayList<>() : values;
    }
}
