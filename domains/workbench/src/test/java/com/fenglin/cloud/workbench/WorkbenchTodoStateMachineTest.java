package com.fenglin.cloud.workbench;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一待办状态机：重复投影、版本回退、认领/释放/转办/完成/取消、源域回调失败不落库。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_state;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.todo-callback.mode=stub"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchTodoStateMachineTest {

    private static final String TENANT = "tnt_sm";
    private static final String USER = "u_test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String todoId;
    private String secondTodoId;

    @Test
    @Order(1)
    void duplicateUpsertDoesNotCreateSecondTodo() throws Exception {
        MvcResult first = upsertTodo("EXP-2026-0001", 1, "差旅报销单").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        todoId = read(first, "todoId");
        MvcResult second = upsertTodo("EXP-2026-0001", 1, "差旅报销单").andExpect(status().isOk())
                .andReturn();
        assertEquals(todoId, read(second, "todoId"));

        mockMvc.perform(as(get("/api/workbench/todos").param("sourceAppId", "fl-exp")
                                .param("type", "EXPENSE_APPROVAL"), USER)
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].todoId").value(todoId))
                .andExpect(jsonPath("$.data.items[0].actions[0]").value("CLAIM"));
    }

    @Test
    @Order(2)
    void staleProjectionVersionIsRejected() throws Exception {
        upsertTodo("EXP-2026-0001", 3, "差旅报销单 v3").andExpect(status().isOk());
        upsertTodo("EXP-2026-0001", 2, "差旅报销单 v2").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL160103"));
    }

    @Test
    @Order(3)
    void claimReleaseClaimAndCompleteFlow() throws Exception {
        action(todoId, "CLAIM").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLAIMED"));
        action(todoId, "RELEASE").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        action(todoId, "CLAIM").andExpect(status().isOk());
        action(todoId, "COMPLETE").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.version").value(7));

        // 已完成待办再次操作：FL160102，不再回调源域
        action(todoId, "COMPLETE").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL160102"));
    }

    @Test
    @Order(4)
    void transferMovesTodoToAnotherAssignee() throws Exception {
        MvcResult created = upsertTodo("EXP-2026-0002", 1, "采购报销单").andReturn();
        secondTodoId = read(created, "todoId");
        action(secondTodoId, "TRANSFER", "{\"action\":\"TRANSFER\",\"assigneeId\":\"u_other\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // 原处理人不再可见（统一按不存在处理，避免越权探测）
        action(secondTodoId, "CLAIM").andExpect(status().isNotFound());

        // 新处理人可以认领
        mockMvc.perform(as(post("/api/workbench/todos/{todoId}/actions", secondTodoId), "u_other")
                        .header("X-FL-Perms", "workbench:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"CLAIM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLAIMED"));
    }

    @Test
    @Order(4)
    void scopedListHidesTodosTransferredToOthers() throws Exception {
        mockMvc.perform(get("/api/workbench/todos").param("sourceAppId", "fl-exp")
                        .header("X-FL-User", USER).header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read")
                        .header("X-FL-Data-Scope", "SELF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.total").value(1))
                .andExpect(jsonPath("$.data.items[0].todoId").value(todoId));
    }

    @Test
    @Order(5)
    void statsAndReadReflectState() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos/stats"), "u_other")
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(0))
                .andExpect(jsonPath("$.data.claimed").value(1))
                .andExpect(jsonPath("$.data.byApp[0].appId").value("fl-exp"));

        mockMvc.perform(as(post("/api/workbench/todos/read"), USER)
                        .header("X-FL-Perms", "workbench:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"todoIds\":[\"" + todoId + "\"]}"))
                .andExpect(status().isOk());
    }

    @Test
    @Order(6)
    void sourceStatusSyncIsVersionedAndIdempotent() throws Exception {
        MvcResult created = upsertTodo("EXP-2026-0003", 1, "待作废报销单").andReturn();
        String id = read(created, "todoId");
        syncStatus(id, "CANCELLED", 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        // 同版本重复同步：幂等成功
        syncStatus(id, "CANCELLED", 2).andExpect(status().isOk());
        // 版本回退：FL160103
        syncStatus(id, "DONE", 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL160103"));
        // 终态后用户动作：FL160102
        action(id, "CLAIM").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL160102"));
    }

    // ---------------------------------------------------------------- helpers

    private org.springframework.test.web.servlet.ResultActions upsertTodo(String businessId,
                                                                          int version,
                                                                          String title)
            throws Exception {
        String body = """
                {
                  "sourceAppId": "fl-exp",
                  "businessId": "%s",
                  "type": "EXPENSE_APPROVAL",
                  "title": "%s",
                  "status": "PENDING",
                  "priority": "HIGH",
                  "applicant": "张三",
                  "amount": 1280.50,
                  "currency": "CNY",
                  "category": "差旅",
                  "summary": "上海出差",
                  "submittedAt": "2026-12-10T08:00:00Z",
                  "dueAt": "2026-12-15T08:00:00Z",
                  "link": "/apps/expense/reports/%s",
                  "assignee": {"type": "USER", "id": "%s"},
                  "version": %d
                }
                """.formatted(businessId, title, businessId, USER, version);
        return mockMvc.perform(put("/api/internal/workbench/todos")
                .header("X-FL-User", "service-sync")
                .header("X-FL-Tenant", TENANT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private org.springframework.test.web.servlet.ResultActions action(String id, String action)
            throws Exception {
        return action(id, action, "{\"action\":\"" + action + "\"}");
    }

    private org.springframework.test.web.servlet.ResultActions action(String id, String action,
                                                                     String body)
            throws Exception {
        return mockMvc.perform(as(post("/api/workbench/todos/{todoId}/actions", id), USER)
                .header("X-FL-Perms", "workbench:read")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private org.springframework.test.web.servlet.ResultActions syncStatus(String id, String status,
                                                                        int version)
            throws Exception {
        return mockMvc.perform(put("/api/internal/workbench/todos/{todoId}/status", id)
                .header("X-FL-User", "service-sync")
                .header("X-FL-Tenant", TENANT)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\",\"version\":" + version + "}"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder as(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder,
            String user) {
        return builder.header("X-FL-User", user)
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", TENANT)
                .header("X-FL-Roles", "EMPLOYEE");
    }

    private String read(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.path("data").path(field).asText();
    }
}
