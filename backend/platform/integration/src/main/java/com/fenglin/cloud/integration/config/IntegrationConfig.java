package com.fenglin.cloud.integration.config;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.crypto.KmsProviderFactory;

/**
 * 服务级基础设施：KMS（凭据/密钥信封加密）、时钟（测试可替换）、同步工作线程池。
 */
@Configuration
public class IntegrationConfig {

    /**
     * KMS：本地文件（FL_KMS_KEY_FILE）优先，其次环境变量（FL_KMS_KEY），
     * 本地开发可回落 FL_CRYPTO_SALT 派生；云 KMS/HSM 通过实现 KmsProvider 接入。
     */
    @Bean
    public KmsProvider kmsProvider(@Value("${fl.kms.provider:local}") String provider,
                                   @Value("${fl.kms.key-file:}") String keyFile,
                                   @Value("${fl.kms.key:}") String key,
                                   @Value("${fl.security.crypto-salt:}") String cryptoSalt) {
        return KmsProviderFactory.create(provider, keyFile, key, cryptoSalt);
    }

    @Bean
    public Clock integrationClock() {
        return Clock.systemUTC();
    }

    /**
     * 处理集成同步，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 集成同步
     */
    @Bean(name = "integrationSyncExecutor")
    public ThreadPoolTaskExecutor integrationSyncExecutor(IntegrationProperties properties) {
        IntegrationProperties.Sync sync = properties.getSync();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, sync.getWorkerCore()));
        executor.setMaxPoolSize(Math.max(sync.getWorkerCore(), sync.getWorkerMax()));
        executor.setQueueCapacity(Math.max(1, sync.getWorkerQueue()));
        executor.setThreadNamePrefix("fl-integration-sync-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        return executor;
    }

    /**
     * 处理集成HTTP客户端，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 集成HTTP客户端
     */
    @Bean
    public HttpClient integrationHttpClient(IntegrationProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getWebhook().getConnectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }
}
