package com.fenglin.gateway.route;

import java.util.List;
import java.util.Map;

/**
 * 控制面下发的网关配置快照。仅包含已发布且启用的路由、启用中的灰度与限流规则。
 */
public record GatewaySnapshot(String version,
                              List<Route> routes,
                              List<GrayRule> grayRules,
                              List<RateLimitRule> rateLimitRules) {

    public static GatewaySnapshot empty() {
        return new GatewaySnapshot("", List.of(), List.of(), List.of());
    }

    public record Route(String id,
                        String uri,
                        List<Predicate> predicates,
                        List<Filter> filters,
                        int order,
                        boolean enabled) {
    }

    public record Predicate(String name, Map<String, String> args) {
    }

    public record Filter(String name, Map<String, String> args) {
    }

    public record GrayRule(long id, String routeId, String matchHeader, String matchValue, String targetUri) {
    }

    public record RateLimitRule(long id, String matchPath, String method, int qps) {
    }
}
