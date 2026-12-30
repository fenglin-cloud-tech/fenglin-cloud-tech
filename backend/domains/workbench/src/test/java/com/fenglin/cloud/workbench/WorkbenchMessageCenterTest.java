package com.fenglin.cloud.workbench;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 消息中心：投递去重、收件人隔离、打开即已读、归档、订阅偏好与模板变量校验。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_message_center;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchMessageCenterTest {

    private static final String TENANT = "tnt_msg";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String userMessageId;
    private String broadcastId;

    @Test
    @Order(1)
    void duplicateDedupeKeyReturnsFirstMessage() throws Exception {
        MvcResult first = create("""
                {"category":"APPROVAL","title":"报销单待审批","body":"请处理",
                 "level":"INFO","audience":{"userId":"u_a"},"dedupeKey":"dup-1"}
                """).andExpect(status().isOk()).andReturn();
        userMessageId = read(first, "messageId");

        MvcResult second = create("""
                {"category":"APPROVAL","title":"重复投递标题","body":"重复",
                 "level":"INFO","audience":{"userId":"u_a"},"dedupeKey":"dup-1"}
                """).andExpect(status().isOk()).andReturn();
        assertEquals(userMessageId, read(second, "messageId"));
        assertEquals("报销单待审批", read(second, "title"));
    }

    @Test
    @Order(2)
    void recipientsAreIsolated() throws Exception {
        mockMvc.perform(list("u_a")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.items[0].messageId").value(userMessageId));

        mockMvc.perform(list("u_b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.unreadCount").value(0));
    }

    @Test
    @Order(3)
    void tenantWideMessageIsVisibleToAllUsers() throws Exception {
        MvcResult result = create("""
                {"category":"SYSTEM","title":"系统维护通知","body":"今晚 22:00 维护",
                 "level":"WARN","audience":{"tenantWide":true}}
                """).andExpect(status().isOk()).andReturn();
        broadcastId = read(result, "messageId");

        mockMvc.perform(list("u_a")).andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(list("u_b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    @Order(4)
    void readIsPerRecipient() throws Exception {
        mockMvc.perform(post("/api/workbench/messages/{id}/read", userMessageId)
                        .header("X-FL-User", "u_a").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read,workbench:message:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        mockMvc.perform(list("u_a")).andExpect(jsonPath("$.data.unreadCount").value(1));
        mockMvc.perform(list("u_b")).andExpect(jsonPath("$.data.unreadCount").value(1));

        // 打开详情即已读（租户广播消息按用户落收件人）
        mockMvc.perform(get("/api/workbench/messages/{id}", broadcastId)
                        .header("X-FL-User", "u_b").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true))
                .andExpect(jsonPath("$.data.messageId").value(broadcastId));
        mockMvc.perform(list("u_b")).andExpect(jsonPath("$.data.unreadCount").value(0));
    }

    @Test
    @Order(5)
    void archiveHidesMessageFromDefaultList() throws Exception {
        mockMvc.perform(post("/api/workbench/messages/{id}/archive", userMessageId)
                        .header("X-FL-User", "u_a").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read,workbench:message:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(true));

        mockMvc.perform(list("u_a")).andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(list("u_a").param("archived", "true"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].messageId").value(userMessageId));
    }

    @Test
    @Order(6)
    void preferencesRoundTrip() throws Exception {
        mockMvc.perform(get("/api/workbench/messages/preferences")
                        .header("X-FL-User", "u_a").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.channels.INBOX").value(true));

        mockMvc.perform(put("/api/workbench/messages/preferences")
                        .header("X-FL-User", "u_a").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channels":{"INBOX":true,"EMAIL":false,"SMS":false,"IM":true,
                                 "PUSH":false},
                                 "quietHours":{"enabled":true,"start":"22:00","end":"08:00",
                                 "timezone":"Asia/Shanghai"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quietHours.enabled").value(true));

        mockMvc.perform(get("/api/workbench/messages/preferences")
                        .header("X-FL-User", "u_a").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(jsonPath("$.data.channels.EMAIL").value(false));
    }

    @Test
    @Order(7)
    void templateRenderingAndMissingVariable() throws Exception {
        create("""
                {"templateCode":"TODO_APPROVAL","audience":{"userId":"u_a"},
                 "variables":{"todoTitle":"差旅报销","applicant":"张三",
                 "businessType":"费用报销"}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("待办「差旅报销」待处理"));

        create("""
                {"templateCode":"TODO_APPROVAL","audience":{"userId":"u_a"},
                 "variables":{"todoTitle":"差旅报销"}}
                """)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL160105"));
    }

    @Test
    @Order(8)
    void roleAudienceFailsExplicitlyUntilDirectoryIsWired() throws Exception {
        create("""
                {"category":"SYSTEM","title":"角色广播","body":"内容",
                 "audience":{"roleCode":"FINANCE_MANAGER"}}
                """)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL160105"));
    }

    private ResultActions create(String body) throws Exception {
        return mockMvc.perform(post("/api/internal/workbench/messages")
                .header("X-FL-User", "service-sync")
                .header("X-FL-Tenant", TENANT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private MockHttpServletRequestBuilder list(String user) {
        return get("/api/workbench/messages")                .header("X-FL-User", user)
                .header("X-FL-Tenant", TENANT)
                .header("X-FL-Perms", "workbench:read");
    }

    private String read(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.path("data").path(field).asText();
    }
}
