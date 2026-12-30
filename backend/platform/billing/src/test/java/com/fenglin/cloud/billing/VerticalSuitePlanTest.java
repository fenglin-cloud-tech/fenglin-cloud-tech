package com.fenglin.cloud.billing;

import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 行业垂直单元套餐覆盖（V5 种子）：旗舰版默认包含、专业版按套件加购、
 * 基础版未覆盖时 FL110601、套餐外单元加购被 FL120602 拦截。
 */
@SpringBootTest(properties = {
        "fl.billing.scheduler-enabled=false",
        "fl.audit.base-url=",
        "fl.events.transport=logging"
})
@AutoConfigureMockMvc
class VerticalSuitePlanTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final List<String> VERTICAL_UNITS = List.of(
            "CLN-V01", "CLN-V02a", "CLN-V02b", "CLN-V03", "FIN-V01a", "FIN-V01b",
            "EDU-ADM", "EDU-STU", "EDU-ACA", "EDU-FEE",
            "SCM-TMS-01", "SCM-TMS-02", "SCM-TMS-03", "SCM-TMS-04");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedsVerticalUnitsIntoPlanMatrix() {
        String placeholders = placeholders();
        assertEquals(14, count("SELECT COUNT(*) FROM plan_unit WHERE plan_code = 'PRO'"
                + " AND version = 1 AND unit_code IN (" + placeholders + ")",
                VERTICAL_UNITS.toArray()));
        assertEquals(14, count("SELECT COUNT(*) FROM plan_unit WHERE plan_code = 'PRO'"
                + " AND version = 1 AND included = FALSE AND addon_price > 0"
                + " AND unit_code IN (" + placeholders + ")", VERTICAL_UNITS.toArray()));
        assertEquals(14, count("SELECT COUNT(*) FROM plan_unit WHERE plan_code = 'ULTIMATE'"
                + " AND version = 1 AND included = TRUE AND unit_code IN (" + placeholders + ")",
                VERTICAL_UNITS.toArray()));
        // 基础版不提供垂直单元：必选单元未覆盖时必须走加购或升级
        assertEquals(0, count("SELECT COUNT(*) FROM plan_unit WHERE plan_code = 'BASIC'"
                + " AND version = 1 AND unit_code IN (" + placeholders + ")",
                VERTICAL_UNITS.toArray()));
    }

    @Test
    void proPlanCoversHealthcareSuiteThroughAddons() throws Exception {
        String body = """
                {"tenantId":"tnt_vert_pro","planCode":"PRO","seats":500,
                 "requiredUnits":["CLN-V01","CLN-V02a","CLN-V02b","CLN-V03","FIN-V01a","FIN-V01b"],
                 "idempotencyKey":"idem-vert-pro-1"}
                """;
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-vert-pro-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = MAPPER.readTree(response).path("data").path("subscriptionId").asText();
        assertEquals(6, count("""
                SELECT COUNT(*) FROM subscription_item
                 WHERE subscription_id = ? AND item_type = 'UNIT'
                """, subscriptionId));
    }

    @Test
    void basicPlanRejectsUncoveredSuiteUnits() throws Exception {
        String body = """
                {"tenantId":"tnt_vert_basic_missing","planCode":"BASIC","seats":50,
                 "requiredUnits":["EDU-ADM","EDU-STU","EDU-ACA","EDU-FEE"],
                 "idempotencyKey":"idem-vert-basic-1"}
                """;
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", "idem-vert-basic-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL110601"));
    }

    @Test
    void rejectsAddonOutsidePlanMatrix() throws Exception {
        String subscriptionId = create("tnt_vert_addon_scope", "BASIC", 50, "idem-vert-scope-1");
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/items"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itemType":"UNIT","itemCode":"CLN-V01","action":"ADD",
                                 "reason":"尝试加购套餐外单元"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120602"));
    }

    @Test
    void rejectsAddonForIncludedUltimateUnit() throws Exception {
        String subscriptionId = create("tnt_vert_addon_included", "ULTIMATE", 2000,
                "idem-vert-included-1");
        mockMvc.perform(admin(post("/api/admin/billing/subscriptions/" + subscriptionId + "/items"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itemType":"UNIT","itemCode":"SCM-TMS-01","action":"ADD",
                                 "reason":"旗舰版已包含，重复加购应被拦截"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL120602"));
    }

    private String create(String tenantId, String plan, int seats, String key) throws Exception {
        String body = """
                {"tenantId":"%s","planCode":"%s","seats":%d,"idempotencyKey":"%s"}
                """.formatted(tenantId, plan, seats, key);
        String response = mockMvc.perform(admin(post("/api/admin/billing/subscriptions"))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response).path("data").path("subscriptionId").asText();
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "platformadmin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Tenant", "tnt_platform")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }

    private String placeholders() {
        return String.join(",", Collections.nCopies(VERTICAL_UNITS.size(), "?"));
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
