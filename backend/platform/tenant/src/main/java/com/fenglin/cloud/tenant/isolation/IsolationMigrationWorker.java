package com.fenglin.cloud.tenant.isolation;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 迁移准备任务执行器：ASYNC 用有界线程池（生产），SYNC 直接执行（测试/单机排障）。
 */
@Component
public class IsolationMigrationWorker {

    private static final Logger log = LoggerFactory.getLogger(IsolationMigrationWorker.class);

    private final ObjectProvider<IsolationMigrationService> serviceProvider;
    private final IsolationProperties properties;
    private ThreadPoolExecutor executor;

    public IsolationMigrationWorker(ObjectProvider<IsolationMigrationService> serviceProvider,
                                    IsolationProperties properties) {
        this.serviceProvider = serviceProvider;
        this.properties = properties;
    }

    @PostConstruct
    void start() {
        if (!"SYNC".equalsIgnoreCase(properties.getMigrationMode())) {
            AtomicInteger counter = new AtomicInteger();
            executor = new ThreadPoolExecutor(properties.getWorkerCore(),
                    properties.getWorkerMax(), 60, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(properties.getWorkerQueue()),
                    runnable -> {
                        Thread thread = new Thread(runnable,
                                "fl-isolation-migration-" + counter.incrementAndGet());
                        thread.setDaemon(true);
                        return thread;
                    },
                    new ThreadPoolExecutor.AbortPolicy());
        }
    }

    /**
     * 提交相关数据，入参依次为migrationId 入参。
     *
     * @param migrationId migrationId 入参
     */
    public void submit(String migrationId) {
        if (executor == null) {
            serviceProvider.getObject().execute(migrationId);
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    serviceProvider.getObject().execute(migrationId);
                } catch (RuntimeException ex) {
                    log.error("隔离迁移执行失败：{}", migrationId, ex);
                }
            });
        } catch (RuntimeException ex) {
            log.error("隔离迁移队列已满，任务保持 PENDING：{}", migrationId, ex);
        }
    }

    public boolean synchronous() {
        return executor == null;
    }

    @PreDestroy
    void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
