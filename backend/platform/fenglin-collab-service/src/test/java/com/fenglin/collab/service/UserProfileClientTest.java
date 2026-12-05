package com.fenglin.collab.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * COL-21：在线成员展示信息客户端的解析、租户头与 60 秒缓存行为。
 */
class UserProfileClientTest {

    @Test
    void resolvesProfilesWithTenantHeaderAndCachesPerUser() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/auth/principals:batch", exchange -> {
            hits.incrementAndGet();
            assertThat(exchange.getRequestHeaders().getFirst("X-Tenant-Id")).isEqualTo("1001");
            String body = """
                    {"code":"0","data":[{"user_id":2001,"display_name":"张三","avatar_url":"https://cdn.example.com/x.png"}]}
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            UserProfileClient client = new UserProfileClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(), new ObjectMapper());

            Map<Long, UserProfileClient.Profile> first = client.profiles(1001, List.of(2001L));
            assertThat(first).containsEntry(2001L,
                    new UserProfileClient.Profile("张三", "https://cdn.example.com/x.png"));

            // 第二次命中 60 秒缓存，不再请求 auth-service
            Map<Long, UserProfileClient.Profile> second = client.profiles(1001, List.of(2001L));
            assertThat(second).containsKey(2001L);
            assertThat(hits).hasValue(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void degradesToEmptyWhenAuthServiceUnavailable() {
        UserProfileClient client = new UserProfileClient("http://127.0.0.1:1", new ObjectMapper());
        assertThat(client.profiles(1001, List.of(2001L))).isEmpty();
    }
}
