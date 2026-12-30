package com.fenglin.cloud.tenant.suite;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 套件安装异步执行器：有界线程池，避免 HTTP 请求线程同步跑完整编排
 * （设计 01 §4.2：L1 私有化可能超过网关 30s 超时）。
 */
@Configuration
public class SuiteExecutionConfig {

    @Bean(name = "suiteInstallExecutor")
    public Executor suiteInstallExecutor(
            @Value("${fl.suite.install.worker-core:2}") int core,
            @Value("${fl.suite.install.worker-max:4}") int max,
            @Value("${fl.suite.install.worker-queue:100}") int queue) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, core));
        executor.setMaxPoolSize(Math.max(core, max));
        executor.setQueueCapacity(Math.max(1, queue));
        executor.setThreadNamePrefix("suite-install-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
