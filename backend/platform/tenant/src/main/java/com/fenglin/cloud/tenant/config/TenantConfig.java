package com.fenglin.cloud.tenant.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
/**
 * tenant 装配配置：注册本模块运行时 Bean 与属性绑定。
 */
@Configuration
public class TenantConfig {

    @Bean
    public Clock tenantClock() {
        return Clock.systemUTC();
    }
}
