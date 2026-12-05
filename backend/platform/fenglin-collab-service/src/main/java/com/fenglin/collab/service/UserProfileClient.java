package com.fenglin.collab.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * COL-21：在线成员展示信息只读客户端。
 *
 * <p>云协与 IAM 是独立库，不能直读 {@code hub_user}，因此按需调用 auth-service 的
 * 内部批量接口 {@code GET /internal/v1/auth/principals:batch}，只取姓名/昵称与头像。
 * 超时 800ms/1500ms，单用户 60 秒短缓存；不可用时返回空映射，在线列表仍按用户 ID 展示。</p>
 */
@Component
public class UserProfileClient {

    private static final Logger log = LoggerFactory.getLogger(UserProfileClient.class);
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final String baseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public UserProfileClient(@Value("${fenglin.collab.auth-service-url:http://localhost:18081}") String baseUrl,
                             ObjectMapper objectMapper) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
    }

    public record Profile(String displayName, String avatarUrl) {
    }

    private record CacheEntry(Instant at, Profile profile) {
    }

    /** 批量解析展示信息；缺失或降级时返回的映射里可能不包含某些 ID。 */
    public Map<Long, Profile> profiles(long tenantId, Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Profile> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        Instant now = Instant.now();
        for (Long userId : userIds) {
            if (userId == null) {
                continue;
            }
            CacheEntry cached = cache.get(cacheKey(tenantId, userId));
            if (cached != null && cached.at().isAfter(now.minus(CACHE_TTL))) {
                result.put(userId, cached.profile());
            } else {
                missing.add(userId);
            }
        }
        if (!missing.isEmpty()) {
            Map<Long, Profile> fetched = fetch(tenantId, missing);
            fetched.forEach((userId, profile) -> {
                cache.put(cacheKey(tenantId, userId), new CacheEntry(Instant.now(), profile));
                result.put(userId, profile);
            });
        }
        return result;
    }

    private Map<Long, Profile> fetch(long tenantId, List<Long> userIds) {
        try {
            String joined = userIds.stream().map(String::valueOf)
                    .reduce((left, right) -> left + "," + right).orElse("");
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/internal/v1/auth/principals:batch?userIds="
                            + URLEncoder.encode(joined, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofMillis(1500))
                    .header("X-Tenant-Id", String.valueOf(tenantId))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("在线成员展示信息降级: auth status {}", response.statusCode());
                return Map.of();
            }
            JsonNode data = objectMapper.readTree(response.body()).path("data");
            if (!data.isArray()) {
                return Map.of();
            }
            Map<Long, Profile> profiles = new LinkedHashMap<>();
            for (JsonNode node : data) {
                long userId = node.path("user_id").asLong(0);
                String displayName = node.path("display_name").asText(null);
                String avatarUrl = node.path("avatar_url").asText(null);
                if (userId > 0 && displayName != null && !displayName.isBlank()) {
                    profiles.put(userId, new Profile(displayName, avatarUrl));
                }
            }
            return profiles;
        } catch (Exception ex) {
            log.warn("在线成员展示信息降级: {}", ex.getMessage());
            return Map.of();
        }
    }

    private String cacheKey(long tenantId, long userId) {
        return tenantId + ":" + userId;
    }
}
