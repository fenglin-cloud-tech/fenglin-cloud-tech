package com.fenglin.cloud.edu;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.fenglin.cloud.edu.EduTestSupport.as;
import static com.fenglin.cloud.edu.EduTestSupport.asAll;
import static com.fenglin.cloud.edu.EduTestSupport.errorCode;
import static com.fenglin.cloud.edu.EduTestSupport.idem;
import static com.fenglin.cloud.edu.EduTestSupport.json;
import static com.fenglin.cloud.edu.EduTestSupport.postOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 收费退费：批量出账幂等、重复收款幂等、超收/超退拦截、退费审批分级与 SoD、越权访问。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:edu_tuition;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.edu.scheduler.enabled=false"
})
@AutoConfigureMockMvc
class EduTuitionRefundTest {

    private static final BigDecimal TUITION = new BigDecimal("12000");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void billBatchIsIdempotentAndSkipsExistingTermBills() throws Exception {
        String first = student("批量出账学生A", "110105200901010018", "530001");
        String second = student("批量出账学生B", "110105200901010026", "530002");
        String itemId = feeItem("530003", "530003", TUITION);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("batchNo", "BB-530003");
        body.put("term", EduTestSupport.currentTerm());
        body.put("studentIds", List.of(first, second));
        body.put("feeItemIds", List.of(itemId));
        body.put("dueDate", LocalDate.now().plusDays(30).toString());

        mockMvc.perform(asAll(post("/api/fin/education/bills/batch")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.succeeded").value(2))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(asAll(get("/api/fin/education/bill-batches/BB-530003")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.succeeded").value(2));

        body.put("batchNo", "BB-530004");
        mockMvc.perform(asAll(post("/api/fin/education/bills/batch")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.succeeded").value(0))
                .andExpect(jsonPath("$.data.skipped").value(2));

        Integer bills = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_edu_bill WHERE tenant_id = ?
                  AND payment_status = 'UNPAID' AND student_id IN (?, ?)
                """, Integer.class, EduTestSupport.TENANT, first, second);
        assertEquals(2, bills, "同一学生同学期只允许一张有效学期账单");
    }

    @Test
    void repeatedPaymentByTradeNoIsIdempotentAndOverpayRejected() throws Exception {
        String studentId = student("收款幂等学生", "110105200902020016", "530005");
        String itemId = feeItem("530006", "530006", TUITION);
        String billId = bill(studentId, itemId, "530006");

        String tradeNo = "TRADE-" + idem().substring(0, 8);
        String firstNo = payment(billId, TUITION, tradeNo, "u_finance_01");
        String secondNo = payment(billId, TUITION, tradeNo, "u_finance_01");
        assertEquals(firstNo, secondNo, "同渠道流水号重复提交必须返回原支付单");
        Map<String, Object> bill = jdbc.queryForMap("""
                SELECT paid_amount, payment_status FROM fin_edu_bill WHERE tenant_id = ? AND id = ?
                """, EduTestSupport.TENANT, billId);
        assertEquals(0, new BigDecimal(TUITION.toPlainString())
                .compareTo((BigDecimal) bill.get("paid_amount")), "重复提交不得重复累加实收");
        assertEquals("PAID", bill.get("payment_status"));

        String otherStudent = student("超收学生", "110105200902020024", "530007");
        String otherItem = feeItem("530008", "530008", TUITION);
        String otherBill = bill(otherStudent, otherItem, "530008");
        var overpay = mockMvc.perform(asAll(post("/api/fin/education/payments")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("billId", otherBill, "amount", 13000,
                                "channel", "BANK_TRANSFER", "channelTradeNo",
                                "OVER-" + idem().substring(0, 8))))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL240223", errorCode(overpay), "超收必须返回 FL240223");
    }

    @Test
    void refundQuoteApprovalChainAndPayment() throws Exception {
        String studentId = student("退费审批学生", "110105200903030014", "530009");
        String itemId = feeItem("530010", "530010", TUITION);
        String billId = bill(studentId, itemId, "530010");
        payment(billId, TUITION, "TRADE-REFUND-" + idem().substring(0, 8), "u_finance_01");

        var quote = mockMvc.perform(asAll(post("/api/fin/education/refunds/quote")
                        .contentType("application/json")
                        .content(json(Map.of("billId", billId, "refundType", "WITHDRAW",
                                "calcMode", "BY_COURSE_HOURS", "consumedHours", 120,
                                "totalHours", 320)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refundRatio").value(0.6250))
                .andExpect(jsonPath("$.data.refundAmount").value(7500.0000))
                .andReturn();
        assertTrue(EduTestSupport.body(quote).contains("breakdown"), "试算应返回账单行分摊");

        Map<String, Object> refundBody = new LinkedHashMap<>();
        refundBody.put("billId", billId);
        refundBody.put("refundType", "WITHDRAW");
        refundBody.put("calcMode", "BY_COURSE_HOURS");
        refundBody.put("consumedHours", 120);
        refundBody.put("totalHours", 320);
        refundBody.put("reason", "学生退学退费");
        String refundId = EduTestSupport.data(mockMvc.perform(as(
                        post("/api/fin/education/refunds").contentType("application/json")
                                .header("Idempotency-Key", idem()).content(json(refundBody)),
                        "u_finance_01", "FINANCE_OFFICER", EduTestSupport.CAMPUS,
                        "fin:education:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.data.requiredLevels").value(2))
                .andReturn()).path("refundId").asText();

        var selfApproval = mockMvc.perform(as(post("/api/fin/education/refunds/" + refundId
                        + "/approve").contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(json(Map.of("decision", "APPROVE", "comment", "自批"))),
                        "u_finance_01", "FINANCE_OFFICER", EduTestSupport.CAMPUS,
                        "fin:education:refund"))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL240421", errorCode(selfApproval), "申请人不得自批（SoD）");

        mockMvc.perform(as(post("/api/fin/education/refunds/" + refundId + "/approve")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("decision", "APPROVE", "comment", "一级审批"))),
                        "u_finance_mgr", "FINANCE_MANAGER", EduTestSupport.CAMPUS,
                        "fin:education:refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.data.approvedLevels").value(1));

        mockMvc.perform(as(post("/api/fin/education/refunds/" + refundId + "/approve")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("decision", "APPROVE", "comment", "二级审批"))),
                        "u_finance_dir", "FINANCE_MANAGER", EduTestSupport.CAMPUS,
                        "fin:education:refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedLevels").value(2));

        mockMvc.perform(as(post("/api/fin/education/refunds/" + refundId + "/confirm-paid")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("voucherNo", "BANK-V-001",
                                "paidAt", java.time.Instant.now().toString()))),
                        "u_cashier", "FINANCE_MANAGER", EduTestSupport.CAMPUS,
                        "fin:education:refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        Map<String, Object> bill = jdbc.queryForMap("""
                SELECT refunded_amount, payment_status FROM fin_edu_bill
                WHERE tenant_id = ? AND id = ?
                """, EduTestSupport.TENANT, billId);
        assertEquals(0, new BigDecimal("7500").compareTo((BigDecimal) bill.get("refunded_amount")),
                "打款后退费金额应回写账单");
        assertEquals("PARTIALLY_REFUNDED", bill.get("payment_status"));
    }

    @Test
    void refundExceedingPaidAmountIsRejected() throws Exception {
        String studentId = student("超额退费学生", "110105200904040012", "530011");
        String itemId = feeItem("530012", "530012", TUITION);
        String billId = bill(studentId, itemId, "530012");
        payment(billId, TUITION, "TRADE-EXCEED-" + idem().substring(0, 8), "u_finance_01");

        var exceeds = mockMvc.perform(asAll(post("/api/fin/education/refunds/quote")
                        .contentType("application/json")
                        .content(json(Map.of("billId", billId, "refundType", "WITHDRAW",
                                "calcMode", "CUSTOM", "customAmount", 20000)))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL240224", errorCode(exceeds), "退费金额超过可退金额必须返回 FL240224");

        var wrongFull = mockMvc.perform(asAll(post("/api/fin/education/refunds/quote")
                        .contentType("application/json")
                        .content(json(Map.of("billId", billId, "refundType", "WITHDRAW",
                                "calcMode", "FULL")))))
                .andExpect(status().isBadRequest()).andReturn();
        assertEquals("FL240121", errorCode(wrongFull), "全额退费仅适用于重复缴费/校方原因");
    }

    @Test
    void crossCampusBillAccessIsForbidden() throws Exception {
        String studentId = student("跨校区账单学生", "110105200905050010", "530013");
        String itemId = feeItem("530014", "530014", TUITION);
        String billId = bill(studentId, itemId, "530014");
        var result = mockMvc.perform(as(get("/api/fin/education/bills/" + billId),
                        "u_fin_officer", "EDU_FINANCE_OFFICER", EduTestSupport.CAMPUS_OTHER,
                        "fin:education:read"))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL240421", errorCode(result), "跨校区账单访问必须返回 FL240421");
    }

    // ---------------------------------------------------------------- 辅助

    private String student(String name, String idCard, String majorCode) throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 10, majorCode);
        Map<String, Object> student = EduTestSupport.enrollStudent(mockMvc, name, idCard, planId,
                majorCode);
        return String.valueOf(student.get("studentId"));
    }

    @Test
    void feeItemEffectiveFromIsRequiredWithReadableFieldMessage() throws Exception {
        // 前端清空生效日期时提交空串：必须给出字段级中文提示，而不是笼统 400
        Map<String, Object> blank = new LinkedHashMap<>();
        blank.put("itemCode", "FEE-EFF-01");
        blank.put("name", "生效日期校验学费");
        blank.put("feeType", "TUITION");
        blank.put("term", EduTestSupport.currentTerm());
        blank.put("level", EduTestSupport.LEVEL);
        blank.put("amount", new BigDecimal("5000"));
        blank.put("invoiceType", "FINANCIAL_RECEIPT");
        blank.put("effectiveFrom", "");
        var failed = mockMvc.perform(asAll(post("/api/fin/education/fee-items")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(blank))))
                .andExpect(status().isBadRequest()).andReturn();
        String message = new String(failed.getResponse().getContentAsByteArray(),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(message.contains("生效日期"), "提示应包含中文字段名：" + message);
        assertTrue(message.contains("effectiveFrom"), "提示应包含契约字段名：" + message);

        // 生效日期填今日、失效日期留空：可正常创建
        Map<String, Object> body = new LinkedHashMap<>(blank);
        body.put("itemCode", "FEE-EFF-02");
        body.put("effectiveFrom", LocalDate.now().toString());
        body.put("effectiveTo", "");
        mockMvc.perform(asAll(post("/api/fin/education/fee-items")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.effectiveFrom").value(LocalDate.now().toString()));
    }

    private String feeItem(String code, String majorCode, BigDecimal amount) throws Exception {
        var result = mockMvc.perform(asAll(post("/api/fin/education/fee-items")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("itemCode", "FEE-" + code, "name", "学费" + code,
                                "feeType", "TUITION", "term", EduTestSupport.currentTerm(),
                                "level", EduTestSupport.LEVEL, "majorCode", majorCode,
                                "amount", amount, "invoiceType", "FINANCIAL_RECEIPT",
                                "reductionAllowed", true)))))
                .andExpect(status().isOk()).andReturn();
        return EduTestSupport.data(result).path("feeItemId").asText();
    }

    private String bill(String studentId, String feeItemId, String majorCode) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("studentId", studentId);
        body.put("term", EduTestSupport.currentTerm());
        body.put("billType", "TERM");
        body.put("dueDate", LocalDate.now().plusDays(30).toString());
        body.put("items", List.of(Map.of("feeItemId", feeItemId, "quantity", 1,
                "amount", TUITION)));
        var result = mockMvc.perform(asAll(post("/api/fin/education/bills")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(12000.0))
                .andReturn();
        return EduTestSupport.data(result).path("billId").asText();
    }

    private String payment(String billId, BigDecimal amount, String tradeNo, String user)
            throws Exception {
        var result = mockMvc.perform(as(post("/api/fin/education/payments")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("billId", billId, "amount", amount,
                                "channel", "BANK_TRANSFER", "channelTradeNo", tradeNo,
                                "paidAt", java.time.Instant.now().toString()))),
                        user, "FINANCE_OFFICER", EduTestSupport.CAMPUS,
                        "fin:education:write"))
                .andExpect(status().isOk()).andReturn();
        return EduTestSupport.data(result).path("paymentNo").asText();
    }
}
