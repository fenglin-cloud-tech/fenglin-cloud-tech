package com.fenglin.cloud.gateway.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.common.serviceauth.ServiceAuthProperties;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.gateway.service.TlsConfigurationGuard;

/**
 * 网关装配配置：注册运行时 Bean 并绑定网关配置项。
 */
@Configuration
@EnableConfigurationProperties({ServiceAuthProperties.class, EntitlementProperties.class})
public class GatewayConfig {

    /**
     * 处理配置守卫，入参依次为environment 入参。
     *
     * @param environment environment 入参
     *
     * @return 配置守卫
     */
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

    /**
     * 处理服务令牌，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 服务令牌
     */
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
