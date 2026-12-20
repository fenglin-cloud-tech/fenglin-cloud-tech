package com.fenglin.cloud.grc;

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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 签署记录：内部电子签署与线下扫描件元数据、重复签署拦截。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_signature;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcSignatureTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void internalAndScannedSignaturesAreRecorded() throws Exception {
        JsonNode signed = read(post("/api/grc/contracts/ctr_demo_004/sign"), """
                {"signType":"INTERNAL","signerId":"u_legal","signerName":"法务专员",
                 "signedAt":"2026-12-18T01:30:00Z","remark":"内部电子签署"}
                """);
        assertEquals("SIGNED", signed.path("status").asText());

        JsonNode detail = read(get("/api/grc/contracts/ctr_demo_004"), null);
        assertEquals(1, detail.path("signatures").size());
        JsonNode signature = detail.path("signatures").get(0);
        assertEquals("INTERNAL", signature.path("signType").asText());
        assertEquals("法务专员", signature.path("signerName").asText());
        assertEquals("内部电子签署", signature.path("signTypeLabel").asText());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_004/sign"), "tnt_demo", "u_grc",
                        "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signType\":\"INTERNAL\"}"))
                .andExpect(status().isConflict());

        String contractId = createApprovedContract("扫描件签署合同");
        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/sign"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signType\":\"SCAN\"}"))
                .andExpect(status().isBadRequest());

        JsonNode scanned = read(post("/api/grc/contracts/" + contractId + "/sign"), """
                {"signType":"SCAN","signerName":"双方授权代表",
                 "signedAt":"2026-12-18T02:00:00Z",
                 "fileName":"扫描件.pdf","fileRef":"oss://fl-grc/tnt_demo/scan.pdf",
                 "fileHash":"sha256:abcdef0123456789","remark":"线下用印"}
                """);
        assertEquals("SIGNED", scanned.path("status").asText());

        JsonNode scannedDetail = read(get("/api/grc/contracts/" + contractId), null);
        JsonNode scanRecord = scannedDetail.path("signatures").get(0);
        assertEquals("SCAN", scanRecord.path("signType").asText());
        assertEquals("线下扫描件", scanRecord.path("signTypeLabel").asText());
        assertEquals("扫描件.pdf", scanRecord.path("fileName").asText());
        assertEquals("oss://fl-grc/tnt_demo/scan.pdf", scanRecord.path("fileRef").asText());
        assertEquals("sha256:abcdef0123456789", scanRecord.path("fileHash").asText());
    }

    private String createApprovedContract(String name) throws Exception {
        JsonNode created = read(post("/api/grc/contracts"), """
                {"name":"%s","typeId":"typ_service","counterpartyId":"cp_demo_customer_b",
                 "amount":120000,"startDate":"2027-01-01","endDate":"2027-12-31"}
                """.formatted(name));
        String id = created.path("id").asText();
        read(post("/api/grc/contracts/" + id + "/submit"), "{}");
        JsonNode approved = read(post("/api/grc/contracts/" + id + "/approve"),
                "{\"decision\":\"APPROVE\"}");
        assertEquals("APPROVED", approved.path("status").asText());
        return id;
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_grc", "TENANT_ADMIN",
                GrcTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
