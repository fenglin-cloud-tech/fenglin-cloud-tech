package com.fenglin.cloud.tenant.isolation;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

import com.fenglin.cloud.rls.config.TenantRoutingProperties;
import com.fenglin.cloud.rls.dao.L2DataSourceRegistry;
import com.fenglin.cloud.rls.dao.TenantDataSourceRegistry;
import com.fenglin.cloud.rls.service.impl.ConfiguredSecretResolver;

/**
 * 隔离模块配置：属性绑定、L2 独立实例注册表与观察期收敛任务。
 */
@Configuration
@EnableConfigurationProperties(IsolationProperties.class)
public class IsolationConfiguration {

    private final IsolationMigrationService migrationService;

    public IsolationConfiguration(IsolationMigrationService migrationService) {
        this.migrationService = migrationService;
    }

    /**
     * fl-mid-tenant 不启用数据面 routing（避免控制面递归），但 L2 迁移/备份需要
     * 独立实例池，因此在这里单独提供注册表；DSN 只从密钥引用解析。
     */
    @Bean
    @ConditionalOnMissingBean(TenantDataSourceRegistry.class)
    public TenantDataSourceRegistry tenantDataSourceRegistry(IsolationProperties properties) {
        TenantRoutingProperties routing = new TenantRoutingProperties();
        routing.setSecrets(properties.getL2Secrets());
        routing.setL2PoolMaxSize(properties.getL2DefaultPoolSize());
        return new L2DataSourceRegistry(new ConfiguredSecretResolver(properties.getL2Secrets()),
                routing);
    }

    /** 每 5 分钟收敛到期观察任务（72 小时后置 SUCCEEDED，旧库进入归档）。 */
    @Scheduled(fixedDelayString = "${fl.tenancy.isolation.observe-sweep-ms:300000}",
            initialDelayString = "${fl.tenancy.isolation.observe-sweep-ms:300000}")
    /**
     * 处理相关数据。
     */
    public void sweepObservation() {
        migrationService.sweepObservation();
    }
}
