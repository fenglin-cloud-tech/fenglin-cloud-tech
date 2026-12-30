package com.fenglin.cloud.scm;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 服务间内部接口：制造域（fl-mom）通过只读库存快照做 MRP 净需求，禁止跨租户读取。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_internal;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmInternalStockSnapshotTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void stockSnapshotReturnsTenantInventoryForManufacturing() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/internal/scm/stock-snapshot?tenantId=tnt_demo"),
                        "tnt_demo", "fl-biz-mom", "SERVICE", "scm:inventory:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(
                        Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.data[0].materialCode").isNotEmpty())
                .andExpect(jsonPath("$.data[0].quantity").isNumber());
    }

    @Test
    void stockSnapshotRejectsCrossTenantRead() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/internal/scm/stock-snapshot?tenantId=tnt_demo"),
                        "tnt_second", "fl-biz-mom", "SERVICE", "scm:inventory:read"))
                .andExpect(status().isForbidden());
    }
}
