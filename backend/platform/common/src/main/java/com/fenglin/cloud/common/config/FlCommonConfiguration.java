package com.fenglin.cloud.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.fenglin.cloud.common.api.GlobalExceptionHandler;
import com.fenglin.cloud.common.security.EndpointAccessInterceptor;
import com.fenglin.cloud.common.security.PermissionInterceptor;
import com.fenglin.cloud.common.security.UnitEntitlementInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceAuthFilter;
import com.fenglin.cloud.common.serviceauth.ServiceAuthProperties;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.common.tenant.TenantContextFilter;
import com.fenglin.cloud.common.tenant.TenantContextTaskDecorator;

/**
 * 所有 Servlet 型服务通过 @EnableFlCommon 引入：租户上下文、权限拦截、统一异常。
 * 网关（WebFlux）不引入本配置。
 */
@Configuration
@EnableConfigurationProperties(ServiceAuthProperties.class)
public class FlCommonConfiguration {

    /**
     * 处理服务令牌，入参依次为配置项。
     *
     * @param properties 配置项
     *
     * @return 服务令牌
     */
    @Bean
    @ConditionalOnMissingBean
    public ServiceTokenService serviceTokenService(ServiceAuthProperties properties) {
        return new ServiceTokenService(properties);
    }

    /**
     * 内部接口服务凭据校验：先于租户上下文执行，避免伪造受信头直达服务。
     */
    @Bean
    public FilterRegistrationBean<ServiceAuthFilter> serviceAuthFilter(
            ServiceTokenService tokenService) {
        FilterRegistrationBean<ServiceAuthFilter> registration =
                new FilterRegistrationBean<>(new ServiceAuthFilter(tokenService));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 5);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * 处理租户过滤器。
     *
     * @return 租户过滤器
     */
    @Bean
    public FilterRegistrationBean<TenantContextFilter> tenantContextFilter() {
        FilterRegistrationBean<TenantContextFilter> registration =
                new FilterRegistrationBean<>(new TenantContextFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * 异步任务租户透传：Spring Boot 会自动把它装配到应用默认线程池。
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantContextTaskDecorator tenantContextTaskDecorator() {
        return new TenantContextTaskDecorator();
    }

    @Bean
    public PermissionInterceptor permissionInterceptor() {
        return new PermissionInterceptor();
    }

    /**
     * 端点访问策略守卫：未声明 {@code @RequirePermission} 或任何访问标记的端点默认拒绝。
     */
    @Bean
    public EndpointAccessInterceptor endpointAccessInterceptor() {
        return new EndpointAccessInterceptor();
    }

    @Bean
    public UnitEntitlementInterceptor unitEntitlementInterceptor() {
        return new UnitEntitlementInterceptor();
    }

    @Bean
    public WebMvcConfigurer permissionWebMvcConfigurer(PermissionInterceptor permissionInterceptor,
                                                       EndpointAccessInterceptor endpointAccessInterceptor,
                                                       UnitEntitlementInterceptor unitEntitlementInterceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(endpointAccessInterceptor).addPathPatterns("/**");
                registry.addInterceptor(permissionInterceptor).addPathPatterns("/**");
                registry.addInterceptor(unitEntitlementInterceptor).addPathPatterns("/**");
            }
        };
    }

    @Bean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
