package com.fenglin.cloud.tenant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class TenantConfig {

    @Bean
    public Clock tenantClock() {
        return Clock.systemUTC();
    }
}
