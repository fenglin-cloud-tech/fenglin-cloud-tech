package com.fenglin.cloud.eam;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 报废与处置：处置权限、状态终态、停止计提折旧与重复处置拦截。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_disposal;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamDisposalTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void disposalRequiresPermissionAndStopsDepreciation() throws Exception {
        mockMvc.perform(as(post("/api/eam/assets/ast_demo_008/dispose"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", "eam:read", "eam:asset:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disposeType\":\"SALE\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/assets/ast_demo_008/dispose"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"disposeType":"SALE","disposeDate":"2026-10-20","income":120000,
                                 "reason":"产线升级，设备对外出售"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPOSED"))
                .andExpect(jsonPath("$.data.disposeType").value("SALE"));

        mockMvc.perform(as(post("/api/eam/assets/ast_demo_008/dispose"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disposeType\":\"SCRAP\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        Matchers.containsString("已处置")));

        mockMvc.perform(as(put("/api/eam/assets/ast_demo_008"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"改名\"}"))
                .andExpect(status().isConflict());

        JsonNode preview = read(get("/api/eam/depreciation/preview?period=2026-10"));
        assertEquals(19, preview.path("assetCount").asInt(), "已处置资产不再计提折旧");
        for (JsonNode item : preview.path("items")) {
            assertTrue(!"ast_demo_008".equals(item.path("assetId").asText()),
                    "折旧明细不应包含已处置资产");
        }

        JsonNode timeline = read(get("/api/eam/assets/ast_demo_008/timeline"));
        JsonNode dispose = timeline.get(timeline.size() - 1);
        assertEquals("DISPOSE", dispose.path("eventType").asText());
        assertEquals("SALE", dispose.path("counterpart").asText());
        assertEquals("报废处置", dispose.path("eventTypeLabel").asText());
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder) throws Exception {
        String response = mockMvc.perform(as(builder, "tnt_demo", "u_eam", "TENANT_ADMIN",
                        EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
