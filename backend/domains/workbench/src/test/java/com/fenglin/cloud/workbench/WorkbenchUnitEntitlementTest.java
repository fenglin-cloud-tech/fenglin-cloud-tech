package com.fenglin.cloud.workbench;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.workbench.service.WorkbenchEntitlementClient;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应用中心按订阅单元过滤；启动未订阅单元的应用返回 FL110602。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_unit_entitlement;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
class WorkbenchUnitEntitlementTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private WorkbenchEntitlementClient entitlementClient;

    @Test
    void appsAreFilteredBySubscribedUnits() throws Exception {
        when(entitlementClient.units("tnt_demo")).thenReturn(Optional.of(List.of("P0-1")));

        mockMvc.perform(as(get("/api/workbench/apps"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].appId", hasItem("fl-exp")))
                .andExpect(jsonPath("$.data.items[*].appId", not(hasItem("fl-scm"))))
                .andExpect(jsonPath("$.data.items[*].appId", not(hasItem("fl-hcm"))));

        mockMvc.perform(as(post("/api/workbench/apps/fl-scm/launch"), "tnt_demo", "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL110602"));

        mockMvc.perform(as(post("/api/workbench/apps/fl-exp/launch"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entryPath").value("/apps/expense"));
    }

    @Test
    void unavailableEntitlementDoesNotHideCatalog() throws Exception {
        when(entitlementClient.units("tnt_demo")).thenReturn(Optional.empty());

        mockMvc.perform(as(get("/api/workbench/apps"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].appId", hasItem("fl-scm")));
    }
}
