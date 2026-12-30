package com.fenglin.cloud.grc;

import java.nio.charset.StandardCharsets;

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

import com.fenglin.cloud.grc.event.GrcTopics;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 合同冒烟链路：起草 → 审批 → 签署 → 续签 → 终止，并校验关键事件落库。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcSmokeFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void draftApproveSignRenewTerminate() throws Exception {
        JsonNode created = read(post("/api/grc/contracts"), """
                {"name":"冒烟测试年度服务合同","typeId":"typ_service",
                 "counterpartyId":"cp_demo_customer_b","amount":680000,"currency":"CNY",
                 "startDate":"2026-12-01","endDate":"2027-11-30","ownerName":"合同测试用户",
                 "departmentId":"dept_demo_rd","departmentName":"研发中心"}
                """);
        String contractId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());

        read(post("/api/grc/contracts/" + contractId + "/submit"), "{\"comment\":\"提交审批\"}");
        JsonNode approved = read(post("/api/grc/contracts/" + contractId + "/approve"),
                "{\"decision\":\"APPROVE\",\"comment\":\"同意\"}");
        assertEquals("APPROVED", approved.path("status").asText());

        JsonNode signed = read(post("/api/grc/contracts/" + contractId + "/sign"), """
                {"signType":"SCAN","signerName":"双方授权代表","fileName":"服务合同扫描件.pdf",
                 "fileRef":"oss://fl-grc/tnt_demo/smoke.pdf","fileHash":"sha256:smoke"}
                """);
        assertEquals("SIGNED", signed.path("status").asText());

        JsonNode renewed = read(post("/api/grc/contracts/" + contractId + "/renew"), """
                {"newStartDate":"2027-12-01","newEndDate":"2028-11-30","amount":720000,
                 "remark":"冒烟续签"}
                """);
        assertEquals("DRAFT", renewed.path("status").asText());
        assertEquals(contractId, renewed.path("previousContractId").asText());
        String renewedId = renewed.path("id").asText();

        JsonNode oldDetail = read(get("/api/grc/contracts/" + contractId), null);
        assertEquals("RENEWED", oldDetail.path("contract").path("status").asText());
        assertEquals(1, oldDetail.path("renewals").size());

        read(post("/api/grc/contracts/" + renewedId + "/submit"), "{}");
        read(post("/api/grc/contracts/" + renewedId + "/approve"), "{\"decision\":\"APPROVE\"}");
        read(post("/api/grc/contracts/" + renewedId + "/sign"),
                "{\"signType\":\"INTERNAL\",\"signerName\":\"合同测试用户\"}");
        JsonNode terminated = read(post("/api/grc/contracts/" + renewedId + "/terminate"),
                "{\"reason\":\"冒烟终止\"}");
        assertEquals("TERMINATED", terminated.path("status").asText());

        JsonNode detail = read(get("/api/grc/contracts/" + renewedId), null);
        assertEquals(2, detail.path("approvals").size());
        assertEquals(1, detail.path("signatures").size());

        assertTrue(countEvents(GrcTopics.CONTRACT_CREATED) >= 2, "起草与续签各生成合同创建事件");
        assertTrue(countEvents(GrcTopics.CONTRACT_APPROVED) >= 2);
        assertTrue(countEvents(GrcTopics.CONTRACT_SIGNED) >= 2);
        assertEquals(1, countEvents(GrcTopics.CONTRACT_TERMINATED));
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_grc", "TENANT_ADMIN",
                GrcTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
