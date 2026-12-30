package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 事件幂等：归档、借阅审批通过、知识发布只在业务状态真正跃迁时写入 Outbox，
 * 重复请求被状态机拦截，不重复产生事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_knowledge_event;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacArchiveKnowledgeEventIdempotencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void archiveEventEmittedOnce() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/archives"), """
                {"categoryId":"acat_demo_rd","archiveNo":"AR-EVT-001","title":"幂等归档测试",
                 "archiveLevel":"DOCUMENT","retentionYears":5}
                """);
        String recordId = created.path("id").asText();
        read(mockMvc, post("/api/oac/archives/" + recordId + "/archive"), null);
        assertEquals(1, countEvents(OacTopics.ARCHIVE_ARCHIVED));

        expectError(mockMvc, post("/api/oac/archives/" + recordId + "/archive"), null, 409);
        assertEquals(1, countEvents(OacTopics.ARCHIVE_ARCHIVED), "重复归档不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.ARCHIVE_ARCHIVED);
        assertTrue(payload.contains(recordId), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
        assertTrue(payload.contains("retentionUntil"), payload);
    }

    @Test
    @Order(2)
    void borrowEventEmittedOnceOnApproval() throws Exception {
        JsonNode requested = read(mockMvc, post("/api/oac/archive-borrows"), """
                {"recordId":"arc_demo_002","reason":"幂等借阅测试"}
                """);
        String borrowId = requested.path("id").asText();
        assertEquals(0, countEvents(OacTopics.ARCHIVE_BORROWED), "申请阶段不发借阅事件");

        read(mockMvc, post("/api/oac/archive-borrows/" + borrowId + "/approve"), null);
        assertEquals(1, countEvents(OacTopics.ARCHIVE_BORROWED));
        expectError(mockMvc, post("/api/oac/archive-borrows/" + borrowId + "/approve"), null,
                409);
        assertEquals(1, countEvents(OacTopics.ARCHIVE_BORROWED), "重复审批不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.ARCHIVE_BORROWED);
        assertTrue(payload.contains(borrowId), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
    }

    @Test
    @Order(3)
    void knowledgePublishEventEmittedOnce() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/knowledge/articles"), """
                {"spaceId":"ksp_demo_company","title":"幂等发布测试","content":"正文",
                 "visibility":"PUBLIC"}
                """);
        String articleId = created.path("id").asText();
        read(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/submit"), null);
        read(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/publish"), null);
        assertEquals(1, countEvents(OacTopics.KNOWLEDGE_PUBLISHED));

        expectError(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/publish"), null,
                409);
        assertEquals(1, countEvents(OacTopics.KNOWLEDGE_PUBLISHED), "重复发布不得重复发事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.KNOWLEDGE_PUBLISHED);
        assertTrue(payload.contains(articleId), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
        assertTrue(payload.contains("\"versionNo\":1"), payload);
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
