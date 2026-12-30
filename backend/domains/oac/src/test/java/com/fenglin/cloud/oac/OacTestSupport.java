package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 协同办公测试辅助：模拟网关注入的受信身份头，并提供常用请求封装。
 */
final class OacTestSupport {

    static final String ALL_PERMISSIONS = "oac:read,oac:announcement:write,oac:document:write,"
            + "oac:meeting:write,oac:task:write,oac:archive:read,oac:archive:write,"
            + "oac:archive:borrow,oac:knowledge:read,oac:knowledge:write,oac:knowledge:publish,"
            + "oac:admin:read,oac:admin:write,oac:admin:approve";
    static final String READ_ONLY = "oac:read";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private OacTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "协同测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", permissions);
    }

    static JsonNode read(MockMvc mockMvc, MockHttpServletRequestBuilder builder, String body)
            throws Exception {
        return read(mockMvc, "tnt_demo", "u_zhangsan", "OA_ADMIN", ALL_PERMISSIONS, builder, body);
    }

    static JsonNode read(MockMvc mockMvc, String tenantId, String userId, String role,
                         String permissions, MockHttpServletRequestBuilder builder, String body)
            throws Exception {
        MockHttpServletRequestBuilder request = as(builder, tenantId, userId, role, permissions);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }

    static String readRaw(MockMvc mockMvc, MockHttpServletRequestBuilder builder, String body)
            throws Exception {
        MockHttpServletRequestBuilder request = as(builder, "tnt_demo", "u_zhangsan", "OA_ADMIN",
                ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    static void expectError(MockMvc mockMvc, MockHttpServletRequestBuilder builder, String body,
                            int expectedStatus) throws Exception {
        expectError(mockMvc, "tnt_demo", "u_zhangsan", "OA_ADMIN", ALL_PERMISSIONS, builder, body,
                expectedStatus);
    }

    static void expectError(MockMvc mockMvc, String tenantId, String userId, String role,
                            String permissions, MockHttpServletRequestBuilder builder, String body,
                            int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = as(builder, tenantId, userId, role, permissions);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        mockMvc.perform(request).andExpect(status().is(expectedStatus));
    }

    static JsonNode createMeeting(MockMvc mockMvc, String roomId, String start, String end,
                                  String title) throws Exception {
        return read(mockMvc, post("/api/oac/meetings"), """
                {"title":"%s","roomId":"%s","startTime":"%s","endTime":"%s",
                 "agenda":"测试会议","reminderMinutes":15,
                 "participants":[{"userId":"u_tadmin","userName":"租户管理员"}]}
                """.formatted(title, roomId, start, end));
    }

    static JsonNode createTask(MockMvc mockMvc, String title, String assigneeId, String dueDate)
            throws Exception {
        return read(mockMvc, post("/api/oac/tasks"), """
                {"title":"%s","description":"测试任务","taskType":"TEAM",
                 "assigneeId":"%s","assigneeName":"%s","priority":"HIGH","dueDate":"%s"}
                """.formatted(title, assigneeId, assigneeId, dueDate));
    }

    static JsonNode updateTaskStatus(MockMvc mockMvc, String taskId, String status)
            throws Exception {
        return read(mockMvc, put("/api/oac/tasks/" + taskId),
                "{\"status\":\"" + status + "\"}");
    }

    static JsonNode announcementDetail(MockMvc mockMvc, String announcementId) throws Exception {
        return read(mockMvc, get("/api/oac/announcements/" + announcementId), null);
    }
}
