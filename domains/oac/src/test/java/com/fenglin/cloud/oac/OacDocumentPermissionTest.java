package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 文档知识库：公开/部门/私有可见性、版本递增与全文搜索范围。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_document;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacDocumentPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void listScopesDocumentsByVisibility() throws Exception {
        JsonNode reader = read(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE",
                OacTestSupport.READ_ONLY, get("/api/oac/documents"), null);
        assertEquals(6, reader.path("total").asInt(), "只读用户仅可见公开文档");

        JsonNode writer = read(mockMvc, get("/api/oac/documents"), null);
        assertEquals(9, writer.path("total").asInt(), "文档维护者可见公开、部门与本人私有文档");

        JsonNode folders = read(mockMvc, get("/api/oac/document-folders"), null);
        assertEquals(3, folders.size());
        JsonNode policyFolder = folderOf(folders, "公司制度");
        assertEquals(3, policyFolder.path("documentCount").asInt());
        assertEquals("/研发知识库/接口规范", folderOf(folders, "接口规范").path("path").asText());
    }

    @Test
    @Order(2)
    void privateAndDepartmentDocumentsEnforcePermissions() throws Exception {
        // 只读用户不能读取部门文档与私有文档
        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                get("/api/oac/documents/doc_demo_002"), null, 403);
        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                get("/api/oac/documents/doc_demo_003"), null, 403);

        // 文档维护者可以读取部门文档，但仍不能读取他人私有文档
        JsonNode department = read(mockMvc, get("/api/oac/documents/doc_demo_002"), null);
        assertEquals("DEPARTMENT", department.path("visibility").asText());
        assertEquals("部门可见", department.path("visibilityLabel").asText());
        expectError(mockMvc, "tnt_demo", "u_writer", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/documents/doc_demo_003"), null, 403);

        // 所有者可以读取自己的私有文档
        JsonNode own = read(mockMvc, get("/api/oac/documents/doc_demo_003"), null);
        assertEquals("PRIVATE", own.path("visibility").asText());
        assertEquals("u_zhangsan", own.path("ownerId").asText());

        // 他人私有文档不可修改
        expectError(mockMvc, "tnt_demo", "u_writer", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                put("/api/oac/documents/doc_demo_003"), "{\"title\":\"越权修改\"}", 403);

        // 公开文档附带附件元数据
        JsonNode publicDoc = read(mockMvc, get("/api/oac/documents/doc_demo_001"), null);
        assertEquals(2, publicDoc.path("currentVersion").asInt());
        assertEquals(1, publicDoc.path("attachments").size());
    }

    @Test
    @Order(3)
    void createAndVersionDocument() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/documents"), """
                {"folderId":"fld_demo_003","title":"协同办公灰度方案","summary":"灰度与回滚",
                 "visibility":"PRIVATE","content":"灰度方案第一版：机密算法与回滚步骤",
                 "changeNote":"初稿"}
                """);
        String documentId = created.path("id").asText();
        assertEquals(1, created.path("currentVersion").asInt());
        assertTrue(created.path("content").asText().contains("机密算法"));

        JsonNode updated = read(mockMvc, put("/api/oac/documents/" + documentId), """
                {"content":"灰度方案第二版：补充租户隔离验证","changeNote":"补充隔离验证"}
                """);
        assertEquals(2, updated.path("currentVersion").asInt());
        assertTrue(updated.path("content").asText().contains("租户隔离"));

        JsonNode versions = read(mockMvc,
                get("/api/oac/documents/" + documentId + "/versions"), null);
        assertEquals(2, versions.size());
        assertEquals(2, versions.get(0).path("versionNo").asInt());
        assertEquals(1, versions.get(1).path("versionNo").asInt());

        JsonNode versionOne = read(mockMvc,
                get("/api/oac/documents/" + documentId + "/versions/1"), null);
        assertTrue(versionOne.path("content").asText().contains("机密算法"));

        // 他人即使持有文档维护权限也读不到该私有文档
        expectError(mockMvc, "tnt_demo", "u_writer", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/documents/" + documentId), null, 403);
    }

    @Test
    @Order(4)
    void searchRespectsVisibilityAndVersions() throws Exception {
        JsonNode ownSearch = read(mockMvc, get("/api/oac/documents/search?q=租户隔离"), null);
        assertTrue(ownSearch.path("total").asInt() >= 1);

        JsonNode otherSearch = read(mockMvc, "tnt_demo", "u_writer", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/documents/search?q=租户隔离"), null);
        assertEquals(0, otherSearch.path("total").asInt(), "搜索不得越过私有可见性");

        JsonNode publicSearch = read(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE",
                OacTestSupport.READ_ONLY, get("/api/oac/documents/search?q=协同办公"), null);
        assertTrue(publicSearch.path("total").asInt() >= 1);

        expectError(mockMvc, get("/api/oac/documents/search?q="), null, 400);
    }

    @Test
    @Order(5)
    void folderCreationValidatesParent() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/document-folders"),
                "{\"parentId\":\"fld_demo_002\",\"name\":\"会议材料\",\"sortOrder\":20}");
        assertEquals("/研发知识库/会议材料", created.path("path").asText());

        expectError(mockMvc, post("/api/oac/document-folders"),
                "{\"parentId\":\"fld_missing\",\"name\":\"越权目录\"}", 400);
        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                post("/api/oac/document-folders"), "{\"name\":\"只读目录\"}", 403);
    }

    private JsonNode folderOf(JsonNode folders, String name) {
        for (JsonNode folder : folders) {
            if (name.equals(folder.path("name").asText())) {
                return folder;
            }
        }
        throw new AssertionError("缺少文件夹：" + name);
    }
}
