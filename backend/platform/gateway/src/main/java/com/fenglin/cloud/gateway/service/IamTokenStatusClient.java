package com.fenglin.cloud.gateway.service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * 通过 IAM 内部接口校验令牌状态：账号停用、口令重置、角色变更会自增 token_version，
 * 网关据此在缓存窗口内拒绝旧令牌，避免等待 JWT TTL 自然过期。
 *
 * <p><b>为什么可以缓存（门禁 2）</b>：默认每请求同步调 IAM 时，200 VU 报销写 P95 从 583ms
 * 抬到 833ms（docs/perf/10 §3.3），IAM 成为全平台单点。本类把结果按「用户」缓存
 * {@code cache-ttl-ms}（默认 1000ms），并做两件事保证安全边界不被放松：</p>
 * <ol>
 *   <li><b>版本比对</b>：缓存条目记录 IAM 返回的当前 token_version。请求携带的版本与缓存不一致
 *       说明令牌已被吊销，直接拒绝，不查库也不放行。</li>
 *   <li><b>主动失效</b>：网关每 {@code epoch-poll-ms}（默认 500ms）拉一次 IAM 的吊销纪元
 *       （全部账号 token_version 之和，任何停止/改密/改角色都会让它单调增大）；
 *       纪元变化立即清空本地缓存，因此「停用 → 旧令牌 401」的最迟生效窗口
 *       = min(缓存 TTL, 纪元轮询) ≤ 1s。</li>
 * </ol>
 * <p>不做无限期缓存，也不 fail-open：IAM 调用失败或超时一律按「令牌无效」处理（拒绝）。</p>
 */
@Component
public class IamTokenStatusClient implements TokenStatusClient {

    private static final Logger log = LoggerFactory.getLogger(IamTokenStatusClient.class);

    /** 缓存 TTL 硬上限：即使误配成很大的值，也不会退化成无限期缓存。 */
    private static final long MAX_CACHE_TTL_MILLIS = 5_000;

    private final WebClient webClient;
    private final ServiceTokenService serviceTokenService;
    private final long cacheTtlMillis;
    private final long timeoutMillis;
    private final Map<String, CachedStatus> cache = new ConcurrentHashMap<>();
    private volatile long lastEpoch = Long.MIN_VALUE;

    public IamTokenStatusClient(@Value("${fl.gateway.token-status.iam-uri:http://localhost:8081}")
                                String iamUri,
                                ServiceTokenService serviceTokenService,
                                @Value("${fl.gateway.token-status.cache-ttl-ms:1000}")
                                long cacheTtlMillis,
                                @Value("${fl.gateway.token-status.timeout-ms:800}")
                                long timeoutMillis) {
        this.webClient = WebClient.builder().baseUrl(iamUri).build();
        this.serviceTokenService = serviceTokenService;
        this.cacheTtlMillis = Math.min(Math.max(0, cacheTtlMillis), MAX_CACHE_TTL_MILLIS);
        this.timeoutMillis = Math.max(100, timeoutMillis);
    }

    @PostConstruct
    void warmEpoch() {
        // 启动时同步一次纪元基线：既避免首请求误清缓存，也尽早发现 IAM 不可达
        Long epoch = fetchEpoch();
        if (epoch != null) {
            lastEpoch = epoch;
        }
    }

    /** 吊销纪元轮询：任何账号版本变化都会让它增大，从而主动失效本地缓存。 */
    @Scheduled(fixedDelayString = "${fl.gateway.token-status.epoch-poll-ms:500}",
            initialDelayString = "${fl.gateway.token-status.epoch-poll-ms:500}")
    /**
     * 刷新相关数据。
     */
    public void refreshEpoch() {
        Long epoch = fetchEpoch();
        if (epoch == null) {
            return;
        }
        long previous = lastEpoch;
        if (epoch != previous) {
            lastEpoch = epoch;
            int size = cache.size();
            if (size > 0) {
                cache.clear();
            }
            if (previous != Long.MIN_VALUE) {
                log.info("令牌吊销纪元变化 {} -> {}，已清空本地令牌状态缓存（{} 条）",
                        previous, epoch, size);
            }
        }
    }

    private Long fetchEpoch() {
        try {
            JsonNode body = webClient.get()
                    .uri("/api/internal/iam/token-status/epoch")
                    .headers(this::serviceHeaders)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofMillis(timeoutMillis))
                    .block();
            return body == null ? null : body.path("data").path("epoch").asLong(0);
        } catch (RuntimeException ex) {
            log.warn("令牌吊销纪元拉取失败（不影响逐请求校验）：{}", ex.getMessage());
            return null;
        }
    }

    @Override
    public Mono<Boolean> isTokenActive(String userId, int tokenVersion) {
        if (userId == null || userId.isBlank()) {
            return Mono.just(false);
        }
        long now = System.currentTimeMillis();
        CachedStatus cached = cache.get(userId);
        if (cached != null && cached.expiresAt() > now) {
            // 版本比对：缓存里的当前版本与令牌版本不一致 ⇒ 令牌已被吊销，直接拒绝
            return Mono.just(cached.active() && cached.tokenVersion() == tokenVersion);
        }
        return webClient.get()
                .uri(uri -> uri.path("/api/internal/iam/token-status")
                        .queryParam("userId", userId)
                        .queryParam("tokenVersion", tokenVersion)
                        .build())
                .headers(this::serviceHeaders)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(Duration.ofMillis(timeoutMillis))
                .map(body -> {
                    JsonNode data = body.path("data");
                    boolean active = data.path("active").asBoolean(false);
                    if (cacheTtlMillis > 0) {
                        cache.put(userId, new CachedStatus(active,
                                data.path("tokenVersion").asInt(tokenVersion),
                                System.currentTimeMillis() + cacheTtlMillis));
                    }
                    return active;
                })
                .onErrorResume(error -> {
                    log.warn("令牌状态校验失败（按 fail-closed 拒绝）：userId={}，原因={}",
                            userId, error.getMessage());
                    return Mono.just(false);
                });
    }

    private void serviceHeaders(HttpHeaders headers) {
        String token = serviceTokenService.tokenOrNull();
        if (token != null) {
            headers.set(ServiceTokenService.HEADER, token);
        }
    }

    /** 仅供测试观察缓存状态。 */
    public int cachedUsers() {
        return cache.size();
    }

    private record CachedStatus(boolean active, int tokenVersion, long expiresAt) {
    }
}
