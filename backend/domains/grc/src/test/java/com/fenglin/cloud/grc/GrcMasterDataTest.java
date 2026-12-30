package com.fenglin.cloud.grc;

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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 合同主数据：5 类合同类型、6 条条款、3 套模板、5 个相对方，以及新增/修改与模板条款组合。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_master;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcMasterDataTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedAndMaintainMasterData() throws Exception {
        JsonNode types = read(get("/api/grc/types"), null);
        assertEquals(5, types.size());
        assertEquals("CTR-SALES", types.get(0).path("code").asText());

        JsonNode clauses = read(get("/api/grc/clauses"), null);
        assertEquals(6, clauses.size());

        JsonNode templates = read(get("/api/grc/templates"), null);
        assertEquals(3, templates.size());
        JsonNode salesTemplate = read(get("/api/grc/templates/tpl_sales"), null);
        assertEquals("TPL-SALES-STD", salesTemplate.path("code").asText());
        assertEquals(4, salesTemplate.path("clauses").size());
        assertEquals("CLA-PAYMENT", salesTemplate.path("clauses").get(0).path("code").asText());

        JsonNode counterparties = read(get("/api/grc/counterparties"), null);
        assertEquals(5, counterparties.size());

        JsonNode meta = read(get("/api/grc/meta/options"), null);
        assertEquals(5, meta.path("types").size());
        assertEquals(5, meta.path("counterparties").size());
        assertEquals(8, meta.path("contractStatuses").size());
        assertEquals(2, meta.path("changeTypes").size());
        assertEquals(2, meta.path("signTypes").size());
        assertEquals(3, meta.path("reminderTypes").size());
        assertEquals(4, meta.path("currencies").size());

        JsonNode type = read(post("/api/grc/types"), """
                {"code":"CTR-CONSULT","name":"咨询合同","category":"SERVICE",
                 "defaultTermMonths":6,"description":"管理咨询"}
                """);
        assertEquals("服务类", type.path("categoryLabel").asText());

        JsonNode clause = read(post("/api/grc/clauses"), """
                {"code":"CLA-AUDIT","name":"审计配合条款","category":"OTHER",
                 "riskLevel":"LOW","content":"双方应配合完成年度审计。"}
                """);
        assertEquals("低风险", clause.path("riskLevelLabel").asText());

        JsonNode template = read(post("/api/grc/templates"), """
                {"code":"TPL-CONSULT","name":"咨询合同模板","typeId":"%s","version":"V1.0",
                 "content":"咨询合同标准文本","clauseIds":["cla_payment","%s"]}
                """.formatted(type.path("id").asText(), clause.path("id").asText()));
        assertEquals(2, template.path("clauses").size());

        JsonNode updated = read(put("/api/grc/counterparties/cp_demo_customer_a"), """
                {"contact":"钱经理","phone":"021-58887777"}
                """);
        assertEquals("钱经理", updated.path("contact").asText());

        JsonNode updatedTemplate = read(put("/api/grc/templates/" + template.path("id").asText()),
                """
                {"name":"咨询合同模板（修订）","version":"V1.1",
                 "clauseIds":["cla_payment","cla_liability","cla_confidentiality"]}
                """);
        assertEquals("V1.1", updatedTemplate.path("version").asText());
        assertEquals(3, updatedTemplate.path("clauses").size());

        JsonNode updatedClause = read(put("/api/grc/clauses/" + clause.path("id").asText()),
                "{\"riskLevel\":\"HIGH\"}");
        assertEquals("高风险", updatedClause.path("riskLevelLabel").asText());
        assertTrue(read(get("/api/grc/clauses?category=OTHER"), null).size() >= 1);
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
