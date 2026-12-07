package com.fenglin.tenant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import com.fenglin.tenant.service.FinanceProvisioner;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 计费域集成测试：套餐/计量/出账/重算/缴费/发票状态/导出，使用真实 PostgreSQL + 迁移与 RLS。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BillingFlowIntegrationTest {

    private static final String READ_PERMISSION = "platform:tenant:switch";
    private static final String WRITE_PERMISSION = "platform:tenant:manage";
    private static final long TENANT_ID = 9301L;
    private static final long PACKAGE_ID = 9201L;
    private static final String JDBC_URL;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    static {
        EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start();
        JDBC_URL = postgres.jdbcUrl();
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_hub")
                .defaultSchema("fenglin_hub")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> JDBC_URL + (JDBC_URL.contains("?") ? "&" : "?") + "currentSchema=fenglin_hub");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE fl_app");
    }

    @TestConfiguration
    static class TestDoublesConfig {

        @Bean
        @Primary
        FinanceProvisioner noopFinanceProvisioner() {
            return new FinanceProvisioner("http://localhost:1", "test") {
                @Override
                public void initialize(long tenantId, String tenantName) {
                }
            };
        }

        @Bean
        @Primary
        AuditSink noopAuditSink() {
            return event -> {
            };
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    TRUNCATE fenglin_hub.hub_bill_payment, fenglin_hub.hub_bill_item, fenglin_hub.hub_bill,
                             fenglin_hub.hub_metering, fenglin_hub.hub_subscription,
                             fenglin_hub.hub_package_item, fenglin_hub.hub_package, fenglin_hub.hub_tenant
                    """);
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_tenant
                        (id, code, name, status, hash_salt_enc, created_at, updated_at, deleted)
                    VALUES (%d, 'T9301', '计费测试租户', 'ACTIVE', 'test-salt', now(), now(), 0)
                    """.formatted(TENANT_ID));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_package
                        (id, code, name, status, price_month, price_year, currency, created_at, updated_at, deleted)
                    VALUES (%d, 'PRO', '专业版', 'ACTIVE', 100.00, 1000.00, 'CNY', now(), now(), 0)
                    """.formatted(PACKAGE_ID));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_package_item
                        (id, package_id, item_code, item_name, quota, unit, unit_price, created_at, updated_at, deleted)
                    VALUES (9202, %d, 'API_CALL', 'API 调用', 100, '次', 0.5000, now(), now(), 0)
                    """.formatted(PACKAGE_ID));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_subscription
                        (id, tenant_id, package_id, status, trial, auto_renew, start_at, created_at, updated_at, deleted)
                    VALUES (9401, %d, %d, 'ACTIVE', 0, 0, now(), now(), now(), 0)
                    """.formatted(TENANT_ID, PACKAGE_ID));
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_metering (id, tenant_id, metric_code, quantity, occurred_at)
                    VALUES (9501, %d, 'API_CALL', 150, now())
                    """.formatted(TENANT_ID));
        }
    }

    @Test
    void packageAndMeteringQueriesExposePricingAndUsage() {
        HttpResult packages = get("/api/hub/v1/admin/packages", Map.of("X-Permissions", READ_PERMISSION));
        assertThat(packages.status()).isEqualTo(200);
        JsonNode item = packages.body().get("data").get(0).get("items").get(0);
        assertThat(item.get("item_code").asText()).isEqualTo("API_CALL");
        assertThat(item.get("unit_price").decimalValue()).isEqualByComparingTo("0.5000");

        HttpResult metering = get("/api/hub/v1/admin/metering?tenantId=" + TENANT_ID,
                Map.of("X-Permissions", READ_PERMISSION));
        assertThat(metering.status()).isEqualTo(200);
        assertThat(metering.body().get("data").get("total").asLong()).isEqualTo(1);
        assertThat(metering.body().get("data").get("records").get(0).get("quantity").decimalValue())
                .isEqualByComparingTo("150.0000");
    }

    @Test
    void generateRecomputeAndSettleBill() throws Exception {
        String period = YearMonth.now(ZoneOffset.UTC).toString();

        HttpResult generated = generate(period, false);
        assertThat(generated.status()).isEqualTo(200);
        JsonNode bill = generated.body().get("data");
        long billId = bill.get("id").asLong();
        assertThat(bill.get("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("125.00"));
        assertThat(bill.get("status").asText()).isEqualTo("PENDING");
        assertThat(bill.get("items").size()).isEqualTo(2);
        assertThat(bill.get("invoice_status").asText()).isEqualTo("NOT_ISSUED");

        assertThat(generate(period, false).status()).isEqualTo(409);

        // 新增计量后重算，超额 100 次 * 0.5 = 50，总计 150
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO fenglin_hub.hub_metering (id, tenant_id, metric_code, quantity, occurred_at)
                    VALUES (9502, %d, 'API_CALL', 50, now())
                    """.formatted(TENANT_ID));
        }
        HttpResult recomputed = generate(period, true);
        assertThat(recomputed.status()).isEqualTo(200);
        assertThat(recomputed.body().get("data").get("amount").decimalValue())
                .isEqualByComparingTo(new BigDecimal("150.00"));

        HttpResult partial = payment(billId, new BigDecimal("50.00"));
        assertThat(partial.status()).isEqualTo(200);
        assertThat(partial.body().get("data").get("status").asText()).isEqualTo("PARTIAL");
        assertThat(partial.body().get("data").get("outstanding_amount").decimalValue())
                .isEqualByComparingTo(new BigDecimal("100.00"));

        HttpResult overpay = payment(billId, new BigDecimal("101.00"));
        assertThat(overpay.status()).isEqualTo(400);

        HttpResult settled = payment(billId, new BigDecimal("100.00"));
        assertThat(settled.status()).isEqualTo(200);
        assertThat(settled.body().get("data").get("status").asText()).isEqualTo("PAID");
        assertThat(settled.body().get("data").get("paid_at").isNull()).isFalse();
        assertThat(settled.body().get("data").get("payments").size()).isEqualTo(2);

        HttpResult invoice = post("/api/hub/v1/admin/billings/" + billId + "/invoice-status",
                Map.of("tenant_id", TENANT_ID, "invoice_status", "ISSUED"),
                Map.of("X-Permissions", WRITE_PERMISSION));
        assertThat(invoice.status()).isEqualTo(200);
        assertThat(invoice.body().get("data").get("invoice_status").asText()).isEqualTo("ISSUED");
    }

    @Test
    void paidBillCannotBeRecomputed() {
        String period = YearMonth.now(ZoneOffset.UTC).toString();
        long billId = generate(period, false).body().get("data").get("id").asLong();
        assertThat(payment(billId, new BigDecimal("125.00")).status()).isEqualTo(200);

        HttpResult recompute = generate(period, true);
        assertThat(recompute.status()).isEqualTo(409);
        assertThat(recompute.body().get("message").asText()).contains("已支付");
    }

    @Test
    void exportContainsBillingSummary() {
        String period = YearMonth.now(ZoneOffset.UTC).toString();
        String billNo = generate(period, false).body().get("data").get("bill_no").asText();

        HttpResult exported = get("/api/hub/v1/admin/billings:export?tenantId=" + TENANT_ID,
                Map.of("X-Permissions", READ_PERMISSION));
        assertThat(exported.status()).isEqualTo(200);
        assertThat(exported.raw()).contains("账单号", billNo, "125.00");
    }

    @Test
    void billingInterfacesRequirePlatformPermissions() {
        assertThat(get("/api/hub/v1/admin/packages", Map.of()).status()).isEqualTo(403);
        assertThat(get("/api/hub/v1/admin/metering?tenantId=" + TENANT_ID, Map.of()).status()).isEqualTo(403);
        assertThat(generate("2026-12", false, Map.of()).status()).isEqualTo(403);
    }

    private HttpResult generate(String period, boolean force) {
        return generate(period, force, Map.of("X-Permissions", WRITE_PERMISSION));
    }

    private HttpResult generate(String period, boolean force, Map<String, String> headers) {
        Map<String, Object> body = new HashMap<>();
        body.put("tenant_id", TENANT_ID);
        body.put("period", period);
        body.put("force", force);
        return post("/api/hub/v1/admin/billings:generate", body, headers);
    }

    private HttpResult payment(long billId, BigDecimal amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("tenant_id", TENANT_ID);
        body.put("amount", amount);
        body.put("method", "BANK_TRANSFER");
        body.put("remark", "测试缴费");
        return post("/api/hub/v1/admin/billings/" + billId + "/payments", body,
                Map.of("X-Permissions", WRITE_PERMISSION));
    }

    private HttpResult post(String path, Object body, Map<String, String> headers) {
        return exchange(HttpMethod.POST, path, body, headers);
    }

    private HttpResult get(String path, Map<String, String> headers) {
        return exchange(HttpMethod.GET, path, null, headers);
    }

    private HttpResult exchange(HttpMethod method, String path, Object body, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        headers.forEach(httpHeaders::set);
        ResponseEntity<String> response = restTemplate.exchange("http://localhost:" + port + path, method,
                new HttpEntity<>(body, httpHeaders), String.class);
        return new HttpResult(response.getStatusCode().value(), response.getBody());
    }

    private Connection ownerConnection() throws Exception {
        return DriverManager.getConnection(JDBC_URL, "postgres", "");
    }

    private record HttpResult(int status, String raw) {

        JsonNode body() {
            try {
                return MAPPER.readTree(raw);
            } catch (Exception e) {
                throw new IllegalStateException("响应不是合法 JSON: " + raw, e);
            }
        }
    }
}
