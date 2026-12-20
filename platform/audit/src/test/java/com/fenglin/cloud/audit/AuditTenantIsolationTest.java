package com.fenglin.cloud.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计跨租户隔离：租户管理员只能检索本租户事件，平台管理员可跨租户检索；
 * 同一事件 id 重复投递（Outbox 重试）被幂等吸收。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:audit_isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class AuditTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void tenantAdminOnlySeesOwnTenantEvents() throws Exception {
        ingest("evt_demo_1", "tnt_demo", "EXPENSE_REPORT_SUBMIT");
        ingest("evt_second_1", "tnt_second", "AUTH_LOGIN");
        ingest("evt_demo_1", "tnt_demo", "EXPENSE_REPORT_SUBMIT");

        mockMvc.perform(get("/api/audit/events")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value("evt_demo_1"))
                .andExpect(jsonPath("$.data[0].tenantId").value("tnt_demo"));

        mockMvc.perform(get("/api/audit/events")
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .header("X-FL-Perms", "admin.audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    private void ingest(String id, String tenantId, String action) throws Exception {
        mockMvc.perform(post("/api/audit/events")
                        .header("X-FL-User", "system")
                        .header("X-FL-Tenant", tenantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","tenantId":"%s","actorId":"u_zhangsan","actorName":"张三",
                                 "clientId":"fl-work","action":"%s","objectType":"expense_report",
                                 "objectId":"exp_1","result":"SUCCESS","detail":"测试事件",
                                 "requestId":"req-1","ip":"127.0.0.1"}
                                """.formatted(id, tenantId, action)))
                .andExpect(status().isOk());
    }
}
