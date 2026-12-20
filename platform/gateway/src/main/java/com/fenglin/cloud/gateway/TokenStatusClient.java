package com.fenglin.cloud.gateway;

import reactor.core.publisher.Mono;

/**
 * 令牌即时吊销校验客户端：由网关在认证后查询 IAM 的 token-status。
 * 抽成接口便于单测替换为内存桩。
 */
public interface TokenStatusClient {

    /**
     * @param userId       令牌主体
     * @param tokenVersion 令牌中的 tv 声明
     * @return true 表示账号有效且令牌版本匹配
     */
    Mono<Boolean> isTokenActive(String userId, int tokenVersion);
}
