package com.fenglin.cloud.audit;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.audit.service.AuditHashChain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计哈希链：按租户串行、链校验通过、内容篡改被检测、跨租户链互不影响。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:audit_chain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class AuditHashChainTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void chainIsPerTenantAndTamperIsDetected() throws Exception {
        ingest("evt_chain_1", "tnt_chain", "ANNOUNCEMENT_CREATE", "创建公告",
                "2026-01-01T00:00:00Z");
        ingest("evt_chain_2", "tnt_chain", "ANNOUNCEMENT_PUBLISH", "发布公告",
                "2026-01-02T00:00:00Z");
        ingest("evt_chain_3", "tnt_other", "TASK_CREATE", "其他租户任务",
                "2026-01-03T00:00:00Z");

        Map<String, Object> first = row("evt_chain_1");
        Map<String, Object> second = row("evt_chain_2");
        Map<String, Object> other = row("evt_chain_3");

        assertEquals(1L, ((Number) first.get("chain_seq")).longValue());
        assertEquals(2L, ((Number) second.get("chain_seq")).longValue());
        assertEquals(1L, ((Number) other.get("chain_seq")).longValue());
        assertEquals(AuditHashChain.GENESIS_HASH, first.get("prev_hash"));
        assertEquals(first.get("record_hash"), second.get("prev_hash"));
        assertNotEquals(first.get("record_hash"), other.get("record_hash"));

        mockMvc.perform(get("/api/audit/chain/verify")
                        .param("tenantId", "tnt_chain")
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .header("X-FL-Perms", "admin.audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].valid").value(true))
                .andExpect(jsonPath("$.data[0].checked").value(2));

        // 模拟数据库内直接改内容（生产由只追加触发器阻断，此处验证哈希链兜底能力）
        jdbc.update("UPDATE audit_event SET detail = '被篡改的内容' WHERE id = 'evt_chain_2'");

        mockMvc.perform(get("/api/audit/chain/verify")
                        .param("tenantId", "tnt_chain")
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .header("X-FL-Perms", "admin.audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].valid").value(false))
                .andExpect(jsonPath("$.data[0].brokenId").value("evt_chain_2"))
                .andExpect(jsonPath("$.data[0].reason").value(
                        Matchers.containsString("记录哈希不匹配")));

        assertFalse(((String) row("evt_chain_2").get("record_hash")).isBlank());
    }

    /**
     * 时间戳精度回归：occurredAt 带纳秒时，落库按微秒截断，链校验不应误判为篡改。
     * （P50 在 PostgreSQL profile 冒烟中发现：写入哈希用纳秒、回读为微秒，校验全链报 BROKEN）
     */
    @Test
    void chainSurvivesTimestampPrecisionTruncation() throws Exception {
        ingest("evt_nano_1", "tnt_nano", "TASK_COMPLETE", "完成纳秒任务",
                "2026-02-01T10:20:30.123456789Z");
        ingest("evt_nano_2", "tnt_nano", "TASK_COMPLETE", "完成纳秒任务2",
                "2026-02-01T10:20:31.987654321Z");

        // 落库时间与入链时间必须同为微秒精度（否则回读重算会不匹配）
        Timestamp stored = jdbc.queryForObject(
                "SELECT occurred_at FROM audit_event WHERE id = 'evt_nano_1'", Timestamp.class);
        assertEquals(Instant.parse("2026-02-01T10:20:30.123456Z"), stored.toInstant());

        mockMvc.perform(get("/api/audit/chain/verify")
                        .param("tenantId", "tnt_nano")
                        .header("X-FL-User", "u_platform")
                        .header("X-FL-Roles", "PLATFORM_ADMIN")
                        .header("X-FL-Perms", "admin.audit.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].valid").value(true))
                .andExpect(jsonPath("$.data[0].checked").value(2))
                .andExpect(jsonPath("$.data[0].brokenId").doesNotExist());
    }

    private void ingest(String id, String tenantId, String action, String detail,
                        String occurredAt) throws Exception {
        mockMvc.perform(post("/api/audit/events")
                        .header("X-FL-User", "system")
                        .header("X-FL-Tenant", tenantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","tenantId":"%s","actorId":"u_zhangsan","actorName":"张三",
                                 "clientId":"fl-work","action":"%s","objectType":"oac",
                                 "objectId":"obj_1","result":"SUCCESS","detail":"%s",
                                 "requestId":"req-chain","ip":"127.0.0.1",
                                 "occurredAt":"%s"}
                                """.formatted(id, tenantId, action, detail, occurredAt)))
                .andExpect(status().isOk());
    }

    private Map<String, Object> row(String id) {
        return jdbc.queryForMap("SELECT chain_seq, prev_hash, record_hash, chain_scope"
                + " FROM audit_event WHERE id = ?", id);
    }
}
