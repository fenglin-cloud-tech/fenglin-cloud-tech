package com.fenglin.cloud.integration.sync;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.integration.adapter.AdapterException;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.RemoteRecord;
import com.fenglin.cloud.integration.adapter.AdapterModels.SendRequest;
import com.fenglin.cloud.integration.adapter.AdapterRegistry;
import com.fenglin.cloud.integration.adapter.ConnectorAdapter;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.deadletter.DeadLetterRepository;
import com.fenglin.cloud.integration.deadletter.DeadLetterService;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.instance.InstanceService;
import com.fenglin.cloud.integration.mapping.MappingEngine;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingError;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingRepository;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Ids;
import com.fenglin.cloud.integration.support.IntegrationErrors;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages.PageInfo;
import com.fenglin.cloud.integration.support.Pages.Paged;
import com.fenglin.cloud.integration.sync.SyncDtos.CursorView;
import com.fenglin.cloud.integration.sync.SyncDtos.JobCreateRequest;
import com.fenglin.cloud.integration.sync.SyncDtos.JobStats;
import com.fenglin.cloud.integration.sync.SyncDtos.JobView;
import com.fenglin.cloud.integration.sync.SyncDtos.RunRequest;
import com.fenglin.cloud.integration.sync.SyncDtos.RunView;
import com.fenglin.cloud.integration.sync.SyncDtos.Schedule;
import com.fenglin.cloud.integration.webhook.WebhookService;

/**
 * 双向同步执行器（设计 02 §6）：
 * 游标/水位、四种冲突策略、删除策略、环回抑制、幂等写入、记录级死信与事件发布。
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);
    private static final Set<String> CONFLICT_POLICIES =
            Set.of("SOURCE_WINS", "TARGET_WINS", "NEWEST_WINS", "MANUAL");
    private static final Set<String> DELETE_POLICIES =
            Set.of("IGNORE", "SOFT_DELETE", "TOMBSTONE");

    private final InstanceRepository instanceRepository;
    private final InstanceService instanceService;
    private final ConnectorCatalogRepository catalogRepository;
    private final AdapterRegistry adapterRegistry;
    private final MappingRepository mappingRepository;
    private final MappingEngine mappingEngine;
    private final SyncJobRepository jobRepository;
    private final SyncRunRepository runRepository;
    private final SyncRecordRepository recordRepository;
    private final SyncConflictRepository conflictRepository;
    private final LoopSuppressor loopSuppressor;
    private final DeadLetterService deadLetterService;
    private final DeadLetterRepository deadLetterRepository;
    private final WebhookService webhookService;
    private final DomainEventPublisher eventPublisher;
    private final IntegrationProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final AuditClient auditClient;
    private final Json json;
    private final Clock clock;

    public SyncService(InstanceRepository instanceRepository, InstanceService instanceService,
                       ConnectorCatalogRepository catalogRepository,
                       AdapterRegistry adapterRegistry, MappingRepository mappingRepository,
                       MappingEngine mappingEngine, SyncJobRepository jobRepository,
                       SyncRunRepository runRepository, SyncRecordRepository recordRepository,
                       SyncConflictRepository conflictRepository, LoopSuppressor loopSuppressor,
                       DeadLetterService deadLetterService, DeadLetterRepository deadLetterRepository,
                       WebhookService webhookService, DomainEventPublisher eventPublisher,
                       IntegrationProperties properties,
                       @Qualifier("integrationSyncExecutor") ThreadPoolTaskExecutor executor,
                       AuditClient auditClient, Json json, Clock clock) {
        this.instanceRepository = instanceRepository;
        this.instanceService = instanceService;
        this.catalogRepository = catalogRepository;
        this.adapterRegistry = adapterRegistry;
        this.mappingRepository = mappingRepository;
        this.mappingEngine = mappingEngine;
        this.jobRepository = jobRepository;
        this.runRepository = runRepository;
        this.recordRepository = recordRepository;
        this.conflictRepository = conflictRepository;
        this.loopSuppressor = loopSuppressor;
        this.deadLetterService = deadLetterService;
        this.deadLetterRepository = deadLetterRepository;
        this.webhookService = webhookService;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
        this.executor = executor;
        this.auditClient = auditClient;
        this.json = json;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ 任务

    /**
     * 创建相关数据，入参依次为实例、请求体。
     *
     * @param instanceId 实例
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public JobView createJob(String instanceId, JobCreateRequest request) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                .orElseThrow(() -> IntegrationErrors.invalidInstance("连接器目录缺失"));
        if (request == null || request.objectCode() == null
                || definition.object(request.objectCode()) == null) {
            throw IntegrationErrors.invalidInstance("objectCode 未在目录中声明");
        }
        String direction = request.direction() == null ? null : request.direction().toUpperCase();
        if (!Set.of("INBOUND", "OUTBOUND", "BIDIRECTIONAL").contains(direction)) {
            throw IntegrationErrors.invalidInstance(
                    "direction 只能是 INBOUND / OUTBOUND / BIDIRECTIONAL");
        }
        Map<String, Object> schedule = validateSchedule(request.schedule());
        String conflictPolicy = request.conflictPolicy() == null ? null
                : request.conflictPolicy().toUpperCase();
        if (!CONFLICT_POLICIES.contains(conflictPolicy)) {
            throw IntegrationErrors.invalidInstance(
                    "conflictPolicy 只能是 SOURCE_WINS / TARGET_WINS / NEWEST_WINS / MANUAL");
        }
        String deletePolicy = request.deletePolicy() == null ? "SOFT_DELETE"
                : request.deletePolicy().toUpperCase();
        if (!DELETE_POLICIES.contains(deletePolicy)) {
            throw IntegrationErrors.invalidInstance(
                    "deletePolicy 只能是 IGNORE / SOFT_DELETE / TOMBSTONE");
        }
        int lookback = request.window() == null || request.window().lookbackMinutes() == null
                ? 30 : request.window().lookbackMinutes();
        if (lookback < 1 || lookback > 10080) {
            throw IntegrationErrors.invalidInstance("lookbackMinutes 需在 1~10080");
        }
        int pageSize = request.window() == null || request.window().pageSize() == null
                ? 100 : request.window().pageSize();
        if (pageSize < 1 || pageSize > 500) {
            throw IntegrationErrors.invalidInstance("pageSize 需在 1~500");
        }
        boolean loopEnabled = request.loopPrevention() == null
                || request.loopPrevention().enabled() == null
                || request.loopPrevention().enabled();
        int loopWindow = request.loopPrevention() == null
                || request.loopPrevention().windowMinutes() == null
                ? 10 : request.loopPrevention().windowMinutes();
        if (loopWindow < 1 || loopWindow > 1440) {
            throw IntegrationErrors.invalidInstance("loopPrevention.windowMinutes 需在 1~1440");
        }
        int mappingVersion = 0;
        if (!"OUTBOUND".equals(direction)) {
            mappingVersion = mappingRepository
                    .findActive(tenantId, instanceId, request.objectCode(), "INBOUND")
                    .orElseThrow(() -> IntegrationErrors.invalidMapping("缺少生效的 INBOUND 映射"))
                    .version();
        }
        if (!"INBOUND".equals(direction)) {
            mappingVersion = mappingRepository
                    .findActive(tenantId, instanceId, request.objectCode(), "OUTBOUND")
                    .orElseThrow(() -> IntegrationErrors.invalidMapping("缺少生效的 OUTBOUND 映射"))
                    .version();
        }
        Instant now = Instant.now(clock);
        String jobId = Ids.newId("job_");
        Map<String, Object> loop = new LinkedHashMap<>();
        loop.put("enabled", loopEnabled);
        loop.put("windowMinutes", loopWindow);
        SyncJobRepository.JobRow row = new SyncJobRepository.JobRow(jobId, tenantId, instanceId,
                request.objectCode(), direction, json.write(schedule), conflictPolicy, deletePolicy,
                json.write(loop), mappingVersion, lookback, pageSize, "ACTIVE", null, null,
                now, now);
        try {
            jobRepository.insert(row);
        } catch (DuplicateKeyException ex) {
            throw IntegrationErrors.invalidInstance("同一实例/对象/方向的任务已存在");
        }
        audit("connector.sync.job.create", jobId, "objectCode=" + request.objectCode()
                + ",direction=" + direction);
        return view(jobRepository.find(tenantId, jobId).orElseThrow());
    }

    /**
     * 查询列表相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public List<JobView> listJobs(String instanceId) {
        String tenantId = TenantContext.requireTenantId();
        return jobRepository.listByInstance(tenantId, instanceId).stream()
                .map(this::view).toList();
    }

    /**
     * 处理相关数据，入参依次为jobId 入参。
     *
     * @param jobId jobId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public JobView pause(String jobId) {
        String tenantId = TenantContext.requireTenantId();
        SyncJobRepository.JobRow job = jobRepository.find(tenantId, jobId)
                .orElseThrow(() -> ApiException.notFound("同步任务不存在：" + jobId));
        jobRepository.updateStatus(tenantId, jobId, "PAUSED", Instant.now(clock));
        audit("connector.sync.job.pause", jobId, "previousStatus=" + job.status());
        return view(jobRepository.find(tenantId, jobId).orElseThrow());
    }

    // ------------------------------------------------------------------ 执行

    /**
     * 执行相关数据，入参依次为jobId 入参、请求体。
     *
     * @param jobId jobId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public RunView run(String jobId, RunRequest request) {
        String tenantId = TenantContext.requireTenantId();
        SyncJobRepository.JobRow job = jobRepository.find(tenantId, jobId)
                .orElseThrow(() -> ApiException.notFound("同步任务不存在：" + jobId));
        if (runRepository.existsRunning(tenantId, jobId)) {
            throw IntegrationErrors.jobRunning("任务正在执行中，禁止并发触发：" + jobId);
        }
        String mode = request == null || request.mode() == null ? "DELTA"
                : request.mode().toUpperCase();
        if (!Set.of("DELTA", "FULL", "REPLAY_FAILED").contains(mode)) {
            throw IntegrationErrors.invalidInstance("mode 只能是 DELTA / FULL / REPLAY_FAILED");
        }
        Instant started = Instant.now(clock);
        String runId = Ids.newId("run_");
        SyncRunRepository.RunRow run = new SyncRunRepository.RunRow(runId, tenantId, jobId,
                job.instanceId(), job.objectCode(), mode, "RUNNING",
                new SyncRunRepository.Counters(0, 0, 0, 0, 0), started, null, null, null);
        runRepository.insert(run);
        jobRepository.markStart(tenantId, jobId, started);

        Runnable task = () -> execute(run, job, mode);
        if ("SYNC".equalsIgnoreCase(properties.getSync().getMode())) {
            task.run();
        } else {
            try {
                executor.execute(task);
            } catch (TaskRejectedException ex) {
                runRepository.finish(tenantId, runId, "FAILED",
                        new SyncRunRepository.Counters(0, 0, 0, 0, 0), Instant.now(clock),
                        "FL140108", "同步工作线程队列已满");
                throw IntegrationErrors.quotaExceeded("同步工作线程队列已满，请稍后重试");
            }
        }
        return runRepository.find(tenantId, runId).map(this::runView).orElseThrow();
    }

    /**
     * 查询列表相关数据，入参依次为jobId 入参、状态、页码、每页条数。
     *
     * @param jobId jobId 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Paged<RunView> listRuns(String jobId, String status, int page, int size) {
        String tenantId = TenantContext.requireTenantId();
        List<RunView> items = runRepository
                .list(tenantId, jobId, status, (page - 1) * size, size)
                .stream().map(this::runView).toList();
        return new Paged<>(items, new PageInfo(page, size,
                runRepository.count(tenantId, jobId, status)));
    }

    private void execute(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job, String mode) {
        String tenantId = run.tenantId();
        CountersState counters = new CountersState();
        String status = "FAILED";
        String errorCode = "FL140104";
        String errorMessage = "同步执行失败";
        InstanceRepository.InstanceRow instance = null;
        ConnectorDefinition definition = null;
        try {
            instance = instanceRepository.find(tenantId, job.instanceId())
                    .orElseThrow(() -> ApiException.notFound("连接器实例不存在"));
            if ("DISABLED".equals(instance.status())) {
                throw IntegrationErrors.invalidInstance("连接器实例已停用");
            }
            definition = catalogRepository.find(instance.connectorCode())
                    .orElseThrow(() -> IntegrationErrors.invalidInstance("连接器目录缺失"));
            ConnectorAdapter adapter = adapterRegistry.require(definition.protocol());
            Map<String, Object> credential = instanceService.credential(instance);

            if ("REPLAY_FAILED".equals(mode)) {
                replayFailed(tenantId, job.instanceId());
            }
            if (!"OUTBOUND".equals(job.direction())) {
                runInbound(run, job, instance, definition, adapter, credential,
                        "FULL".equals(mode), counters);
            }
            if (!"INBOUND".equals(job.direction())) {
                runOutbound(run, job, instance, definition, adapter, credential, counters);
            }
            status = counters.failed > 0 ? "PARTIAL" : "SUCCEEDED";
            errorCode = null;
            errorMessage = null;
            jobRepository.markSuccess(tenantId, job.jobId(), Instant.now(clock));
            updateHealth(instance, "HEALTHY", null);
        } catch (AdapterException ex) {
            errorCode = "FL140104";
            errorMessage = ex.getMessage();
            if (instance != null) {
                updateHealth(instance, ex.failureType() == AdapterException.FailureType.AUTH
                        ? "DEGRADED" : "UNREACHABLE", ex.getMessage());
            }
        } catch (ApiException ex) {
            errorCode = ex.getCode();
            errorMessage = ex.getMessage();
        } catch (RuntimeException ex) {
            log.error("同步执行异常 jobId={} runId={}", job.jobId(), run.runId(), ex);
            errorCode = "FL140104";
            errorMessage = ex.getClass().getSimpleName() + ": " + ex.getMessage();
        } finally {
            Instant finished = Instant.now(clock);
            SyncRunRepository.Counters snapshot = counters.toRecord();
            runRepository.finish(tenantId, run.runId(), status, snapshot, finished, errorCode,
                    errorMessage);
            publishResult(run, job, instance, definition, status, snapshot, errorCode, errorMessage);
        }
    }

    private void replayFailed(String tenantId, String instanceId) {
        List<DeadLetterRepository.DeadLetterRow> open = deadLetterRepository
                .list(tenantId, "SYNC", "OPEN", 0, 200).stream()
                .filter(row -> instanceId == null || instanceId.equals(row.instanceId()))
                .toList();
        for (DeadLetterRepository.DeadLetterRow row : open) {
            try {
                deadLetterService.replay(row.deadLetterId());
            } catch (RuntimeException ex) {
                log.warn("死信重放失败 deadLetterId={}", row.deadLetterId());
            }
        }
    }

    private void runInbound(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                            InstanceRepository.InstanceRow instance,
                            ConnectorDefinition definition, ConnectorAdapter adapter,
                            Map<String, Object> credential, boolean full,
                            CountersState counters) {
        String tenantId = run.tenantId();
        MappingRepository.MappingRow mapping = mappingRepository
                .findActive(tenantId, job.instanceId(), job.objectCode(), "INBOUND")
                .orElseThrow(() -> IntegrationErrors.invalidMapping("缺少生效的 INBOUND 映射"));
        String watermark = full ? null : watermarkWithLookback(tenantId, job);
        int offset = 0;
        int pages = 0;
        int maxPages = Math.max(1, properties.getSync().getMaxPages());
        while (pages < maxPages) {
            FetchRequest request = new FetchRequest(job.instanceId(), instance.endpoint(),
                    instance.authType(), credential, job.objectCode(), watermark, null,
                    job.pageSize(), offset, instance.timezone(),
                    instanceService.rateLimitOf(instance).maxRequestsPerSecond());
            FetchPage page = fetchWithRetry(adapter, request);
            if (page.records().isEmpty()) {
                break;
            }
            counters.read += page.records().size();
            Instant maxUpdated = null;
            String lastExternalId = null;
            for (RemoteRecord record : page.records()) {
                processInbound(run, job, instance, definition, mapping, record, counters);
                lastExternalId = record.externalId();
                if (maxUpdated == null || record.updatedAt().isAfter(maxUpdated)) {
                    maxUpdated = record.updatedAt();
                }
            }
            if (maxUpdated != null) {
                watermark = maxUpdated.toString();
                jobRepository.saveCursor(tenantId, job.jobId(), watermark, lastExternalId);
            }
            pages++;
            if (!page.hasMore()) {
                break;
            }
            offset = page.nextOffset();
        }
    }

    private FetchPage fetchWithRetry(ConnectorAdapter adapter, FetchRequest request) {
        int maxAttempts = Math.max(1, properties.getSync().getMaxAttempts());
        AdapterException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return adapter.fetch(request);
            } catch (AdapterException ex) {
                last = ex;
                if (!ex.retryable()) {
                    throw ex;
                }
                sleep(properties.getSync().getRetryBackoffMs() * attempt);
            }
        }
        throw last == null ? new AdapterException(AdapterException.FailureType.TRANSIENT,
                "同步拉取失败") : last;
    }

    private void processInbound(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                                InstanceRepository.InstanceRow instance,
                                ConnectorDefinition definition,
                                MappingRepository.MappingRow mapping, RemoteRecord record,
                                CountersState counters) {
        String tenantId = run.tenantId();
        MappingResult mapped = mappingEngine.apply(mapping.document(), record.data(), tenantId);
        if (!mapped.errors().isEmpty()) {
            counters.failed++;
            createSyncDeadLetter(run, job, record, mapping, mapped);
            return;
        }
        Map<String, Object> target = mapped.target();
        String targetJson = json.canonical(target);
        String contentHash = Hashing.sha256(targetJson);
        if (loopSuppressor.suppressed(tenantId, job.instanceId(), job.objectCode(),
                record.externalId(), record.sourceEventId(), contentHash)) {
            counters.skipped++;
            return;
        }
        boolean deleted = Boolean.TRUE.equals(target.get("deleted"))
                || Boolean.TRUE.equals(target.get("__deleted"))
                || Boolean.TRUE.equals(record.data().get("deleted"));
        if (deleted && "IGNORE".equals(job.deletePolicy())) {
            counters.skipped++;
            return;
        }
        var existing = recordRepository.find(tenantId, job.instanceId(), job.objectCode(),
                record.externalId());
        if (existing.isPresent() && record.version() < existing.get().version()) {
            counters.skipped++;
            return;
        }
        if (existing.isPresent() && record.version() == existing.get().version()) {
            if (contentHash.equals(existing.get().contentHash())) {
                counters.skipped++;
                return;
            }
            String policy = job.conflictPolicy();
            if ("TARGET_WINS".equals(policy)) {
                counters.skipped++;
                return;
            }
            if ("MANUAL".equals(policy)) {
                conflictRepository.insert(tenantId, job.jobId(), job.objectCode(),
                        record.externalId(), existing.get().payloadJson(), targetJson);
                counters.conflicts++;
                counters.skipped++;
                return;
            }
            if ("NEWEST_WINS".equals(policy)) {
                Instant localUpdated = existing.get().remoteUpdatedAt();
                if (localUpdated != null && !record.updatedAt().isAfter(localUpdated)) {
                    counters.skipped++;
                    return;
                }
            }
        } else if (existing.isPresent() && "TARGET_WINS".equals(job.conflictPolicy())) {
            counters.skipped++;
            return;
        }

        recordRepository.upsert(tenantId, job.instanceId(), job.objectCode(),
                record.externalId(), record.version(), contentHash, targetJson, deleted,
                "EXTERNAL", record.updatedAt(), run.runId());
        counters.written++;
        emitRecordChanged(run, job, instance, definition, mapping, record, target, deleted,
                existing.map(SyncRecordRepository.RecordRow::payloadJson).orElse(null));
    }

    private void emitRecordChanged(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                                   InstanceRepository.InstanceRow instance,
                                   ConnectorDefinition definition,
                                   MappingRepository.MappingRow mapping, RemoteRecord record,
                                   Map<String, Object> target, boolean deleted, String previous) {
        String event = deleted ? "deleted" : previous == null ? "created" : "updated";
        List<String> changedFields = deleted ? List.of()
                : changedFields(previous, target);
        try {
            webhookService.enqueueEvent(run.tenantId(), job.instanceId(),
                    definition.connectorCode(), job.objectCode(), record.externalId(), event,
                    record.version(), Instant.now(clock), mapping.version(),
                    record.origin(), changedFields, target);
        } catch (RuntimeException ex) {
            log.warn("Webhook 入队失败 instanceId={} object={}", job.instanceId(),
                    job.objectCode());
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("instanceId", job.instanceId());
            payload.put("objectCode", job.objectCode());
            payload.put("externalId", record.externalId());
            payload.put("operation", event.toUpperCase());
            payload.put("version", record.version());
            payload.put("origin", record.origin());
            eventPublisher.publish("fl.integration.record.changed.v1",
                    "fl.integration.record.changed.v1", payload);
        } catch (RuntimeException ex) {
            log.warn("记录变更事件发布失败 externalId={}", record.externalId());
        }
    }

    private List<String> changedFields(String previousJson, Map<String, Object> target) {
        if (previousJson == null) {
            return List.of();
        }
        Map<String, Object> previous = json.readMap(previousJson);
        Set<String> fields = new LinkedHashSet<>(previous.keySet());
        fields.addAll(target.keySet());
        List<String> changed = new ArrayList<>();
        for (String field : fields) {
            Object before = previous.get(field);
            Object after = target.get(field);
            if (before == null ? after != null : !before.equals(after)) {
                changed.add(field);
            }
        }
        return changed;
    }

    private void runOutbound(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                             InstanceRepository.InstanceRow instance,
                             ConnectorDefinition definition, ConnectorAdapter adapter,
                             Map<String, Object> credential, CountersState counters) {
        String tenantId = run.tenantId();
        MappingRepository.MappingRow mapping = mappingRepository
                .findActive(tenantId, job.instanceId(), job.objectCode(), "OUTBOUND")
                .orElseThrow(() -> IntegrationErrors.invalidMapping("缺少生效的 OUTBOUND 映射"));
        int pages = 0;
        int maxPages = Math.max(1, properties.getSync().getMaxPages());
        while (pages < maxPages) {
            List<SyncRecordRepository.OutboundRow> pending = recordRepository
                    .pendingOutbound(tenantId, job.instanceId(), job.objectCode(), job.pageSize());
            if (pending.isEmpty()) {
                break;
            }
            for (SyncRecordRepository.OutboundRow row : pending) {
                counters.read++;
                Map<String, Object> source = json.readMap(row.payloadJson());
                MappingResult mapped = mappingEngine.apply(mapping.document(), source, tenantId);
                if (!mapped.errors().isEmpty()) {
                    counters.failed++;
                    recordRepository.markOutbound(tenantId, row.outboundId(), "FAILED",
                            mapped.errors().stream().map(MappingError::reason)
                                    .reduce((a, b) -> a + "; " + b).orElse("映射失败"));
                    createOutboundDeadLetter(run, job, row, mapping, mapped);
                    continue;
                }
                String sourceEventId = Ids.newId("oev_");
                try {
                    sendWithRetry(adapter, new SendRequest(job.instanceId(), instance.endpoint(),
                            instance.authType(), credential, job.objectCode(), mapped.target(),
                            sourceEventId, instance.timezone()));
                    recordRepository.markOutbound(tenantId, row.outboundId(), "SENT", null);
                    counters.written++;
                    if (loopEnabled(job)) {
                        String hash = Hashing.sha256(json.canonical(mapped.target()));
                        loopSuppressor.register(tenantId, job.instanceId(), job.objectCode(),
                                row.externalId(), sourceEventId, hash, loopWindow(job));
                    }
                } catch (AdapterException ex) {
                    counters.failed++;
                    recordRepository.markOutbound(tenantId, row.outboundId(), "FAILED",
                            ex.getMessage());
                    createOutboundDeadLetter(run, job, row, mapping, mapped);
                }
            }
            pages++;
            if (pending.size() < job.pageSize()) {
                break;
            }
        }
    }

    private void sendWithRetry(ConnectorAdapter adapter, SendRequest request) {
        int maxAttempts = Math.max(1, properties.getSync().getMaxAttempts());
        AdapterException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                adapter.send(request);
                return;
            } catch (AdapterException ex) {
                last = ex;
                if (!ex.retryable()) {
                    throw ex;
                }
                sleep(properties.getSync().getRetryBackoffMs() * attempt);
            }
        }
        throw last == null ? new AdapterException(AdapterException.FailureType.TRANSIENT,
                "出站写入失败") : last;
    }

    private void createSyncDeadLetter(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                                      RemoteRecord record, MappingRepository.MappingRow mapping,
                                      MappingResult mapped) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("instanceId", job.instanceId());
        payload.put("jobId", job.jobId());
        payload.put("objectCode", job.objectCode());
        payload.put("externalId", record.externalId());
        payload.put("version", record.version());
        payload.put("mappingVersion", mapping.version());
        payload.put("mapped", mapped.target());
        payload.put("errors", mapped.errors().stream().map(MappingError::reason).toList());
        String messages = mapped.errors().stream().map(MappingError::reason)
                .reduce((a, b) -> a + "; " + b).orElse("映射失败");
        deadLetterService.create(run.tenantId(), job.instanceId(), "SYNC", run.runId(),
                "FL140102", messages, json.write(payload), 1);
    }

    private void createOutboundDeadLetter(SyncRunRepository.RunRow run,
                                          SyncJobRepository.JobRow job,
                                          SyncRecordRepository.OutboundRow row,
                                          MappingRepository.MappingRow mapping,
                                          MappingResult mapped) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("instanceId", job.instanceId());
        payload.put("jobId", job.jobId());
        payload.put("objectCode", job.objectCode());
        payload.put("externalId", row.externalId());
        payload.put("version", row.version());
        payload.put("mappingVersion", mapping.version());
        payload.put("mapped", mapped.target());
        payload.put("errors", mapped.errors().stream().map(MappingError::reason).toList());
        deadLetterService.create(run.tenantId(), job.instanceId(), "SYNC", run.runId(),
                "FL140102", "出站映射失败", json.write(payload), 1);
    }

    // ------------------------------------------------------------------ 辅助

    private Map<String, Object> validateSchedule(Schedule schedule) {
        Map<String, Object> value = new LinkedHashMap<>();
        String type = schedule == null || schedule.type() == null ? "MANUAL"
                : schedule.type().toUpperCase();
        if (!Set.of("MANUAL", "INTERVAL", "CRON").contains(type)) {
            throw IntegrationErrors.invalidInstance("schedule.type 只能是 MANUAL / INTERVAL / CRON");
        }
        value.put("type", type);
        if ("INTERVAL".equals(type)) {
            int seconds = schedule.intervalSeconds() == null ? 300 : schedule.intervalSeconds();
            if (seconds < 60 || seconds > 86400) {
                throw IntegrationErrors.invalidInstance("intervalSeconds 需在 60~86400");
            }
            value.put("intervalSeconds", seconds);
        }
        if ("CRON".equals(type)) {
            String cron = schedule.cron();
            if (cron == null || cron.isBlank() || cron.length() > 64) {
                throw IntegrationErrors.invalidInstance("cron 必填且长度不超过 64");
            }
            try {
                CronExpression.parse(cron);
            } catch (IllegalArgumentException ex) {
                throw IntegrationErrors.invalidInstance("cron 表达式非法：" + cron);
            }
            value.put("cron", cron);
        }
        return value;
    }

    private String watermarkWithLookback(String tenantId, SyncJobRepository.JobRow job) {
        return jobRepository.cursor(tenantId, job.jobId())
                .map(SyncJobRepository.CursorRow::watermark)
                .filter(value -> !value.isBlank())
                .map(value -> {
                    try {
                        return Instant.parse(value).minus(
                                Duration.ofMinutes(job.lookbackMinutes())).toString();
                    } catch (RuntimeException ex) {
                        return value;
                    }
                })
                .orElse(null);
    }

    private boolean loopEnabled(SyncJobRepository.JobRow job) {
        var node = json.read(job.loopPreventionJson());
        return node == null || node.path("enabled").asBoolean(true);
    }

    private int loopWindow(SyncJobRepository.JobRow job) {
        var node = json.read(job.loopPreventionJson());
        return node == null ? 10 : node.path("windowMinutes").asInt(10);
    }

    private void updateHealth(InstanceRepository.InstanceRow instance, String health,
                              String message) {
        boolean changed = !health.equals(instance.healthStatus());
        instanceRepository.updateHealth(instance.tenantId(), instance.instanceId(), health,
                message, Instant.now(clock));
        if (changed) {
            try {
                eventPublisher.publish("fl.integration.instance.status.changed.v1",
                        "fl.integration.instance.status.changed.v1",
                        Map.of("instanceId", instance.instanceId(), "healthStatus", health));
            } catch (RuntimeException ex) {
                log.warn("实例健康事件发布失败 instanceId={}", instance.instanceId());
            }
        }
    }

    private void publishResult(SyncRunRepository.RunRow run, SyncJobRepository.JobRow job,
                               InstanceRepository.InstanceRow instance,
                               ConnectorDefinition definition, String status,
                               SyncRunRepository.Counters counters, String errorCode,
                               String errorMessage) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.runId());
        payload.put("jobId", job.jobId());
        payload.put("instanceId", job.instanceId());
        payload.put("objectCode", job.objectCode());
        payload.put("status", status);
        payload.put("counters", counters);
        if (errorCode != null) {
            payload.put("errorCode", errorCode);
            payload.put("errorMessage", errorMessage);
        }
        boolean success = "SUCCEEDED".equals(status) || "PARTIAL".equals(status);
        try {
            eventPublisher.publish(success ? "fl.integration.sync.succeeded.v1"
                            : "fl.integration.sync.failed.v1",
                    success ? "fl.integration.sync.succeeded.v1"
                            : "fl.integration.sync.failed.v1", payload);
        } catch (RuntimeException ex) {
            log.warn("同步结果事件发布失败 runId={}", run.runId());
        }
        if (instance != null && definition != null) {
            try {
                webhookService.enqueueEvent(run.tenantId(), job.instanceId(),
                        definition.connectorCode(), job.objectCode(), run.runId(),
                        success ? "sync.succeeded" : "sync.failed", 1, Instant.now(clock),
                        null, "FL_INTERNAL", null, payload);
            } catch (RuntimeException ex) {
                log.warn("同步结果 Webhook 入队失败 runId={}", run.runId());
            }
        }
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(Math.min(millis, 2000));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private JobView view(SyncJobRepository.JobRow row) {
        CursorView cursor = jobRepository.cursor(row.tenantId(), row.jobId())
                .map(value -> new CursorView(value.watermark(), value.lastExternalId()))
                .orElse(new CursorView(null, null));
        Instant now = Instant.now(clock);
        long lag = row.lastSuccessAt() == null
                ? Math.max(0, Duration.between(row.createdAt(), now).toSeconds())
                : Math.max(0, Duration.between(row.lastSuccessAt(), now).toSeconds());
        JobStats stats = new JobStats(row.lastRunAt(), row.lastSuccessAt(),
                runRepository.successRate24h(row.tenantId(), row.jobId(), now.minus(Duration.ofHours(24))),
                lag);
        return new JobView(row.jobId(), row.instanceId(), row.objectCode(), row.direction(),
                row.status(), json.readMap(row.scheduleJson()), cursor, stats);
    }

    private RunView runView(SyncRunRepository.RunRow row) {
        return new RunView(row.runId(), row.jobId(), row.mode(), row.status(), row.counters(),
                row.startedAt(), row.finishedAt(), row.errorCode(), row.errorMessage());
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "sync_job", objectId, "SUCCESS", detail));
    }

    private static final class CountersState {
        private int read;
        private int written;
        private int skipped;
        private int failed;
        private int conflicts;

        SyncRunRepository.Counters toRecord() {
            return new SyncRunRepository.Counters(read, written, skipped, failed, conflicts);
        }
    }
}
