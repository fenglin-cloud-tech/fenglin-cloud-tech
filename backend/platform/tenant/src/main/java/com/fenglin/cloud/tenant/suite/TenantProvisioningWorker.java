package com.fenglin.cloud.tenant.suite;

import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 租户开通异步任务提交入口（与套件安装共用有界线程池）。
 */
@Component
public class TenantProvisioningWorker {

    private static final Logger log = LoggerFactory.getLogger(TenantProvisioningWorker.class);

    private final TenantProvisioningService service;
    private final Executor executor;
    private final boolean sync;

    public TenantProvisioningWorker(TenantProvisioningService service,
                                    @Qualifier("suiteInstallExecutor") Executor executor,
                                    @Value("${fl.suite.install.mode:ASYNC}") String mode) {
        this.service = service;
        this.executor = executor;
        this.sync = "SYNC".equalsIgnoreCase(mode);
    }

    /**
     * 提交相关数据，入参依次为开通。
     *
     * @param provisioningId 开通
     */
    public void submit(String provisioningId) {
        if (sync) {
            service.execute(provisioningId);
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    service.execute(provisioningId);
                } catch (RuntimeException ex) {
                    log.error("租户开通任务执行异常：provisioningId={}", provisioningId, ex);
                }
            });
        } catch (RuntimeException ex) {
            log.error("租户开通任务提交失败：provisioningId={}，原因={}", provisioningId,
                    ex.getMessage());
        }
    }
}
