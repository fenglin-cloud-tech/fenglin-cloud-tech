package com.fenglin.cloud.suite.config;

import java.time.Clock;
import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.fenglin.cloud.suite.bundle.TrustedKeyRepository;

/**
 * 套件工厂装配：时钟、导入线程池、信任密钥引导。
 */
@Configuration
public class SuiteFactoryConfig implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuiteFactoryConfig.class);

    private final SuiteFactoryProperties properties;
    private final TrustedKeyRepository trustedKeyRepository;

    public SuiteFactoryConfig(SuiteFactoryProperties properties,
                              TrustedKeyRepository trustedKeyRepository) {
        this.properties = properties;
        this.trustedKeyRepository = trustedKeyRepository;
    }

    @Bean
    public Clock suiteClock() {
        return Clock.systemUTC();
    }

    /** 有界导入线程池：队列满直接拒绝，由 API 返回 FL130108（429）提示按 Retry-After 重试。 */
    @Bean("suiteImportExecutor")
    public ThreadPoolTaskExecutor suiteImportExecutor(SuiteFactoryProperties properties) {
        SuiteFactoryProperties.ImportSettings config = properties.getImport();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, config.getWorkerCore()));
        executor.setMaxPoolSize(Math.max(config.getWorkerCore(), config.getWorkerMax()));
        executor.setQueueCapacity(Math.max(1, config.getWorkerQueue()));
        executor.setThreadNamePrefix("suite-import-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Override
    public void run(ApplicationArguments args) {
        registerTrustedKeys();
    }

    private void registerTrustedKeys() {
        for (SuiteFactoryProperties.TrustedKey key : properties.getTrustedKeys()) {
            if (key.getKeyId() == null || key.getKeyId().isBlank()
                    || key.getPublicKey() == null || key.getPublicKey().isBlank()) {
                continue;
            }
            trustedKeyRepository.register(key.getKeyId(), key.getAlgorithm(), key.getPublicKey(),
                    key.getPublisherId(), "ACTIVE");
            log.info("套件信任密钥已登记：keyId={}，algorithm={}", key.getKeyId(), key.getAlgorithm());
        }
    }
}
