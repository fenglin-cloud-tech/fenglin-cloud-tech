package com.fenglin.cloud.gateway;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.common.serviceauth.ServiceAuthProperties;
/**
 * gateway 装配配置：注册本模块运行时 Bean 与属性绑定。
 */
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

@Configuration
@EnableConfigurationProperties({ServiceAuthProperties.class, EntitlementProperties.class})
public class GatewayConfig {

    @Bean
    public TlsConfigurationGuard tlsConfigurationGuard(Environment environment) {
        return new TlsConfigurationGuard(environment);
    }

    @Bean
    public JwtService jwtService(@Value("${fl.jwt.secret:}") String secret,
                                 @Value("${fl.jwt.previous-secrets:}") String previousSecrets,
                                 @Value("${fl.jwt.ttl-seconds:1800}") long ttlSeconds) {
        return new JwtService(secret, ttlSeconds, splitSecrets(previousSecrets));
    }

    @Bean
    public ServiceTokenService serviceTokenService(ServiceAuthProperties properties) {
        return new ServiceTokenService(properties);
    }

    private static List<String> splitSecrets(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }
}
