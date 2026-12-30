package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 跨租户隔离：档案、借阅与知识文章均只能访问本租户数据，跨租户详情返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_knowledge_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacArchiveKnowledgeTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void isolatesArchiveAndBorrowData() throws Exception {
        JsonNode demoArchives = read(mockMvc, get("/api/oac/archives"), null);
        assertEquals(7, demoArchives.path("total").asInt());

        JsonNode secondArchives = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/archives"), null);
        assertEquals(1, secondArchives.path("total").asInt());
        assertEquals("arc_second_001", secondArchives.path("items").get(0).path("id").asText());

        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/archives/arc_demo_001"), null, 404);
        expectError(mockMvc, "tnt_demo", "u_zhangsan", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/archives/arc_second_001"), null,
                404);

        JsonNode secondBorrows = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/archive-borrows"), null);
        assertEquals(1, secondBorrows.path("total").asInt());
        assertEquals("bor_second_001", secondBorrows.path("items").get(0).path("id").asText());
        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS,
                MockMvcRequestBuilders.post(
                        "/api/oac/archive-borrows/bor_demo_003/approve"), null, 404);

        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/archives/arc_demo_001/versions"),
                null, 404);
    }

    @Test
    void isolatesKnowledgeSpacesAndArticles() throws Exception {
        JsonNode secondSpaces = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge-spaces"), null);
        assertEquals(1, secondSpaces.size());
        assertEquals("ksp_second_mfg", secondSpaces.get(0).path("id").asText());

        JsonNode secondArticles = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles"), null);
        assertEquals(1, secondArticles.path("total").asInt());
        assertEquals("kar_second_001",
                secondArticles.path("items").get(0).path("id").asText());

        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles/kar_demo_001"),
                null, 404);
        expectError(mockMvc, "tnt_demo", "u_zhangsan", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles/kar_second_001"),
                null, 404);

        JsonNode secondSearch = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/knowledge/articles/search?q=差旅"),
                null);
        assertEquals(0, secondSearch.path("total").asInt());
        assertFalse(secondSearch.path("items").elements().hasNext());
    }
}
