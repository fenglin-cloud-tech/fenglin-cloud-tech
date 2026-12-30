package com.fenglin.cloud.audit;

import java.nio.charset.StandardCharsets;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理端审计检索与导出：过滤条件生效、租户只能导出本租户、CSV 带 BOM 与哈希列。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:audit_query;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class AuditQueryExportTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void searchAndExportRespectTenantScope() throws Exception {
        ingest("evt_q1", "tnt_q", "OAC_ANNOUNCEMENT_CREATE", "创建公告");
        ingest("evt_q2", "tnt_q", "OAC_MEETING_CREATE", "创建会议");
        ingest("evt_q3", "tnt_other", "OAC_MEETING_CREATE", "其他租户会议");

        mockMvc.perform(get("/api/audit/search")
                        .param("action", "OAC_MEETING_CREATE")
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .header("X-FL-Perms", "admin.audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].recordHash").isNotEmpty());

        mockMvc.perform(get("/api/audit/search")
                        .param("keyword", "公告")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", "tnt_q")
                        .header("X-FL-Perms", "audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("evt_q1"));

        String csv = mockMvc.perform(get("/api/audit/export")
                        .header("X-FL-User", "u_tadmin")
                        .header("X-FL-Tenant", "tnt_q")
                        .header("X-FL-Perms", "audit.read"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        Matchers.containsString("text/csv")))
                .andExpect(header().string("X-FL-Audit-Rows", "2"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertTrue(csv.startsWith("\uFEFF"), "CSV 应带 UTF-8 BOM");
        assertTrue(csv.contains("prevHash"), "CSV 表头应包含哈希列");
        assertTrue(csv.contains("evt_q1"), csv);
        assertTrue(!csv.contains("evt_q3"), "不得导出其他租户数据");
    }

    private void ingest(String id, String tenantId, String action, String detail) throws Exception {
        mockMvc.perform(post("/api/audit/events")
                        .header("X-FL-User", "system")
                        .header("X-FL-Tenant", tenantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","tenantId":"%s","actorId":"u_zhangsan","actorName":"张三",
                                 "clientId":"fl-work","action":"%s","objectType":"oac",
                                 "objectId":"obj_1","result":"SUCCESS","detail":"%s",
                                 "requestId":"req-q","ip":"127.0.0.1",
                                 "occurredAt":"2026-02-01T00:00:00Z"}
                                """.formatted(id, tenantId, action, detail)))
                .andExpect(status().isOk());
    }
}
