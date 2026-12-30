package com.fenglin.cloud.eam;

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

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：资产、分类、折旧与盘点数据均按 tenant_id 过滤，跨租户访问返回 404/不可见。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void assetsAndDepreciationAreTenantScoped() throws Exception {
        JsonNode demoAssets = read(get("/api/eam/assets"), "tnt_demo");
        assertEquals(20, demoAssets.path("total").asInt());

        JsonNode secondAssets = read(get("/api/eam/assets"), "tnt_second");
        assertEquals(0, secondAssets.path("total").asInt(), "第二租户不应看到演示租户资产");

        mockMvc.perform(as(get("/api/eam/assets/ast_demo_001"), "tnt_second", "u_second",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(post("/api/eam/categories"), "tnt_second", "u_second",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AST-IT\",\"name\":\"电子设备\",\"usefulLifeMonths\":36}"))
                .andExpect(status().isOk());

        JsonNode created = read(post("/api/eam/assets"), "tnt_second", """
                {"name":"第二租户服务器","categoryId":"%s","purchaseDate":"2025-06-01",
                 "originalCost":30000}
                """.formatted(categoryIdOfSecondTenant()));
        assertEquals("FL-2025-0001", created.path("assetNo").asText(), "资产编码按租户独立编号");

        JsonNode afterCreate = read(get("/api/eam/assets"), "tnt_demo");
        assertEquals(20, afterCreate.path("total").asInt(), "演示租户资产数不受影响");

        mockMvc.perform(as(get("/api/eam/assets/" + created.path("id").asText()), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        JsonNode secondRun = read(post("/api/eam/depreciation/runs"), "tnt_second",
                "{\"period\":\"2026-12\"}");
        assertEquals(1, secondRun.path("assetCount").asInt(), "第二租户只计提自己的资产");

        JsonNode demoPreview = read(get("/api/eam/depreciation/preview?period=2026-12"), "tnt_demo");
        assertEquals(20, demoPreview.path("assetCount").asInt());
        JsonNode demoRuns = read(get("/api/eam/depreciation/runs"), "tnt_demo");
        assertEquals(1, demoRuns.path("total").asInt(), "折旧批次同样按租户隔离（仅种子批次）");
        assertEquals("2026-01", demoRuns.path("items").get(0).path("period").asText());
    }

    private String categoryIdOfSecondTenant() throws Exception {
        JsonNode categories = read(get("/api/eam/categories"), "tnt_second");
        return categories.get(0).path("id").asText();
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId) throws Exception {
        return read(builder, tenantId, null);
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId, String body) throws Exception {
        var request = as(builder, tenantId, "u_" + tenantId, "TENANT_ADMIN",
                EamTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
