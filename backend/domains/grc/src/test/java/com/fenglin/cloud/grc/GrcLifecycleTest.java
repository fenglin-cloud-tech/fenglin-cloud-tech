package com.fenglin.cloud.grc;

import java.math.BigDecimal;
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

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 合同生命周期状态机：起草 → 提交审批 → 审批 → 签署 → 履约 → 变更 → 续签 → 终止 → 归档，
 * 并校验非法跳转被拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void draftApproveSignPerformChangeRenewTerminateArchive() throws Exception {
        JsonNode created = read(post("/api/grc/contracts"), """
                {"name":"生命周期测试销售合同","typeId":"typ_sales",
                 "counterpartyId":"cp_demo_customer_a","amount":500000,"currency":"CNY",
                 "startDate":"2027-01-01","endDate":"2027-12-31",
                 "departmentId":"dept_demo_sales","departmentName":"销售中心","remark":"生命周期测试"}
                """);
        String contractId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());
        assertEquals("FL-CT-2027-0011", created.path("contractNo").asText());

        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/perform"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode updated = read(put("/api/grc/contracts/" + contractId), """
                {"name":"生命周期测试销售合同（修订）","amount":520000,"remark":"补充报价"}
                """);
        assertEquals("生命周期测试销售合同（修订）", updated.path("name").asText());
        assertEquals(0, updated.path("amount").decimalValue()
                .compareTo(new BigDecimal("520000.00")));

        JsonNode submitted = read(post("/api/grc/contracts/" + contractId + "/submit"),
                "{\"comment\":\"提交审批\"}");
        assertEquals("PENDING_APPROVAL", submitted.path("status").asText());

        mockMvc.perform(as(put("/api/grc/contracts/" + contractId), "tnt_demo", "u_grc",
                        "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"审批中不允许修改\"}"))
                .andExpect(status().isConflict());

        JsonNode approved = read(post("/api/grc/contracts/" + contractId + "/approve"),
                "{\"decision\":\"APPROVE\",\"comment\":\"同意\"}");
        assertEquals("APPROVED", approved.path("status").asText());

        JsonNode signed = read(post("/api/grc/contracts/" + contractId + "/sign"),
                "{\"signType\":\"INTERNAL\",\"signerName\":\"合同测试用户\","
                        + "\"signedAt\":\"2026-12-18T02:00:00Z\",\"remark\":\"内部电子签署\"}");
        assertEquals("SIGNED", signed.path("status").asText());
        assertTrue(signed.path("signedAt").asText().startsWith("2026-12-18"));

        JsonNode performing = read(post("/api/grc/contracts/" + contractId + "/perform"), null);
        assertEquals("PERFORMING", performing.path("status").asText());

        JsonNode changed = read(post("/api/grc/contracts/" + contractId + "/changes"), """
                {"changeType":"CHANGE","title":"追加服务范围","description":"追加实施服务",
                 "amountDelta":20000,"effectiveDate":"2027-03-01"}
                """);
        assertEquals(0, changed.path("amount").decimalValue()
                .compareTo(new BigDecimal("540000.00")));

        JsonNode newContract = read(post("/api/grc/contracts/" + contractId + "/renew"), """
                {"newStartDate":"2028-01-01","newEndDate":"2028-12-31","amount":560000,
                 "remark":"年度续签"}
                """);
        assertEquals("DRAFT", newContract.path("status").asText());
        assertEquals(contractId, newContract.path("previousContractId").asText());
        assertEquals("FL-CT-2028-0012", newContract.path("contractNo").asText());

        JsonNode oldDetail = read(get("/api/grc/contracts/" + contractId), null);
        assertEquals("RENEWED", oldDetail.path("contract").path("status").asText());
        assertEquals(1, oldDetail.path("renewals").size());
        assertEquals(1, oldDetail.path("changes").size());
        assertEquals(2, oldDetail.path("approvals").size(), "提交与审批合计两条记录");
        assertEquals(1, oldDetail.path("signatures").size());

        String newId = newContract.path("id").asText();
        mockMvc.perform(as(post("/api/grc/contracts/" + newId + "/terminate"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"起草阶段直接终止\"}"))
                .andExpect(status().isConflict());

        read(post("/api/grc/contracts/" + newId + "/submit"), "{}");
        read(post("/api/grc/contracts/" + newId + "/approve"), "{\"decision\":\"APPROVE\"}");
        read(post("/api/grc/contracts/" + newId + "/sign"),
                "{\"signType\":\"INTERNAL\",\"signerName\":\"合同测试用户\"}");
        JsonNode terminated = read(post("/api/grc/contracts/" + newId + "/terminate"),
                "{\"reason\":\"客户预算调整\",\"terminatedAt\":\"2026-12-18T03:00:00Z\"}");
        assertEquals("TERMINATED", terminated.path("status").asText());

        JsonNode archived = read(post("/api/grc/contracts/" + newId + "/archive"),
                "{\"remark\":\"终止后归档\"}");
        assertEquals("ARCHIVED", archived.path("status").asText());

        mockMvc.perform(as(post("/api/grc/contracts/" + newId + "/archive"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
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
