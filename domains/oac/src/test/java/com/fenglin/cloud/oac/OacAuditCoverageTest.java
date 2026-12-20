package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.fenglin.cloud.oac.OacTestSupport.createMeeting;
import static com.fenglin.cloud.oac.OacTestSupport.createTask;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 变更类操作审计埋点覆盖：公告、文档、会议、任务、档案、知识、行政七个域各发起一个写操作，
 * 断言审计事件经本地事务性 Outbox（topic=fl.audit.event）与业务写入同事务落库。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacAuditCoverageTest {

    private static final String AUDIT_TOPIC = "fl.audit.event";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void writeOperationsAreAuditedToOutbox() throws Exception {
        read(mockMvc, post("/api/oac/announcements"), """
                {"categoryId":"cat_ann_activity","title":"审计埋点公告","summary":"审计埋点",
                 "content":"公告写操作审计埋点验证"}
                """);
        read(mockMvc, post("/api/oac/documents"), """
                {"folderId":"fld_demo_002","title":"审计埋点文档","summary":"审计埋点",
                 "visibility":"PUBLIC","content":"文档写操作审计埋点验证","changeNote":"初稿"}
                """);
        createMeeting(mockMvc, "room_demo_002", "2026-12-29T09:00:00", "2026-12-29T10:00:00",
                "审计埋点会议");
        createTask(mockMvc, "审计埋点任务", "u_zhangsan", "2026-12-30");
        read(mockMvc, post("/api/oac/archives"), """
                {"categoryId":"acat_demo_hr","archiveNo":"AR-2026-HR-AUDIT",
                 "title":"审计埋点档案案卷","description":"档案写操作审计埋点验证",
                 "archiveLevel":"CASE_FILE","securityLevel":"INTERNAL","retentionYears":10}
                """);
        read(mockMvc, post("/api/oac/knowledge/articles"), """
                {"spaceId":"ksp_demo_company","categoryId":"kcat_demo_guide",
                 "title":"审计埋点知识文章","summary":"审计埋点",
                 "content":"知识文章写操作审计埋点验证","visibility":"PUBLIC"}
                """);
        read(mockMvc, post("/api/oac/admin/dorm-rooms"), """
                {"building":"Z 座","roomNo":"9901","capacity":4,"gender":"MIXED"}
                """);

        List<String> payloads = jdbc.queryForList(
                "SELECT payload FROM outbox_event WHERE topic = ?", String.class, AUDIT_TOPIC);
        assertEquals(7, payloads.size(), "每个写操作应产生一条审计事件：" + payloads);
        String auditTrail = String.join("\n", payloads);
        for (String action : List.of("OAC_ANNOUNCEMENT_CREATE", "OAC_DOCUMENT_CREATE",
                "OAC_MEETING_CREATE", "OAC_TASK_CREATE", "OAC_ARCHIVE_RECORD_CREATE",
                "OAC_KNOWLEDGE_ARTICLE_CREATE", "OAC_ADMIN_DORM_ROOM_CREATE")) {
            assertTrue(auditTrail.contains(action), "缺少审计 action：" + action);
        }
        assertTrue(auditTrail.contains("\"tenantId\":\"tnt_demo\""), auditTrail);
        assertTrue(auditTrail.contains("\"objectType\":\"oac_announcement\""), auditTrail);
        assertTrue(auditTrail.contains("\"objectType\":\"oac_admin_dorm_room\""), auditTrail);
    }
}
