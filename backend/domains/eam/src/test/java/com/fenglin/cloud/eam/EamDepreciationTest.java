package com.fenglin.cloud.eam;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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
 * 折旧计算：直线法与双倍余额递减法、残值率下限、月度计提、折旧明细与重复期间拦截。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_depreciation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EamDepreciationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void previewAppliesStraightLineAndDoubleDeclining() throws Exception {
        JsonNode preview = read(get("/api/eam/depreciation/preview?period=2026-10"));
        assertEquals(20, preview.path("assetCount").asInt());
        assertTrue(preview.path("totalAmount").decimalValue().signum() > 0);

        JsonNode laptop = lineOf(preview, "ast_demo_001");
        assertEquals("STRAIGHT_LINE", laptop.path("method").asText());
        assertEquals(0, laptop.path("amount").decimalValue()
                .compareTo(new BigDecimal("343.03")), "直线法：(12999 × 95%) ÷ 36");
        assertEquals(0, laptop.path("netBefore").decimalValue()
                .compareTo(new BigDecimal("12655.97")));
        assertEquals(0, laptop.path("accumulatedAfter").decimalValue()
                .compareTo(new BigDecimal("686.06")));
        assertEquals(0, laptop.path("netAfter").decimalValue()
                .compareTo(new BigDecimal("12312.94")));

        JsonNode vehicle = lineOf(preview, "ast_demo_015");
        assertEquals("DOUBLE_DECLINING", vehicle.path("method").asText());
        assertEquals(0, vehicle.path("amount").decimalValue()
                .compareTo(new BigDecimal("13741.67")), "双倍余额递减：329800 × 2 ÷ 48");
    }

    @Test
    @Order(2)
    void runPersistsDetailsAndUpdatesAssetNetValue() throws Exception {
        JsonNode run = read(post("/api/eam/depreciation/runs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"period\":\"2026-12\",\"remark\":\"十二月折旧\"}"));
        assertEquals("POSTED", run.path("status").asText());
        assertEquals(20, run.path("assetCount").asInt());
        assertTrue(run.path("eventId").asText().startsWith("evt_"));

        BigDecimal sum = BigDecimal.ZERO;
        for (JsonNode item : run.path("items")) {
            sum = sum.add(item.path("amount").decimalValue());
        }
        assertEquals(0, sum.compareTo(run.path("totalAmount").decimalValue()),
                "批次合计应等于明细合计");

        JsonNode asset = read(get("/api/eam/assets/ast_demo_001"));
        assertEquals(0, asset.path("asset").path("accumulatedDepreciation").decimalValue()
                .compareTo(new BigDecimal("686.06")));
        assertEquals(0, asset.path("asset").path("netValue").decimalValue()
                .compareTo(new BigDecimal("12312.94")));
        assertEquals("2026-12", asset.path("asset").path("lastDepreciationPeriod").asText());
        assertEquals(2, asset.path("asset").path("depreciatedMonths").asInt());

        JsonNode details = read(get("/api/eam/depreciation/details?period=2026-12&assetId=ast_demo_001"));
        assertEquals(1, details.path("total").asInt());
        assertEquals("FL-2026-0001", details.path("items").get(0).path("assetNo").asText());
        assertEquals(0, details.path("items").get(0).path("accumulatedAfter").decimalValue()
                .compareTo(new BigDecimal("686.06")));
    }

    @Test
    @Order(3)
    void duplicatePeriodIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-11\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-11\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        Matchers.containsString("2026-11 已计提折旧")));
    }

    @Test
    @Order(4)
    void depreciationStopsAtResidualValue() throws Exception {
        JsonNode asset = read(post("/api/eam/assets")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"残值下限测试设备","categoryId":"cat_demo_it","purchaseDate":"2026-01-05",
                         "originalCost":1000,"residualRate":0.05,"usefulLifeMonths":1}
                        """));
        String assetId = asset.path("id").asText();

        JsonNode run = read(post("/api/eam/depreciation/runs")
                .contentType(MediaType.APPLICATION_JSON).content("{\"period\":\"2026-09\"}"));
        JsonNode line = lineOf(run, assetId);
        assertEquals(0, line.path("amount").decimalValue()
                .compareTo(new BigDecimal("950.00")), "计提金额不得超过可折旧金额");
        assertEquals(0, line.path("netAfter").decimalValue().compareTo(new BigDecimal("50.00")),
                "净值停留在预计净残值");

        JsonNode next = read(get("/api/eam/depreciation/preview?period=2026-10"));
        assertEquals(20, next.path("assetCount").asInt(), "已提足折旧的资产不再计提");
    }

    private JsonNode lineOf(JsonNode page, String assetId) {
        for (JsonNode item : page.path("items")) {
            if (assetId.equals(item.path("assetId").asText())) {
                return item;
            }
        }
        throw new AssertionError("折旧明细缺少资产：" + assetId);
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
