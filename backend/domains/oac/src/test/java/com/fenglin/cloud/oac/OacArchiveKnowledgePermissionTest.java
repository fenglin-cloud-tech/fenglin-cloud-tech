package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 档案与知识库权限点：读、写、借阅、发布相互独立，缺权限时接口层直接 403。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_knowledge_perm;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacArchiveKnowledgePermissionTest {

    private static final String ARCHIVE_READER = "oac:archive:read";
    private static final String ARCHIVE_BORROWER = "oac:archive:read,oac:archive:borrow";
    private static final String KNOWLEDGE_READER = "oac:knowledge:read";
    private static final String KNOWLEDGE_WRITER = "oac:knowledge:read,oac:knowledge:write";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void archiveWriteAndBorrowPermissionsAreSeparated() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_READER,
                post("/api/oac/archives"),
                "{\"categoryId\":\"acat_demo_fin\",\"archiveNo\":\"AR-X\",\"title\":\"越权档案\"}",
                403);
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_READER,
                post("/api/oac/archive-categories"),
                "{\"code\":\"X\",\"name\":\"越权分类\"}", 403);
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_READER,
                post("/api/oac/archive-borrows"),
                "{\"recordId\":\"arc_demo_002\",\"reason\":\"越权借阅\"}", 403);

        assertEquals(7, read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_READER,
                get("/api/oac/archives"), null).path("total").asInt());

        var borrow = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_BORROWER,
                post("/api/oac/archive-borrows"),
                "{\"recordId\":\"arc_demo_002\",\"reason\":\"合规检查借阅\"}");
        assertEquals("PENDING", borrow.path("status").asText());
        assertEquals("u_lisi", borrow.path("borrowerId").asText());

        var mine = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", ARCHIVE_BORROWER,
                get("/api/oac/archive-borrows"), null);
        assertEquals(1, mine.path("total").asInt(), "无档案维护权限仅见本人借阅");
    }

    @Test
    void knowledgePublishIsSeparatedFromWrite() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", KNOWLEDGE_READER,
                post("/api/oac/knowledge-spaces"),
                "{\"code\":\"X\",\"name\":\"越权空间\"}", 403);

        var created = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", KNOWLEDGE_WRITER,
                post("/api/oac/knowledge/articles"),
                "{\"spaceId\":\"ksp_demo_company\",\"title\":\"权限校验文章\",\"content\":\"正文\","
                        + "\"visibility\":\"PUBLIC\"}");
        String articleId = created.path("id").asText();
        read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", KNOWLEDGE_WRITER,
                post("/api/oac/knowledge/articles/" + articleId + "/submit"), null);
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", KNOWLEDGE_WRITER,
                post("/api/oac/knowledge/articles/" + articleId + "/publish"), null, 403);

        var published = read(mockMvc, post("/api/oac/knowledge/articles/" + articleId
                + "/publish"), null);
        assertEquals("PUBLISHED", published.path("status").asText());
    }

    @Test
    void rejectRequiresPublishPermission() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", KNOWLEDGE_WRITER,
                post("/api/oac/knowledge/articles/kar_demo_006/reject"),
                "{\"reason\":\"越权驳回\"}", 403);
    }
}
