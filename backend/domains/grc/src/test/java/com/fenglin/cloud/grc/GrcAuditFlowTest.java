package com.fenglin.cloud.grc;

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
 * 内控与审计冒烟链路：审计计划 → 项目 → 底稿 → 问题 → 整改验证闭环，另覆盖匿名举报与调查结案。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_audit_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcAuditFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void planProjectWorkpaperFindingRectificationLoop() throws Exception {
        JsonNode plan = read(post("/api/grc/audit/plans"), """
                {"name":"冒烟测试专项审计计划","planYear":2026,"planType":"SPECIAL",
                 "scope":"冒烟覆盖采购付款控制","startDate":"2026-12-01","endDate":"2026-12-31"}
                """);
        String planId = plan.path("id").asText();
        assertEquals("DRAFT", plan.path("status").asText());

        JsonNode approved = read(post("/api/grc/audit/plans/" + planId + "/approve"), null);
        assertEquals("APPROVED", approved.path("status").asText());
        assertTrue(approved.path("approvedAt").asText().length() > 10);

        JsonNode project = read(post("/api/grc/audit/projects"), """
                {"planId":"%s","name":"冒烟测试采购合规审计","auditType":"COMPLIANCE",
                 "objective":"验证采购审批控制","riskLevel":"HIGH",
                 "startDate":"2026-12-02","endDate":"2026-12-20","leadAuditor":"冒烟审计经理"}
                """.formatted(planId));
        String projectId = project.path("id").asText();
        assertEquals("PLANNED", project.path("status").asText());

        JsonNode started = read(post("/api/grc/audit/projects/" + projectId + "/start"), null);
        assertEquals("IN_PROGRESS", started.path("status").asText());

        JsonNode workpaper = read(post("/api/grc/audit/projects/" + projectId + "/workpapers"), """
                {"title":"采购订单审批抽样","procedureDesc":"抽取 20 笔订单核对审批层级",
                 "sampleSize":20,"conclusion":"发现 1 笔超授权"}
                """);
        String workpaperId = workpaper.path("id").asText();
        assertEquals("DRAFT", workpaper.path("status").asText());

        JsonNode submitted = read(post("/api/grc/audit/workpapers/" + workpaperId + "/submit"), null);
        assertEquals("SUBMITTED", submitted.path("status").asText());

        JsonNode reviewed = read(post("/api/grc/audit/workpapers/" + workpaperId + "/review"),
                "{\"conclusion\":\"底稿要素完整，复核通过\"}");
        assertEquals("REVIEWED", reviewed.path("status").asText());

        JsonNode finding = read(post("/api/grc/audit/findings"), """
                {"projectId":"%s","title":"采购订单超授权审批","description":"1 笔订单越权审批",
                 "severity":"HIGH","category":"CONTROL_OPERATION","responsibleDept":"采购中心",
                 "responsiblePerson":"采购经理","dueDate":"2026-12-31"}
                """.formatted(projectId));
        String findingId = finding.path("id").asText();
        assertEquals("OPEN", finding.path("status").asText());
        assertTrue(finding.path("findingNo").asText().startsWith("AF-"));

        JsonNode rectification = read(post("/api/grc/audit/findings/" + findingId + "/rectifications"), """
                {"action":"补办审批会签并调整授权矩阵","ownerName":"采购经理","dueDate":"2026-12-28"}
                """);
        String rectificationId = rectification.path("id").asText();
        assertEquals("PENDING", rectification.path("status").asText());

        JsonNode rectSubmit = read(post("/api/grc/audit/rectifications/" + rectificationId + "/submit"),
                "{\"evidence\":\"会签单与审批矩阵更新截图\"}");
        assertEquals("SUBMITTED", rectSubmit.path("status").asText());

        JsonNode verified = read(post("/api/grc/audit/rectifications/" + rectificationId + "/verify"),
                "{\"result\":\"VERIFY\",\"remark\":\"整改验证通过\"}");
        assertEquals("VERIFIED", verified.path("status").asText());

        JsonNode findings = read(get("/api/grc/audit/findings?projectId=" + projectId), null);
        assertEquals(1, findings.size());
        assertEquals("CLOSED", findings.path(0).path("status").asText());
        assertEquals(1, findings.path(0).path("verifiedRectificationCount").asInt());

        JsonNode closedProject = read(post("/api/grc/audit/projects/" + projectId + "/close"), null);
        assertEquals("CLOSED", closedProject.path("status").asText());

        JsonNode plans = read(get("/api/grc/audit/plans?status=COMPLETED"), null);
        assertTrue(plans.size() >= 1);

        assertEquals(1, eventCount(GrcTopics.AUDIT_FINDING_RAISED, findingId));
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event"
                + " WHERE topic = ? AND payload LIKE ?", String.class,
                GrcTopics.AUDIT_FINDING_RAISED, "%" + findingId + "%");
        JsonNode node = MAPPER.readTree(payload).path("payload");
        assertEquals(findingId, node.path("findingId").asText());
        assertEquals("HIGH", node.path("severity").asText());
        assertEquals("OPEN", node.path("status").asText());
        assertEquals(projectId, node.path("projectId").asText());
    }

    @Test
    void projectWithOpenFindingCannotClose() throws Exception {
        JsonNode project = read(post("/api/grc/audit/projects"), """
                {"planId":"apl_2026","name":"冒烟测试结项拦截","auditType":"OPERATIONAL",
                 "riskLevel":"MEDIUM","startDate":"2026-12-02","endDate":"2026-12-20"}
                """);
        String projectId = project.path("id").asText();
        read(post("/api/grc/audit/projects/" + projectId + "/start"), null);
        read(post("/api/grc/audit/findings"), """
                {"projectId":"%s","title":"冒烟未整改问题","severity":"MEDIUM",
                 "category":"COMPLIANCE","dueDate":"2027-01-31"}
                """.formatted(projectId));
        mockMvc.perform(as(post("/api/grc/audit/projects/" + projectId + "/close"),
                        "tnt_demo", "u_grc", "TENANT_ADMIN",
                        GrcTestSupport.LEGAL_AUDIT_PERMISSIONS.split(",")))
                .andExpect(status().isConflict());
    }

    @Test
    void anonymousReportAndInvestigation() throws Exception {
        JsonNode report = read(post("/api/grc/audit/reports"), """
                {"channel":"HOTLINE","category":"BRIBERY","anonymous":true,
                 "content":"冒烟测试匿名举报内容","receivedAt":"2026-12-16T09:00:00Z"}
                """);
        String reportId = report.path("id").asText();
        assertEquals("RECEIVED", report.path("status").asText());
        assertTrue(report.path("reporterCode").asText().startsWith("ANON-"));
        assertTrue(report.path("anonymous").asBoolean());

        JsonNode investigation = read(post("/api/grc/audit/reports/" + reportId + "/investigate"), """
                {"leadInvestigator":"审计经理","teamMembers":"审计部/人力资源部",
                 "startDate":"2026-12-17"}
                """);
        String investigationId = investigation.path("id").asText();
        assertEquals("ONGOING", investigation.path("status").asText());
        assertTrue(investigation.path("investigationNo").asText().startsWith("IV-"));

        JsonNode closed = read(post("/api/grc/audit/investigations/" + investigationId + "/close"),
                "{\"conclusion\":\"未发现违规，已结案\"}");
        assertEquals("CLOSED", closed.path("status").asText());

        JsonNode reports = read(get("/api/grc/audit/reports?status=CLOSED"), null);
        assertTrue(reports.size() >= 2);
    }

    private int eventCount(String topic, String findingId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = ? AND payload LIKE ?", Integer.class, topic,
                "%" + findingId + "%");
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
