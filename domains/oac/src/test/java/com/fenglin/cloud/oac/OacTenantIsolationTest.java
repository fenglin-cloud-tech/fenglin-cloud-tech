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

/**
 * 跨租户隔离：公告、文档、会议、日程与任务均只能看到本租户数据，跨租户详情返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void keepsTenantDataIsolated() throws Exception {
        JsonNode demoAnnouncements = read(mockMvc, get("/api/oac/announcements"), null);
        assertEquals(5, demoAnnouncements.path("total").asInt());
        JsonNode secondAnnouncements = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/announcements"), null);
        assertEquals(1, secondAnnouncements.path("total").asInt());
        assertEquals("ann_second_001",
                secondAnnouncements.path("items").get(0).path("id").asText());

        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/announcements/ann_demo_001"), null, 404);

        JsonNode demoDocuments = read(mockMvc, get("/api/oac/documents"), null);
        assertEquals(9, demoDocuments.path("total").asInt());
        JsonNode secondDocuments = read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/documents"), null);
        assertEquals(1, secondDocuments.path("total").asInt());
        assertEquals("doc_second_001",
                secondDocuments.path("items").get(0).path("id").asText());

        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/documents/doc_demo_001"), null, 404);

        assertEquals(3, read(mockMvc, get("/api/oac/meeting-rooms"), null).size());
        assertEquals(1, read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/meeting-rooms"), null).size());

        assertEquals(5, read(mockMvc, get("/api/oac/meetings"), null).path("total").asInt());
        assertEquals(1, read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/meetings"), null)
                .path("total").asInt());
        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/meetings/meet_demo_001"), null, 404);

        assertEquals(2, read(mockMvc, get("/api/oac/schedules"), null).size());
        assertEquals(1, read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/schedules"), null).size());

        assertEquals(9, read(mockMvc, get("/api/oac/tasks"), null).path("total").asInt());
        assertEquals(2, read(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN",
                OacTestSupport.ALL_PERMISSIONS, get("/api/oac/tasks"), null).path("total").asInt());
        expectError(mockMvc, "tnt_second", "u_lisi", "OA_ADMIN", OacTestSupport.ALL_PERMISSIONS,
                get("/api/oac/tasks/task_demo_001"), null, 404);
    }
}
