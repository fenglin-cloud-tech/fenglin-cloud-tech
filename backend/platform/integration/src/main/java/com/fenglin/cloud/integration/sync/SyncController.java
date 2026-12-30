package com.fenglin.cloud.integration.sync;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.integration.support.IdempotencyService;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.Paged;
import com.fenglin.cloud.integration.sync.SyncDtos.JobCreateRequest;
import com.fenglin.cloud.integration.sync.SyncDtos.JobView;
import com.fenglin.cloud.integration.sync.SyncDtos.RunRequest;
import com.fenglin.cloud.integration.sync.SyncDtos.RunView;

/**
 * 同步任务 API（契约 Sync 4 个 operation）。
 */
@Tag(name = "集成中台 · Sync")
@RestController
@RequestMapping({"/api/v1/admin/connectors", "/api/admin/connectors"})
@RequirePermission({"admin.connector.write"})
public class SyncController {

    private final SyncService service;
    private final IdempotencyService idempotency;
    private final Json json;

    public SyncController(SyncService service, IdempotencyService idempotency, Json json) {
        this.service = service;
        this.idempotency = idempotency;
        this.json = json;
    }

    /**
     * 查询列表相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    @GetMapping("/instances/{instanceId}/sync-jobs")
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Map<String, Object>> list(@PathVariable String instanceId) {
        List<JobView> items = service.listJobs(instanceId);
        return ApiResponse.ok(Map.of("items", items));
    }

    @PostMapping("/instances/{instanceId}/sync-jobs")
    public ResponseEntity<ApiResponse<JobView>> create(
            @PathVariable String instanceId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody JobCreateRequest request) {
        String idempotencyKey = idempotency.requireKey(key);
        JobView view = service.createJob(instanceId, request);
        idempotency.remember("connector.sync.job.create:" + instanceId, idempotencyKey,
                json.write(request), view.jobId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(view));
    }

    @PostMapping("/sync-jobs/{jobId}/runs")
    public ResponseEntity<ApiResponse<RunView>> run(
            @PathVariable String jobId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody(required = false) RunRequest request) {
        idempotency.requireKey(key);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(
                service.run(jobId, request == null
                        ? new RunRequest("DELTA", null, null) : request)));
    }

    @PostMapping("/sync-jobs/{jobId}/pause")
    public ApiResponse<JobView> pause(
            @PathVariable String jobId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        idempotency.requireKey(key);
        return ApiResponse.ok(service.pause(jobId));
    }

    @GetMapping("/sync-jobs/{jobId}/runs")
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Paged<RunView>> runs(
            @PathVariable String jobId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.listRuns(jobId, status,
                Pages.page(page, 1), Pages.size(size, 20)));
    }
}
