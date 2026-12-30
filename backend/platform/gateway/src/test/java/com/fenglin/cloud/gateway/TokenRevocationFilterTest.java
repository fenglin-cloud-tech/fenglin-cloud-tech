package com.fenglin.cloud.gateway;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.gateway.service.TokenRevocationFilter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌即时吊销：停用/改密后旧令牌在下一次请求即被网关拒绝。
 */
class TokenRevocationFilterTest {

    @Test
    void rejectsStaleTokenVersion() {
        TokenRevocationFilter filter = new TokenRevocationFilter((userId, version) ->
                Mono.just(version == 2), true);
        AtomicBoolean chained = new AtomicBoolean();

        MockServerWebExchange stale = exchange("u_zhangsan", "1");
        filter.filter(stale, chain(chained)).block();
        assertEquals(HttpStatus.UNAUTHORIZED, stale.getResponse().getStatusCode());
        assertFalse(chained.get());

        MockServerWebExchange current = exchange("u_zhangsan", "2");
        filter.filter(current, chain(chained)).block();
        assertTrue(chained.get());
    }

    @Test
    void failedStatusLookupIsFailClosed() {
        TokenRevocationFilter filter = new TokenRevocationFilter((userId, version) ->
                Mono.just(false), true);
        MockServerWebExchange exchange = exchange("u_zhangsan", "0");
        filter.filter(exchange, chain(new AtomicBoolean())).block();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void openPathsAndDisabledModeSkipCheck() {
        AtomicBoolean chained = new AtomicBoolean();
        TokenRevocationFilter filter = new TokenRevocationFilter((userId, version) -> {
            throw new AssertionError("开放路径不应触发状态校验");
        }, true);

        MockServerWebExchange login = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login").build());
        filter.filter(login, chain(chained)).block();
        assertTrue(chained.get());

        chained.set(false);
        TokenRevocationFilter disabled = new TokenRevocationFilter((userId, version) ->
                Mono.just(false), false);
        MockServerWebExchange any = exchange("u_zhangsan", "0");
        disabled.filter(any, chain(chained)).block();
        assertTrue(chained.get());
    }

    private static GatewayFilterChain chain(AtomicBoolean called) {
        return exchange -> {
            called.set(true);
            return Mono.empty();
        };
    }

    private static MockServerWebExchange exchange(String userId, String tokenVersion) {
        return MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/expense/reports")
                .header("X-FL-User", userId)
                .header("X-FL-Token-Version", tokenVersion)
                .build());
    }

    @SuppressWarnings("unused")
    private static void assertChained(ServerWebExchange exchange) {
        assertTrue(exchange.getResponse().getStatusCode() == null);
    }
}
