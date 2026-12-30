package com.fenglin.cloud.eam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 固定资产冒烟链路：购置入账 → 月度折旧计提 → 折旧凭证事件 → 报废处置。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamSmokeFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void purchaseDepreciationDisposalAndVoucherEvent() throws Exception {
        LocalDate today = LocalDate.now();
        YearMonth period = YearMonth.from(today);
        YearMonth nextPeriod = period.plusMonths(1);
        LocalDate purchaseDate = today.minusMonths(1);
        JsonNode asset = read(post("/api/eam/assets"), """
                {"name":"冒烟测试服务器","categoryId":"cat_demo_it","purchaseDate":"%s",
                 "originalCost":60000,"departmentId":"dept_demo_rd","departmentName":"研发中心",
                 "locationId":"loc_demo_rd"}
                """.formatted(purchaseDate));
        String assetId = asset.path("id").asText();
        assertEquals("IDLE", asset.path("status").asText());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/issue"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentName\":\"研发中心\",\"custodianName\":\"张三\"}"))
                .andExpect(status().isOk());

        JsonNode run = read(post("/api/eam/depreciation/runs"),
                "{\"period\":\"%s\",\"remark\":\"冒烟计提\"}".formatted(period));
        assertTrue(run.path("totalAmount").decimalValue().signum() > 0);
        assertTrue(run.path("assetCount").asInt() >= 21);

        Map<String, Object> event = jdbc.queryForMap(
                "SELECT payload FROM outbox_event WHERE id = ?", run.path("eventId").asText());
        JsonNode payload = MAPPER.readTree(String.valueOf(event.get("payload"))).path("payload");
        assertEquals(run.path("id").asText(), payload.path("runId").asText());
        assertEquals(period.toString(), payload.path("period").asText());
        assertEquals(0, payload.path("totalAmount").decimalValue()
                .compareTo(run.path("totalAmount").decimalValue()));

        boolean containsNewAsset = false;
        for (JsonNode line : payload.path("lines")) {
            if (assetId.equals(line.path("assetId").asText())) {
                containsNewAsset = true;
                assertEquals("660206", line.path("expenseAccountCode").asText());
            }
        }
        assertTrue(containsNewAsset, "折旧事件应包含新购置资产");

        JsonNode overview = read(get("/api/eam/overview?period=" + period), null);
        assertTrue(overview.path("totals").path("count").asInt() >= 21);
        assertEquals(0, overview.path("totals").path("monthlyDepreciation").decimalValue()
                .compareTo(run.path("totalAmount").decimalValue()));
        assertTrue(overview.path("depreciation").path("posted").asBoolean());
        assertTrue(overview.path("byStatus").size() >= 6);
        assertTrue(overview.path("byCategory").size() >= 1);
        assertTrue(overview.path("recentMovements").size() >= 1);

        JsonNode postedPreview = read(
                get("/api/eam/depreciation/preview?period=" + period), null);
        assertTrue(postedPreview.path("alreadyRun").asBoolean(), "已计提期间预览应标记已经计提");
        assertEquals(0, postedPreview.path("totalAmount").decimalValue()
                .compareTo(run.path("totalAmount").decimalValue()));
        assertEquals(run.path("assetCount").asInt(), postedPreview.path("assetCount").asInt());

        mockMvc.perform(as(post("/api/eam/assets/" + assetId + "/dispose"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disposeType\":\"SCRAP\",\"disposeDate\":\"%s\","
                                .formatted(today)
                                + "\"income\":800,\"reason\":\"冒烟报废\"}"))
                .andExpect(status().isOk());

        JsonNode detail = read(get("/api/eam/assets/" + assetId), null);
        assertEquals("DISPOSED", detail.path("asset").path("status").asText());
        assertEquals("DISPOSE",
                detail.path("timeline").get(detail.path("timeline").size() - 1)
                        .path("eventType").asText());

        JsonNode preview = read(
                get("/api/eam/depreciation/preview?period=" + nextPeriod), null);
        for (JsonNode line : preview.path("items")) {
            assertTrue(!assetId.equals(line.path("assetId").asText()), "已处置资产不再计提折旧");
        }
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
