package com.fenglin.cloud.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.billing.service.BillService;
import com.fenglin.cloud.billing.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 按量计价全链路：定制套餐（阶梯价）→ 采集上报 → 聚合 → 账单行计价；
 * 以及套餐配额（QPS/存储/导出/事件推送）校验与幂等记账。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.billing.usage-enforcement=true",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class UsageBillingQuotaIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BillService bills;

    @Autowired
    private SubscriptionRepository subscriptions;

    @Test
    void tieredUsageIsPricedIntoBillLines() throws Exception {
        String tenantId = "tnt_metered_pricing";
        createMeteredPlan("METERED_PRICING");
        String subscriptionId = createAndActivate(tenantId, "idem-metered", "METERED_PRICING");
        SubscriptionRepository.SubscriptionRow subscription = subscriptions
                .findById(subscriptionId).orElseThrow();

        // 采集：2500 次调用（先扣 0 包含量，阶梯 1000×0.10 + 1000×0.05 + 500×0.05 = 175）
        mockMvc.perform(admin(post("/api/internal/billing/usage"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","meterCode":"api_calls",
                                 "windowStart":"2026-12-01T00:00:00Z",
                                 "records":[
                                   {"dedupKey":"metered-%s-1","quantity":"2000"},
                                   {"dedupKey":"metered-%s-2","quantity":"500"}]}
                                """.formatted(tenantId, tenantId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(2));

        // 重复上报同一 dedupKey → 幂等忽略
        mockMvc.perform(admin(post("/api/internal/billing/usage"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","meterCode":"api_calls",
                                 "windowStart":"2026-12-01T00:00:00Z",
                                 "records":[{"dedupKey":"metered-%s-1","quantity":"2000"}]}
                                """.formatted(tenantId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(1));

        // 重算账期账单：阶梯价应写入 USAGE 行
        var bill = bills.generateForPeriod(subscriptionId, subscription.currentPeriodStart(),
                subscription.currentPeriodEnd(), "test");
        BigDecimal usageAmount = jdbc.queryForObject("""
                SELECT amount FROM bill_line WHERE bill_id = ? AND line_type = 'USAGE'
                  AND item_code = 'api_calls'
                """, BigDecimal.class, bill.billId());
        assertEquals(0, new BigDecimal("175.0000").compareTo(usageAmount));
        Boolean incomplete = jdbc.queryForObject(
                "SELECT usage_incomplete FROM bill WHERE bill_id = ?", Boolean.class, bill.billId());
        assertFalse(Boolean.TRUE.equals(incomplete));
        String total = jdbc.queryForObject("SELECT total_amount FROM bill WHERE bill_id = ?",
                String.class, bill.billId());
        // 基础价 1000 + 用量 175，含 6% 税
        assertEquals(0, new BigDecimal("1245.5000").compareTo(new BigDecimal(total)));
    }

    @Test
    void quotasAreEnforcedAndConsumptionIsIdempotent() throws Exception {
        String tenantId = "tnt_metered_quota";
        createMeteredPlan("METERED_QUOTA");
        createAndActivate(tenantId, "idem-quota", "METERED_QUOTA");

        mockMvc.perform(admin(get("/api/internal/billing/tenants/" + tenantId + "/quotas")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quotas.apiQps").value("50"))
                .andExpect(jsonPath("$.data.quotas.exportRows").value("100"))
                .andExpect(jsonPath("$.data.quotas.storageGb").value("10"));

        // 导出配额：60 通过
        consume(tenantId, "exportRows", "60", "quota-export-1", 200);
        // 重放同 dedupKey 不重复累计
        consume(tenantId, "exportRows", "60", "quota-export-1", 200)
                .andExpect(jsonPath("$.data.consumed").value("0"))
                .andExpect(jsonPath("$.data.used").value("60"));
        // 再导 50 超限 → FL120703
        consume(tenantId, "exportRows", "50", "quota-export-2", 409)
                .andExpect(jsonPath("$.code").value("FL120703"));
        consume(tenantId, "exportRows", "40", "quota-export-3", 200)
                .andExpect(jsonPath("$.data.used").value("100"));

        // 存储为 gauge：当前用量 12GB 超 10GB 上限 → 拒绝；8GB 通过
        consume(tenantId, "storageGb", "12", "quota-storage-1", 409);
        consume(tenantId, "storageGb", "8", "quota-storage-2", 200);
        mockMvc.perform(admin(post("/api/internal/billing/quotas/check"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","quotaKey":"storageGb","requested":"9"}
                                """.formatted(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.used").value("8"));

        // QPS 不支持用量记账（由网关执行）
        consume(tenantId, "apiQps", "1", "quota-qps-1", 400);
    }

    private org.springframework.test.web.servlet.ResultActions consume(String tenantId, String key,
                                                                     String quantity, String dedup,
                                                                     int expectedStatus)
            throws Exception {
        return mockMvc.perform(admin(post("/api/internal/billing/quotas/consume"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","quotaKey":"%s","quantity":"%s","dedupKey":"%s"}
                                """.formatted(tenantId, key, quantity, dedup)))
                .andExpect(status().is(expectedStatus));
    }

    private void createMeteredPlan(String planCode) throws Exception {
        mockMvc.perform(admin(post("/api/admin/billing/plans"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"planCode":"%s","planName":"计量测试版","edition":"PRO",
                                 "description":"阶梯计价测试","productCode":"FL-HUB"}
                                """.formatted(planCode)))
                .andExpect(status().isOk());
        String version = """
                {"billingCycle":"YEAR","currency":"CNY","basePrice":"1000.0000",
                 "minSeats":1,"maxSeats":100,
                 "quota":{"seat":1,"seatPrice":"0.0000","apiQps":50,"storageGb":10,
                          "exportRows":100,"eventPushes":20},
                 "entitlement":{"workbench.enabled":true},
                 "meters":[
                   {"meterCode":"seat_active","includedQty":"1","overagePrice":"0.0000",
                    "aggregation":"MAX","resetPeriod":"PERIOD","enforcement":"HARD"},
                   {"meterCode":"api_calls","includedQty":"0","overagePrice":"0.2000",
                    "aggregation":"SUM","resetPeriod":"MONTH","enforcement":"HARD",
                    "tiers":[{"fromQty":"0","toQty":"1000","unitPrice":"0.10"},
                             {"fromQty":"1000","toQty":null,"unitPrice":"0.05"}]}],
                 "units":[{"unitCode":"P0-1","included":true,"addonPrice":"0.0000",
                          "defaultSeats":1}]}
                """;
        String created = mockMvc.perform(admin(post("/api/admin/billing/plans/" + planCode
                        + "/versions"))
                        .contentType(MediaType.APPLICATION_JSON).content(version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.meters[0].meterCode").value("api_calls"))
                .andExpect(jsonPath("$.data.meters[0].tiers[0].unitPrice").value("0.10"))
                .andReturn().getResponse().getContentAsString();
        int versionNo = MAPPER.readTree(created).path("data").path("version").path("version").asInt();
        mockMvc.perform(admin(post("/api/admin/billing/plans/" + planCode + "/versions/"
                        + versionNo + "/publish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.status").value("PUBLISHED"));
    }

    private String createAndActivate(String tenantId, String idempotencyKey, String planCode)
            throws Exception {
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s","planCode":"%s","trialDays":1,"seats":1,
                                 "idempotencyKey":"%s"}
                                """.formatted(tenantId, planCode, idempotencyKey)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId")
                .asText();
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId
                        + "/activate"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"试用转正\"}"))
                .andExpect(status().isOk());
        assertTrue(subscriptionId.startsWith("sub_"));
        return subscriptionId;
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "platformadmin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Tenant", "tnt_platform")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }
}
