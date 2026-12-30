package com.fenglin.cloud.cln;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.cln.ClnTestSupport.CAMPUS;
import static com.fenglin.cloud.cln.ClnTestSupport.CASHIER;
import static com.fenglin.cloud.cln.ClnTestSupport.POLICY;
import static com.fenglin.cloud.cln.ClnTestSupport.REGION;
import static com.fenglin.cloud.cln.ClnTestSupport.as;
import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.asScoped;
import static com.fenglin.cloud.cln.ClnTestSupport.data;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.inProgressVisit;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.paidCharge;
import static com.fenglin.cloud.cln.ClnTestSupport.readField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 退费单列表/详情与医保预结算测算：状态与时间筛选、跨租户隔离、院区越权、测算分段合计。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_read_fin;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnFinancialReadQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void refundListAndDetailExposeChargeContext() throws Exception {
        String visitId = inProgressVisit(mockMvc, "退费查询患者", "110105199008080097", "AM",
                "NORMAL");
        String chargeId = paidCharge(mockMvc, visitId);
        String refundId = readField(mockMvc.perform(asAll(
                        post("/api/fin/medical/charges/" + chargeId + "/refunds")
                                .contentType("application/json")
                                .content(json(Map.of("amount", 5, "reason", "部分退费",
                                        "refundMethod", "ORIGINAL")))
                                .header("Idempotency-Key", idem()), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"))
                .andReturn(), "refundId");

        mockMvc.perform(asAll(get("/api/fin/medical/refunds").queryParam("status", "REFUNDED")
                        .queryParam("chargeId", chargeId), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].refundId").value(refundId))
                .andExpect(jsonPath("$.data.items[0].chargeId").value(chargeId))
                .andExpect(jsonPath("$.data.items[0].visitId").value(visitId))
                .andExpect(jsonPath("$.data.items[0].amount").value(5.0));
        mockMvc.perform(asAll(get("/api/fin/medical/refunds")
                        .queryParam("status", "PENDING_APPROVAL")
                        .queryParam("chargeId", chargeId), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asAll(get("/api/fin/medical/refunds/" + refundId), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chargeId").value(chargeId))
                .andExpect(jsonPath("$.data.visitId").value(visitId))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
        // 状态枚举非法 → 400，避免静默空页
        mockMvc.perform(asAll(get("/api/fin/medical/refunds").queryParam("status", "ALL"),
                        CASHIER, "CLN_CASHIER"))
                .andExpect(status().isBadRequest());
        // 其他收费单过滤为 0
        mockMvc.perform(asAll(get("/api/fin/medical/refunds").queryParam("chargeId", "chg_none"),
                        CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void refundReadsSupportTimeFilterAndIsolation() throws Exception {
        String visitId = inProgressVisit(mockMvc, "退费隔离患者", "110105199009090107", "AM",
                "EXPERT");
        String chargeId = paidCharge(mockMvc, visitId);
        String refundId = readField(mockMvc.perform(asAll(
                        post("/api/fin/medical/charges/" + chargeId + "/refunds")
                                .contentType("application/json")
                                .content(json(Map.of("amount", 3, "reason", "时间筛选退费")))
                                .header("Idempotency-Key", idem()), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk()).andReturn(), "refundId");
        String past = Instant.now().minusSeconds(3600).toString();
        String future = Instant.now().plusSeconds(86400).toString();
        mockMvc.perform(asAll(get("/api/fin/medical/refunds").queryParam("from", past)
                        .queryParam("chargeId", chargeId), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(asAll(get("/api/fin/medical/refunds").queryParam("from", future)
                        .queryParam("chargeId", chargeId), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        // 跨租户：列表为空、详情 404
        mockMvc.perform(asScoped(get("/api/fin/medical/refunds"), "tnt_other", CASHIER,
                        "TENANT_ADMIN", CAMPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asScoped(get("/api/fin/medical/refunds/" + refundId), "tnt_other",
                        CASHIER, "TENANT_ADMIN", CAMPUS))
                .andExpect(status().isNotFound());
        // 院区越权：范围收敛为 0；未携带院区头 → 403
        mockMvc.perform(as(get("/api/fin/medical/refunds"), CASHIER, "CLN_CASHIER", "cmp_other",
                        "fin:medical:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(as(get("/api/fin/medical/refunds"), CASHIER, "CLN_CASHIER", null,
                        "fin:medical:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/medical/refunds/" + refundId), CASHIER, "CLN_CASHIER",
                        "cmp_other", "fin:medical:read"))
                .andExpect(status().isForbidden());
        // 缺 fin:medical:read → 403
        mockMvc.perform(as(get("/api/fin/medical/refunds/" + refundId), CASHIER, "CLN_CASHIER",
                        CAMPUS, "fin:medical:charge:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void settlementEstimateReturnsSegmentsRatiosAndSelfPay() throws Exception {
        String visitId = inProgressVisit(mockMvc, "医保测算患者", "110105199010100114", "PM",
                "NORMAL");
        String chargeId = paidCharge(mockMvc, visitId);
        MvcResult result = mockMvc.perform(asAll(
                        post("/api/fin/medical/settlements/estimate")
                                .contentType("application/json")
                                .content(json(Map.of("chargeId", chargeId, "regionCode", REGION,
                                        "policyVersion", POLICY))),
                        CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.estimate").value(true))
                .andExpect(jsonPath("$.data.source").value("LOCAL_RULE"))
                .andReturn();
        JsonNode estimate = data(result);
        assertEquals(0, estimate.path("totalAmount").decimalValue()
                .compareTo(new BigDecimal("35.0000")));
        assertEquals(0, estimate.path("fundAmount").decimalValue()
                .compareTo(new BigDecimal("19.2500")));
        assertEquals(0, estimate.path("selfPayAmount").decimalValue()
                .compareTo(new BigDecimal("15.7500")));
        assertEquals(0, estimate.path("selfFundAmount").decimalValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, estimate.path("reimburseRatio").decimalValue()
                .compareTo(new BigDecimal("0.55")));
        assertTrue(estimate.path("segments").size() >= 1);
        BigDecimal segmentTotal = BigDecimal.ZERO;
        for (JsonNode segment : estimate.path("segments")) {
            segmentTotal = segmentTotal.add(segment.path("amount").decimalValue());
            assertEquals(0, segment.path("fundAmount").decimalValue()
                    .compareTo(segment.path("policyAmount").decimalValue()
                            .multiply(segment.path("reimburseRatio").decimalValue())
                            .setScale(4, RoundingMode.HALF_UP)));
        }
        assertEquals(0, segmentTotal.compareTo(estimate.path("totalAmount").decimalValue()));
        // 契约路径与模块既有 /insurance 前缀别名一致
        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/estimate")
                                .contentType("application/json")
                                .content(json(Map.of("chargeId", chargeId, "regionCode", REGION,
                                        "policyVersion", POLICY))),
                        CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chargeId").value(chargeId));
        // 预测不落结算单
        mockMvc.perform(asAll(get("/api/fin/medical/insurance/settlements")
                        .queryParam("chargeId", chargeId), CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk());
    }

    @Test
    void settlementEstimateRequiresPermissionAndCharge() throws Exception {
        String visitId = inProgressVisit(mockMvc, "测算越权患者", "11010519901111012X", "NIGHT",
                "NORMAL");
        String chargeId = paidCharge(mockMvc, visitId);
        mockMvc.perform(as(post("/api/fin/medical/settlements/estimate")
                        .contentType("application/json")
                        .content(json(Map.of("chargeId", chargeId, "regionCode", REGION))),
                        CASHIER, "CLN_CASHIER", CAMPUS, "fin:medical:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(asAll(post("/api/fin/medical/settlements/estimate")
                                .contentType("application/json")
                                .content(json(Map.of("regionCode", REGION))),
                        CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isNotFound());
    }
}
