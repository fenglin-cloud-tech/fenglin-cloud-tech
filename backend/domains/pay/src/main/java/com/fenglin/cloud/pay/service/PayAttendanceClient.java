package com.fenglin.cloud.pay.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.pay.dao.PayRepository.AttendanceRow;

/**
 * 考勤月结结果拉取：调用 HCM 内部接口获取当月每名员工的缺勤/请假/加班口径。
 *
 * <p>薪酬域不直接读取考勤库，保持业务域边界；HCM 未部署时由调用方按零口径处理，
 * 避免算薪被非核心依赖阻断。</p>
 */
@Component
class PayAttendanceClient {

    private static final Logger log = LoggerFactory.getLogger(PayAttendanceClient.class);

    record AttendanceMonth(boolean closed, List<AttendanceRow> rows) {
    }

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    PayAttendanceClient(@Value("${fl.pay.hcm.base-url:}") String baseUrl,
                        @Value("${fl.pay.hcm.timeout-millis:3000}") long timeoutMillis,
                        ObjectMapper objectMapper,
                        ServiceTokenService
                                serviceTokenService) {
        this.baseUrl = baseUrl;
        this.objectMapper = objectMapper;
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory)
                .requestInterceptor(new com.fenglin.cloud.common.serviceauth
                        .ServiceAuthInterceptor(serviceTokenService))
                .build();
    }

    AttendanceMonth fetch(String tenantId, String month) {        if (baseUrl == null || baseUrl.isBlank()) {
            throw ApiException.unprocessable("未配置考勤服务地址（fl.pay.hcm.base-url），无法同步考勤月结");
        }
        String body;
        try {
            body = restClient.get()
                    .uri(baseUrl + "/internal/hcm/attendance/payroll-summaries?month={month}", month)
                    .header("X-FL-User", "pay-attendance-sync")
                    .header("X-FL-User-Name", "b64:" + Base64.getEncoder().encodeToString(
                            "考勤同步".getBytes(StandardCharsets.UTF_8)))
                    .header("X-FL-Tenant", tenantId)
                    .header("X-FL-Roles", "HR_ADMIN")
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
        } catch (RuntimeException ex) {
            log.warn("考勤月结拉取失败 tenant={} month={}", tenantId, month, ex);
            throw ApiException.unprocessable("考勤服务调用失败，请确认 HCM 已启动：" + ex.getMessage());
        }
        try {
            JsonNode root = objectMapper.readTree(body == null ? "{}" : body);
            JsonNode data = root.path("data");
            boolean closed = data.path("closed").asBoolean(false);
            List<AttendanceRow> rows = new ArrayList<>();
            for (JsonNode node : data.path("employees")) {
                rows.add(new AttendanceRow(node.path("employeeId").asText(),
                        node.path("workDays").asInt(0), node.path("presentDays").asInt(0),
                        decimal(node, "absentDays"), decimal(node, "leaveDays"),
                        decimal(node, "unpaidLeaveDays"), decimal(node, "overtimeHours"),
                        node.path("monthClosed").asBoolean(closed)));
            }
            return new AttendanceMonth(closed, rows);
        } catch (JsonProcessingException ex) {
            throw ApiException.unprocessable("考勤月结返回解析失败：" + ex.getMessage());
        }
    }

    /**
     * 员工自助范围：按登录账号（IAM 用户）在 HCM 员工花名册中解析绑定的员工 ID。
     * 返回 null 表示 HCM 未配置或未绑定，调用方按空结果处理，绝不回退到全量数据。
     */
    String findEmployeeIdByUser(String tenantId, String userId) {
        if (baseUrl == null || baseUrl.isBlank() || userId == null || userId.isBlank()) {
            return null;
        }
        String body;
        try {
            body = restClient.get()
                    .uri(baseUrl + "/internal/hcm/employees")
                    .header("X-FL-User", "pay-self-scope")
                    .header("X-FL-User-Name", "b64:" + Base64.getEncoder().encodeToString(
                            "员工自助".getBytes(StandardCharsets.UTF_8)))
                    .header("X-FL-Tenant", tenantId)
                    .header("X-FL-Roles", "EMPLOYEE")
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
            JsonNode data = objectMapper.readTree(body == null ? "{}" : body).path("data");
            for (JsonNode node : data) {
                if (userId.equals(node.path("iamUserId").asText())) {
                    return node.path("employeeId").asText(null);
                }
            }
            return null;
        } catch (RuntimeException | IOException ex) {
            log.warn("员工自助身份解析失败 tenant={} userId={}", tenantId, userId, ex);
            return null;
        }
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? PaySupport.ZERO
                : PaySupport.money(value.decimalValue());
    }
}
