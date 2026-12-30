package com.fenglin.cloud.tenant.suite;

import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 套件编排任务提交入口。{@code fl.suite.install.mode=SYNC} 仅用于测试与单机排障，
 * 默认 ASYNC（接口先返回 202/实例快照，再由有界线程池执行）。
 */
@Component
public class SuiteInstallWorker {

    private static final Logger log = LoggerFactory.getLogger(SuiteInstallWorker.class);

    private final SuiteInstallService service;
    private final Executor executor;
    private final boolean sync;

    public SuiteInstallWorker(SuiteInstallService service,
                              @Qualifier("suiteInstallExecutor") Executor executor,
                              @Value("${fl.suite.install.mode:ASYNC}") String mode) {
        this.service = service;
        this.executor = executor;
        this.sync = "SYNC".equalsIgnoreCase(mode);
    }

    /**
     * 提交安装，入参依次为安装。
     *
     * @param installId 安装
     */
    public void submitInstall(String installId) {
        submit("INSTALL", installId, () -> service.executeInstall(installId));
    }

    /**
     * 提交相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void submitUpgrade(String installId) {
        submit("UPGRADE", installId, () -> service.executeUpgrade(installId));
    }

    /**
     * 提交相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void submitUninstall(String installId) {
        submit("UNINSTALL", installId, () -> service.executeUninstall(installId));
    }

    /**
     * 提交相关数据，入参依次为安装、operation 入参。
     *
     * @param installId 安装
     *
     * @param operation operation 入参
     */
    public void submitRetry(String installId, String operation) {
        switch (operation == null ? "INSTALL" : operation) {
            case "UPGRADE" -> submitUpgrade(installId);
            case "UNINSTALL" -> submitUninstall(installId);
            default -> submitInstall(installId);
        }
    }

    public boolean synchronous() {
        return sync;
    }

    private void submit(String operation, String installId, Runnable task) {
        if (sync) {
            task.run();
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException ex) {
                    log.error("套件{}任务执行异常：installId={}", operation, installId, ex);
                }
            });
        } catch (RuntimeException ex) {
            log.error("套件{}任务提交失败：installId={}，原因={}", operation, installId,
                    ex.getMessage());
        }
    }
}
