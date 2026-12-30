package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 源域回调失败：返回 424 FL160104，本地待办状态保持不变（不得“工作台已办、单据未审批”）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_callback_fail;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.todo-callback.mode=stub",
        "fl.workbench.todo-callback.stub-fail=true"
})
@AutoConfigureMockMvc
class WorkbenchTodoCallbackFailureTest {

    private static final String TENANT = "tnt_cb";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void callbackFailureKeepsClaimedStatus() throws Exception {
        mockMvc.perform(put("/api/internal/workbench/todos")
                        .header("X-FL-User", "service-sync")
                        .header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAppId":"fl-exp","businessId":"EXP-FAIL-1",
                                 "type":"EXPENSE_APPROVAL","title":"回调失败单据","status":"PENDING",
                                 "priority":"HIGH","applicant":"李四","category":"差旅",
                                 "submittedAt":"2026-12-10T08:00:00Z","dueAt":"2026-12-15T08:00:00Z",
                                 "link":"/apps/expense/reports/EXP-FAIL-1",
                                 "assignee":{"type":"USER","id":"u_cb"},"version":1}
                                """))
                .andExpect(status().isOk());

        String todoId = jdbc.queryForObject(
                "SELECT id FROM wb_todo WHERE tenant_id = ? AND business_id = ?",
                String.class, TENANT, "EXP-FAIL-1");

        mockMvc.perform(post("/api/workbench/todos/{todoId}/actions", todoId)
                        .header("X-FL-User", "u_cb").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"CLAIM\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workbench/todos/{todoId}/actions", todoId)
                        .header("X-FL-User", "u_cb").header("X-FL-Tenant", TENANT)
                        .header("X-FL-Perms", "workbench:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"COMPLETE\",\"comment\":\"同意\"}"))
                .andExpect(status().isFailedDependency())
                .andExpect(jsonPath("$.code").value("FL160104"));

        mockMvc.perform(get("/api/internal/workbench/todos/{todoId}", todoId)
                        .header("X-FL-User", "service-sync").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.todo.status").value("CLAIMED"));
    }
}
