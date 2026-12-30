package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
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
 * 知识库可见性：公开全员可见、部门需维护权限、私有仅作者；草稿与审核中文章不对外。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_knowledge_visibility;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacKnowledgeVisibilityTest {

    private static final String READER = "oac:read,oac:knowledge:read";
    private static final String WRITER = "oac:read,oac:knowledge:read,oac:knowledge:write";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void filtersSpacesByVisibility() throws Exception {
        assertEquals(1, read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge-spaces"), null).size());
        assertEquals(2, read(mockMvc, "tnt_demo", "u_zhangsan", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge-spaces"), null).size());
        assertEquals(3, read(mockMvc, "tnt_demo", "u_tadmin", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge-spaces"), null).size());
    }

    @Test
    void filtersArticlesByVisibilityAndStatus() throws Exception {
        JsonNode readerPage = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge/articles"), null);
        assertEquals(2, readerPage.path("total").asInt(), "只读用户仅可见公开已发布文章");

        JsonNode writerPage = read(mockMvc, "tnt_demo", "u_zhangsan", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge/articles"), null);
        assertEquals(6, writerPage.path("total").asInt(), "维护者可见本部门文章与本人草稿");

        JsonNode adminPage = read(mockMvc, "tnt_demo", "u_zhangsan", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles"), null);
        assertEquals(6, adminPage.path("total").asInt(), "维护者可见公开、部门与本人草稿");

        JsonNode ownerPage = read(mockMvc, "tnt_demo", "u_tadmin", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles"), null);
        assertEquals(4, ownerPage.path("total").asInt(),
                "租户管理员可见公开、部门与本人私有文章");

        JsonNode privateOnly = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge/articles?visibility=PRIVATE"), null);
        assertEquals(0, privateOnly.path("total").asInt());
    }

    @Test
    void enforcesDetailVisibility() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge/articles/kar_demo_004"), null, 403);
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge/articles/kar_demo_003"), null, 403);
        expectError(mockMvc, "tnt_demo", "u_tadmin", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge/articles/kar_demo_005"), null, 403);

        JsonNode department = read(mockMvc, "tnt_demo", "u_zhangsan", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge/articles/kar_demo_003"), null);
        assertEquals("DEPARTMENT", department.path("visibility").asText());
        assertEquals("部门可见", department.path("visibilityLabel").asText());

        JsonNode privateArticle = read(mockMvc, "tnt_demo", "u_tadmin", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge/articles/kar_demo_004"), null);
        assertEquals("PRIVATE", privateArticle.path("visibility").asText());
    }

    @Test
    void searchRespectsVisibilityAndSpaceAccess() throws Exception {
        JsonNode readerSearch = read(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge/articles/search?q=薪酬"), null);
        assertEquals(0, readerSearch.path("total").asInt());
        JsonNode adminSearch = read(mockMvc, "tnt_demo", "u_tadmin", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/knowledge/articles/search?q=薪酬"), null);
        assertEquals(1, adminSearch.path("total").asInt());

        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                get("/api/oac/knowledge-spaces/ksp_demo_rd/categories"), null, 403);
        assertEquals(1, read(mockMvc, "tnt_demo", "u_zhangsan", "EMPLOYEE", WRITER,
                get("/api/oac/knowledge-spaces/ksp_demo_rd/categories"), null).size());
    }

    @Test
    void readOnlyUserCannotWriteOrComment() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                post("/api/oac/knowledge/articles"),
                "{\"spaceId\":\"ksp_demo_company\",\"title\":\"越权文章\",\"content\":\"正文\"}", 403);
        expectError(mockMvc, "tnt_demo", "u_lisi", "EMPLOYEE", READER,
                post("/api/oac/knowledge/articles/kar_demo_001/comments"),
                "{\"content\":\"越权评论\"}", 403);
        expectError(mockMvc, "tnt_demo", "u_zhangsan", "EMPLOYEE", WRITER,
                post("/api/oac/knowledge/articles/kar_demo_001/publish"), null, 403);
    }
}
