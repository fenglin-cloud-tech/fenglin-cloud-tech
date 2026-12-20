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
 * 统一待办主流程：筛选、详情、标记已读、通过、驳回与状态冲突。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_todo_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchTodoFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void listSupportsFiltersKeywordAndPaging() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos?type=SYSTEM_TASK"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].type").value("SYSTEM_TASK"));

        mockMvc.perform(as(get("/api/workbench/todos?status=PENDING"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(as(get("/api/workbench/todos?priority=HIGH"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("td_exp_exp_demo_001"));

        mockMvc.perform(as(get("/api/workbench/todos?keyword=信息安全"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("td_sys_demo_001"));

        mockMvc.perform(as(get("/api/workbench/todos?page=2&size=2"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.page").value(2))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1));

        mockMvc.perform(as(get("/api/workbench/todos?type=UNKNOWN"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }

    @Test
    @Order(2)
    void detailContainsFieldsAndTimeline() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos/td_exp_exp_demo_001"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(1280.5))
                .andExpect(jsonPath("$.data.currency").value("CNY"))
                .andExpect(jsonPath("$.data.detail.fields.length()").value(6))
                .andExpect(jsonPath("$.data.detail.timeline.length()").value(1));
    }

    @Test
    @Order(3)
    void markTodoReadClearsUnreadBadge() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_sys_demo_001/read"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unread").value(false))
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    @Order(4)
    void approveResolvesPendingTodo() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_exp_exp_demo_001/approve"), "tnt_demo",
                        "workbench:read", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"票据齐全，同意报销\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.unread").value(false))
                .andExpect(jsonPath("$.data.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.resolution.action").value("APPROVED"))
                .andExpect(jsonPath("$.data.resolution.comment").value("票据齐全，同意报销"));
    }

    @Test
    @Order(5)
    void approveResolvedTodoReturnsConflict() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_exp_exp_demo_001/approve"), "tnt_demo",
                        "workbench:read", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"重复审批\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));
    }

    @Test
    @Order(6)
    void rejectRequiresReason() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_exp_exp_second_001/reject"), "tnt_second",
                        "workbench:read", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL100400"));
    }

    @Test
    @Order(7)
    void rejectResolvesPendingTodoWithReason() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_exp_exp_second_001/reject"), "tnt_second",
                        "workbench:read", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"缺少供应商发票\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.resolution.action").value("REJECTED"))
                .andExpect(jsonPath("$.data.resolution.comment").value("缺少供应商发票"));
    }

    @Test
    @Order(8)
    void unknownTodoReturnsNotFound() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos/td_not_exist"), "tnt_demo", "workbench:read"))
                .andExpect(status().isNotFound());
    }
}
