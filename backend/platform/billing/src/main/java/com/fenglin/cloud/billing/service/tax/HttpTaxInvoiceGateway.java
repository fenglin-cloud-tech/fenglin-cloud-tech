package com.fenglin.cloud.billing.service.tax;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.billing.config.BillingProperties;
import com.fenglin.cloud.billing.service.BillingErrors;
import com.fenglin.cloud.common.api.ApiException;

/**
 * HTTP 税控网关适配（可替换）：POST /api/tax/invoices 开蓝票、/api/tax/invoices/red 红冲，
 * 请求头 X-FL-App-Id + X-FL-Sign（HMAC-SHA256(appId + body)）。
 *
 * <p>外部税控厂商协议差异由该适配层吸收；未配置 base-url/app-id/secret 时
 * {@link #configured()} 为 false，计费侧降级为人工录入票号，不阻断账单与收款。</p>
 */
@Component
@ConditionalOnProperty(name = "fl.billing.tax.provider", havingValue = "HTTP")
public class HttpTaxInvoiceGateway implements TaxInvoiceGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpTaxInvoiceGateway.class);

    private final BillingProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RestClient restClient;

    public HttpTaxInvoiceGateway(BillingProperties properties, ObjectMapper objectMapper,
                                 Clock clock) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        String baseUrl = properties.getTax().getBaseUrl();
        this.restClient = baseUrl == null || baseUrl.isBlank() ? null
                : RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public String provider() {
        return "HTTP";
    }

    @Override
    public boolean configured() {
        BillingProperties.Tax tax = properties.getTax();
        return restClient != null && notBlank(tax.getAppId()) && notBlank(tax.getSecret());
    }

    @Override
    public Result issue(Request request) {
        Map<String, Object> body = body(request);
        body.put("action", "ISSUE");
        return call("/api/tax/invoices", body);
    }

    @Override
    public Result redFlush(Request request) {
        Map<String, Object> body = body(request);
        body.put("action", "RED_FLUSH");
        body.put("originalInvoiceNo", request.originalInvoiceNo());
        body.put("originalInvoiceCode", request.originalInvoiceCode());
        return call("/api/tax/invoices/red", body);
    }

    private Result call(String path, Map<String, Object> body) {
        if (!configured()) {
            throw BillingErrors.gatewayUnavailable("税控接口未配置，请人工录入票号");
        }
        try {
            String json = objectMapper.writeValueAsString(body);
            JsonNode response = restClient.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-FL-App-Id", properties.getTax().getAppId())
                    .header("X-FL-Sign", sign(json))
                    .body(json)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode data = response == null ? null : response.path("data");
            if (data == null || data.path("invoiceNo").asText("").isBlank()) {
                throw BillingErrors.gatewayUnavailable("税控接口未返回票号");
            }
            return new Result(data.path("invoiceNo").asText(),
                    data.path("invoiceCode").asText(null),
                    data.path("taxControlNo").asText(null),
                    data.path("fileRef").asText(null),
                    data.hasNonNull("issuedAt") ? Instant.parse(data.path("issuedAt").asText())
                            : Instant.now(clock));
        } catch (ApiException ex) {
            throw ex;
        } catch (JsonProcessingException | RuntimeException ex) {
            log.warn("税控接口调用失败：{}", ex.getMessage());
            throw BillingErrors.gatewayUnavailable("税控接口调用失败：" + ex.getMessage());
        }
    }

    private Map<String, Object> body(Request request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("invoiceId", request.invoiceId());
        body.put("tenantId", request.tenantId());
        body.put("invoiceType", request.invoiceType());
        body.put("title", request.title());
        body.put("taxNo", request.taxNo());
        body.put("amount", request.amount().toPlainString());
        body.put("taxAmount", request.taxAmount().toPlainString());
        body.put("totalAmount", request.totalAmount().toPlainString());
        body.put("remark", request.remark());
        body.put("sellerTaxNo", properties.getTax().getSellerTaxNo());
        return body;
    }

    private String sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getTax().getSecret()
                    .getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(
                    (properties.getTax().getAppId() + body).getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw BillingErrors.gatewayUnavailable("税控签名失败");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
