package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 知识文章闭环：新建草稿 → 升版 → 提交审核 → 发布 → 全文检索，以及驳回后回到草稿与评论。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_knowledge_publish;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacKnowledgeVersionPublishTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void versionsPublishesAndSearchesArticle() throws Exception {
        assertEquals(2, read(mockMvc, get("/api/oac/knowledge-spaces"), null).size());

        JsonNode created = read(mockMvc, post("/api/oac/knowledge/articles"), """
                {"spaceId":"ksp_demo_company","categoryId":"kcat_demo_policy",
                 "title":"档案借阅操作说明","summary":"档案借阅申请与归还流程",
                 "content":"第一版：在协同办公档案管理中提交借阅申请，经档案管理员审批后到档案室领取。",
                 "keywords":"档案,借阅,归还","visibility":"PUBLIC","changeNote":"初稿"}
                """);
        String articleId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());
        assertEquals(1, created.path("currentVersion").asInt());

        JsonNode updated = read(mockMvc, put("/api/oac/knowledge/articles/" + articleId), """
                {"content":"第二版：借阅申请需填写事由与预计归还日期，审批通过后到档案室领取，归还时由档案管理员确认。",
                 "changeNote":"补充归还确认要求"}
                """);
        assertEquals(2, updated.path("currentVersion").asInt());
        assertEquals(2, updated.path("versions").size());

        JsonNode versions = read(mockMvc,
                get("/api/oac/knowledge/articles/" + articleId + "/versions"), null);
        assertEquals(2, versions.size());
        JsonNode v1 = read(mockMvc,
                get("/api/oac/knowledge/articles/" + articleId + "/versions/1"), null);
        assertTrue(v1.path("content").asText().contains("第一版"));

        JsonNode submitted = read(mockMvc,
                post("/api/oac/knowledge/articles/" + articleId + "/submit"), null);
        assertEquals("IN_REVIEW", submitted.path("status").asText());

        JsonNode published = read(mockMvc,
                post("/api/oac/knowledge/articles/" + articleId + "/publish"), null);
        assertEquals("PUBLISHED", published.path("status").asText());
        assertFalse(published.path("publishedAt").asText().isBlank());
        assertEquals(1, countEvents(OacTopics.KNOWLEDGE_PUBLISHED));

        expectError(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/publish"), null,
                409);
        assertEquals(1, countEvents(OacTopics.KNOWLEDGE_PUBLISHED));

        JsonNode search = read(mockMvc,
                get("/api/oac/knowledge/articles/search?q=档案借阅"), null);
        assertTrue(search.path("total").asInt() >= 1);
        boolean found = false;
        for (JsonNode item : search.path("items")) {
            if (articleId.equals(item.path("id").asText())) {
                found = true;
            }
        }
        assertTrue(found, "发布文章应可被全文检索命中");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?"
                + " ORDER BY created_at DESC LIMIT 1", String.class,
                OacTopics.KNOWLEDGE_PUBLISHED);
        assertTrue(payload.contains(articleId), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
    }

    @Test
    void rejectedArticleReturnsToDraftAfterEdit() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/knowledge/articles"), """
                {"spaceId":"ksp_demo_company","title":"待驳回的知识文章",
                 "content":"初稿内容", "visibility":"PUBLIC"}
                """);
        String articleId = created.path("id").asText();
        read(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/submit"), null);
        JsonNode rejected = read(mockMvc,
                post("/api/oac/knowledge/articles/" + articleId + "/reject"),
                "{\"reason\":\"缺少适用范围说明\"}");
        assertEquals("REJECTED", rejected.path("status").asText());
        assertEquals("缺少适用范围说明", rejected.path("rejectReason").asText());

        JsonNode edited = read(mockMvc, put("/api/oac/knowledge/articles/" + articleId),
                "{\"content\":\"补充适用范围后的正文\",\"changeNote\":\"按驳回意见修改\"}");
        assertEquals("DRAFT", edited.path("status").asText());
        assertEquals(2, edited.path("currentVersion").asInt());
    }

    @Test
    void commentsAppendAndReturnInDetail() throws Exception {
        int before = read(mockMvc,
                get("/api/oac/knowledge/articles/kar_demo_001/comments"), null).size();
        JsonNode comment = read(mockMvc,
                post("/api/oac/knowledge/articles/kar_demo_001/comments"),
                "{\"content\":\"请确认 2027 年标准是否沿用\"}");
        assertEquals("请确认 2027 年标准是否沿用", comment.path("content").asText());
        JsonNode detail = read(mockMvc, get("/api/oac/knowledge/articles/kar_demo_001"), null);
        assertEquals(before + 1, detail.path("comments").size());
        assertEquals(1, detail.path("attachments").size());
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
