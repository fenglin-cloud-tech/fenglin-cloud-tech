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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：合同、类型与相对方均按 tenant_id 过滤，跨租户访问返回 404/不可见。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contractsAndMasterDataAreTenantScoped() throws Exception {
        JsonNode demoContracts = read(get("/api/grc/contracts"), "tnt_demo", null);
        assertEquals(10, demoContracts.path("total").asInt());

        JsonNode secondContracts = read(get("/api/grc/contracts"), "tnt_second", null);
        assertEquals(0, secondContracts.path("total").asInt(), "第二租户不应看到演示租户合同");

        JsonNode secondTypes = read(get("/api/grc/types"), "tnt_second", null);
        assertEquals(0, secondTypes.size(), "第二租户不应看到演示租户合同类型");

        mockMvc.perform(as(get("/api/grc/contracts/ctr_demo_001"), "tnt_second", "u_second",
                        "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        JsonNode type = read(post("/api/grc/types"), "tnt_second", """
                {"code":"CTR-SALES","name":"销售合同","category":"SALES",
                 "defaultTermMonths":12}
                """);
        JsonNode counterparty = read(post("/api/grc/counterparties"), "tnt_second", """
                {"code":"CP-CUST-001","name":"第二租户客户","type":"CUSTOMER"}
                """);
        JsonNode created = read(post("/api/grc/contracts"), "tnt_second", """
                {"name":"第二租户销售合同","typeId":"%s","counterpartyId":"%s","amount":88000,
                 "startDate":"2026-06-01","endDate":"2027-05-31"}
                """.formatted(type.path("id").asText(), counterparty.path("id").asText()));
        assertEquals("FL-CT-2026-0001", created.path("contractNo").asText(), "合同编号按租户独立生成");
        assertEquals("第二租户客户", created.path("counterpartyName").asText());

        JsonNode demoAfter = read(get("/api/grc/contracts"), "tnt_demo", null);
        assertEquals(10, demoAfter.path("total").asInt(), "演示租户合同数不受影响");

        mockMvc.perform(as(get("/api/grc/contracts/" + created.path("id").asText()), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String tenantId, String body)
            throws Exception {
        var request = as(builder, tenantId, "u_" + tenantId, "TENANT_ADMIN",
                GrcTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
