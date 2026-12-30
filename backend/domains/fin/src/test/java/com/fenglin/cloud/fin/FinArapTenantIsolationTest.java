package com.fenglin.cloud.fin;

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

import static com.fenglin.cloud.fin.FinArapTestSupport.arInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.partnerBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应收应付跨租户隔离：同一编码可在不同租户独立存在，租户间单据互不可见。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void partnerCodeIsUniquePerTenantAndCrossTenantReadIsDenied() throws Exception {
        JsonNode demoPartner = json(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(partnerBody("CUSTOMER", "CUST-TNT-001", "租户隔离客户",
                        "100000.0000", 30)), 200);
        String demoPartnerId = demoPartner.path("data").path("id").asText();

        mockMvc.perform(as(get("/api/fin/partners/" + demoPartnerId), "tnt_second", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        JsonNode secondPartner = json(as(post("/api/fin/partners"), "tnt_second", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(partnerBody("CUSTOMER", "CUST-TNT-001", "第二租户隔离客户",
                        "50000.0000", 45)), 200);
        assertEquals("CUST-TNT-001", secondPartner.path("data").path("code").asText());
        assertEquals("第二租户隔离客户", secondPartner.path("data").path("name").asText());

        JsonNode invoice = json(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(arInvoiceBody(demoPartnerId, "2026-12-10", "2027-01-09", 1000, 0)), 200);
        String invoiceId = invoice.path("data").path("id").asText();
        String invoiceNo = invoice.path("data").path("invoiceNo").asText();

        mockMvc.perform(as(get("/api/fin/ar/invoices/" + invoiceId), "tnt_second", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        JsonNode secondList = json(as(get("/api/fin/ar/invoices?keyword=" + invoiceNo),
                "tnt_second", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(0, secondList.path("data").path("total").asInt());

        JsonNode demoList = json(as(get("/api/fin/ar/invoices?keyword=" + invoiceNo),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(1, demoList.path("data").path("total").asInt());
        assertTrue(demoList.path("data").path("items").get(0).path("invoiceNo").asText()
                .startsWith("AR-"));
    }

    private JsonNode json(MockHttpServletRequestBuilder builder, int expectedStatus)
            throws Exception {
        String body = mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
