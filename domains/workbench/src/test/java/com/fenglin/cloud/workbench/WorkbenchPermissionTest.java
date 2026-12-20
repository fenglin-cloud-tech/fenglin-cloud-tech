package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;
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
 * 权限点校验：workbench:read / workbench:todo:approve / workbench:message:write /
 * workbench:app:subscribe 缺一不可，平台管理员由公共拦截器放行。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresWorkbenchReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/workbench/summary"), "tnt_demo", "workbench.access"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/workbench/summary"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk());
    }

    @Test
    void approveRequiresTodoApprovePermission() throws Exception {
        mockMvc.perform(as(post("/api/workbench/todos/td_sys_demo_001/approve"), "tnt_demo",
                        "workbench:read", "workbench:message:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/workbench/todos/td_sys_demo_001/approve"), "tnt_demo",
                        "workbench:read", "workbench:todo:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void messageWriteRequiresPermission() throws Exception {
        mockMvc.perform(as(post("/api/workbench/messages/msg_demo_002/read"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/workbench/messages/msg_demo_002/read"), "tnt_demo",
                        "workbench:read", "workbench:message:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));
    }

    @Test
    void subscribeRequiresAppSubscribePermission() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-mkt/subscribe"), "tnt_demo",
                        "workbench:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/workbench/apps/fl-mkt/subscribe"), "tnt_demo",
                        "workbench:read", "workbench:app:subscribe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscription").value("SUBSCRIBED"));
    }
}
