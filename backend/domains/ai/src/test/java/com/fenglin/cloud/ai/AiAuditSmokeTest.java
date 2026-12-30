package com.fenglin.cloud.ai;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.ai.event.AiTopics;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟链路：单据提交 → 规则命中与模型建议 → 人工确认留痕（不自动过账）→ 重复确认拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AiAuditSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_audit";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void rulesCoverLimitEvidenceDuplicateTaxAndVendor() throws Exception {
        mockMvc.perform(as(get("/api/ai/audit/rules?docType=INVOICE"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        mockMvc.perform(as(get("/api/ai/audit/rules?docType=EXPENSE"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
    }

    @Test
    @Order(2)
    void expenseOverLimitAndMissingEvidenceProducesSuggestionOnly() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/ai/audit/cases")
                                .contentType("application/json")
                                .content(AiTestSupport.expenseCaseBody("exp_test_001",
                                        "EXP202612180001", 8600.00, 0)),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.status").value("PENDING"))
                .andExpect(jsonPath("$.data.reviewCase.riskScore").value(60.0))
                .andExpect(jsonPath("$.data.reviewCase.riskLevel").value("HIGH"))
                .andExpect(jsonPath("$.data.reviewCase.modelCode").value("rule_model_v1"))
                .andExpect(jsonPath("$.data.findings.length()").value(2))
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_expense_limit')]").exists())
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_expense_evidence')]").exists())
                .andReturn();
        String caseId = AiTestSupport.readPath(result, "reviewCase", "id");
        String recommendation = AiTestSupport.readPath(result, "reviewCase", "recommendation");
        assertTrue(recommendation.contains("不过账") || recommendation.contains("退回"), recommendation);

        mockMvc.perform(as(post("/api/ai/audit/cases/" + caseId + "/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"CONFIRM\",\"comment\":\"已补充说明并复核\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.reviewCase.decision").value("CONFIRM"))
                .andExpect(jsonPath("$.data.reviewCase.reviewerId").value(USER))
                .andExpect(jsonPath("$.data.reviewCase.reviewedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/ai/audit/cases/" + caseId + "/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"CONFIRM\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isConflict());

        // 只记录审单结论，不产生任何财务过账记录（本域无过账表，审单状态停留在 CONFIRMED）
        Integer confirmed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_review_case WHERE tenant_id = ? AND status = 'CONFIRMED'
                """, Integer.class, TENANT);
        assertTrue(confirmed != null && confirmed >= 1);
        assertTrue(eventCount(AiTopics.REVIEW_CONFIRMED) >= 1);
    }

    @Test
    @Order(3)
    void duplicateInvoiceAndTaxRateAreFlagged() throws Exception {
        MvcResult duplicated = mockMvc.perform(as(post("/api/ai/audit/cases")
                                .contentType("application/json")
                                .content(AiTestSupport.invoiceCaseBody("inv_test_dup_001",
                                        "INV202612200001", "云海科技", 126000.00, "NORMAL", 0.13,
                                        "2026-12-20T10:00:00Z")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.riskLevel").value("MEDIUM"))
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_invoice_duplicate')]")
                        .exists())
                .andReturn();
        String body = duplicated.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("疑似重复票据"), body);

        mockMvc.perform(as(post("/api/ai/audit/cases")
                                .contentType("application/json")
                                .content(AiTestSupport.invoiceCaseBody("inv_test_tax_001",
                                        "INV202612200002", "北辰信息", 88000.00, "NORMAL", 0.20,
                                        "2026-12-20T11:00:00Z")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.riskLevel").value("LOW"))
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_invoice_tax')]").exists());
    }

    @Test
    @Order(4)
    void contractWithHighRiskVendorRequiresEscalation() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/ai/audit/cases")
                                .contentType("application/json")
                                .content("""
                                        {"docType":"CONTRACT","docId":"con_test_001",
                                         "docNo":"CON202612200001","title":"集成测试施工合同",
                                         "applicantName":"测试申请人","department":"工程管理部",
                                         "amount":780000.00,"currency":"CNY",
                                         "vendorId":"vnd_test_build","vendorName":"测试建设",
                                         "vendorRiskLevel":"HIGH","attachmentCount":2,
                                         "submittedAt":"2026-12-20T12:00:00Z"}
                                        """),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.riskScore").value(80.0))
                .andExpect(jsonPath("$.data.reviewCase.riskLevel").value("HIGH"))
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_contract_limit')]").exists())
                .andExpect(jsonPath("$.data.findings[?(@.ruleCode=='rule_vendor_risk')]").exists())
                .andReturn();
        String caseId = AiTestSupport.readPath(result, "reviewCase", "id");
        mockMvc.perform(as(post("/api/ai/audit/cases/" + caseId + "/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"ESCALATE\",\"comment\":\"上报分管领导审批\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.status").value("ESCALATED"));
    }

    @Test
    @Order(5)
    void submittingSameDocumentTwiceIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/ai/audit/cases")
                                .contentType("application/json")
                                .content(AiTestSupport.expenseCaseBody("exp_test_001",
                                        "EXP202612180001", 8600.00, 0)),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }
}
