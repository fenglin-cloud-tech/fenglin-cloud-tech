package com.fenglin.cloud.oac;

import java.util.HashSet;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 种子数据：档案借阅（待审批/借阅中/已归还/逾期）与知识文章版本可被接口直接读取。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_knowledge_seed;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacArchiveKnowledgeSeedDataTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedsArchiveCategoriesRecordsBorrowsAndLogs() throws Exception {
        assertEquals(3, count("oac_archive_category", "tnt_demo"));
        assertEquals(7, count("oac_archive_record", "tnt_demo"));
        assertEquals(8, count("oac_archive_version", "tnt_demo"));
        assertEquals(4, count("oac_archive_borrow", "tnt_demo"));
        assertEquals(4, count("oac_archive_access_log", "tnt_demo"));
        assertEquals(1, count("oac_archive_borrow", "tnt_second"));

        JsonNode borrows = read(mockMvc, get("/api/oac/archive-borrows"), null);
        assertEquals(4, borrows.path("total").asInt());
        Set<String> statuses = new HashSet<>();
        for (JsonNode item : borrows.path("items")) {
            statuses.add(item.path("status").asText());
        }
        assertTrue(statuses.contains("PENDING"));
        assertTrue(statuses.contains("APPROVED"));
        assertTrue(statuses.contains("RETURNED"));

        JsonNode record = read(mockMvc, get("/api/oac/archives/arc_demo_001"), null);
        assertEquals(2, record.path("versions").size());
        assertEquals("APPROVED", record.path("activeBorrow").path("status").asText());
        assertEquals(1, record.path("attachmentCount").asInt());
    }

    @Test
    void seedsKnowledgeSpacesArticlesVersionsAndComments() throws Exception {
        assertEquals(3, count("oac_knowledge_space", "tnt_demo"));
        assertEquals(4, count("oac_knowledge_category", "tnt_demo"));
        assertEquals(7, count("oac_knowledge_article", "tnt_demo"));
        assertEquals(9, count("oac_knowledge_article_version", "tnt_demo"));
        assertEquals(1, count("oac_knowledge_article_version", "tnt_second"));
        assertEquals(3, count("oac_knowledge_comment", "tnt_demo"));

        JsonNode article = read(mockMvc, get("/api/oac/knowledge/articles/kar_demo_001"), null);
        assertEquals(2, article.path("currentVersion").asInt());
        assertEquals(2, article.path("versions").size());
        assertFalse(article.path("publishedAt").asText().isBlank());
        assertEquals(2, article.path("comments").size());
        assertEquals(1, article.path("attachments").size());

        JsonNode versions = read(mockMvc,
                get("/api/oac/knowledge/articles/kar_demo_001/versions"), null);
        assertEquals(2, versions.size());
        assertTrue(versions.get(0).path("versionNo").asInt()
                > versions.get(1).path("versionNo").asInt());
    }

    private int count(String table, String tenantId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        return value == null ? 0 : value;
    }
}
