package com.fenglin.cloud.eam;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 资产生命周期：购置入账 → 领用 → 调拨 → 借用 → 归还 → 维修 → 附属设备，并校验时间线与状态机。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamAssetLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void purchaseIssueTransferBorrowRepairAndTimeline() throws Exception {
        JsonNode asset = read(post("/api/eam/assets"), """
                {"name":"生命周期测试服务器","categoryId":"cat_demo_it","spec":"2U 机架式",
                 "purchaseDate":"2026-01-15","originalCost":12000,
                 "departmentId":"dept_demo_rd","departmentName":"研发中心",
                 "locationId":"loc_demo_rd","sourceId":"src_demo_purchase",
                 "accessories":[{"name":"导轨套件","quantity":1,"unit":"套","amount":300}]}
                """);
        String assetId = asset.path("id").asText();
        assertEquals("IDLE", asset.path("status").asText());
        assertEquals("FL-2026-0021", asset.path("assetNo").asText(), "按年度与序号自动生成资产编码");
        assertEquals(0, asset.path("originalCost").decimalValue().compareTo(new BigDecimal("12000.00")));
        assertEquals(0, asset.path("netValue").decimalValue().compareTo(new BigDecimal("12000.00")));
        assertEquals(1, asset.path("accessories").size());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/issue"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentName\":\"研发中心\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_USE"))
                .andExpect(jsonPath("$.data.custodianName").value("资产测试用户"));

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/issue"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentName\":\"研发中心\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/transfer"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\":\"dept_demo_hq\",\"departmentName\":\"集团总部\","
                                + "\"locationId\":\"loc_demo_hq\",\"reason\":\"项目组并入总部\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departmentName").value("集团总部"))
                .andExpect(jsonPath("$.data.status").value("IN_USE"));

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/return"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IDLE"))
                .andExpect(jsonPath("$.data.custodianName").doesNotExist());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/borrow"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrower\":\"上海云创科技有限公司\","
                                + "\"borrowerDepartment\":\"合作研发部\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BORROWED"));

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/return"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/give-back"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"借用归还，设备完好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IDLE"));

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/repair"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"START\",\"vendor\":\"联想服务站\",\"cost\":680}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REPAIRING"));

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/repair"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"FINISH\",\"cost\":680}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IDLE"));

        JsonNode timeline = read(get("/api/eam/assets/" + assetId + "/timeline"), null);
        List<String> types = new ArrayList<>();
        timeline.forEach(item -> types.add(item.path("eventType").asText()));
        assertEquals(List.of("PURCHASE", "ISSUE", "TRANSFER", "RETURN", "BORROW", "GIVE_BACK",
                "REPAIR_START", "REPAIR_FINISH"), types);
        assertTrue(timeline.get(2).path("counterpart").asText().contains("集团总部"),
                "调拨时间线应记录调出 → 调入部门");
        assertEquals("送修", timeline.get(6).path("eventTypeLabel").asText());

        mockMvc.perform(as(get("/api/eam/assets/" + assetId),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", "eam:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.asset.assetNo").value("FL-2026-0021"))
                .andExpect(jsonPath("$.data.timeline.length()").value(8))
                .andExpect(jsonPath("$.data.asset.accessories.length()").value(1));
    }

    @Test
    void accessoriesCanBeAddedUpdatedAndDeleted() throws Exception {
        mockMvc.perform(as(post("/api/eam/assets/ast_demo_004/accessories"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"备用遥控器\",\"quantity\":2,\"amount\":240}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("备用遥控器"))
                .andExpect(jsonPath("$.data.quantity").value(2));

        JsonNode list = read(get("/api/eam/assets/ast_demo_004/accessories"), null);
        assertEquals(2, list.size(), "种子 1 个 + 新增 1 个");

        String accessoryId = null;
        for (JsonNode item : list) {
            if ("备用遥控器".equals(item.path("name").asText())) {
                accessoryId = item.path("id").asText();
            }
        }
        assertTrue(accessoryId != null, "应能查询到新增的附属设备");

        mockMvc.perform(as(MockMvcRequestBuilders
                        .put("/api/eam/assets/ast_demo_004/accessories/" + accessoryId),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(3));

        mockMvc.perform(as(MockMvcRequestBuilders
                        .delete("/api/eam/assets/ast_demo_004/accessories/" + accessoryId),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk());

        JsonNode after = read(get("/api/eam/assets/ast_demo_004/accessories"), null);
        assertEquals(1, after.size());
    }

    @Test
    void metaOptionsExposeDictionariesForFrontend() throws Exception {
        JsonNode meta = read(get("/api/eam/meta/options"), null);
        assertEquals(5, meta.path("categories").size());
        assertEquals(3, meta.path("locations").size());
        assertEquals(3, meta.path("sources").size());
        assertEquals(2, meta.path("depreciationMethods").size());
        assertEquals(6, meta.path("assetStatuses").size());
        assertEquals(3, meta.path("disposeTypes").size());
        assertEquals(11, meta.path("eventTypes").size());
        assertEquals(4, meta.path("inventoryResults").size());
        assertEquals("AST-IT", meta.path("categories").get(0).path("code").asText());
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_eam", "TENANT_ADMIN",
                EamTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
