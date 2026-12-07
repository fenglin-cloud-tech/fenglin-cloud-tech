package com.fenglin.gateway.filter;

import com.fenglin.gateway.config.GatewayProperties;
import com.fenglin.gateway.route.GatewaySnapshot;
import com.fenglin.gateway.route.GatewaySnapshotStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.net.URI;

/**
 * 灰度分流（F-GW-05）：按控制面下发的规则匹配「路由 id 前缀 + 请求头」，
 * 命中后把上游目标改写为 target_uri（保留原 path 与 query），并向下游注入 X-Gray-Route。
 * YAML 中的 gray.rules 仍作为兜底，只注入标签、不改写目标。
 */
@Component
public class GrayGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GrayGlobalFilter.class);

    public static final String HEADER_GRAY_ROUTE = "X-Gray-Route";

    private final GatewayProperties properties;
    private final GatewaySnapshotStore snapshotStore;

    public GrayGlobalFilter(GatewayProperties properties, GatewaySnapshotStore snapshotStore) {
        this.properties = properties;
        this.snapshotStore = snapshotStore;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        String routeId = route == null ? null : route.getId();
        if (routeId != null) {
            for (GatewaySnapshot.GrayRule rule : snapshotStore.current().grayRules()) {
                if (!routeId.startsWith(rule.routeId())) {
                    continue;
                }
                String actual = exchange.getRequest().getHeaders().getFirst(rule.matchHeader());
                if (actual == null || !actual.equals(rule.matchValue())) {
                    continue;
                }
                URI target = rewriteTarget(exchange, rule.targetUri());
                if (target != null) {
                    exchange.getAttributes().put(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR, target);
                }
                return chain.filter(exchange.mutate()
                        .request(exchange.getRequest().mutate()
                                .headers(headers -> headers.set(HEADER_GRAY_ROUTE, rule.matchValue()))
                                .build())
                        .build());
            }
        }
        return chain.filter(withYamlTag(exchange));
    }

    private ServerWebExchange withYamlTag(ServerWebExchange exchange) {
        GatewayProperties.Gray gray = properties.getGray();
        if (!gray.isEnabled() || gray.getRules() == null || gray.getRules().isEmpty()) {
            return exchange;
        }
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        String routeId = route == null ? "" : route.getId();
        for (GatewayProperties.GrayRule rule : gray.getRules()) {
            if (rule.getRouteIdPrefix() != null && !routeId.startsWith(rule.getRouteIdPrefix())) {
                continue;
            }
            String actual = exchange.getRequest().getHeaders().getFirst(rule.getMatchHeader());
            if (actual != null && actual.equals(rule.getMatchValue())) {
                return exchange.mutate()
                        .request(exchange.getRequest().mutate()
                                .headers(headers -> headers.set(HEADER_GRAY_ROUTE, rule.getTargetTag()))
                                .build())
                        .build();
            }
        }
        return exchange;
    }

    private URI rewriteTarget(ServerWebExchange exchange, String targetUri) {
        URI original = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (original == null || targetUri == null || targetUri.isBlank()) {
            return null;
        }
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(targetUri);
            builder.path(original.getRawPath());
            if (original.getRawQuery() != null) {
                builder.query(original.getRawQuery());
            }
            return builder.build(true).toUri();
        } catch (IllegalArgumentException e) {
            log.warn("灰度目标地址不合法，忽略本次改写 target={} 原因={}", targetUri, e.toString());
            return null;
        }
    }

    @Override
    public int getOrder() {
        // 必须晚于 RouteToRequestUrlFilter(10000)：后者会用路由 URI 覆盖 GATEWAY_REQUEST_URL_ATTR，
        // 早于它执行时灰度改写会被冲掉；同时早于 NettyRoutingFilter(MAX)，改写后的目标才会被真正转发。
        return 10200;
    }
}
