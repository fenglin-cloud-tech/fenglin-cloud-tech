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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 盘点：计划与任务、盘盈登记、盘亏核销、差异处理与结束条件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_inventory;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamInventoryTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void inventoryPlanHandlesSurplusAndLossDifferences() throws Exception {
        JsonNode created = read(post("/api/eam/inventory/plans"), """
                {"name":"研发中心专项盘点","startDate":"2026-12-10","endDate":"2026-12-20",
                 "scopeDepartmentName":"研发中心","owner":"赵六",
                 "assetIds":["ast_demo_001","ast_demo_002","ast_demo_003"]}
                """);
        String planId = created.path("plan").path("id").asText();
        assertEquals("DRAFT", created.path("plan").path("status").asText());
        assertEquals(3, created.path("plan").path("taskCount").asInt());
        assertEquals(3, created.path("tasks").size());

        mockMvc.perform(as(post("/api/eam/inventory/plans/" + planId + "/start"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.status").value("IN_PROGRESS"));

        String taskFound = taskIdOf(created, "ast_demo_001");
        String taskMissing = taskIdOf(created, "ast_demo_002");
        String taskPending = taskIdOf(created, "ast_demo_003");

        mockMvc.perform(as(post("/api/eam/inventory/tasks/" + taskFound + "/check"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"FOUND\",\"actualLocationId\":\"loc_demo_rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("FOUND"))
                .andExpect(jsonPath("$.data.handled").value(true));

        mockMvc.perform(as(post("/api/eam/inventory/tasks/" + taskMissing + "/check"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"MISSING\",\"remark\":\"研发工位未找到设备\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("MISSING"))
                .andExpect(jsonPath("$.data.differenceType").value("LOSS"))
                .andExpect(jsonPath("$.data.handled").value(false));

        mockMvc.perform(as(post("/api/eam/inventory/tasks/" + taskMissing + "/check"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"FOUND\"}"))
                .andExpect(status().isConflict());

        JsonNode surplus = read(post("/api/eam/inventory/plans/" + planId + "/surplus"), """
                {"surplusName":"账外交换机","surplusSpec":"S5720-28X","surplusCategoryId":"cat_demo_it",
                 "surplusOriginalCost":8600,"actualLocationId":"loc_demo_rd","remark":"机房清理发现"}
                """);
        assertEquals("SURPLUS", surplus.path("result").asText());
        assertEquals("GAIN", surplus.path("differenceType").asText());
        String taskSurplus = surplus.path("id").asText();

        mockMvc.perform(as(post("/api/eam/inventory/plans/" + planId + "/close"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(as(post("/api/eam/inventory/plans/" + planId + "/differences"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"taskId\":\"" + taskMissing
                                + "\",\"action\":\"CONFIRM_GAIN\"}]}"))
                .andExpect(status().isUnprocessableEntity());

        JsonNode differences = read(post("/api/eam/inventory/plans/" + planId + "/differences"), """
                {"items":[{"taskId":"%s","action":"CONFIRM_LOSS","remark":"确认遗失，追责处理"},
                          {"taskId":"%s","action":"CONFIRM_GAIN","remark":"盘盈入账"}]}
                """.formatted(taskMissing, taskSurplus));
        assertEquals(2, differences.path("handledCount").asInt());
        assertEquals(1, differences.path("lossCount").asInt());
        assertEquals(1, differences.path("gainCount").asInt());
        assertEquals(2, differences.path("assetIds").size());

        mockMvc.perform(as(get("/api/eam/assets/ast_demo_002"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.asset.status").value("LOST"));

        String gainedAssetId = differences.path("assetIds").get(1).asText();
        mockMvc.perform(as(get("/api/eam/assets/" + gainedAssetId), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.asset.name").value("账外交换机"))
                .andExpect(jsonPath("$.data.asset.status").value("IDLE"))
                .andExpect(jsonPath("$.data.timeline[0].eventType").value("INVENTORY_GAIN"));

        mockMvc.perform(as(post("/api/eam/inventory/tasks/" + taskPending + "/check"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"FOUND\"}"))
                .andExpect(status().isOk());

        JsonNode closed = read(post("/api/eam/inventory/plans/" + planId + "/close"));
        assertEquals("COMPLETED", closed.path("plan").path("status").asText());
        assertEquals(4, closed.path("plan").path("taskCount").asInt());
        assertEquals(4, closed.path("plan").path("checkedCount").asInt());
        assertEquals(1, closed.path("plan").path("lossCount").asInt());
        assertEquals(1, closed.path("plan").path("gainCount").asInt());
        assertTrue(closed.path("plan").path("closedAt").asText().length() > 0);

        JsonNode plans = read(get("/api/eam/inventory/plans?status=COMPLETED"));
        assertEquals(1, plans.path("total").asInt());
    }

    private String taskIdOf(JsonNode planDetail, String assetId) {
        for (JsonNode task : planDetail.path("tasks")) {
            if (assetId.equals(task.path("assetId").asText())) {
                return task.path("id").asText();
            }
        }
        throw new AssertionError("盘点任务缺少资产：" + assetId);
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder) throws Exception {
        return read(builder, null);
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String body) throws Exception {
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
