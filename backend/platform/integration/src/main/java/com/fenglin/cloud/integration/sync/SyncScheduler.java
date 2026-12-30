package com.fenglin.cloud.integration.sync;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.sync.SyncDtos.RunRequest;

/**
 * 调度器：按 job 一致性哈希分片的简化实现（单实例内扫描到期任务），
 * 同实例任务由「执行中互斥」保证串行（设计 02 §9.2）。
 */
@Component
public class SyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);

    private final SyncJobRepository jobRepository;
    private final SyncService syncService;
    private final IntegrationProperties properties;
    private final Clock clock;

    public SyncScheduler(SyncJobRepository jobRepository, SyncService syncService,
                         IntegrationProperties properties, Clock clock) {
        this.jobRepository = jobRepository;
        this.syncService = syncService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(fixedDelayString = "${fl.integration.sync.scheduler-delay-ms:30000}")
    public void tick() {
        if (!properties.getSync().isSchedulerEnabled()) {
            return;
        }
        List<SyncJobRepository.JobRow> due = jobRepository
                .listDueCandidates(Instant.now(clock), 200);
        for (SyncJobRepository.JobRow job : due) {
            TenantContext.set("scheduler-" + job.jobId(), job.tenantId(), "system",
                    "sync-scheduler", Set.of("PLATFORM_ADMIN"), Set.of(), "fl-mid-integration");
            try {
                syncService.run(job.jobId(), new RunRequest("DELTA", null, null));
            } catch (RuntimeException ex) {
                log.warn("调度触发同步失败 jobId={}：{}", job.jobId(), ex.getMessage());
            } finally {
                TenantContext.clear();
            }
        }
    }
}
