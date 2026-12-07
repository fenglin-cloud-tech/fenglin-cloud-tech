package com.fenglin.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.core.RequestContext;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.tenant.mapper.GatewayConfigMapper;
import com.fenglin.tenant.web.dto.GatewayDtos.CreateRouteRequest;
import com.fenglin.tenant.web.dto.GatewayDtos.RouteFilter;
import com.fenglin.tenant.web.dto.GatewayDtos.RoutePredicate;
import com.fenglin.tenant.web.dto.GatewayDtos.RouteView;
import com.fenglin.tenant.web.dto.GatewayDtos.RuleRequest;
import com.fenglin.tenant.web.dto.GatewayDtos.RuleView;
import com.fenglin.tenant.web.dto.GatewayDtos.SnapshotGrayRule;
import com.fenglin.tenant.web.dto.GatewayDtos.SnapshotRateLimitRule;
import com.fenglin.tenant.web.dto.GatewayDtos.SnapshotRoute;
import com.fenglin.tenant.web.dto.GatewayDtos.SnapshotView;
import com.fenglin.tenant.web.dto.GatewayDtos.UpdateRouteRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 网关路由与灰度/限流规则管理。
 *
 * <p>路由采用草稿/发布双态：编辑只改草稿字段，publish 把草稿快照进 published_config，
 * 旧发布快照进 previous_config；rollback 把上一版发布快照同时恢复为草稿与当前发布配置。
 * 网关每 1 秒拉取 {@link #snapshot()} 的快照，按 version 变化热刷新路由，无需重启。</p>
 */
@Service
public class GatewayConfigService {

    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String RULE_GRAY = "GRAY";
    private static final String RULE_RATE_LIMIT = "RATE_LIMIT";
    private static final String DEFAULT_GRAY_HEADER = "X-Gray-Tag";
    private static final Set<String> ROUTE_SCHEMES = Set.of("http", "https", "ws", "wss");
    private static final Set<String> RULE_TYPES = Set.of(RULE_GRAY, RULE_RATE_LIMIT);

    private final GatewayConfigMapper mapper;
    private final AuditSink auditSink;
    private final ObjectMapper objectMapper;

    public GatewayConfigService(GatewayConfigMapper mapper, AuditSink auditSink, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.auditSink = auditSink;
        this.objectMapper = objectMapper;
    }

    // ---------- 路由 ----------

    @Transactional(readOnly = true)
    public List<RouteView> listRoutes() {
        return mapper.findRoutes().stream().map(this::toRouteView).toList();
    }

    @Transactional
    public RouteView createRoute(CreateRouteRequest request) {
        String routeId = request.routeId().trim();
        if (mapper.findRouteIdByRouteId(routeId) != null) {
            throw new BizException(CommonErrorCode.CONFLICT, "路由已存在: " + routeId);
        }
        String uri = requireRouteUri(request.uri());
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        boolean enabled = request.enabled() == null || request.enabled();
        long id = IdWorker.getId();
        mapper.insertRoute(id, routeId, uri, toJson(emptyIfNull(request.predicates())),
                toJson(emptyIfNull(request.filters())), sortOrder, enabled ? 1 : 0, currentUserId());
        audit("CREATE", "gateway_route", routeId);
        return toRouteView(requireRoute(id));
    }

    @Transactional
    public RouteView updateRoute(long id, UpdateRouteRequest request) {
        Map<String, Object> row = requireRoute(id);
        String uri = requireRouteUri(request.uri());
        int sortOrder = request.sortOrder() == null ? intValue(row.get("sort_order")) : request.sortOrder();
        boolean enabled = request.enabled() == null ? intValue(row.get("enabled")) == 1 : request.enabled();
        mapper.updateRouteDraft(id, uri, toJson(emptyIfNull(request.predicates())),
                toJson(emptyIfNull(request.filters())), sortOrder, enabled ? 1 : 0, currentUserId());
        audit("UPDATE", "gateway_route", string(row.get("route_id")));
        return toRouteView(requireRoute(id));
    }

    @Transactional
    public RouteView deleteRoute(long id) {
        Map<String, Object> row = requireRoute(id);
        mapper.deleteRoute(id, currentUserId());
        audit("DELETE", "gateway_route", string(row.get("route_id")));
        return toRouteView(row);
    }

    @Transactional
    public RouteView publishRoute(long id) {
        Map<String, Object> row = requireRoute(id);
        String routeId = string(row.get("route_id"));
        String config = draftConfig(row);
        mapper.publishRoute(id, config, Instant.now(), currentUserId());
        audit("PUBLISH", "gateway_route", routeId);
        return toRouteView(requireRoute(id));
    }

    @Transactional
    public RouteView rollbackRoute(long id) {
        Map<String, Object> row = requireRoute(id);
        String routeId = string(row.get("route_id"));
        String previous = string(row.get("previous_config"));
        if (!STATUS_PUBLISHED.equals(string(row.get("status"))) || previous == null || previous.isBlank()) {
            throw new BizException(CommonErrorCode.CONFLICT, "没有可回滚的上一发布版本: " + routeId);
        }
        JsonNode node = readTree(previous);
        int updated = mapper.rollbackRoute(id,
                node.path("uri").asText(),
                node.path("predicates").isMissingNode() ? "[]" : node.path("predicates").toString(),
                node.path("filters").isMissingNode() ? "[]" : node.path("filters").toString(),
                node.path("sort_order").asInt(0),
                node.path("enabled").asBoolean(true) ? 1 : 0,
                Instant.now(), currentUserId());
        if (updated == 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "没有可回滚的上一发布版本: " + routeId);
        }
        audit("ROLLBACK", "gateway_route", routeId);
        return toRouteView(requireRoute(id));
    }

    // ---------- 规则 ----------

    @Transactional(readOnly = true)
    public List<RuleView> listRules() {
        return mapper.findRules().stream().map(this::toRuleView).toList();
    }

    @Transactional
    public RuleView createRule(RuleRequest request) {
        NormalizedRule rule = normalizeRule(request);
        long id = IdWorker.getId();
        mapper.insertRule(id, rule.routeId(), rule.matchHeader(), rule.matchValue(), rule.weight(),
                rule.enabled() ? 1 : 0, rule.ruleType(), rule.targetUri(), rule.matchPath(),
                rule.qps(), rule.method(), currentUserId());
        audit("CREATE", "gateway_rule", String.valueOf(id));
        return toRuleView(requireRule(id));
    }

    @Transactional
    public RuleView updateRule(long id, RuleRequest request) {
        requireRule(id);
        NormalizedRule rule = normalizeRule(request);
        mapper.updateRule(id, rule.routeId(), rule.matchHeader(), rule.matchValue(), rule.weight(),
                rule.enabled() ? 1 : 0, rule.ruleType(), rule.targetUri(), rule.matchPath(),
                rule.qps(), rule.method(), currentUserId());
        audit("UPDATE", "gateway_rule", String.valueOf(id));
        return toRuleView(requireRule(id));
    }

    @Transactional
    public RuleView deleteRule(long id) {
        Map<String, Object> row = requireRule(id);
        mapper.deleteRule(id, currentUserId());
        audit("DELETE", "gateway_rule", String.valueOf(id));
        return toRuleView(row);
    }

    // ---------- 内部快照 ----------

    @Transactional(readOnly = true)
    public SnapshotView snapshot() {
        List<SnapshotRoute> routes = new ArrayList<>();
        for (Map<String, Object> row : mapper.findRoutes()) {
            if (!STATUS_PUBLISHED.equals(string(row.get("status")))) {
                continue;
            }
            String config = string(row.get("published_config"));
            if (config == null || config.isBlank()) {
                continue;
            }
            JsonNode node = readTree(config);
            if (!node.path("enabled").asBoolean(true)) {
                continue;
            }
            String uri = node.path("uri").asText(null);
            if (uri == null || uri.isBlank()) {
                continue;
            }
            routes.add(new SnapshotRoute(
                    string(row.get("route_id")),
                    uri,
                    readList(node.path("predicates"), new TypeReference<>() {
                    }),
                    readList(node.path("filters"), new TypeReference<>() {
                    }),
                    node.path("sort_order").asInt(0),
                    true));
        }
        routes.sort(Comparator.comparingInt(SnapshotRoute::order).thenComparing(SnapshotRoute::id));
        List<SnapshotGrayRule> grayRules = new ArrayList<>();
        List<SnapshotRateLimitRule> rateLimitRules = new ArrayList<>();
        for (Map<String, Object> row : mapper.findRules()) {
            if (intValue(row.get("enabled")) != 1) {
                continue;
            }
            String ruleType = string(row.get("rule_type"));
            if (RULE_GRAY.equals(ruleType)) {
                String target = string(row.get("target_uri"));
                String matchValue = string(row.get("match_value"));
                String routeId = string(row.get("route_id"));
                if (target == null || target.isBlank() || matchValue == null || routeId == null) {
                    continue;
                }
                String header = string(row.get("match_header"));
                grayRules.add(new SnapshotGrayRule(number(row.get("id")), routeId,
                        header == null || header.isBlank() ? DEFAULT_GRAY_HEADER : header, matchValue, target));
            } else if (RULE_RATE_LIMIT.equals(ruleType)) {
                String matchPath = string(row.get("match_path"));
                Integer qps = nullableInt(row.get("qps"));
                if (matchPath == null || matchPath.isBlank() || qps == null || qps <= 0) {
                    continue;
                }
                rateLimitRules.add(new SnapshotRateLimitRule(number(row.get("id")), matchPath,
                        string(row.get("method")), qps));
            }
        }
        String version = fingerprint(routes, grayRules, rateLimitRules);
        return new SnapshotView(version, routes, grayRules, rateLimitRules, Instant.now());
    }

    // ---------- 映射 ----------

    private RouteView toRouteView(Map<String, Object> row) {
        String publishedConfig = string(row.get("published_config"));
        JsonNode publishedNode = publishedConfig == null || publishedConfig.isBlank()
                ? null : readTree(publishedConfig);
        String draftConfig = draftConfig(row);
        boolean dirty = publishedNode == null || !publishedNode.equals(readTree(draftConfig));
        return new RouteView(
                number(row.get("id")),
                string(row.get("route_id")),
                string(row.get("uri")),
                readList(readTreeOrEmpty(string(row.get("predicates"))), new TypeReference<>() {
                }),
                readList(readTreeOrEmpty(string(row.get("filters"))), new TypeReference<>() {
                }),
                intValue(row.get("sort_order")),
                intValue(row.get("enabled")) == 1,
                string(row.get("status")),
                dirty,
                publishedNode == null ? null : publishedNode.path("uri").asText(null),
                nullableInt(row.get("published_version")),
                instant(row.get("published_at")),
                row.get("published_by") == null ? null : number(row.get("published_by")));
    }

    private RuleView toRuleView(Map<String, Object> row) {
        return new RuleView(
                number(row.get("id")),
                string(row.get("rule_type")),
                string(row.get("route_id")),
                string(row.get("match_header")),
                string(row.get("match_value")),
                string(row.get("target_uri")),
                string(row.get("match_path")),
                string(row.get("method")),
                nullableInt(row.get("qps")),
                intValue(row.get("weight")),
                intValue(row.get("enabled")) == 1);
    }

    /**
     * 草稿配置的规范化 JSON，字段与 published_config 保持一致，便于 dirty 比较与发布快照。
     */
    private String draftConfig(Map<String, Object> row) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("route_id", string(row.get("route_id")));
        config.put("uri", string(row.get("uri")));
        config.put("predicates", readList(readTreeOrEmpty(string(row.get("predicates"))), new TypeReference<>() {
        }));
        config.put("filters", readList(readTreeOrEmpty(string(row.get("filters"))), new TypeReference<>() {
        }));
        config.put("sort_order", intValue(row.get("sort_order")));
        config.put("enabled", intValue(row.get("enabled")) == 1);
        return toJson(config);
    }

    // ---------- 校验 ----------

    private String requireRouteUri(String value) {
        String uri = value == null ? "" : value.trim();
        try {
            URI parsed = URI.create(uri);
            if (parsed.getScheme() == null || !ROUTE_SCHEMES.contains(parsed.getScheme().toLowerCase(Locale.ROOT))
                    || parsed.getHost() == null) {
                throw new IllegalArgumentException("scheme/host");
            }
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "路由目标地址不合法: " + value);
        }
        return uri;
    }

    private NormalizedRule normalizeRule(RuleRequest request) {
        String ruleType = request.ruleType() == null ? "" : request.ruleType().trim().toUpperCase(Locale.ROOT);
        if (!RULE_TYPES.contains(ruleType)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "规则类型只允许 GRAY 或 RATE_LIMIT");
        }
        boolean enabled = request.enabled() == null || request.enabled();
        int weight = request.weight() == null ? 0 : Math.max(request.weight(), 0);
        if (RULE_GRAY.equals(ruleType)) {
            String routeId = trimToNull(request.routeId());
            String matchValue = trimToNull(request.matchValue());
            String targetUri = trimToNull(request.targetUri());
            if (routeId == null || matchValue == null || targetUri == null) {
                throw new BizException(CommonErrorCode.BAD_REQUEST,
                        "灰度规则需要 route_id、match_value 与 target_uri");
            }
            return new NormalizedRule(ruleType, routeId,
                    trimToNull(request.matchHeader()) == null ? DEFAULT_GRAY_HEADER : request.matchHeader().trim(),
                    matchValue, targetUri, null, null, null, weight, enabled);
        }
        String matchPath = trimToNull(request.matchPath());
        if (matchPath == null || !matchPath.startsWith("/")) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "限流规则需要以 / 开头的 match_path");
        }
        if (request.qps() == null || request.qps() <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "限流规则需要大于 0 的 qps");
        }
        String method = trimToNull(request.method());
        return new NormalizedRule(ruleType, null, null, null, null, matchPath,
                method == null ? null : method.toUpperCase(Locale.ROOT), request.qps(), weight, enabled);
    }

    private record NormalizedRule(String ruleType, String routeId, String matchHeader, String matchValue,
                                  String targetUri, String matchPath, String method, Integer qps,
                                  int weight, boolean enabled) {
    }

    // ---------- 读取与审计 ----------

    private Map<String, Object> requireRoute(long id) {
        Map<String, Object> row = mapper.findRoute(id);
        if (row == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "路由不存在: " + id);
        }
        return row;
    }

    private Map<String, Object> requireRule(long id) {
        Map<String, Object> row = mapper.findRule(id);
        if (row == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "网关规则不存在: " + id);
        }
        return row;
    }

    private Long currentUserId() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        return snapshot == null ? null : snapshot.userId();
    }

    private void audit(String action, String resourceType, String resourceId) {
        auditSink.publish(new AuditEvent(
                UUID.randomUUID().toString(),
                "GATEWAY_" + action,
                "gateway",
                action,
                "HIGH",
                null,
                currentUserId(),
                "ADMIN",
                RequestContext.requestId(),
                resourceType,
                resourceId,
                Instant.now()));
    }

    private String fingerprint(List<SnapshotRoute> routes, List<SnapshotGrayRule> grayRules,
                               List<SnapshotRateLimitRule> rateLimitRules) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("routes", routes);
        payload.put("gray_rules", grayRules);
        payload.put("rate_limit_rules", rateLimitRules);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(toJson(payload).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "网关配置序列化失败: " + e.getOriginalMessage());
        }
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("网关配置 JSON 解析失败: " + e.getOriginalMessage(), e);
        }
    }

    private JsonNode readTreeOrEmpty(String json) {
        return json == null || json.isBlank() ? objectMapper.createArrayNode() : readTree(json);
    }

    private <T> List<T> readList(JsonNode node, TypeReference<List<T>> type) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            return List.of();
        }
        return objectMapper.convertValue(node, type);
    }

    private static <T> List<T> emptyIfNull(List<T> value) {
        return value == null ? List.of() : value;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static long number(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private static int intValue(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static Integer nullableInt(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static Instant instant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return null;
    }
}
