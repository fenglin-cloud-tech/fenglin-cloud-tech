package com.fenglin.cloud.cln;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.postJson;
import static com.fenglin.cloud.cln.ClnTestSupport.readField;
import static com.fenglin.cloud.cln.ClnTestSupport.readPath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 医保结算：重复结算拒绝、撤销冲正后可重新结算、已申报禁止撤销、申报与回款核销。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_insurance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnInsuranceSettlementTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void settlementCanBeVoidedAndResettledButNotAfterClaim() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "医保结算患者",
                "110105199001010125");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "PM", 2,
                "10");
        MvcResult registration = postJson(mockMvc, "/api/cln/registrations",
                ClnTestSupport.registrationBody(patientId, slotId));
        String chargeId = readPath(registration, "chargeId");

        MvcResult settlement = postJson(mockMvc, "/api/fin/medical/insurance/settlements",
                json(Map.of("chargeId", chargeId, "regionCode", ClnTestSupport.REGION,
                        "policyVersion", ClnTestSupport.POLICY)));
        String settlementId = readField(settlement, "settlementId");
        String fundAmount = readPath(settlement, "fundAmount");

        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements")
                                .contentType("application/json")
                                .content(json(Map.of("chargeId", chargeId, "regionCode",
                                        ClnTestSupport.REGION)))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL240211"));

        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/" + settlementId
                                + "/confirm").header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.fundAmount").value(Double.parseDouble(fundAmount)));
        mockMvc.perform(asAll(get("/api/fin/medical/charges/" + chargeId),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.insuranceAmount")
                        .value(Double.parseDouble(fundAmount)));

        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/" + settlementId
                                + "/void")
                                .contentType("application/json")
                                .content(json(Map.of("reason", "医保平台冲正")))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VOIDED"))
                .andExpect(jsonPath("$.data.voidReason").value("医保平台冲正"));
        mockMvc.perform(asAll(get("/api/fin/medical/charges/" + chargeId),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.insuranceAmount").value(0.0))
                .andExpect(jsonPath("$.data.selfPayAmount").value(10.0));

        MvcResult resettled = postJson(mockMvc, "/api/fin/medical/insurance/settlements",
                json(Map.of("chargeId", chargeId, "regionCode", ClnTestSupport.REGION,
                        "policyVersion", ClnTestSupport.POLICY)));
        String resettledId = readField(resettled, "settlementId");
        Assertions.assertNotEquals(settlementId, resettledId,
                "冲正后重新结算应生成新结算单");
        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/" + resettledId
                                + "/confirm").header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        String claimId = readField(postJson(mockMvc, "/api/fin/medical/insurance/claims",
                json(Map.of("periodStart", LocalDate.now().toString(), "periodEnd",
                        LocalDate.now().toString(), "regionCode", ClnTestSupport.REGION,
                        "settlementIds", List.of(resettledId)))), "claimId");
        mockMvc.perform(asAll(post("/api/fin/medical/insurance/claims/" + claimId + "/submit")
                        .header("Idempotency-Key", idem()), ClnTestSupport.CASHIER,
                        "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/" + resettledId
                                + "/void")
                                .contentType("application/json")
                                .content(json(Map.of("reason", "已申报后冲正")))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL240213"));
        Integer claimed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_med_settlement
                WHERE tenant_id = ? AND id = ? AND status = 'CLAIMED'
                """, Integer.class, ClnTestSupport.TENANT, resettledId);
        assertEquals(1, claimed);
    }

    @Test
    void shortfallReceiptCreatesOpenReconDifference() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "回款差异患者",
                "110105199001010133");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "AM", 2,
                "10");
        String chargeId = readPath(postJson(mockMvc, "/api/cln/registrations",
                ClnTestSupport.registrationBody(patientId, slotId)), "chargeId");
        String settlementId = readField(postJson(mockMvc,
                "/api/fin/medical/insurance/settlements",
                json(Map.of("chargeId", chargeId, "regionCode", ClnTestSupport.REGION))),
                "settlementId");
        MvcResult confirmed = mockMvc.perform(asAll(post(
                                "/api/fin/medical/insurance/settlements/" + settlementId
                                        + "/confirm").header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk()).andReturn();
        BigDecimal fund = new BigDecimal(readPath(confirmed, "fundAmount"));

        String claimId = readField(postJson(mockMvc, "/api/fin/medical/insurance/claims",
                json(Map.of("periodStart", LocalDate.now().toString(), "periodEnd",
                        LocalDate.now().toString(), "regionCode", ClnTestSupport.REGION,
                        "settlementIds", List.of(settlementId)))), "claimId");
        postJson(mockMvc, "/api/fin/medical/insurance/claims/" + claimId + "/submit", "{}");
        postJson(mockMvc, "/api/fin/medical/insurance/receipts",
                json(Map.of("claimId", claimId, "amount",
                        fund.subtract(new BigDecimal("1.00")),
                        "receivedDate", LocalDate.now().toString())));

        mockMvc.perform(asAll(get("/api/fin/medical/insurance/recon/diffs")
                        .param("claimId", claimId), ClnTestSupport.CASHIER,
                        "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].diffType").value("SHORT_PAY"))
                .andExpect(jsonPath("$.data.items[0].status").value("OPEN"));
    }
}
