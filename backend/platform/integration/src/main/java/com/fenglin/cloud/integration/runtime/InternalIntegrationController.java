package com.fenglin.cloud.integration.runtime;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.deadletter.DeadLetterRepository;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Ids;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.sync.SyncConflictRepository;
import com.fenglin.cloud.integration.sync.SyncDtos.RunRequest;
import com.fenglin.cloud.integration.sync.SyncDtos.RunView;
import com.fenglin.cloud.integration.sync.SyncJobRepository;
import com.fenglin.cloud.integration.sync.SyncRecordRepository;
import com.fenglin.cloud.integration.sync.SyncRunRepository;
import com.fenglin.cloud.integration.sync.SyncService;

/**
 * 内部与运维端点（设计 02 §11.2）：实例摘要、补偿触发、出站记录投递、冲突裁决。
 * 由网关以 mTLS + 服务账号保护（ServiceAuthFilter）。
 */
@Tag(name = "集成中台 · InternalIntegration")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/integration", "/api/internal/integration"})
public class InternalIntegrationController {

    private final InstanceRepository instanceRepository;
    private final SyncJobRepository jobRepository;
    private final SyncRunRepository runRepository;
    private final DeadLetterRepository deadLetterRepository;
    private final SyncRecordRepository recordRepository;
    private final SyncConflictRepository conflictRepository;
    private final SyncService syncService;
    private final Json json;
    private final Clock clock;

    public InternalIntegrationController(InstanceRepository instanceRepository,
                                         SyncJobRepository jobRepository,
                                         SyncRunRepository runRepository,
                                         DeadLetterRepository deadLetterRepository,
                                         SyncRecordRepository recordRepository,
                                         SyncConflictRepository conflictRepository,
                                         SyncService syncService, Json json, Clock clock) {
        this.instanceRepository = instanceRepository;
        this.jobRepository = jobRepository;
        this.runRepository = runRepository;
        this.deadLetterRepository = deadLetterRepository;
        this.recordRepository = recordRepository;
        this.conflictRepository = conflictRepository;
        this.syncService = syncService;
        this.json = json;
        this.clock = clock;
    }

    /**
     * 内部请求体，字段与契约 schema 一一对应。
     */
    public record InternalRunRequest(String jobId, String mode, Instant windowStart,
                                     Instant windowEnd) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record OutboundRequest(String instanceId, String objectCode, String externalId,
                                  Integer version, Map<String, Object> payload) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record ResolveRequest(String resolution) {
    }

    /**
     * 处理相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    @GetMapping("/instances/{instanceId}/summary")
    public ApiResponse<Map<String, Object>> summary(@PathVariable String instanceId) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        List<SyncJobRepository.JobRow> jobs = jobRepository.listByInstance(tenantId, instanceId);
        double successRate = 100.0;
        long lag = 0;
        Instant lastRun = null;
        if (!jobs.isEmpty()) {
            double total = 0;
            Instant now = Instant.now(clock);
            for (SyncJobRepository.JobRow job : jobs) {
                total += runRepository.successRate24h(tenantId, job.jobId(),
                        now.minus(Duration.ofHours(24)));
                if (job.lastSuccessAt() != null) {
                    lag = Math.max(lag, Duration.between(job.lastSuccessAt(), now).toSeconds());
                }
                if (job.lastRunAt() != null
                        && (lastRun == null || job.lastRunAt().isAfter(lastRun))) {
                    lastRun = job.lastRunAt();
                }
            }
            successRate = total / jobs.size();
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("instanceId", instance.instanceId());
        summary.put("connectorCode", instance.connectorCode());
        summary.put("status", instance.status());
        summary.put("healthStatus", instance.healthStatus());
        summary.put("lastCheckAt", instance.lastCheckAt());
        summary.put("jobCount", jobs.size());
        summary.put("syncSuccessRate24h", Math.round(successRate * 100.0) / 100.0);
        summary.put("syncLagSeconds", lag);
        summary.put("lastRunAt", lastRun);
        summary.put("deadLetterOpen", deadLetterRepository.countOpen(tenantId));
        return ApiResponse.ok(summary);
    }

    /**
     * 执行相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/sync/run")
    public ApiResponse<RunView> run(@Valid @RequestBody InternalRunRequest request) {
        if (request == null || request.jobId() == null) {
            throw ApiException.badRequest("jobId 必填");
        }
        return ApiResponse.ok(syncService.run(request.jobId(),
                new RunRequest(request.mode() == null ? "DELTA" : request.mode(),
                        request.windowStart(), request.windowEnd())));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/outbound-records")
    public ApiResponse<Map<String, Object>> outbound(@Valid @RequestBody OutboundRequest request) {
        String tenantId = TenantContext.requireTenantId();
        if (request == null || request.instanceId() == null || request.objectCode() == null
                || request.externalId() == null || request.payload() == null) {
            throw ApiException.badRequest("instanceId / objectCode / externalId / payload 必填");
        }
        instanceRepository.find(tenantId, request.instanceId())
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + request.instanceId()));
        String outboundId = Ids.newId("out_");
        recordRepository.insertOutbound(outboundId, tenantId, request.instanceId(),
                request.objectCode(), request.externalId(),
                request.version() == null ? 1 : request.version(), json.write(request.payload()));
        return ApiResponse.ok(Map.of("outboundId", outboundId, "status", "PENDING"));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @GetMapping("/conflicts")
    public ApiResponse<Map<String, Object>> conflicts() {
        String tenantId = TenantContext.requireTenantId();
        List<SyncConflictRepository.ConflictRow> rows = conflictRepository.listOpen(tenantId, 100);
        return ApiResponse.ok(Map.of("items", rows));
    }

    @PostMapping("/conflicts/{conflictId}/resolve")
    public ApiResponse<Map<String, Object>> resolve(@PathVariable String conflictId,
                                                     @Valid @RequestBody ResolveRequest request) {
        String tenantId = TenantContext.requireTenantId();
        String resolution = request == null || request.resolution() == null ? null
                : request.resolution().toUpperCase();
        if (!List.of("LOCAL", "REMOTE").contains(resolution)) {
            throw ApiException.badRequest("resolution 只能是 LOCAL / REMOTE");
        }
        SyncConflictRepository.ConflictRow conflict = conflictRepository
                .find(tenantId, conflictId)
                .orElseThrow(() -> ApiException.notFound("冲突不存在：" + conflictId));
        if ("REMOTE".equals(resolution) && conflict.remoteValue() != null) {
            SyncJobRepository.JobRow job = jobRepository.find(tenantId, conflict.jobId())
                    .orElseThrow(() -> ApiException.notFound("同步任务不存在"));
            Map<String, Object> remote = json.readMap(conflict.remoteValue());
            String payload = json.canonical(remote);
            int version = recordRepository.find(tenantId, job.instanceId(), job.objectCode(),
                            conflict.externalId())
                    .map(row -> row.version() + 1).orElse(1);
            recordRepository.upsert(tenantId, job.instanceId(), job.objectCode(),
                    conflict.externalId(), version, Hashing.sha256(payload), payload, false,
                    "MANUAL_REMOTE", Instant.now(clock), null);
        }
        conflictRepository.resolve(tenantId, conflictId, resolution, TenantContext.userId());
        return ApiResponse.ok(Map.of("conflictId", conflictId, "resolution", resolution,
                "status", "RESOLVED"));
    }
}
