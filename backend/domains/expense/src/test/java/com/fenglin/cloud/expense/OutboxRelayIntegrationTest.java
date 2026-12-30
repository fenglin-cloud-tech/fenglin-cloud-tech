package com.fenglin.cloud.expense;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.eventbus.service.impl.LoggingEventTransport;
import com.fenglin.cloud.expense.service.TenantApproverClient;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事务性 Outbox 端到端：提交报销单后，审计事件与领域事件同事务落库，
 * 提交后由中继投递（审计走 HTTP/日志通道，领域事件走本地事件总线）。
 */
@SpringBootTest(properties = {
        "fl.audit.base-url=",
        "spring.datasource.url=jdbc:h2:mem:expense_outbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class OutboxRelayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LoggingEventTransport loggingEventTransport;

    @MockBean
    private TenantApproverClient approverClient;

    @BeforeEach
    void seedEmployeeProjection() {
        jdbc.update("""
                INSERT INTO expense_employee_projection (tenant_id, employee_id, employee_no, name,
                    iam_user_id, department_id, department_name, cost_center, manager_id,
                    manager_name, status, updated_at)
                VALUES ('tnt_demo', 'emp_demo_001', 'EMP-2024-001', '张三', 'u_zhangsan',
                    'dept_demo_rd', '研发中心', 'CC-RD-001', NULL, NULL, 'ACTIVE', CURRENT_TIMESTAMP)
                """);
        when(approverClient.findFallback(anyString(), any()))
                .thenReturn(Optional.of(new TenantApproverClient.Approver(
                        "u_tadmin", "租户管理员", "TENANT_ADMIN")));
    }

    @Test
    void submittingReportWritesAndDispatchesOutboxEvents() throws Exception {
        mockMvc.perform(post("/api/expense/reports")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-User-Name", "张三")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 66.60, "currency": "CNY", "category": "MEAL"}
                                """))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(10)).until(() ->
                countOutbox("fl.expense.report.submitted", "SENT") == 1);
        await().atMost(Duration.ofSeconds(10)).until(() ->
                countOutbox("fl.audit.event", "SENT") >= 1);

        List<String> topics = loggingEventTransport.recent(20).stream()
                .map(message -> message.topic()).toList();
        assertTrue(topics.contains("fl.expense.report.submitted"),
                "领域事件应通过本地事件总线适配器投递：" + topics);

        String auditPayload = jdbc.queryForObject("""
                SELECT payload FROM outbox_event WHERE topic = 'fl.audit.event' LIMIT 1
                """, String.class);
        assertTrue(auditPayload != null && auditPayload.contains("EXPENSE_REPORT_SUBMIT"),
                "审计事件应包含报销提交动作：" + auditPayload);
    }

    private long countOutbox(String topic, String status) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND status = ?",
                Long.class, topic, status);
        return count == null ? 0 : count;
    }
}
