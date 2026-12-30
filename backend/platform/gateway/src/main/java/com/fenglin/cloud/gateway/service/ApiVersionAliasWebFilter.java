package com.fenglin.cloud.gateway.service;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * 对外 URL 版本化兼容层：把已发布的 {@code /api/v1/**} 归一化为服务内部的 {@code /api/**} 路由前缀。
 *
 * <p>版本化策略为「新增不改旧」：
 * <ul>
 *   <li>新调用方统一使用 {@code /api/v1/**}（前端 {@code api.js} 已切换）；</li>
 *   <li>{@code /api/**} 继续作为兼容别名长期保留，存量集成方与既有契约零改动；</li>
 *   <li>归一化只发生在网关入口，下游路由谓词、权益前缀、鉴权白名单无需重复声明两套路径。</li>
 * </ul>
 *
 * <p>过滤器在网关路由匹配之前执行（{@link Ordered#HIGHEST_PRECEDENCE} 之后、路由处理器映射之前），
 * 因此后续 {@link JwtAuthFilter}、权益过滤与 {@code spring.cloud.gateway.routes} 看到的都是归一化路径。
 * 服务端同时声明了 {@code /api/v1/**} 与 {@code /api/**} 两套映射，私有化部署绕过网关直连服务时同样可用。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiVersionAliasWebFilter implements WebFilter {

    /** 对外的版本前缀。 */
    private static final String VERSIONED_PREFIX = "/api/v1";

    /** 归一化后的内部前缀。 */
    private static final String LEGACY_PREFIX = "/api";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        String normalized = normalize(path);
        if (normalized == null) {
            return chain.filter(exchange);
        }
        ServerHttpRequest request = exchange.getRequest().mutate().path(normalized).build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    /**
     * 计算归一化后的路径。
     *
     * @param path 原始请求路径
     * @return 归一化路径；不属于 {@code /api/v1} 前缀时返回 {@code null} 表示无需改写
     */
    public static String normalize(String path) {
        if (path == null || !path.startsWith(VERSIONED_PREFIX)) {
            return null;
        }
        String rest = path.substring(VERSIONED_PREFIX.length());
        if (rest.isEmpty()) {
            return LEGACY_PREFIX;
        }
        if (rest.charAt(0) != '/') {
            return null;
        }
        return LEGACY_PREFIX + rest;
    }
}
