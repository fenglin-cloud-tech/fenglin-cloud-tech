package com.fenglin.tenant.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 网关配置 DTO：路由草稿/发布、灰度规则、限流规则与内部快照。
 * JSON 字段由全局 SNAKE_CASE 策略转换。
 */
public final class GatewayDtos {

    private GatewayDtos() {
    }

    public record RoutePredicate(String name, Map<String, String> args) {
    }

    public record RouteFilter(String name, Map<String, String> args) {
    }

    public record RouteView(
            long id,
            String routeId,
            String uri,
            List<RoutePredicate> predicates,
            List<RouteFilter> filters,
            int sortOrder,
            boolean enabled,
            String status,
            boolean dirty,
            String publishedUri,
            Integer publishedVersion,
            Instant publishedAt,
            Long publishedBy) {
    }

    public record CreateRouteRequest(
            @NotBlank @Size(max = 64)
            @Pattern(regexp = "[A-Za-z0-9._-]+", message = "route_id 仅允许字母数字与 ._-")
            String routeId,
            @NotBlank @Size(max = 512) String uri,
            List<RoutePredicate> predicates,
            List<RouteFilter> filters,
            Integer sortOrder,
            Boolean enabled) {
    }

    public record UpdateRouteRequest(
            @NotBlank @Size(max = 512) String uri,
            List<RoutePredicate> predicates,
            List<RouteFilter> filters,
            Integer sortOrder,
            Boolean enabled) {
    }

    public record RuleView(
            long id,
            String ruleType,
            String routeId,
            String matchHeader,
            String matchValue,
            String targetUri,
            String matchPath,
            String method,
            Integer qps,
            int weight,
            boolean enabled) {
    }

    public record RuleRequest(
            @NotBlank String ruleType,
            @Size(max = 64) String routeId,
            @Size(max = 64) String matchHeader,
            @Size(max = 256) String matchValue,
            @Size(max = 512) String targetUri,
            @Size(max = 512) String matchPath,
            @Size(max = 16) String method,
            Integer qps,
            Integer weight,
            Boolean enabled) {
    }

    /** 内部快照：仅包含已发布且启用的路由及启用规则。 */
    public record SnapshotView(
            String version,
            List<SnapshotRoute> routes,
            List<SnapshotGrayRule> grayRules,
            List<SnapshotRateLimitRule> rateLimitRules,
            Instant generatedAt) {
    }

    public record SnapshotRoute(
            String id,
            String uri,
            List<RoutePredicate> predicates,
            List<RouteFilter> filters,
            int order,
            boolean enabled) {
    }

    public record SnapshotGrayRule(
            long id,
            String routeId,
            String matchHeader,
            String matchValue,
            String targetUri) {
    }

    public record SnapshotRateLimitRule(
            long id,
            String matchPath,
            String method,
            int qps) {
    }
}
