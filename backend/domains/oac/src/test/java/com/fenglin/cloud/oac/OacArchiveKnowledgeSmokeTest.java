package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 「档案与知识」端到端冒烟：档案归档→借阅→归还，知识文章→版本→发布→检索。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_knowledge_smoke;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacArchiveKnowledgeSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void archiveFlowFromArchiveToBorrowAndReturn() throws Exception {
        assertEquals(2, read(mockMvc, get("/api/oac/archive-meta/options"), null)
                .path("levels").size());
        assertTrue(read(mockMvc, get("/api/oac/archives/retention-reminders"), null).size() >= 2);

        JsonNode created = read(mockMvc, post("/api/oac/archives"), """
                {"categoryId":"acat_demo_hr","archiveNo":"AR-2026-HR-900","title":"冒烟测试劳动合同案卷",
                 "description":"冒烟覆盖归档、借阅与归还","archiveLevel":"CASE_FILE",
                 "securityLevel":"CONFIDENTIAL","retentionYears":30}
                """);
        String recordId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());

        JsonNode archived = read(mockMvc, post("/api/oac/archives/" + recordId + "/archive"), null);
        assertEquals("ARCHIVED", archived.path("status").asText());
        assertEquals("已归档", archived.path("statusLabel").asText());

        JsonNode borrow = read(mockMvc, post("/api/oac/archive-borrows"), """
                {"recordId":"%s","reason":"冒烟借阅"}
                """.formatted(recordId));
        String borrowId = borrow.path("id").asText();
        JsonNode approved = read(mockMvc,
                post("/api/oac/archive-borrows/" + borrowId + "/approve"), null);
        assertEquals("APPROVED", approved.path("status").asText());

        JsonNode returned = read(mockMvc,
                post("/api/oac/archive-borrows/" + borrowId + "/return"), null);
        assertEquals("RETURNED", returned.path("status").asText());

        JsonNode search = read(mockMvc,
                get("/api/oac/archives/search?q=冒烟测试劳动合同"), null);
        assertTrue(search.path("total").asInt() >= 1);
        JsonNode detail = read(mockMvc, get("/api/oac/archives/" + recordId), null);
        assertEquals(1, detail.path("versions").size());
        assertTrue(read(mockMvc, get("/api/oac/archives/" + recordId + "/access-logs"), null)
                .size() >= 4);
    }

    @Test
    void knowledgeFlowFromDraftToPublishedAndSearchable() throws Exception {
        assertEquals(4, read(mockMvc, get("/api/oac/knowledge-meta/options"), null)
                .path("statuses").size());

        JsonNode created = read(mockMvc, post("/api/oac/knowledge/articles"), """
                {"spaceId":"ksp_demo_company","categoryId":"kcat_demo_guide",
                 "title":"档案与知识冒烟指南","summary":"冒烟覆盖文章版本与发布",
                 "content":"第一版：介绍档案借阅与知识发布流程。","keywords":"冒烟,档案,知识",
                 "visibility":"PUBLIC"}
                """);
        String articleId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());

        JsonNode updated = read(mockMvc, put("/api/oac/knowledge/articles/" + articleId),
                "{\"content\":\"第二版：补充档案归档与知识审核节点。\",\"changeNote\":\"冒烟升版\"}");
        assertEquals(2, updated.path("currentVersion").asInt());

        read(mockMvc, post("/api/oac/knowledge/articles/" + articleId + "/submit"), null);
        JsonNode published = read(mockMvc,
                post("/api/oac/knowledge/articles/" + articleId + "/publish"), null);
        assertEquals("PUBLISHED", published.path("status").asText());

        JsonNode search = read(mockMvc,
                get("/api/oac/knowledge/articles/search?q=档案与知识冒烟"), null);
        assertTrue(search.path("total").asInt() >= 1);
        boolean found = false;
        for (JsonNode item : search.path("items")) {
            if (articleId.equals(item.path("id").asText())) {
                found = true;
            }
        }
        assertTrue(found);

        JsonNode detail = read(mockMvc, get("/api/oac/knowledge/articles/" + articleId), null);
        assertEquals(2, detail.path("versions").size());
        assertTrue(detail.path("viewCount").asInt() >= 1);
    }
}
