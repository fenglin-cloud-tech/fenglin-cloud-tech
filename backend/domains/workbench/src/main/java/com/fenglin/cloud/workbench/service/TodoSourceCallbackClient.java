package com.fenglin.cloud.workbench.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.workbench.dao.TodoProjectionRepository.TodoRow;

/**
 * 完成类动作必须回调源域（POST /api/internal/{domain}/todo-actions）：
 * 源域确认后才落 DONE，源域不可用返回 424，本地状态不变，避免“工作台已办、单据未审批”。
 *
 * <p>测试/本地可通过 {@code fl.workbench.todo-callback.mode=stub} 使用桩实现；
 * 生产必须为 http，并按 {@code fl.workbench.source-domains.{appId}=http://host:port} 配置源域地址。</p>
 */
@Component
public class TodoSourceCallbackClient {

    private static final Logger log = LoggerFactory.getLogger(TodoSourceCallbackClient.class);

    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final ServiceTokenService serviceTokenService;
    private final String mode;
    private final boolean stubFail;
    private final long timeoutMillis;

    public TodoSourceCallbackClient(Environment environment, ObjectMapper objectMapper,
                                    ServiceTokenService serviceTokenService,
                                    @Value("${fl.workbench.todo-callback.mode:http}") String mode,
                                    @Value("${fl.workbench.todo-callback.stub-fail:false}")
                                    boolean stubFail,
                                    @Value("${fl.workbench.todo-callback.timeout-ms:3000}")
                                    long timeoutMillis) {
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.serviceTokenService = serviceTokenService;
        this.mode = mode == null ? "http" : mode.trim().toLowerCase();
        this.stubFail = stubFail;
        this.timeoutMillis = Math.max(500, timeoutMillis);
    }

    /**
     * 处理相关数据，入参依次为待办、action 入参、说明、resolution 入参。
     *
     * @param todo 待办
     *
     * @param action action 入参
     *
     * @param comment 说明
     *
     * @param resolution resolution 入参
     *
     * @return 相关数据
     */
    public Result complete(TodoRow todo, String action, String comment, Map<String, Object> resolution) {
        if ("stub".equals(mode)) {
            return stubFail
                    ? new Result(false, "STUB_FAILED", todo.version(), "桩回调模拟源域不可用")
                    : new Result(true, "APPROVED", todo.version() + 1, "stub");
        }
        String baseUrl = sourceBaseUrl(todo.sourceAppId());
        if (baseUrl == null || baseUrl.isBlank()) {
            return new Result(false, "UNCONFIGURED", todo.version(),
                    "源域地址未配置：" + todo.sourceAppId());
        }
        String domain = todo.sourceAppId() != null && todo.sourceAppId().startsWith("fl-")
                ? todo.sourceAppId().substring(3) : todo.sourceAppId();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("todoId", todo.id());
        payload.put("businessId", todo.businessId());
        payload.put("businessNo", todo.businessNo());
        payload.put("sourceAppId", todo.sourceAppId());
        payload.put("action", action == null ? "COMPLETE" : action);
        payload.put("operator", TenantContext.userId());
        payload.put("comment", comment);
        payload.put("resolution", resolution == null ? Map.of() : resolution);
        payload.put("version", todo.version());
        try {
            Duration timeout = Duration.ofMillis(timeoutMillis);
            HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(timeout);
            RestClient client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                    .requestInterceptor(new ServiceAuthInterceptor(serviceTokenService)).build();
            JsonNode body = client.post()
                    .uri("/api/internal/{domain}/todo-actions", domain)
                    .header("X-FL-Tenant", todo.tenantId())
                    .header("X-FL-User", TenantContext.userId() == null ? "service" : TenantContext.userId())
                    .header("Content-Type", "application/json")
                    .body(objectMapper.writeValueAsString(payload))
                    .retrieve().body(JsonNode.class);
            JsonNode data = body == null ? null : body.path("data");
            String status = data == null ? "OK" : data.path("status").asText("OK");
            long businessVersion = data == null ? todo.version() : data.path("businessVersion")
                    .asLong(todo.version());
            return new Result(true, status, businessVersion, null);
        } catch (JsonProcessingException ex) {
            log.warn("源域动作回调失败：appId={}, todoId={}, error={}", todo.sourceAppId(), todo.id(), ex.toString());
            return new Result(false, "UNAVAILABLE", todo.version(), ex.getMessage());
        }
    }

    private String sourceBaseUrl(String appId) {
        if (appId == null || appId.isBlank()) {
            return null;
        }
        String value = environment.getProperty("fl.workbench.source-domains." + appId);
        if (value == null || value.isBlank()) {
            value = environment.getProperty("fl.workbench.source-domains." + appId.replace("-", ""));
        }
        return value;
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Result(boolean ok, String status, long businessVersion, String message) {
    }
}
