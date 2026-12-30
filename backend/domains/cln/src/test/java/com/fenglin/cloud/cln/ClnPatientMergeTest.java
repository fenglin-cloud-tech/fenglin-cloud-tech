package com.fenglin.cloud.cln;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Map;

import static com.fenglin.cloud.cln.ClnTestSupport.as;
import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.postJson;
import static com.fenglin.cloud.cln.ClnTestSupport.readId;
import static com.fenglin.cloud.cln.ClnTestSupport.readPath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * EMPI 一致性：一证一人查重、合并活动就诊保护、合并后主索引改指、合并回滚。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_patient;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnPatientMergeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void createWithoutIdNoSucceeds() throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", "无证件患者");
        body.put("gender", "FEMALE");
        body.put("birthDate", "1992-03-04");
        body.put("phone", "13800007777");
        body.put("insuranceType", "SELF_PAY");
        body.put("privacyConsent", true);
        String patientId = ClnTestSupport.readField(
                postJson(mockMvc, "/api/cln/patients", json(body)), "patientId");
        mockMvc.perform(asAll(get("/api/cln/patients/" + patientId), "u_data_steward",
                        "CLN_DATA_STEWARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("无证件患者"));
    }

    @Test
    void duplicateIdentityIsRejectedWithExistingPatient() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "查重患者",
                "110105200001010059");
        MvcResult duplicate = mockMvc.perform(asAll(post("/api/cln/patients")
                                .contentType("application/json")
                                .content(ClnTestSupport.patientBody("查重患者",
                                        "110105200001010059"))
                                .header("Idempotency-Key", idem()),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL210201"))
                .andReturn();
        assertEquals("FL210201", ClnTestSupport.errorCode(duplicate));
        org.junit.jupiter.api.Assertions.assertTrue(
                duplicate.getResponse().getContentAsString().contains(patientId),
                "重复建档错误必须返回已存在患者 ID");
    }

    @Test
    void mergeIsBlockedWhileVisitInProgressThenMovesClinicalData() throws Exception {
        String sourceId = ClnTestSupport.createPatient(mockMvc, "合并源患者",
                "110105197705050062");
        String targetId = ClnTestSupport.createPatient(mockMvc, "合并目标患者",
                "110105199901010075");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "AM", 2,
                "10");
        String registrationId = ClnTestSupport.register(mockMvc, sourceId, slotId);
        String visitId = ClnTestSupport.checkIn(mockMvc, registrationId);

        mockMvc.perform(asAll(post("/api/cln/patients/" + sourceId + "/merge")
                                .contentType("application/json")
                                .content(json(Map.of("targetPatientId", targetId,
                                        "reason", "重复建档", "confirmed", true)))
                                .header("Idempotency-Key", idem()),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL210203"));

        postJson(mockMvc, "/api/cln/visits",
                json(Map.of("registrationId", registrationId,
                        "doctorId", ClnTestSupport.DOCTOR)));
        ClnTestSupport.signEmr(mockMvc, visitId);
        ClnTestSupport.finishVisit(mockMvc, visitId);

        mockMvc.perform(asAll(post("/api/cln/patients/" + sourceId + "/merge")
                                .contentType("application/json")
                                .content(json(Map.of("targetPatientId", targetId,
                                        "reason", "重复建档", "confirmed", true)))
                                .header("Idempotency-Key", idem()),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourcePatientId").value(sourceId))
                .andExpect(jsonPath("$.data.targetPatientId").value(targetId))
                .andExpect(jsonPath("$.data.affected.visits").value(1));

        mockMvc.perform(asAll(get("/api/cln/patients/" + sourceId),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MERGED"))
                .andExpect(jsonPath("$.data.mergedInto").value(targetId));
        mockMvc.perform(asAll(get("/api/cln/patients/" + targetId),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        Integer movedVisits = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_visit WHERE tenant_id = ? AND patient_id = ?
                """, Integer.class, ClnTestSupport.TENANT, targetId);
        assertEquals(1, movedVisits, "合并后就诊应改指目标患者");
        Integer logCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_patient_merge_log
                WHERE tenant_id = ? AND source_patient_id = ? AND split_at IS NULL
                """, Integer.class, ClnTestSupport.TENANT, sourceId);
        assertEquals(1, logCount);
    }

    @Test
    void mergeCanBeRolledBackWithinWindow() throws Exception {
        String sourceId = ClnTestSupport.createPatient(mockMvc, "拆分源患者",
                "110105199406060083");
        String targetId = ClnTestSupport.createPatient(mockMvc, "拆分目标患者",
                "110105199001010010");
        mockMvc.perform(asAll(post("/api/cln/patients/" + sourceId + "/merge")
                                .contentType("application/json")
                                .content(json(Map.of("targetPatientId", targetId,
                                        "reason", "误合并", "confirmed", true)))
                                .header("Idempotency-Key", idem()),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk());
        mockMvc.perform(asAll(post("/api/cln/patients/" + sourceId + "/split")
                                .contentType("application/json")
                                .content(json(Map.of("reason", "误合并回滚")))
                                .header("Idempotency-Key", idem()),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk());
        mockMvc.perform(asAll(get("/api/cln/patients/" + sourceId),
                        "u_data_steward", "CLN_DATA_STEWARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void campusScopeIsEnforcedOnPatientDetail() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "院区隔离患者",
                "110105199001010117");
        mockMvc.perform(as(get("/api/cln/patients/" + patientId), "u_clerk", "CLN_REG_CLERK",
                        "cmp_other", "cln:patient:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL210401"));
        mockMvc.perform(as(get("/api/cln/patients/" + patientId), "u_clerk", "CLN_REG_CLERK",
                        ClnTestSupport.CAMPUS, "cln:patient:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.idNoMasked").isNotEmpty())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }
}
