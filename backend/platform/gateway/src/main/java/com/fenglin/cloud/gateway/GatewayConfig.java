package com.fenglin.cloud.gateway;

import com.fenglin.cloud.common.serviceauth.ServiceAuthProperties;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.common.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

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

    private static java.util.List<String> splitSecrets(String value) {
        if (value == null || value.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }
}
