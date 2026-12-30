package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：物流 read/write/settle 与补货 read/write/run 相互独立，越权返回 403；
 * 缺少租户上下文返回 401。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_lr_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmLogisticsReplenishmentPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void logisticsReadWriteSettleAreSeparated() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/carriers"), "tnt_demo", "u_lr_read",
                        "VIEWER", "scm:logistics:read"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/carriers").contentType("application/json")
                                .content(ScmTestSupport.carrierBody("CAR-PERM-0001", "越权承运商")),
                        "tnt_demo", "u_lr_read", "VIEWER", "scm:logistics:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight-settlements")
                                .contentType("application/json")
                                .content(ScmTestSupport.settlementBody("car_demo_001", "2026-11")),
                        "tnt_demo", "u_lr_write", "LOGISTICS_MANAGER", "scm:logistics:read",
                        "scm:logistics:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-plans/tp_demo_001/dispatch"),
                        "tnt_demo", "u_lr_settle", "FINANCE", "scm:logistics:read",
                        "scm:logistics:settle"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/shipments"), "tnt_demo", "u_lr_supplier",
                        "VIEWER", "scm:supplier:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/scm/carriers").contentType("application/json")
                        .content(ScmTestSupport.carrierBody("CAR-NO-TENANT", "无租户承运商")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void replenishmentReadWriteRunAreSeparated() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/demand-forecasts"), "tnt_demo",
                        "u_rp_read", "VIEWER", "scm:replenish:read"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/demand-forecasts/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.forecastRunBody("2026-12", "wh_demo_001",
                                        "MOVING_AVERAGE", 3, 0.3)),
                        "tnt_demo", "u_rp_read", "VIEWER", "scm:replenish:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.replenishRunBody("2026-12")),
                        "tnt_demo", "u_rp_write", "PLANNING_MANAGER", "scm:replenish:read",
                        "scm:replenish:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shortage-alerts/scan")
                                .contentType("application/json")
                                .content(ScmTestSupport.shortageScanBody("2026-12")),
                        "tnt_demo", "u_rp_write2", "PLANNING_MANAGER", "scm:replenish:read",
                        "scm:replenish:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment-policies")
                                .contentType("application/json")
                                .content(ScmTestSupport.policyBody("mat_demo_002", "wh_demo_001",
                                        "MIN_MAX", 100, 200, 0, 50, 7)),
                        "tnt_demo", "u_rp_run", "PLANNING_MANAGER", "scm:replenish:read",
                        "scm:replenish:run"))
                .andExpect(status().isForbidden());
    }
}
