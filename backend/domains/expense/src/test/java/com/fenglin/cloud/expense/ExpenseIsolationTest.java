package com.fenglin.cloud.expense;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ExpenseIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void reportsAreScopedByTenant() throws Exception {
        mockMvc.perform(get("/api/expense/reports")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[0].reportNo").isNotEmpty());

        mockMvc.perform(get("/api/expense/reports")
                        .header("X-FL-User", "u_lisi")
                        .header("X-FL-Tenant", "tnt_second")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2));
    }

    /**
     * 门禁 3：分页契约。默认首页 20 条、上限 100；非法参数 400；
     * 第 2 页只返回剩余行，total/pages 与筛选一致。
     */
    @Test
    void reportsArePagedWithContractFields() throws Exception {
        mockMvc.perform(get("/api/expense/reports")
                        .param("page", "1").param("size", "2")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.pages").value(2));

        mockMvc.perform(get("/api/expense/reports")
                        .param("page", "2").param("size", "3")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pages").value(2));

        // 上限 100：超出即 400，不允许一次拉全表
        mockMvc.perform(get("/api/expense/reports")
                        .param("size", "101")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/expense/reports")
                        .param("page", "0")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "expense.report.read"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingPermissionIsForbidden() throws Exception {
        mockMvc.perform(get("/api/expense/reports")
                        .header("X-FL-User", "u_zhangsan")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Perms", "workbench.access"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    @Test
    void missingIdentityIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/expense/reports"))
                .andExpect(status().isUnauthorized());
    }
}
