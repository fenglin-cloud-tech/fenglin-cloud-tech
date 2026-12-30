package com.fenglin.cloud.cln;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.postJson;
import static com.fenglin.cloud.cln.ClnTestSupport.readId;
import static com.fenglin.cloud.cln.ClnTestSupport.readPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 门诊闭环冒烟：建档 → 挂号 → 签到 → 分诊叫号 → 接诊 → 医嘱/处方 → 病历签名 → 结束就诊
 * → 收费收款 → 医保结算 → 申报 → 回款核销。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnOutpatientFlowTest {

    private static final String USER = "u_doctor_flow";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void appRegistrationCheckInAllowedAfterRegistrationFeePaid() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "预约挂号患者",
                "110105199202020020");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "PM", 2,
                "20");
        MvcResult registration = postJson(mockMvc, "/api/cln/registrations",
                json(Map.of("patientId", patientId, "slotId", slotId, "channel", "APP",
                        "insuranceType", "URBAN_EMPLOYEE")));
        String registrationId = ClnTestSupport.readField(registration, "registrationId");
        String chargeId = ClnTestSupport.readField(registration, "chargeId");
        org.junit.jupiter.api.Assertions.assertEquals("UNPAID",
                readPath(registration, "paymentStatus"));

        mockMvc.perform(asAll(post("/api/cln/registrations/" + registrationId + "/check-in")
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.DOCTOR, "CLN_NURSE"))
                .andExpect(status().isConflict());

        mockMvc.perform(asAll(post("/api/fin/medical/charges/" + chargeId + "/pay")
                                .contentType("application/json")
                                .content(json(Map.of("payments", List.of(Map.of("method", "CASH",
                                        "amount", new java.math.BigDecimal("20"),
                                        "transactionNo", "TXN-" + chargeId)))))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        mockMvc.perform(asAll(get("/api/cln/registrations/" + registrationId),
                        ClnTestSupport.CASHIER, "CLN_REGISTRATION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.status").value("REGISTERED"));

        mockMvc.perform(asAll(post("/api/cln/registrations/" + registrationId + "/check-in")
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.DOCTOR, "CLN_NURSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING"));
    }

    @Test
    void outpatientClosedLoopFromRegistrationToInsuranceReconciliation() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "闭环患者",
                "110105199001010010");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "AM", 2,
                "10");

        MvcResult registration = postJson(mockMvc, "/api/cln/registrations",
                ClnTestSupport.registrationBody(patientId, slotId));
        String registrationId = ClnTestSupport.readField(registration, "registrationId");
        org.junit.jupiter.api.Assertions.assertEquals("REGISTERED",
                readPath(registration, "status"));
        org.junit.jupiter.api.Assertions.assertEquals("PAID",
                readPath(registration, "paymentStatus"));
        org.junit.jupiter.api.Assertions.assertFalse(readPath(registration, "chargeId").isBlank(),
                "窗口挂号应生成已收款收费单");

        MvcResult checkIn = mockMvc.perform(asAll(
                        post("/api/cln/registrations/" + registrationId + "/check-in")
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.DOCTOR, "CLN_NURSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING"))
                .andReturn();
        String visitId = readPath(checkIn, "visitId");
        String ticketId = readPath(checkIn, "queueTicketId");
        org.junit.jupiter.api.Assertions.assertFalse(ticketId.isBlank());

        mockMvc.perform(asAll(post("/api/cln/queue-tickets/" + ticketId + "/call")
                        .header("Idempotency-Key", idem()), ClnTestSupport.DOCTOR, "CLN_NURSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CALLED"));

        mockMvc.perform(asAll(post("/api/cln/visits/" + visitId + "/triage")
                                .contentType("application/json")
                                .content(json(Map.of("temperature", 37.2, "pulse", 82,
                                        "respiration", 18, "systolic", 120, "diastolic", 78,
                                        "height", 175.5, "weight", 70.2, "painScore", 1,
                                        "triageLevel", "LEVEL_3")))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.DOCTOR, "CLN_NURSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.triageLevel").value("LEVEL_3"));

        mockMvc.perform(asAll(post("/api/cln/visits")
                                .contentType("application/json")
                                .content(json(Map.of("registrationId", registrationId,
                                        "doctorId", ClnTestSupport.DOCTOR)))
                                .header("Idempotency-Key", idem()), USER, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        String labOrderId = ClnTestSupport.createOrder(mockMvc, visitId, "mci_demo_cbc", "LAB",
                "1");
        String prescriptionOrderId = ClnTestSupport.createOrder(mockMvc, visitId,
                "mci_demo_aml", "PRESCRIPTION", "1");
        for (String orderId : List.of(labOrderId, prescriptionOrderId)) {
            postJson(mockMvc, "/api/cln/orders/" + orderId + "/submit", "{}");
        }
        String documentId = ClnTestSupport.signEmr(mockMvc, visitId);
        mockMvc.perform(asAll(get("/api/cln/emr/documents/" + documentId), USER, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SIGNED"))
                .andExpect(jsonPath("$.data.signatureHash").isNotEmpty());

        String prescriptionId = jdbc.queryForObject("""
                SELECT id FROM cln_prescription WHERE tenant_id = ? AND visit_id = ?
                """, String.class, ClnTestSupport.TENANT, visitId);

        mockMvc.perform(asAll(post("/api/cln/prescriptions/" + prescriptionId + "/verify")
                        .header("Idempotency-Key", idem()), "u_pharmacist", "CLN_PHARMACIST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VERIFIED"));
        mockMvc.perform(asAll(post("/api/cln/prescriptions/" + prescriptionId + "/dispense")
                                .contentType("application/json")
                                .content(json(Map.of("warehouseId", "wh_pharmacy_01",
                                        "items", List.of(Map.of("itemId", "mci_demo_aml",
                                                "quantity", 1)))))
                                .header("Idempotency-Key", idem()),
                        "u_pharmacist", "CLN_PHARMACIST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPENSED"));

        postJson(mockMvc, "/api/cln/orders/" + labOrderId + "/execute", "{}");

        MvcResult finish = postJson(mockMvc, "/api/cln/visits/" + visitId + "/finish",
                json(Map.of("diagnosisSummary", "急性上呼吸道感染", "needFollowUp", true,
                        "followUpDays", 3)));
        String chargeId = readPath(finish, "charge", "chargeId");
        org.junit.jupiter.api.Assertions.assertEquals("FINISHED", readPath(finish, "status"));

        MvcResult charge = mockMvc.perform(asAll(get("/api/fin/medical/charges/" + chargeId),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(47.8))
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andReturn();
        String totalAmount = readPath(charge, "totalAmount");

        mockMvc.perform(asAll(post("/api/fin/medical/charges/" + chargeId + "/pay")
                                .contentType("application/json")
                                .content(json(Map.of("payments", List.of(Map.of("method", "CASH",
                                        "amount", new java.math.BigDecimal(totalAmount),
                                        "transactionNo", "TXN-" + chargeId)),
                                        "invoiceRequested", true)))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.invoice.status").value("ISSUED"));

        MvcResult preview = mockMvc.perform(asAll(
                        post("/api/fin/medical/insurance/settlements/preview")
                                .contentType("application/json")
                                .content(json(Map.of("chargeId", chargeId, "regionCode",
                                        ClnTestSupport.REGION, "policyVersion",
                                        ClnTestSupport.POLICY)))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preview").value(true))
                .andReturn();
        org.junit.jupiter.api.Assertions.assertEquals("LOCAL_RULE",
                readPath(preview, "source"));

        MvcResult settlement = postJson(mockMvc, "/api/fin/medical/insurance/settlements",
                json(Map.of("chargeId", chargeId, "visitId", visitId, "regionCode",
                        ClnTestSupport.REGION, "policyVersion", ClnTestSupport.POLICY)));
        String settlementId = ClnTestSupport.readField(settlement, "settlementId");
        MvcResult confirmed = mockMvc.perform(asAll(post("/api/fin/medical/insurance/settlements/"
                                + settlementId + "/confirm").header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andReturn();
        String fundAmount = readPath(confirmed, "fundAmount");

        String claimId = ClnTestSupport.readField(postJson(mockMvc,
                "/api/fin/medical/insurance/claims",
                json(Map.of("periodStart", LocalDate.now().toString(), "periodEnd",
                        LocalDate.now().toString(), "regionCode", ClnTestSupport.REGION,
                        "settlementIds", List.of(settlementId)))), "claimId");
        mockMvc.perform(asAll(post("/api/fin/medical/insurance/claims/" + claimId + "/submit")
                        .header("Idempotency-Key", idem()), ClnTestSupport.CASHIER,
                        "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(asAll(post("/api/fin/medical/insurance/receipts")
                                .contentType("application/json")
                                .content(json(Map.of("claimId", claimId, "amount",
                                        new java.math.BigDecimal(fundAmount), "receivedDate",
                                        LocalDate.now().toString(), "bankReference", "BANK-001")))
                                .header("Idempotency-Key", idem()),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));

        mockMvc.perform(asAll(get("/api/fin/medical/insurance/claims/" + claimId),
                        ClnTestSupport.CASHIER, "CLN_INSURANCE_OFFICER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECONCILED"));
    }
}
