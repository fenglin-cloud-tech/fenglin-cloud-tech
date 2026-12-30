package com.fenglin.cloud.cln;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.cln.service.PatientService;

import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.createPatient;
import static com.fenglin.cloud.cln.ClnTestSupport.createSlot;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static com.fenglin.cloud.cln.ClnTestSupport.postJson;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 回归缺口闭环验证（CLN 侧）：
 * 1）挂号建单/列表在查询侧 join 带回患者姓名、科室名称、医生姓名（此前只有 ID 与「 / 」占位）；
 * 2）统一搜索启动回填能把存量患者重新投递到 fl.search.document.changed.v1。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_gap_close;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url=",
        "fl.search.backfill.enabled=false"
})
@AutoConfigureMockMvc
class ClnRegistrationViewAndBackfillTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PatientService patientService;

    @Test
    void registrationCarriesPatientDepartmentAndDoctorNames() throws Exception {
        String patientId = createPatient(mockMvc, "挂号视图患者", "110105199303030033");
        String slotId = createSlot(mockMvc, LocalDate.now().plusDays(1).toString(), "AM", 5, "30");
        String registrationId = data(postJson(mockMvc, "/api/cln/registrations",
                json(Map.of("patientId", patientId, "slotId", slotId, "channel", "WINDOW",
                        "insuranceType", "URBAN_EMPLOYEE")))).path("registrationId").asText();

        MvcResult detail = mockMvc.perform(asAll(get("/api/cln/registrations/" + registrationId),
                        ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        JsonNode view = data(detail);
        assertEquals("挂号视图患者", view.path("patientName").asText());
        // 科室/医生姓名来自 cln_department 字典与号源医生名，不再返回原始 ID
        assertEquals("内科", view.path("departmentName").asText());
        assertEquals("测试医生", view.path("doctorName").asText());

        MvcResult page = mockMvc.perform(asAll(get("/api/cln/registrations")
                                .param("patientId", patientId).param("size", "5"),
                        ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        JsonNode item = data(page).path("items").get(0);
        assertEquals("挂号视图患者", item.path("patientName").asText());
        assertEquals("内科", item.path("departmentName").asText());
        assertEquals("测试医生", item.path("doctorName").asText());
    }

    @Test
    void backfillRepublishesExistingPatients() throws Exception {
        createPatient(mockMvc, "回填患者甲", "110105199404040046");
        String topic = "fl.search.document.changed.v1";
        Integer before = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                Integer.class, topic, "%cln.patient%");
        int republished = patientService.reindexAll();
        Integer after = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                Integer.class, topic, "%cln.patient%");
        assertTrue(republished >= 1, "回填应至少重投一条患者索引");
        assertTrue(after != null && before != null && after > before,
                "回填后 fl.search.document.changed.v1 事件应增加：" + before + " -> " + after);
    }

    @Test
    void idempotentReplayStillReturnsNames() throws Exception {
        String patientId = createPatient(mockMvc, "重复挂号患者", "110105199505050059");
        String slotId = createSlot(mockMvc, LocalDate.now().plusDays(2).toString(), "PM", 5, "30");
        String body = json(Map.of("patientId", patientId, "slotId", slotId, "channel", "WINDOW",
                "insuranceType", "URBAN_EMPLOYEE"));
        String key = idem();
        JsonNode first = data(mockMvc.perform(asAll(post("/api/cln/registrations")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", key), ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn());
        JsonNode replay = data(mockMvc.perform(asAll(post("/api/cln/registrations")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", key), ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn());
        assertEquals(first.path("registrationId").asText(), replay.path("registrationId").asText());
        assertEquals("内科", replay.path("departmentName").asText());
        assertEquals("测试医生", replay.path("doctorName").asText());
    }

    private JsonNode data(MvcResult result) throws Exception {
        String body = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        JsonNode root = MAPPER.readTree(body);
        assertEquals("OK", root.path("code").asText(), body);
        return root.path("data");
    }
}
