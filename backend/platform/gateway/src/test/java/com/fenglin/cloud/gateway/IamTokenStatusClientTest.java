package com.fenglin.cloud.gateway;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.serviceauth.ServiceAuthProperties;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.gateway.service.IamTokenStatusClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 门禁 2：token-status 缓存与主动失效。
 *
 * <p>验证三件事：① 1s 缓存把「每请求调 IAM」降为「每个用户每 TTL 一次」；
 * ② 令牌版本不一致时本地直接拒绝（版本比对）；③ 吊销纪元变化后主动清缓存，
 * 停用/改密的旧令牌在 ≤1s 内被拒。任何 IAM 异常都按拒绝处理（不允许 fail-open）。</p>
 */
class IamTokenStatusClientTest {

    private HttpServer server;
    private final AtomicInteger statusCalls = new AtomicInteger();
    private final AtomicInteger epochCalls = new AtomicInteger();
    private final AtomicInteger currentVersion = new AtomicInteger(0);
    private final AtomicLong epoch = new AtomicLong(1);
    private volatile boolean failStatus;
    private volatile boolean failEpoch;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/internal/iam/token-status/epoch", exchange -> {
            epochCalls.incrementAndGet();
            if (failEpoch) {
                respond(exchange, 500, "{\"code\":\"FL100500\"}");
                return;
            }
            respond(exchange, 200, "{\"code\":\"0\",\"data\":{\"epoch\":" + epoch.get() + "}}");
        });
        server.createContext("/api/internal/iam/token-status", exchange -> {
            statusCalls.incrementAndGet();
            if (failStatus) {
                respond(exchange, 500, "{\"code\":\"FL100500\"}");
                return;
            }
            String query = exchange.getRequestURI().getQuery();
            int presented = query != null && query.contains("tokenVersion=1") ? 1 : 0;
            int version = currentVersion.get();
            boolean active = presented == version;
            respond(exchange, 200, "{\"code\":\"0\",\"data\":{\"active\":" + active
                    + ",\"tokenVersion\":" + version + ",\"passwordChangeRequired\":false}}");
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void cachesStatusWithinTtlAndSkipsIamPerRequest() {
        IamTokenStatusClient client = client(2_000);

        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());

        assertEquals(1, statusCalls.get(), "TTL 内同一用户只允许一次 IAM 调用");
        assertEquals(1, client.cachedUsers());
    }

    @Test
    void rejectsStaleTokenVersionLocallyOnceCacheHoldsNewVersion() {
        IamTokenStatusClient client = client(2_000);
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        assertEquals(1, statusCalls.get());

        // 改密/停用：账号版本升到 1，纪元变化后缓存被清空
        currentVersion.set(1);
        epoch.set(2);
        client.refreshEpoch();

        // 新令牌通过并刷新缓存（缓存里记录的当前版本 = 1）
        assertTrue(client.isTokenActive("u_zhangsan", 1).block());
        assertEquals(2, statusCalls.get());

        // 旧令牌：缓存版本比对不一致，本地直接拒绝，不再打 IAM
        assertFalse(client.isTokenActive("u_zhangsan", 0).block());
        assertEquals(2, statusCalls.get(), "版本比对在本地完成，不应再打 IAM");
    }

    @Test
    void epochChangeEvictsCacheSoRevocationTakesEffectWithinOneSecond() {
        IamTokenStatusClient client = client(2_000);
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        assertEquals(1, statusCalls.get());

        // 停用账号：版本自增 + 纪元自增
        currentVersion.set(1);
        epoch.set(2);
        client.refreshEpoch();

        assertEquals(0, client.cachedUsers(), "纪元变化必须清空本地缓存");
        assertFalse(client.isTokenActive("u_zhangsan", 0).block(), "旧令牌应在 ≤1s 内失效");
        assertEquals(2, statusCalls.get(), "缓存失效后重新向 IAM 确认");
    }

    @Test
    void ttlExpiryRefetchesAndIamFailureIsFailClosed() throws InterruptedException {
        // IAM 故障 → 拒绝（不允许 fail-open）
        failStatus = true;
        assertFalse(client(2_000).isTokenActive("u_zhangsan", 0).block());

        // TTL 到期后必须重新校验（不允许无限期缓存）
        failStatus = false;
        IamTokenStatusClient client = client(100);
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        Thread.sleep(150);
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
        assertEquals(3, statusCalls.get(), "首次失败 1 次 + TTL 到期后 2 次");

        // 纪元拉取失败不清缓存、也不影响逐请求校验
        failEpoch = true;
        client.refreshEpoch();
        assertTrue(client.isTokenActive("u_zhangsan", 0).block());
    }

    private IamTokenStatusClient client(long ttlMillis) {
        return new IamTokenStatusClient("http://127.0.0.1:" + server.getAddress().getPort(),
                new ServiceTokenService(new ServiceAuthProperties()), ttlMillis, 1_000);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
