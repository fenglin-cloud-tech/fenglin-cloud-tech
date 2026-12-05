package com.fenglin.audit.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 审计归档/退役定时任务：默认每日执行一次。
 * 单轮内先清理到期退役分区，再对符合保留策略的月分区执行归档与 DETACH；
 * 失败不会 DETACH，下一轮自动重试。
 */
@Component
public class AuditRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(AuditRetentionJob.class);

    private final AuditRetirementService retirementService;
    private final boolean enabled;

    public AuditRetentionJob(AuditRetirementService retirementService,
                             @Value("${fenglin.audit.retention.enabled:true}") boolean enabled) {
        this.retirementService = retirementService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${fenglin.audit.retention.cron:0 30 2 * * *}")
    public void scheduledRun() {
        if (!enabled) {
            return;
        }
        try {
            AuditRetirementService.RunSummary summary = retirementService.runOnce(Instant.now());
            log.info("审计归档退役任务完成：处理 {} 个月，清理 {} 个退役分区",
                    summary.processed(), summary.purged());
        } catch (RuntimeException ex) {
            log.error("审计归档退役任务执行失败", ex);
        }
    }
}
