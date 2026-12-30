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
 * 法务与诉讼冒烟链路：案件立案 → 判决 → 执行 → 关闭，含律师、费用、回款与结案事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_legal_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcLegalFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void fileJudgeEnforceCloseCase() throws Exception {
        JsonNode created = read(post("/api/grc/legal/cases"), """
                {"title":"冒烟测试买卖合同纠纷","caseType":"LITIGATION","court":"上海市浦东新区人民法院",
                 "cause":"买卖合同纠纷","opposingParty":"冒烟客户有限公司","claimAmount":260000,
                 "currency":"CNY","lawFirmId":"lf_jc","lawyerId":"lw_zhangwei",
                 "filingDate":"2026-12-01","remark":"冒烟立案"}
                """);
        String caseId = created.path("id").asText();
        assertEquals("FILED", created.path("stage").asText());
        assertEquals("张维", created.path("lawyerName").asText());
        assertEquals("金诚律师事务所", created.path("lawFirmName").asText());
        assertTrue(created.path("caseNo").asText().startsWith("LGL-"));

        JsonNode fee = read(post("/api/grc/legal/cases/" + caseId + "/fees"), """
                {"feeType":"AGENCY","amount":18000,"currency":"CNY","incurredDate":"2026-12-02",
                 "payee":"金诚律师事务所","status":"PAID","invoiceNo":"INV-SMOKE-001"}
                """);
        assertTrue(fee.path("feeNo").asText().startsWith("LF-"));

        JsonNode recovery = read(post("/api/grc/legal/cases/" + caseId + "/recoveries"), """
                {"amount":60000,"currency":"CNY","receivedDate":"2026-12-03","payer":"冒烟客户有限公司",
                 "method":"BANK","remark":"诉前调解回款"}
                """);
        assertTrue(recovery.path("recoveryNo").asText().startsWith("LR-"));

        JsonNode trial = read(post("/api/grc/legal/cases/" + caseId + "/stages"),
                "{\"stage\":\"TRIAL\",\"occurredAt\":\"2026-12-05T10:00:00Z\",\"summary\":\"第一次开庭\"}");
        assertEquals("TRIAL", trial.path("stage").asText());

        JsonNode judged = read(post("/api/grc/legal/cases/" + caseId + "/stages"),
                "{\"stage\":\"JUDGMENT\",\"occurredAt\":\"2026-12-10T10:00:00Z\",\"summary\":\"判决支持全部诉请\"}");
        assertEquals("JUDGMENT", judged.path("stage").asText());
        assertEquals("2026-12-10", judged.path("judgmentDate").asText());

        JsonNode enforced = read(post("/api/grc/legal/cases/" + caseId + "/stages"),
                "{\"stage\":\"ENFORCEMENT\",\"occurredAt\":\"2026-12-12T10:00:00Z\",\"summary\":\"申请强制执行\"}");
        assertEquals("ENFORCEMENT", enforced.path("stage").asText());
        assertEquals("2026-12-12", enforced.path("enforcementDate").asText());

        JsonNode closed = read(post("/api/grc/legal/cases/" + caseId + "/close"),
                "{\"result\":\"WIN\",\"closedAt\":\"2026-12-15T10:00:00Z\",\"summary\":\"执行完毕结案\"}");
        assertEquals("CLOSED", closed.path("stage").asText());
        assertEquals("WIN", closed.path("result").asText());
        assertEquals("胜诉", closed.path("resultLabel").asText());

        JsonNode detail = read(get("/api/grc/legal/cases/" + caseId), null);
        assertEquals(5, detail.path("stages").size());
        assertEquals(1, detail.path("fees").size());
        assertEquals(1, detail.path("recoveries").size());
        assertEquals(0, detail.path("legalCase").path("claimAmount").decimalValue()
                .compareTo(new BigDecimal("260000")));

        mockMvc.perform(as(post("/api/grc/legal/cases/" + caseId + "/close")
                                .contentType(MediaType.APPLICATION_JSON).content("{}"),
                        "tnt_demo", "u_grc", "TENANT_ADMIN",
                        GrcTestSupport.LEGAL_AUDIT_PERMISSIONS.split(",")))
                .andExpect(status().isConflict());

        assertEquals(1, eventCount(GrcTopics.LEGAL_CASE_CLOSED));
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, GrcTopics.LEGAL_CASE_CLOSED);
        JsonNode node = MAPPER.readTree(payload).path("payload");
        assertEquals(caseId, node.path("caseId").asText());
        assertEquals("WIN", node.path("result").asText());
        assertEquals("CLOSED", node.path("stage").asText());
        assertTrue(node.path("closedAt").asText().startsWith("2026-12-15"));
        assertEquals(0, node.path("recoveredAmount").decimalValue()
                .compareTo(new BigDecimal("60000")));
    }

    @Test
    void backwardStageIsRejected() throws Exception {
        JsonNode created = read(post("/api/grc/legal/cases"), """
                {"title":"冒烟测试阶段回退","caseType":"ARBITRATION","claimAmount":100000,
                 "filingDate":"2026-12-01"}
                """);
        String caseId = created.path("id").asText();
        read(post("/api/grc/legal/cases/" + caseId + "/stages"), "{\"stage\":\"JUDGMENT\"}");
        mockMvc.perform(as(post("/api/grc/legal/cases/" + caseId + "/stages")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"stage\":\"TRIAL\"}"),
                        "tnt_demo", "u_grc", "TENANT_ADMIN",
                        GrcTestSupport.LEGAL_AUDIT_PERMISSIONS.split(",")))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_grc", "TENANT_ADMIN",
                GrcTestSupport.LEGAL_AUDIT_PERMISSIONS.split(","));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
