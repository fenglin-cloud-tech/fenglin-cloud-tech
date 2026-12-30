package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.POSTER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 凭证主流程：借贷平衡校验、提交/审核/记账、三权分离、附件元数据与红冲。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_workflow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinVoucherWorkflowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void unbalancedVoucherIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voucherBody("借贷不平", 100, 90)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }

    @Test
    void threeWaySeparationAndRedReversal() throws Exception {
        JsonNode created = perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voucherBody("差旅费报销", 100, 100)), 200);
        String voucherId = created.path("data").path("id").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());
        assertEquals(100.0, created.path("data").path("totalDebit").asDouble(), 0.0001);
        assertEquals("invoice-001.pdf", created.path("data").path("attachment")
                .path("fileName").asText());
        assertEquals(2, created.path("data").path("lines").size());

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/submit"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/review"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"自审\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/review"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"审核通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"));

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/post"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"自记\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/post"), "tnt_demo",
                        POSTER, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.postedBy").value(POSTER));
        assertEquals(1, outboxCount(FinTopics.VOUCHER_POSTED));

        JsonNode reversal = perform(as(post("/api/fin/vouchers/" + voucherId + "/reverse"),
                        "tnt_demo", POSTER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"票据作废\"}"),
                200);
        assertEquals(-100.0, reversal.path("data").path("totalDebit").asDouble(), 0.0001);
        assertEquals(voucherId, reversal.path("data").path("reversalOf").asText());
        assertEquals("POSTED", reversal.path("data").path("status").asText());
        assertEquals(2, outboxCount(FinTopics.VOUCHER_POSTED));

        mockMvc.perform(as(get("/api/fin/vouchers/" + voucherId), "tnt_demo", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVERSED"));

        mockMvc.perform(as(post("/api/fin/vouchers/" + voucherId + "/reverse"), "tnt_demo",
                        POSTER, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"重复红冲\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void nonLeafAccountIsRejected() throws Exception {
        String body = """
                {"voucherDate":"2026-12-17","summary":"非末级科目",
                 "lines":[{"accountCode":"6602","debitAmount":10,"creditAmount":0},
                          {"accountCode":"224101","debitAmount":0,"creditAmount":10}]}
                """;
        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"));
    }

    @Test
    void requiredAuxiliaryDimensionIsEnforced() throws Exception {
        String missing = """
                {"voucherDate":"2026-12-17","summary":"应收账款",
                 "lines":[{"accountCode":"1122","debitAmount":10,"creditAmount":0},
                          {"accountCode":"6001","debitAmount":0,"creditAmount":10}]}
                """;
        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(missing))
                .andExpect(status().isUnprocessableEntity());

        String supplied = """
                {"voucherDate":"2026-12-17","summary":"应收账款",
                 "lines":[{"accountCode":"1122","debitAmount":10,"creditAmount":0,
                           "legalEntity":"le_demo"},
                          {"accountCode":"6001","debitAmount":0,"creditAmount":10}]}
                """;
        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(supplied))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].legalEntity").value("le_demo"));
    }

    private JsonNode perform(org.springframework.test.web.servlet.request
                                     .MockHttpServletRequestBuilder builder,
                             int expectedStatus) throws Exception {
        String body = mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private int outboxCount(String topic) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class, topic);
        return count == null ? 0 : count;
    }

    private static String voucherBody(String summary, double debit, double credit) {
        return """
                {"voucherDate":"2026-12-17","summary":"%s",
                 "attachment":{"fileName":"invoice-001.pdf","contentType":"application/pdf",
                               "sizeBytes":2048,"storageKey":"fin/2026/12/invoice-001.pdf"},
                 "lines":[
                   {"accountCode":"660201","summary":"差旅费","debitAmount":%s,"creditAmount":0},
                   {"accountCode":"224101","summary":"员工报销款","debitAmount":0,"creditAmount":%s}
                 ]}
                """.formatted(summary, debit, credit);
    }
}
