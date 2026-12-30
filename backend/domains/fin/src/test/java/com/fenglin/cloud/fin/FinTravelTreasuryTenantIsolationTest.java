package com.fenglin.cloud.fin;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商旅、资金与合并跨租户隔离：tnt_second 看不到 tnt_demo 的差旅单、账户、资金计划与合并数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_travel_treasury_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTravelTreasuryTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void travelTreasuryAndConsolidationDataAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/fin/travel/requests/tr_demo_0001"), "tnt_second", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
        assertEquals(0, json(get("/api/fin/travel/requests"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, json(get("/api/fin/travel/bookings"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(2, json(get("/api/fin/travel/requests"), "tnt_demo")
                .path("data").path("total").asInt());

        assertEquals(0, json(get("/api/fin/treasury/accounts"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, json(get("/api/fin/treasury/plans"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(3, json(get("/api/fin/treasury/accounts"), "tnt_demo")
                .path("data").path("total").asInt());
        mockMvc.perform(as(get("/api/fin/treasury/payments/pi_demo_0001"), "tnt_second",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        assertEquals(0, json(get("/api/fin/consolidation/entities"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, json(get("/api/fin/consolidation/internal-transactions"), "tnt_second")
                .path("data").path("total").asInt());
        mockMvc.perform(as(get("/api/fin/consolidation/runs/cr_demo_202610"), "tnt_second",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
        assertEquals(3, json(get("/api/fin/consolidation/entities"), "tnt_demo")
                .path("data").path("total").asInt());
    }

    private JsonNode json(MockHttpServletRequestBuilder builder, String tenantId)
            throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
