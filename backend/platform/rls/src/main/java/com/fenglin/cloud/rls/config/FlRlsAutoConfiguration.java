package com.fenglin.cloud.rls.config;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;

import com.fenglin.cloud.rls.service.TenantRlsDataSource;

/**
 * 仅在 postgres profile 开启（fl.tenancy.rls.enabled=true）时包装 DataSource。
 * H2 本地测试保持关闭，RLS 策略只在 PostgreSQL 迁移目录中创建。
 */
@AutoConfiguration
@ConditionalOnClass(DataSource.class)
@ConditionalOnExpression("'${fl.tenancy.rls.enabled:false}' == 'true'"
        + " and '${fl.tenancy.routing.enabled:false}' != 'true'")

/**
 * RLS 自动装配：注册租户路由数据源与行级安全相关的拦截组件。
 */
public class FlRlsAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(FlRlsAutoConfiguration.class);

    /**
     * 处理租户数据来源。
     *
     * @return 租户数据来源
     */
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
