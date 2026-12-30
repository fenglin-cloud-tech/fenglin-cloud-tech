package com.fenglin.cloud.fin;

import java.math.BigDecimal;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应收应付演示种子：客户/供应商各 6 家，销售/采购发票各 8 张，收款/付款各 5 笔，账龄五档均有分布。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapSeedDataTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void demoSeedCoversPartnersDocumentsAndAgingBuckets() throws Exception {
        assertEquals(6, json(get("/api/fin/partners?type=CUSTOMER&size=100")).path("data")
                .path("total").asInt());
        assertEquals(6, json(get("/api/fin/partners?type=SUPPLIER&size=100")).path("data")
                .path("total").asInt());
        assertEquals(8, json(get("/api/fin/ar/invoices?size=100")).path("data")
                .path("total").asInt());
        assertEquals(5, json(get("/api/fin/ar/receipts?size=100")).path("data")
                .path("total").asInt());
        assertEquals(8, json(get("/api/fin/ap/invoices?size=100")).path("data")
                .path("total").asInt());
        assertEquals(5, json(get("/api/fin/ap/payments?size=100")).path("data")
                .path("total").asInt());

        JsonNode arAging = json(get("/api/fin/ar/aging?asOf=2026-12-31")).path("data");
        assertAllBucketsPopulated(arAging);
        JsonNode apAging = json(get("/api/fin/ap/aging?asOf=2026-12-31")).path("data");
        assertAllBucketsPopulated(apAging);
    }

    private void assertAllBucketsPopulated(JsonNode aging) {
        JsonNode buckets = aging.path("buckets");
        assertEquals(5, buckets.size());
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode bucket : buckets) {
            assertTrue(bucket.path("amount").decimalValue().compareTo(BigDecimal.ZERO) > 0,
                    "账龄区间应包含余额：" + bucket.path("code").asText());
            total = total.add(bucket.path("amount").decimalValue());
        }
        assertEquals(aging.path("totalOutstanding").decimalValue(), total);
        assertTrue(aging.path("partners").size() >= 5);
    }

    private JsonNode json(MockHttpServletRequestBuilder builder) throws Exception {
        String body = mockMvc.perform(as(builder, "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
