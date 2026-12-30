package com.fenglin.cloud.grc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 合同变更/补充、续签、终止与归档：金额调整、原合同状态、续签新合同继承关系与非法状态拦截。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_change;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcChangeRenewTerminateTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void changeRenewTerminateArchive() throws Exception {
        JsonNode changed = read(post("/api/grc/contracts/ctr_demo_006/changes"), """
                {"changeType":"SUPPLEMENT","title":"补充年度框架数量","description":"追加采购量",
                 "amountDelta":100000,"effectiveDate":"2026-12-01"}
                """);
        assertEquals(0, changed.path("amount").decimalValue()
                .compareTo(new BigDecimal("2500000.00")));

        JsonNode detail = read(get("/api/grc/contracts/ctr_demo_006"), null);
        assertEquals(3, detail.path("changes").size(), "种子 2 条 + 新增 1 条");
        assertEquals("补充协议", detail.path("changes").get(2).path("changeTypeLabel").asText());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_001/changes"), "tnt_demo", "u_grc",
                        "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"起草中变更\"}"))
                .andExpect(status().isConflict());

        JsonNode renewed = read(post("/api/grc/contracts/ctr_demo_006/renew"), """
                {"newStartDate":"2027-01-01","newEndDate":"2027-12-31","amount":2600000,
                 "remark":"核心物料年度续签"}
                """);
        assertEquals("DRAFT", renewed.path("status").asText());
        assertEquals("ctr_demo_006", renewed.path("previousContractId").asText());
        assertNotEquals("FL-CT-2025-0006", renewed.path("contractNo").asText());

        JsonNode oldDetail = read(get("/api/grc/contracts/ctr_demo_006"), null);
        assertEquals("RENEWED", oldDetail.path("contract").path("status").asText());
        assertEquals(1, oldDetail.path("renewals").size());
        assertEquals(renewed.path("id").asText(),
                oldDetail.path("renewals").get(0).path("newContractId").asText());

        JsonNode terminated = read(post("/api/grc/contracts/ctr_demo_007/terminate"),
                "{\"reason\":\"客户提前结束运维服务\"}");
        assertEquals("TERMINATED", terminated.path("status").asText());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_007/terminate"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        JsonNode archived = read(post("/api/grc/contracts/ctr_demo_007/archive"),
                "{\"remark\":\"终止后归档\"}");
        assertEquals("ARCHIVED", archived.path("status").asText());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_010/terminate"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"起草阶段\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/grc/contracts/" + renewed.path("id").asText() + "/archive"),
                        "tnt_demo", "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_grc", "TENANT_ADMIN",
                GrcTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
