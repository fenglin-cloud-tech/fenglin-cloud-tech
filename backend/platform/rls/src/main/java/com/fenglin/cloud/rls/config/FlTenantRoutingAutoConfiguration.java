package com.fenglin.cloud.rls.config;

import java.time.Duration;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import com.fenglin.cloud.rls.dao.L2DataSourceRegistry;
import com.fenglin.cloud.rls.dao.TenantDataSourceRegistry;
import com.fenglin.cloud.rls.service.SecretResolver;
import com.fenglin.cloud.rls.service.TenantConnectionBudget;
import com.fenglin.cloud.rls.service.TenantRlsDataSource;
import com.fenglin.cloud.rls.service.TenantRouteProvider;
import com.fenglin.cloud.rls.service.TenantRoutingDataSource;
import com.fenglin.cloud.rls.service.impl.ConfiguredSecretResolver;

/**
 * 数据面路由自动装配：{@code fl.tenancy.routing.enabled=true} 且存在
 * {@link TenantRouteProvider} Bean 时，把业务 DataSource 包装为
 * {@link TenantRoutingDataSource}。
 *
 * <p>控制面服务（fl-mid-tenant）本身保持 L0，不启用本开关，避免路由解析递归；
 * 域服务通过 HTTP/缓存实现 {@link TenantRouteProvider}。</p>
 */
@AutoConfiguration
@ConditionalOnClass(DataSource.class)
@ConditionalOnProperty(name = "fl.tenancy.routing.enabled", havingValue = "true")
@EnableConfigurationProperties(TenantRoutingProperties.class)
public class FlTenantRoutingAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(FlTenantRoutingAutoConfiguration.class);

    /**
     * 处理租户密钥解析器，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 租户密钥解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public SecretResolver tenantSecretResolver(TenantRoutingProperties properties) {
        return new ConfiguredSecretResolver(properties.getSecrets());
    }

    @Bean
    @ConditionalOnMissingBean
    public TenantDataSourceRegistry tenantDataSourceRegistry(SecretResolver secretResolver,
                                                             TenantRoutingProperties properties) {
        return new L2DataSourceRegistry(secretResolver, properties);
    }

    /**
     * 处理租户预算，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 租户预算
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantConnectionBudget tenantConnectionBudget(TenantRoutingProperties properties) {
        return new TenantConnectionBudget(properties.getGlobalConnectionBudget(),
                properties.getL1MaxConcurrentPerTenant(),
                properties.getL2MaxConcurrentPerTenant(),
                properties.getAcquireTimeout());
    }

    @Bean
    public static BeanPostProcessor tenantRoutingDataSourcePostProcessor(
            ObjectProvider<TenantRouteProvider> routeProvider,
            ObjectProvider<TenantDataSourceRegistry> registry,
            ObjectProvider<TenantConnectionBudget> budget,
            TenantRoutingProperties properties) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!(bean instanceof DataSource dataSource)
                        || bean instanceof TenantRoutingDataSource
                        || bean instanceof TenantRlsDataSource) {
                    return bean;
                }
                TenantRouteProvider provider = routeProvider.getIfAvailable();
                if (provider == null) {
                    log.debug("未发现 TenantRouteProvider，DataSource '{}' 保持共享形态", beanName);
                    return bean;
                }
                log.info("租户数据源路由已启用：DataSource '{}' 包装为 TenantRoutingDataSource", beanName);
                return new TenantRoutingDataSource(dataSource, provider,
                        registry.getIfAvailable(() -> new L2DataSourceRegistry(new SecretResolver() {
                            @Override
                            public String resolve(String secretRef) {
                                return null;
                            }
                        }, properties)),
                        budget.getIfAvailable(() -> new TenantConnectionBudget(
                                properties.getGlobalConnectionBudget(),
                                properties.getL1MaxConcurrentPerTenant(),
                                properties.getL2MaxConcurrentPerTenant(),
                                properties.getAcquireTimeout())),
                        Duration.ofSeconds(properties.getCacheTtlSeconds()),
                        properties.getCacheMaxEntries());
            }
        };
    }
}
