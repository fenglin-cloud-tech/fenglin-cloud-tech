package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 消息中心：分类/已读筛选、单条已读、按分类全部已读与未读计数。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_message_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchMessageFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void listSupportsCategoryStatusKeywordAndPaging() throws Exception {
        mockMvc.perform(as(get("/api/workbench/messages?category=APPROVAL"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].category").value("APPROVAL"));

        mockMvc.perform(as(get("/api/workbench/messages?status=UNREAD"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.counts.unread").value(3));

        mockMvc.perform(as(get("/api/workbench/messages?keyword=维护"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("msg_demo_002"));

        mockMvc.perform(as(get("/api/workbench/messages?page=1&size=2"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.total").value(4));
    }

    @Test
    @Order(2)
    void readSingleMessageUpdatesUnreadCount() throws Exception {
        mockMvc.perform(as(post("/api/workbench/messages/msg_demo_001/read"), "tnt_demo",
                        "workbench:message:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("msg_demo_001"))
                .andExpect(jsonPath("$.data.read").value(true))
                .andExpect(jsonPath("$.data.unreadCount").value(2));
    }

    @Test
    @Order(3)
    void readAllByCategoryOnlyAffectsThatCategory() throws Exception {
        mockMvc.perform(as(post("/api/workbench/messages/read-all"), "tnt_demo",
                        "workbench:message:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"SECURITY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    @Order(4)
    void readAllClearsRemainingUnread() throws Exception {
        mockMvc.perform(as(post("/api/workbench/messages/read-all"), "tnt_demo",
                        "workbench:message:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
    }

    @Test
    @Order(5)
    void unknownMessageReturnsNotFound() throws Exception {
        mockMvc.perform(as(post("/api/workbench/messages/msg_not_exist/read"), "tnt_demo",
                        "workbench:message:write"))
                .andExpect(status().isNotFound());
    }
}
