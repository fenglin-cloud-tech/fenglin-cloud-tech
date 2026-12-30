package com.fenglin.cloud.billing.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
/**
 * billing 装配配置：注册本模块运行时 Bean 与属性绑定。
 */
@Configuration
@EnableConfigurationProperties(BillingProperties.class)
public class BillingConfig {

    @Bean
    public Clock billingClock() {
        return Clock.systemUTC();
    }
}
