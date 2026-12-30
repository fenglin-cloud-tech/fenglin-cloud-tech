package com.fenglin.cloud.pay;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;

import static com.fenglin.cloud.pay.PayTestSupport.approve;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static com.fenglin.cloud.pay.PayTestSupport.submit;
import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 薪酬域变更类操作审计覆盖：档案、薪资项目、工资条发放、银行代发文件导出
 * 均通过与既有 payroll 事件一致的 Outbox → 审计链路留痕。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayAuditCoverageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void profileAndSalaryItemChangesAreAudited() throws Exception {
        String profile = """
                {"employeeId":"emp_audit_001","employeeNo":"EMP-AUDIT-001","employeeName":"审计员工",
                 "departmentId":"dept_demo_rd","departmentName":"研发中心","baseSalary":21000,
                 "socialCity":"SH","effectiveDate":"2026-01-01","status":"ACTIVE"}
                """;
        read(mockMvc, post("/api/pay/profiles"), profile);
        assertAudited("PAY_SALARY_PROFILE_CREATE");

        String item = """
                {"code":"AUDIT_ITEM","name":"审计津贴","itemType":"EARNING","category":"ALLOWANCE",
                 "taxable":true,"affectsSocialBase":false,"defaultAmount":100,"status":"ACTIVE"}
                """;
        read(mockMvc, post("/api/pay/salary-items"), item);
        assertAudited("PAY_SALARY_ITEM_CREATE");
    }

    @Test
    void payslipIssueAndBankFileExportAreAudited() throws Exception {
        String batchId = createBatch(mockMvc, "2026-09").path("id").asText();
        calculate(mockMvc, batchId);
        submit(mockMvc, batchId);
        approve(mockMvc, batchId);

        read(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/payslips"), null);
        assertAudited("PAY_PAYSLIP_ISSUE");

        read(mockMvc, get("/api/pay/payroll/batches/" + batchId + "/bank-file"), null);
        assertAudited("PAY_BANK_FILE_EXPORT");
    }

    private void assertAudited(String action) {
        Mockito.verify(auditClient, Mockito.atLeastOnce()).record(
                argThat((AuditEvent event) -> event != null && action.equals(event.action())));
    }
}
