package com.fenglin.cloud.cln;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 搜索索引启动回填：服务启动后把存量患者重新投递到搜索中台。
 *
 * <p>此前只在患者新建/变更时投递 {@code fl.search.document.changed.v1}，
 * 历史数据与首次部署的存量患者从未进入索引，统一搜索对 {@code cln.patient} 长期 0 命中。
 * 回填与实时事件使用同一投影（docId + version），可重复执行；开关
 * {@code fl.search.backfill.enabled} 默认开启，批量导出场景可关闭。</p>
 */
@Component
public class ClnSearchBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ClnSearchBackfillRunner.class);

    private final PatientService patientService;

    @Value("${fl.search.backfill.enabled:true}")
    private boolean enabled;

    ClnSearchBackfillRunner(PatientService patientService) {
        this.patientService = patientService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            int count = patientService.reindexAll();
            log.info("统一搜索患者索引回填完成：{} 条", count);
        } catch (RuntimeException ex) {
            // 回填失败不影响业务服务启动；可重启服务或调用管理端重建任务重试
            log.warn("统一搜索患者索引回填失败：{}", ex.toString());
        }
    }
}
