package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.createMeeting;
import static com.fenglin.cloud.oac.OacTestSupport.createTask;
import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static com.fenglin.cloud.oac.OacTestSupport.updateTaskStatus;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 协同办公冒烟链路：公告发布与已读 → 文档创建与版本 → 会议预约与纪要 → 任务流转与评论。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacSmokeFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void oacSmokeFromAnnouncementToTask() throws Exception {
        // 元数据与公告
        JsonNode meta = read(mockMvc, get("/api/oac/meta/options"), null);
        assertEquals(3, meta.path("announcementCategories").size());

        JsonNode announcements = read(mockMvc, get("/api/oac/announcements"), null);
        assertEquals(5, announcements.path("total").asInt());

        JsonNode detail = read(mockMvc, get("/api/oac/announcements/ann_demo_002"), null);
        assertEquals(1, detail.path("attachments").size());

        JsonNode createdAnnouncement = read(mockMvc, post("/api/oac/announcements"), """
                {"categoryId":"cat_ann_activity","title":"协同办公冒烟公告","summary":"冒烟链路",
                 "content":"公告→文档→会议→任务冒烟验证"}
                """);
        String announcementId = createdAnnouncement.path("id").asText();
        JsonNode published = read(mockMvc,
                post("/api/oac/announcements/" + announcementId + "/publish"), null);
        assertEquals("PUBLISHED", published.path("status").asText());

        JsonNode attachment = read(mockMvc, post("/api/oac/attachments"), """
                {"bizType":"ANNOUNCEMENT","bizId":"%s","fileName":"冒烟附件.pdf",
                 "fileUrl":"https://files.fenglin.cloud/oac/smoke.pdf","fileSize":10240,
                 "contentType":"application/pdf"}
                """.formatted(announcementId));
        assertEquals("冒烟附件.pdf", attachment.path("fileName").asText());
        assertEquals(1, read(mockMvc, get("/api/oac/attachments?bizType=ANNOUNCEMENT&bizId="
                + announcementId), null).size());

        JsonNode receipt = read(mockMvc,
                post("/api/oac/announcements/" + announcementId + "/read"), null);
        assertFalse(receipt.path("alreadyRead").asBoolean());

        // 文档与知识库
        assertEquals(3, read(mockMvc, get("/api/oac/document-folders"), null).size());
        JsonNode documents = read(mockMvc, get("/api/oac/documents"), null);
        assertEquals(9, documents.path("total").asInt());
        JsonNode search = read(mockMvc, get("/api/oac/documents/search?q=协同办公"), null);
        assertTrue(search.path("total").asInt() >= 1);

        JsonNode document = read(mockMvc, post("/api/oac/documents"), """
                {"folderId":"fld_demo_002","title":"协同办公冒烟记录","summary":"冒烟",
                 "visibility":"PUBLIC","content":"第一版冒烟记录","changeNote":"初稿"}
                """);
        String documentId = document.path("id").asText();
        JsonNode versionTwo = read(mockMvc, put("/api/oac/documents/" + documentId), """
                {"content":"第二版冒烟记录，覆盖会议与任务","changeNote":"补充会议任务"}
                """);
        assertEquals(2, versionTwo.path("currentVersion").asInt());
        assertEquals(2, read(mockMvc, get("/api/oac/documents/" + documentId + "/versions"),
                null).size());

        // 会议
        assertEquals(3, read(mockMvc, get("/api/oac/meeting-rooms"), null).size());
        JsonNode meeting = createMeeting(mockMvc, "room_demo_002", "2026-12-27T13:00:00",
                "2026-12-27T14:00:00", "协同办公冒烟会议");
        String meetingId = meeting.path("id").asText();
        read(mockMvc, put("/api/oac/meetings/" + meetingId + "/minutes"),
                "{\"content\":\"冒烟会议纪要：链路全部通过。\"}");
        JsonNode minutes = read(mockMvc, get("/api/oac/meetings/" + meetingId + "/minutes"), null);
        assertTrue(minutes.path("content").asText().contains("链路全部通过"));

        // 日程
        assertEquals(2, read(mockMvc, get("/api/oac/schedules"), null).size());
        JsonNode schedule = read(mockMvc, post("/api/oac/schedules"), """
                {"title":"冒烟个人日程","scheduleType":"PERSONAL",
                 "startTime":"2026-12-27T15:00:00","endTime":"2026-12-27T16:00:00",
                 "location":"研发讨论室","description":"冒烟验证"}
                """);
        assertEquals("PERSONAL", schedule.path("scheduleType").asText());

        // 任务
        JsonNode task = createTask(mockMvc, "协同办公冒烟任务", "u_zhangsan", "2026-12-28");
        String taskId = task.path("id").asText();
        assertEquals("TODO", task.path("status").asText());
        assertEquals("IN_PROGRESS", updateTaskStatus(mockMvc, taskId, "IN_PROGRESS")
                .path("status").asText());
        JsonNode comment = read(mockMvc, post("/api/oac/tasks/" + taskId + "/comments"),
                "{\"content\":\"冒烟评论：已完成公告到任务链路。\"}");
        assertEquals("u_zhangsan", comment.path("authorId").asText());
        JsonNode done = updateTaskStatus(mockMvc, taskId, "DONE");
        assertEquals("DONE", done.path("status").asText());
        assertFalse(done.path("completedAt").asText().isBlank());
        assertEquals(1, done.path("comments").size());

        // 事件与权限边界
        assertEquals(1, countEvents(OacTopics.ANNOUNCEMENT_PUBLISHED));
        assertEquals(1, countEvents(OacTopics.MEETING_CREATED));
        assertEquals(1, countEvents(OacTopics.TASK_ASSIGNED));

        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                post("/api/oac/announcements/" + announcementId + "/pin"),
                "{\"pinned\":true}", 403);
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
