package com.fenglin.cloud.fin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商旅、资金与合并最小权限：查询、维护、审批/执行/运行分别由独立权限点控制。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_travel_treasury_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTravelTreasuryPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void travelReadWriteAndApproveAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                        "fin:treasury:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                        "fin:travel:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                        "fin:travel:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationCity":"北京","cityTier":"T1","startDate":"2026-12-20",
                                 "endDate":"2026-12-21","grade":"P6"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/travel/requests/tr_demo_0002/approve"), "tnt_demo",
                        ACCOUNTANT, "fin:travel:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/travel/requests/tr_demo_0002/approve"), "tnt_demo",
                        ACCOUNTANT, "fin:travel:approve"))
                .andExpect(status().isOk());
    }

    @Test
    void treasuryReadWriteAndExecuteAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/fin/treasury/accounts"), "tnt_demo", ACCOUNTANT,
                        "fin:travel:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/treasury/accounts"), "tnt_demo", ACCOUNTANT,
                        "fin:treasury:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/treasury/plans"), "tnt_demo", ACCOUNTANT,
                        "fin:treasury:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planBody("MONTHLY", "2026-12",
                                planItem("INFLOW", "OTHER", "2026-12-20", 1000))))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/treasury/payments/pi_demo_0001/execute"), "tnt_demo",
                        ACCOUNTANT, "fin:treasury:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/treasury/payments/pi_demo_0001/execute"), "tnt_demo",
                        ACCOUNTANT, "fin:treasury:execute"))
                .andExpect(status().isOk());
    }

    @Test
    void consolidationReadWriteAndRunAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/fin/consolidation/entities"), "tnt_demo", ACCOUNTANT,
                        "fin:travel:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/consolidation/entities"), "tnt_demo", ACCOUNTANT,
                        "fin:consolidation:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/consolidation/runs"), "tnt_demo", ACCOUNTANT,
                        "fin:consolidation:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodNo\":\"2026-11\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/consolidation/runs"), "tnt_demo", ACCOUNTANT,
                        "fin:consolidation:run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodNo\":\"2026-11\"}"))
                .andExpect(status().isOk());
    }
}
