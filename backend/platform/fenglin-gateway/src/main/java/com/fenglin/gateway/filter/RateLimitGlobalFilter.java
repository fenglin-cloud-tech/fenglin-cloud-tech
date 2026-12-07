package com.fenglin.gateway.filter;

import com.fenglin.gateway.config.GatewayProperties;
import com.fenglin.gateway.route.GatewaySnapshot;
import com.fenglin.gateway.route.GatewaySnapshotStore;
import com.fenglin.gateway.security.GatewayPrincipal;
import com.fenglin.gateway.web.GatewayResponses;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户 + 接口级限流（F-GW-04）。
 *
 * <p>先检查管理端下发的 RATE_LIMIT 规则（match_path 前缀 + method + qps/1 秒窗口），
 * 再回落到按接口类别的内置阈值：登录 50 QPS、列表 500 QPS、写 100 QPS、图片 300 QPS。
 * 单节点内存窗口，集群化时替换为 Redis 令牌桶（待办）。</p>
 */
@Component
public class RateLimitGlobalFilter implements GlobalFilter, Ordered {

    private static final String LOGIN_PATH = "/api/hub/v1/sso/login";

    private final GatewayProperties properties;
    private final GatewaySnapshotStore snapshotStore;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitGlobalFilter(GatewayProperties properties, GatewaySnapshotStore snapshotStore) {
        this.properties = properties;
        this.snapshotStore = snapshotStore;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/actuator/") || path.equals("/ws/messages")) {
            // WebSocket 握手不是业务读写请求，且连接建立后不经过网关过滤器链，单独不纳入 HTTP QPS 限流
            return chain.filter(exchange);
        }
        GatewayPrincipal principal = exchange.getAttribute(AuthGlobalFilter.PRINCIPAL_ATTRIBUTE);
        String tenant = principal == null ? "anonymous" : String.valueOf(principal.tenantId());

        for (GatewaySnapshot.RateLimitRule rule : snapshotStore.current().rateLimitRules()) {
            if (!path.startsWith(rule.matchPath())) {
                continue;
            }
            String method = exchange.getRequest().getMethod() == null
                    ? null : exchange.getRequest().getMethod().name();
            if (rule.method() != null && !rule.method().isBlank()
                    && !rule.method().equalsIgnoreCase(method)) {
                continue;
            }
            if (!allow(tenant + ":rule:" + rule.id(), rule.qps())) {
                return tooManyRequests(exchange);
            }
        }

        String category = category(exchange.getRequest());
        if (!allow(tenant + ":" + category, limit(category))) {
            return tooManyRequests(exchange);
        }
        return chain.filter(exchange);
    }

    private boolean allow(String key, int limit) {
        long second = System.currentTimeMillis() / 1000;
        Window window = windows.computeIfAbsent(key, ignored -> new Window());
        long current;
        synchronized (window) {
            if (window.second != second) {
                window.second = second;
                window.count = 0;
            }
            current = ++window.count;
        }
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().second < second - 60);
        }
        return current <= limit;
    }

    private Mono<Void> tooManyRequests(ServerWebExchange exchange) {
        exchange.getResponse().getHeaders().set("Retry-After", "1");
        return GatewayResponses.error(exchange, HttpStatus.TOO_MANY_REQUESTS, "FL-COMMON-0429", "触发限流");
    }

    private String category(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        if (LOGIN_PATH.equals(path)) {
            return "login";
        }
        // COL-07：文档图片代理单独限流，避免图片加载挤占普通读接口额度
        if (path.startsWith("/api/collab/v1/docs/") && path.contains("/images/")) {
            return "image";
        }
        return HttpMethod.GET.equals(request.getMethod()) ? "read" : "write";
    }

    private int limit(String category) {
        return switch (category) {
            case "login" -> properties.getRateLimit().getLoginQps();
            case "image" -> properties.getRateLimit().getImageQps();
            case "read" -> properties.getRateLimit().getReadQps();
            default -> properties.getRateLimit().getWriteQps();
        };
    }

    @Override
    public int getOrder() {
        return -90;
    }

    private static final class Window {
        private long second;
        private long count;
    }
}
