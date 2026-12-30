package com.fenglin.cloud.cln;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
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
import static com.fenglin.cloud.cln.ClnTestSupport.DOCTOR;
import static com.fenglin.cloud.cln.ClnTestSupport.as;
import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.asScoped;
import static com.fenglin.cloud.cln.ClnTestSupport.data;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.inProgressVisit;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.readField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * LIS/PACS 结果读取：按患者/就诊检索、异常值标记、报告索引、跨租户与越权。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_read_result;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnResultReadQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void lisResultsReturnAbnormalFlagsAndSupportAbnormalOnly() throws Exception {
        String visitId = inProgressVisit(mockMvc, "检验读取患者", "110105199012120135", "AM",
                "NORMAL");
        String patientId = patientOf(visitId);
        ingestLis(patientId, visitId, "SP-1001", "R-1001", true, List.of(
                lisItem("WBC", "白细胞", "18.2", "10^9/L", "3.5-9.5", "H"),
                lisItem("RBC", "红细胞", "4.8", "10^12/L", "4.3-5.8", "N")));
        MvcResult page = mockMvc.perform(asAll(get("/api/cln/lis/results")
                        .queryParam("patientId", patientId).queryParam("visitId", visitId),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].abnormalCount").value(1))
                .andExpect(jsonPath("$.data.items[0].criticalFlag").value(true))
                .andExpect(jsonPath("$.data.items[0].items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].items[0].abnormalFlag").value("H"))
                .andReturn();
        String resultId = data(page).path("items").get(0).path("resultId").asText();
        mockMvc.perform(asAll(get("/api/cln/lis/results/" + resultId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resultNo").value("R-1001"))
                .andExpect(jsonPath("$.data.abnormalCount").value(1));

        ingestLis(patientId, visitId, "SP-1002", "R-1002", false, List.of(
                lisItem("CRP", "C 反应蛋白", "2.1", "mg/L", "0-5", "N")));
        mockMvc.perform(asAll(get("/api/cln/lis/results").queryParam("visitId", visitId),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(asAll(get("/api/cln/lis/results").queryParam("visitId", visitId)
                        .queryParam("abnormalOnly", "true"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].resultNo").value("R-1001"));
        // 缺少患者与就诊 → 400
        mockMvc.perform(asAll(get("/api/cln/lis/results"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lisResultsAreTenantIsolatedAndScopeGuarded() throws Exception {
        String visitId = inProgressVisit(mockMvc, "检验隔离患者", "110105199001010029", "AM",
                "EXPERT");
        String patientId = patientOf(visitId);
        String resultId = ingestLis(patientId, visitId, "SP-2001", "R-2001", false,
                List.of(lisItem("GLU", "血糖", "5.1", "mmol/L", "3.9-6.1", "N")));
        mockMvc.perform(asScoped(get("/api/cln/lis/results").queryParam("visitId", visitId),
                        "tnt_other", DOCTOR, "TENANT_ADMIN", CAMPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asScoped(get("/api/cln/lis/results/" + resultId), "tnt_other", DOCTOR,
                        "TENANT_ADMIN", CAMPUS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/cln/lis/results").queryParam("visitId", visitId), DOCTOR,
                        "CLN_DOCTOR", "cmp_other", "cln:lis:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(as(get("/api/cln/lis/results").queryParam("visitId", visitId), DOCTOR,
                        "CLN_DOCTOR", null, "cln:lis:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/cln/lis/results").queryParam("visitId", visitId), CASHIER,
                        "CLN_CASHIER", CAMPUS, "cln:order:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pacsReportIndexIsQueryableByPatientAndVisit() throws Exception {
        String visitId = inProgressVisit(mockMvc, "影像读取患者", "110105199002020034", "PM",
                "NORMAL");
        String patientId = patientOf(visitId);
        String uid = "1.2.840.113619.2.55.3." + System.nanoTime();
        mockMvc.perform(asAll(post("/api/cln/pacs/studies").contentType("application/json")
                        .content(json(Map.of("studyInstanceUid", uid, "visitId", visitId,
                                "modality", "CT", "studyAt",
                                Instant.now().toString())))
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(false));
        MvcResult created = mockMvc.perform(asAll(post("/api/cln/pacs/reports")
                        .contentType("application/json")
                        .content(json(Map.of("studyInstanceUid", uid, "visitId", visitId,
                                "reportVersion", 1, "conclusion", "双肺纹理增粗，未见明确实变",
                                "reportUrl", "https://pacs.example/report/" + uid,
                                "releasedAt", Instant.now().toString())))
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        String reportId = readField(created, "resultId");
        mockMvc.perform(asAll(get("/api/cln/pacs/reports").queryParam("patientId", patientId)
                        .queryParam("visitId", visitId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].reportId").value(reportId))
                .andExpect(jsonPath("$.data.items[0].studyInstanceUid").value(uid))
                .andExpect(jsonPath("$.data.items[0].modality").value("CT"))
                .andExpect(jsonPath("$.data.items[0].patientId").value(patientId));
        mockMvc.perform(asAll(get("/api/cln/pacs/reports/" + reportId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportVersion").value(1))
                .andExpect(jsonPath("$.data.conclusion").isNotEmpty());
        mockMvc.perform(asScoped(get("/api/cln/pacs/reports").queryParam("visitId", visitId),
                        "tnt_other", DOCTOR, "TENANT_ADMIN", CAMPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(as(get("/api/cln/pacs/reports").queryParam("visitId", visitId), DOCTOR,
                        "CLN_DOCTOR", CAMPUS, "cln:lis:read"))
                .andExpect(status().isForbidden());
    }

    private String patientOf(String visitId) throws Exception {
        MvcResult detail = mockMvc.perform(asAll(get("/api/cln/visits/" + visitId), DOCTOR,
                "CLN_DOCTOR")).andExpect(status().isOk()).andReturn();
        return readField(detail, "patientId");
    }

    private String ingestLis(String patientId, String visitId, String specimenNo, String resultNo,
                             boolean critical, List<Map<String, Object>> items) throws Exception {
        MvcResult result = mockMvc.perform(asAll(post("/api/cln/lis/results")
                        .contentType("application/json")
                        .content(json(Map.of("specimenNo", specimenNo, "resultNo", resultNo,
                                "patientId", patientId, "visitId", visitId,
                                "criticalFlag", critical, "items", items)))
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(true)).andReturn();
        assertTrue(readField(result, "resultId").startsWith("lrs_"));
        return readField(result, "resultId");
    }

    private Map<String, Object> lisItem(String code, String name, String value, String unit,
                                        String refRange, String flag) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("name", name);
        item.put("value", value);
        item.put("unit", unit);
        item.put("refRange", refRange);
        item.put("abnormalFlag", flag);
        return item;
    }

    @Test
    void lisItemsAppearInJsonResponse() throws Exception {
        String visitId = inProgressVisit(mockMvc, "检验条目患者", "11010519900303004X", "NIGHT",
                "NORMAL");
        String patientId = patientOf(visitId);
        ingestLis(patientId, visitId, "SP-3001", "R-3001", false, List.of(
                lisItem("K", "血钾", "3.1", "mmol/L", "3.5-5.3", "L")));
        MvcResult page = mockMvc.perform(asAll(get("/api/cln/lis/results")
                        .queryParam("visitId", visitId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        JsonNode items = data(page).path("items").get(0).path("items");
        assertEquals(1, items.size());
        assertEquals("K", items.get(0).path("code").asText());
        assertEquals("L", items.get(0).path("abnormalFlag").asText());
        assertEquals(1, data(page).path("items").get(0).path("abnormalCount").asInt());
    }
}
