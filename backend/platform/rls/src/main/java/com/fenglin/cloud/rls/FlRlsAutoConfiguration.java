package com.fenglin.cloud.rls;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;

/**
 * 仅在 postgres profile 开启（fl.tenancy.rls.enabled=true）时包装 DataSource。
 * H2 本地测试保持关闭，RLS 策略只在 PostgreSQL 迁移目录中创建。
 */
@AutoConfiguration
@ConditionalOnClass(DataSource.class)
@ConditionalOnExpression("'${fl.tenancy.rls.enabled:false}' == 'true'"
        + " and '${fl.tenancy.routing.enabled:false}' != 'true'")
public class FlRlsAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(FlRlsAutoConfiguration.class);

    @Bean
    public static BeanPostProcessor tenantRlsDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource && !(bean instanceof TenantRlsDataSource)) {
                    log.info("RLS 已启用：DataSource '{}' 包装为 TenantRlsDataSource", beanName);
                    return new TenantRlsDataSource(dataSource);
                }
                return bean;
            }
        };
    }
}
