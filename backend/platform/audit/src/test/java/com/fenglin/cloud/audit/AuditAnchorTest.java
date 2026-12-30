package com.fenglin.cloud.audit;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.audit.service.AuditAnchorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日终锚定与篡改检测：
 * 1) 锚定后按区间校验通过，重复锚定幂等，新增事件产生连续的下一条锚定；
 * 2) 内容篡改导致链校验失败，锚定比对同步失败；
 * 3) 锚定签名被改写时签名校验失败（链本身仍完整）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:audit_anchor;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class AuditAnchorTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuditAnchorService anchorService;

    @Test
    void anchorVerifiesRangeAndStaysContinuous() throws Exception {
        ingest("evt_anchor_1", "tnt_anchor", "2026-03-01T08:00:00Z");
        ingest("evt_anchor_2", "tnt_anchor", "2026-03-01T09:00:00Z");
        ingest("evt_anchor_3", "tnt_anchor", "2026-03-02T09:00:00Z");

        List<AuditAnchorService.AnchorRow> first = anchorService.anchor(
                LocalDate.parse("2026-03-02"), "test");
        AuditAnchorService.AnchorRow anchor = only(first, "tnt_anchor");
        assertEquals(1, anchor.fromSeq());
        assertEquals(3, anchor.toSeq());

        mockMvc.perform(get("/api/audit/chain/verify/range")
                        .param("scope", "tnt_anchor")
                        .param("fromSeq", "1")
                        .param("toSeq", "3")
                        .header("X-FL-User", "u_auditor")
                        .header("X-FL-Roles", "SECURITY_AUDITOR")
                        .header("X-FL-Perms", "audit.read,audit.anchor.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chainValid").value(true))
                .andExpect(jsonPath("$.data.anchorMatched").value(true));

        // 重复锚定幂等：链尾未前进则不新增
        assertTrue(anchorService.anchor(LocalDate.parse("2026-03-02"), "test").stream()
                .noneMatch(row -> "tnt_anchor".equals(row.scope())));

        // 新增事件后再锚定：from_seq = 上一条 to_seq + 1，连续性可校验
        ingest("evt_anchor_4", "tnt_anchor", "2026-03-03T09:00:00Z");
        AuditAnchorService.AnchorRow second = only(
                anchorService.anchor(LocalDate.parse("2026-03-03"), "test"), "tnt_anchor");
        assertEquals(4, second.fromSeq());
        assertEquals(4, second.toSeq());

        mockMvc.perform(get("/api/audit/anchor/verify")
                        .param("scope", "tnt_anchor")
                        .header("X-FL-User", "u_auditor")
                        .header("X-FL-Roles", "SECURITY_AUDITOR")
                        .header("X-FL-Perms", "audit.anchor.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].anchorMatched").value(true))
                .andExpect(jsonPath("$.data[1].anchorMatched").value(true));

        // 手工触发接口可用（覆盖权限点与控制器装配）
        mockMvc.perform(post("/api/audit/anchor/run")
                        .param("date", "2026-03-04")
                        .header("X-FL-User", "u_auditor")
                        .header("X-FL-Roles", "SECURITY_AUDITOR")
                        .header("X-FL-Perms", "audit.anchor.run"))
                .andExpect(status().isOk());
    }

    @Test
    void contentTamperBreaksChainAndAnchor() throws Exception {
        ingest("evt_tamper_1", "tnt_tamper", "2026-04-01T08:00:00Z");
        ingest("evt_tamper_2", "tnt_tamper", "2026-04-01T09:00:00Z");
        anchorService.anchor(LocalDate.parse("2026-04-01"), "test");

        jdbc.update("UPDATE audit_event SET detail = ? WHERE id = 'evt_tamper_1'", "被篡改");

        AuditAnchorService.RangeReport report = anchorService.verifyRange("tnt_tamper", 1, 2);
        assertFalse(report.chainValid());
        assertFalse(report.anchorMatched());

        mockMvc.perform(get("/api/audit/anchor/verify")
                        .param("scope", "tnt_tamper")
                        .header("X-FL-User", "u_auditor")
                        .header("X-FL-Roles", "SECURITY_AUDITOR")
                        .header("X-FL-Perms", "audit.anchor.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].anchorMatched").value(false));
    }

    @Test
    void forgedAnchorSignatureIsDetected() throws Exception {
        ingest("evt_sig_1", "tnt_sig", "2026-05-01T08:00:00Z");
        anchorService.anchor(LocalDate.parse("2026-05-01"), "test");

        // 模拟攻击者同时改了锚定签名（链本身仍完整）
        jdbc.update("UPDATE audit_anchor SET signature = 'forged' WHERE scope = 'tnt_sig'");

        AuditAnchorService.RangeReport report = anchorService.verifyRange("tnt_sig", 1, 1);
        assertTrue(report.chainValid());
        assertFalse(report.anchorMatched());
    }

    private static AuditAnchorService.AnchorRow only(
            List<AuditAnchorService.AnchorRow> rows, String scope) {
        return rows.stream().filter(row -> scope.equals(row.scope())).findFirst()
                .orElseThrow(() -> new AssertionError("未生成锚定：" + scope));
    }

    private void ingest(String id, String tenantId, String occurredAt) throws Exception {
        mockMvc.perform(post("/api/audit/events")
                        .header("X-FL-User", "system")
                        .header("X-FL-Tenant", tenantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","tenantId":"%s","actorId":"u_zhangsan","actorName":"张三",
                                 "clientId":"fl-work","action":"ANCHOR_TEST","objectType":"oac",
                                 "objectId":"obj_anchor","result":"SUCCESS","detail":"锚定测试",
                                 "requestId":"req-anchor","ip":"127.0.0.1",
                                 "occurredAt":"%s"}
                                """.formatted(id, tenantId, occurredAt)))
                .andExpect(status().isOk());
    }
}
