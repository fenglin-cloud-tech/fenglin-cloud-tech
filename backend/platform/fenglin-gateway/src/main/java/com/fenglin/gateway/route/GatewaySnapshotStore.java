package com.fenglin.gateway.route;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.gateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 控制面快照拉取：每 1 秒调用 tenant-service 内部接口 /internal/v1/gateway/snapshot。
 * version（内容哈希）变化时替换本地快照并发布 {@link RefreshRoutesEvent}，实现路由与规则热更新；
 * 控制面不可用时沿用上一份快照（fail-open），不影响既有流量。
 */
@Component
public class GatewaySnapshotStore {

    private static final Logger log = LoggerFactory.getLogger(GatewaySnapshotStore.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final GatewayProperties properties;
    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    private volatile GatewaySnapshot snapshot = GatewaySnapshot.empty();

    public GatewaySnapshotStore(GatewayProperties properties, WebClient.Builder webClientBuilder,
                                ObjectMapper objectMapper, ApplicationEventPublisher eventPublisher) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.webClient = webClientBuilder.baseUrl(properties.getControlPlaneUri()).build();
    }

    public GatewaySnapshot current() {
        return snapshot;
    }

    @Scheduled(fixedDelayString = "${fenglin.gateway.control-plane-interval-ms:1000}")
    public void refresh() {
        if (!properties.isControlPlaneEnabled()) {
            return;
        }
        try {
            JsonNode body = webClient.get()
                    .uri("/internal/v1/gateway/snapshot")
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .switchIfEmpty(Mono.error(new IllegalStateException("控制面快照响应为空")))
                    .timeout(TIMEOUT)
                    .block();
            GatewaySnapshot next = parse(body.path("data"));
            if (!next.version().equals(snapshot.version())) {
                snapshot = next;
                eventPublisher.publishEvent(new RefreshRoutesEvent(this));
                log.info("网关配置快照已更新 version={} routes={} grayRules={} rateLimitRules={}",
                        next.version(), next.routes().size(), next.grayRules().size(),
                        next.rateLimitRules().size());
            }
        } catch (Exception e) {
            log.warn("网关配置快照拉取失败，沿用上一版本 version={}：{}", snapshot.version(), e.toString());
        }
    }

    private GatewaySnapshot parse(JsonNode data) {
        String version = data.path("version").asText("");
        List<GatewaySnapshot.Route> routes = new ArrayList<>();
        for (JsonNode node : data.path("routes")) {
            routes.add(new GatewaySnapshot.Route(
                    node.path("id").asText(),
                    node.path("uri").asText(),
                    convert(node.path("predicates"), new TypeReference<List<GatewaySnapshot.Predicate>>() {
                    }),
                    convert(node.path("filters"), new TypeReference<List<GatewaySnapshot.Filter>>() {
                    }),
                    node.path("order").asInt(0),
                    node.path("enabled").asBoolean(true)));
        }
        List<GatewaySnapshot.GrayRule> grayRules = new ArrayList<>();
        for (JsonNode node : data.path("gray_rules")) {
            grayRules.add(new GatewaySnapshot.GrayRule(
                    node.path("id").asLong(),
                    node.path("route_id").asText(),
                    node.path("match_header").asText("X-Gray-Tag"),
                    node.path("match_value").asText(),
                    node.path("target_uri").asText()));
        }
        List<GatewaySnapshot.RateLimitRule> rateLimitRules = new ArrayList<>();
        for (JsonNode node : data.path("rate_limit_rules")) {
            rateLimitRules.add(new GatewaySnapshot.RateLimitRule(
                    node.path("id").asLong(),
                    node.path("match_path").asText(),
                    node.path("method").asText(null),
                    node.path("qps").asInt(0)));
        }
        return new GatewaySnapshot(version, routes, grayRules, rateLimitRules);
    }

    private <T> List<T> convert(JsonNode node, TypeReference<List<T>> type) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            return List.of();
        }
        return objectMapper.convertValue(node, type);
    }
}
