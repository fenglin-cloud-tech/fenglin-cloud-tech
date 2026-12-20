package com.fenglin.cloud.cln;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Map;

import static com.fenglin.cloud.cln.ClnTestSupport.as;
import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.asTenant;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 越权访问：缺权限 403、跨院区 403、跨租户隔离、非接诊医生签名 403、缺幂等键 400。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnPermissionScopeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void patientCreateRequiresPermissionAndIdempotencyKey() throws Exception {
        mockMvc.perform(as(post("/api/cln/patients")
                                .contentType("application/json")
                                .content(ClnTestSupport.patientBody("越权患者",
                                        "110105199001010168"))
                                .header("Idempotency-Key", idem()),
                        "u_clerk", "CLN_REG_CLERK", ClnTestSupport.CAMPUS,
                        "cln:registration:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/cln/patients")
                                .contentType("application/json")
                                .content(ClnTestSupport.patientBody("缺幂等键患者",
                                        "110105199001010176")),
                        "u_data_steward", "CLN_DATA_STEWARD", ClnTestSupport.CAMPUS,
                        "cln:patient:create"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }

    @Test
    void crossCampusRegistrationAndCheckInAreRejected() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "跨院区患者",
                "110105199001010184");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "AM", 2,
                "10");

        mockMvc.perform(as(post("/api/cln/registrations")
                                .contentType("application/json")
                                .content(ClnTestSupport.registrationBody(patientId, slotId))
                                .header("Idempotency-Key", idem()),
                        "u_clerk_other", "CLN_REG_CLERK", "cmp_other",
                        "cln:registration:create"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL210411"));

        MvcResult allowed = mockMvc.perform(as(post("/api/cln/registrations")
                                .contentType("application/json")
                                .content(ClnTestSupport.registrationBody(patientId, slotId))
                                .header("Idempotency-Key", idem()),
                        "u_clerk", "CLN_REG_CLERK", ClnTestSupport.CAMPUS,
                        "cln:registration:create"))
                .andExpect(status().isOk()).andReturn();
        String registrationId = ClnTestSupport.readField(allowed, "registrationId");

        mockMvc.perform(as(post("/api/cln/registrations/" + registrationId + "/check-in")
                                .header("Idempotency-Key", idem()),
                        "u_nurse_other", "CLN_NURSE", "cmp_other", "cln:visit:checkin"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL210421"));
    }

    @Test
    void otherDoctorCannotSignEmr() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "签名越权患者",
                "110105199001010192");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "PM", 2,
                "10");
        String registrationId = ClnTestSupport.register(mockMvc, patientId, slotId);
        String visitId = ClnTestSupport.checkIn(mockMvc, registrationId);
        ClnTestSupport.startVisit(mockMvc, registrationId);
        String documentId = ClnTestSupport.readField(ClnTestSupport.postJson(mockMvc,
                "/api/cln/emr/documents", ClnTestSupport.emrBody(visitId)), "documentId");
        mockMvc.perform(as(post("/api/cln/emr/documents/" + documentId + "/sign")
                                .contentType("application/json").content("{\"confirm\":true}")
                                .header("Idempotency-Key", idem()),
                        "u_doctor_other", "CLN_DOCTOR", ClnTestSupport.CAMPUS, "cln:emr:sign"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL210431"));
    }

    @Test
    void tenantIsolationOnPatientList() throws Exception {
        ClnTestSupport.createPatient(mockMvc, "租户隔离患者", "110105199001010205");
        mockMvc.perform(asTenant(get("/api/cln/patients"), "tnt_other", "u_admin", "TENANT_ADMIN",
                        ClnTestSupport.CAMPUS, "cln:patient:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asAll(get("/api/cln/patients"), "u_admin", "TENANT_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThan(0)));
    }
}
