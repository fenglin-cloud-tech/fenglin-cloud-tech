package com.fenglin.cloud.audit.service;

import java.time.LocalDate;
import java.time.ZoneOffset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 日终锚定定时任务：默认每天 01:30（UTC 口径的上一自然日）执行，
 * 通过 {@code fl.audit.anchor.scheduled=true} 启用，cron 可配置。
 */
@Component
@ConditionalOnProperty(prefix = "fl.audit.anchor", name = "scheduled", havingValue = "true")
public class AuditAnchorScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuditAnchorScheduler.class);

    private final AuditAnchorService anchorService;

    public AuditAnchorScheduler(AuditAnchorService anchorService) {
        this.anchorService = anchorService;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(cron = "${fl.audit.anchor.cron:0 30 1 * * *}")
    public void anchorYesterday() {
        LocalDate date = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        int created = anchorService.anchor(date, "scheduler").size();
        log.info("日终审计锚定任务完成：date={}，新增锚定={}", date, created);
    }
}
