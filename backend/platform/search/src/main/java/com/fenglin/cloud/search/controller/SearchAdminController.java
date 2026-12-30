package com.fenglin.cloud.search.controller;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDocumentRecord;
import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.service.SearchAclResolver;
import com.fenglin.cloud.search.service.SearchIndexService;
import com.fenglin.cloud.search.service.SearchIndexTaskService;

/**
 * 索引管理接口：重建任务（管理端）与内部文档写入（回填/补偿）。
 */
@Tag(name = "统一搜索 · SearchAdmin")
@RestController
public class SearchAdminController {

    private final SearchIndexTaskService taskService;
    private final SearchIndexService indexService;
    private final SearchAclResolver aclResolver;
    private final SearchRepository repository;
    private final ObjectMapper objectMapper;

    public SearchAdminController(SearchIndexTaskService taskService, SearchIndexService indexService,
                                 SearchAclResolver aclResolver, SearchRepository repository,
                                 ObjectMapper objectMapper) {
        this.taskService = taskService;
        this.indexService = indexService;
        this.aclResolver = aclResolver;
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /**
     * 索引任务请求体，字段与契约 schema 一一对应。
     */
    public record IndexTaskRequest(String mode, String tenantId, List<String> types,
                                   String fromDate) {
    }

    /**
     * 文档请求体，字段与契约 schema 一一对应。
     */
    public record DocumentRequest(String tenantId, String type, String docId, @NotBlank String title,
                                  String summary, String body, List<String> keywords, String appId,
                                  String appName, String unitCode, String permissionCode,
                                  String ownerId, String orgId, String orgPath, String status,
                                  List<String> tags, String url, Long version, String updatedAt,
                                  String createdAt, BigDecimal amount, String currency,
                                  Boolean deleted, String extra) {
    }

    @PostMapping({"/api/v1/admin/search/index-tasks", "/api/admin/search/index-tasks"})
    @RequirePermission({"search:index:admin"})
    public ResponseEntity<ApiResponse<SearchDtos.IndexTask>> createTask(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody(required = false) IndexTaskRequest body) {
        if (body == null) {
            throw new ApiException("FL150101", "请求体不能为空", HttpStatus.BAD_REQUEST);
        }
        String tenantId = aclResolver.requireTenant();
        String key = requireKey(idempotencyKey);
        var cached = repository.findIdempotent(tenantId, key);
        if (cached.isPresent()) {
            try {
                return ResponseEntity.accepted().body(ApiResponse.ok(objectMapper.readValue(
                        cached.get(), SearchDtos.IndexTask.class)));
            } catch (JsonProcessingException ignored) {
                // 缓存损坏时重新执行
            }
        }
        SearchDtos.IndexTask task = taskService.create(body.mode(), body.tenantId(), body.types(),
                body.fromDate());
        save(tenantId, key, task);
        return ResponseEntity.accepted().body(ApiResponse.ok(task));
    }

    /**
     * 获取任务，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 任务
     */
    @GetMapping({"/api/v1/admin/search/index-tasks/{taskId}", "/api/admin/search/index-tasks/{taskId}"})
    @RequirePermission({"search:index:admin"})
    public ApiResponse<SearchDtos.IndexTask> getTask(@PathVariable String taskId) {
        aclResolver.requireTenant();
        return ApiResponse.ok(taskService.get(taskId));
    }

    @InternalEndpoint
    @PutMapping({"/api/v1/internal/search/documents/{type}/{docId}", "/api/internal/search/documents/{type}/{docId}"})
    public ApiResponse<SearchDtos.UpsertResult> upsertDocument(
            @PathVariable String type,
            @PathVariable String docId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-FL-Tenant", required = false) String tenantHeader,
            @Valid @RequestBody(required = false) DocumentRequest body,
            HttpServletRequest request) {
        String tenantId = aclResolver.requireTenant();
        if (tenantHeader == null || tenantHeader.isBlank()) {
            throw new ApiException("FL150101", "缺少 X-FL-Tenant", HttpStatus.BAD_REQUEST);
        }
        if (!tenantId.equals(tenantHeader)) {
            throw ApiException.forbidden("X-FL-Tenant 与身份租户不一致");
        }
        if (body == null) {
            throw new ApiException("FL150101", "请求体不能为空", HttpStatus.BAD_REQUEST);
        }
        if (body.tenantId() != null && !body.tenantId().isBlank()
                && !tenantId.equals(body.tenantId())) {
            throw ApiException.forbidden("请求体 tenantId 与身份租户不一致");
        }
        if (body.type() != null && !body.type().isBlank() && !body.type().equals(type)) {
            throw new ApiException("FL150101", "路径 type 与请求体不一致", HttpStatus.BAD_REQUEST);
        }
        if (body.docId() != null && !body.docId().isBlank() && !body.docId().equals(docId)) {
            throw new ApiException("FL150101", "路径 docId 与请求体不一致", HttpStatus.BAD_REQUEST);
        }
        if (body.title() == null || body.title().isBlank()) {
            throw new ApiException("FL150101", "title 不能为空", HttpStatus.BAD_REQUEST);
        }
        if (body.url() == null || body.url().isBlank()) {
            throw new ApiException("FL150101", "url 不能为空", HttpStatus.BAD_REQUEST);
        }
        if (body.version() == null || body.version() < 1) {
            throw new ApiException("FL150101", "version 必须大于等于 1", HttpStatus.BAD_REQUEST);
        }
        if (body.updatedAt() == null || body.updatedAt().isBlank()) {
            throw new ApiException("FL150101", "updatedAt 不能为空", HttpStatus.BAD_REQUEST);
        }
        String key = requireKey(idempotencyKey);
        var cached = repository.findIdempotent(tenantId, key);
        if (cached.isPresent()) {
            try {
                return ApiResponse.ok(objectMapper.readValue(cached.get(),
                        SearchDtos.UpsertResult.class));
            } catch (JsonProcessingException ignored) {
                // 缓存损坏时重新执行
            }
        }
        Instant updatedAt;
        try {
            updatedAt = Instant.parse(body.updatedAt());
        } catch (RuntimeException ex) {
            throw new ApiException("FL150101", "updatedAt 必须为 ISO-8601 时间",
                    HttpStatus.BAD_REQUEST);
        }
        Instant createdAt = null;
        if (body.createdAt() != null && !body.createdAt().isBlank()) {
            try {
                createdAt = Instant.parse(body.createdAt());
            } catch (RuntimeException ex) {
                throw new ApiException("FL150101", "createdAt 必须为 ISO-8601 时间",
                        HttpStatus.BAD_REQUEST);
            }
        }
        SearchDocumentRecord doc = new SearchDocumentRecord(tenantId, docId, type, null,
                body.appId(), body.appName(), body.unitCode(), body.permissionCode(),
                body.ownerId(), body.orgId(), body.orgPath(), body.status(),
                body.tags() == null ? List.of() : body.tags(), body.title(), body.summary(),
                body.body(), body.keywords() == null ? List.of() : body.keywords(), body.url(),
                body.amount(), body.currency(), body.version(), updatedAt, createdAt,
                Boolean.TRUE.equals(body.deleted()), false, body.extra());
        SearchIndexService.Outcome outcome = indexService.upsert(doc, false);
        if (outcome.stale()) {
            throw new ApiException("FL150104",
                    "文档版本回退已丢弃，当前版本 " + outcome.version(), HttpStatus.CONFLICT);
        }
        SearchDtos.UpsertResult result = new SearchDtos.UpsertResult(outcome.indexed(),
                (int) outcome.version());
        save(tenantId, key, result);
        return ApiResponse.ok(result);
    }

    private String requireKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 80) {
            throw new ApiException("FL150101", "Idempotency-Key 必填且长度 8-80",
                    HttpStatus.BAD_REQUEST);
        }
        return key;
    }

    private void save(String tenantId, String key, Object value) {
        try {
            repository.saveIdempotent(tenantId, key, "internal", objectMapper.writeValueAsString(value));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("幂等结果序列化失败", ex);
        }
    }

    /** 供审计/诊断：当前调用者租户（避免与请求体混淆）。 */
    String currentTenant() {
        return TenantContext.tenantId();
    }
}
