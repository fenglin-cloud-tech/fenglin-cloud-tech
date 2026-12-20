package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：待办、消息、应用与统计只返回当前租户数据，跨租户访问详情/消息一律 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void todosAreScopedByTenant() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.counts.total").value(3))
                .andExpect(jsonPath("$.data.counts.pending").value(2))
                .andExpect(jsonPath("$.data.counts.unread").value(2))
                .andExpect(jsonPath("$.data.counts.approved").value(1))
                .andExpect(jsonPath("$.data.counts.byType.EXPENSE_APPROVAL").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(3));

        mockMvc.perform(as(get("/api/workbench/todos"), "tnt_second", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.counts.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("td_sys_second_001"))
                .andExpect(jsonPath("$.data.items[1].id").value("td_exp_exp_second_001"));
    }

    @Test
    void todoDetailCannotBeReadAcrossTenants() throws Exception {
        mockMvc.perform(as(get("/api/workbench/todos/td_exp_exp_demo_001"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceApp.appId").value("fl-exp"));

        mockMvc.perform(as(get("/api/workbench/todos/td_exp_exp_demo_001"), "tnt_second",
                        "workbench:read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL100404"));
    }

    @Test
    void messagesAreScopedByTenant() throws Exception {
        mockMvc.perform(as(get("/api/workbench/messages"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.counts.total").value(4))
                .andExpect(jsonPath("$.data.counts.unread").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(4));

        mockMvc.perform(as(get("/api/workbench/messages"), "tnt_second", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.counts.total").value(2));

        mockMvc.perform(as(post("/api/workbench/messages/msg_demo_001/read"), "tnt_second",
                        "workbench:message:write"))
                .andExpect(status().isNotFound());
    }

    @Test
    void appsAndSummaryAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/workbench/apps"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscribedCount").value(54))
                .andExpect(jsonPath("$.data.availableCount").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(56));

        mockMvc.perform(as(get("/api/workbench/summary"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_demo"))
                .andExpect(jsonPath("$.data.pendingTodoCount").value(2))
                .andExpect(jsonPath("$.data.unreadMessageCount").value(3))
                .andExpect(jsonPath("$.data.subscribedAppCount").value(54))
                .andExpect(jsonPath("$.data.availableAppCount").value(2));
    }

    @Test
    void missingIdentityOrTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/workbench/summary"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/workbench/summary")
                        .header("X-FL-User", "u_test")
                        .header("X-FL-Perms", "workbench:read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FL100401"));
    }
}
