package com.fenglin.gateway.security;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OPEN-06 二期 2.1：网关写令牌授权。
 *
 * <p>写令牌不直接放行：网关把动作、方法、路径、grant/jti/switch 交给 auth 内部接口，
 * auth 校验动作目录、工单状态/窗口/审批完整性并原子消费一次，返回所需下游权限与
 * execution_id。网关不可用时写请求 503（fail-close）。</p>
 */
public class PlatformWriteGuard {

    private final WebClient webClient;
    private final Duration timeout;

    public PlatformWriteGuard(WebClient webClient, Duration timeout) {
        this.webClient = webClient;
        this.timeout = timeout;
    }

    public Mono<WriteAuthorization> authorize(long grantId, String actionCode, long operatorId,
                                              long targetTenantId, String method, String path,
                                              String requestId, String jti, String switchId, String pov) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("grant_id", grantId);
        body.put("action_code", actionCode);
        body.put("operator_id", operatorId);
        body.put("target_tenant_id", targetTenantId);
        body.put("method", method);
        body.put("path", path);
        body.put("request_id", requestId);
        body.put("jti", jti);
        body.put("switch_id", switchId);
        body.put("pov", pov);

        return webClient.post()
                .uri("/internal/v1/auth/platform-write/authorize")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(timeout)
                .map(node -> {
                    JsonNode data = node.path("data");
                    return new WriteAuthorization(
                            data.path("authorized").asBoolean(false),
                            data.hasNonNull("execution_id") ? data.path("execution_id").asLong() : null,
                            text(data, "required_permission"),
                            text(data, "message"));
                });
    }

    /** 下游非 2xx 时回填 FAILED；回填失败只记日志，不影响已经生成的响应。 */
    public Mono<Void> finalizeFailure(long executionId, String errorMessage) {
        Map<String, Object> body = Map.of(
                "result", "FAILED",
                "error_message", errorMessage == null ? "downstream failed" : errorMessage);
        return webClient.post()
                .uri(builder -> builder.path("/internal/v1/auth/platform-write/executions/{id}:finalize")
                        .build(executionId))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .toBodilessEntity()
                .timeout(timeout)
                .then();
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    public record WriteAuthorization(boolean authorized, Long executionId,
                                     String requiredPermission, String message) {
    }
}
