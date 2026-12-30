package com.fenglin.cloud.cln;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 门诊组织字典（P3 复测）：科室以 id 或 code 归一化写入，避免号源手填 {@code D001}
 * 导致挂号列表联表查不到中文名；字典接口为号源/挂号页面提供下拉选项。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_org_dict;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url=",
        "fl.search.backfill.enabled=false"
})
@AutoConfigureMockMvc
class ClnOrgDictionaryTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void orgOptionsExposeCampusAndDepartmentNames() throws Exception {
        MvcResult result = mockMvc.perform(asAll(get("/api/cln/org/options"),
                        ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        JsonNode data = data(result);
        JsonNode campuses = data.path("campuses");
        JsonNode departments = data.path("departments");
        assertTrue(campuses.size() >= 1, "院区字典应有值");
        assertEquals("丰麟示范医院·徐汇院区", campuses.get(0).path("name").asText());
        assertTrue(departments.size() >= 1, "科室字典应有值");
        JsonNode internal = null;
        for (JsonNode item : departments) {
            if ("DEP-INT".equals(item.path("code").asText())) {
                internal = item;
            }
        }
        assertTrue(internal != null, "科室字典应包含内科：" + departments);
        assertEquals("内科", internal.path("name").asText());
    }

    @Test
    void slotAcceptsDepartmentCodeAndStoresCanonicalId() throws Exception {
        String body = slotJson("DEP-INT", "code");
        MvcResult result = mockMvc.perform(asAll(post("/api/cln/schedule-slots")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", ClnTestSupport.idem()),
                        ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andReturn();
        String text = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        assertEquals(200, result.getResponse().getStatus(), text);
        JsonNode slot = MAPPER.readTree(text).path("data");
        assertEquals("dep_internal", slot.path("departmentId").asText());
        assertEquals("内科", slot.path("departmentName").asText());
    }

    @Test
    void slotRejectsUnknownDepartmentWithReadableMessage() throws Exception {
        String body = slotJson("D001", "bogus");
        MvcResult result = mockMvc.perform(asAll(post("/api/cln/schedule-slots")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", ClnTestSupport.idem()),
                        ClnTestSupport.DOCTOR, "CLN_DOCTOR"))
                .andReturn();
        String text = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        JsonNode root = MAPPER.readTree(text);
        assertEquals(400, result.getResponse().getStatus(), text);
        assertEquals("FL210111", root.path("code").asText(), text);
        assertTrue(root.path("message").asText().contains("科室不存在"), text);
        assertTrue(root.path("message").asText().contains("D001"), text);
    }

    private String slotJson(String departmentId, String doctorSuffix) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("campusId", ClnTestSupport.CAMPUS);
        body.put("departmentId", departmentId);
        body.put("doctorId", "u_doctor_" + doctorSuffix);
        body.put("doctorName", "测试医生");
        body.put("slotDate", LocalDate.now().plusDays(3).toString());
        body.put("period", "AM");
        body.put("regType", "NORMAL");
        body.put("feeAmount", 15);
        body.put("capacity", 5);
        return MAPPER.writeValueAsString(body);
    }

    private JsonNode data(MvcResult result) throws Exception {
        String body = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        JsonNode root = MAPPER.readTree(body);
        assertEquals("OK", root.path("code").asText(), body);
        return root.path("data");
    }
}
