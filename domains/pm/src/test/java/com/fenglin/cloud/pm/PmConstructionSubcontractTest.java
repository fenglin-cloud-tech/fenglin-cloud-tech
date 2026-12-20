package com.fenglin.cloud.pm;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.pm.PmTestSupport.as;
import static com.fenglin.cloud.pm.PmTestSupport.readId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 分包计量与结算：分包预算控制、同一计量期唯一、累计计量不超分包合同、
 * 结算不超已确认计量、质保金与应付计算、结算确认事件与产值汇总。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_construction_subcontract;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmConstructionSubcontractTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_subcontract";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String projectId;
    private static String subcontractId;

    @Test
    @Order(1)
    void subcontractCannotExceedProjectBudget() throws Exception {
        projectId = createApprovedProject("建筑分包结算项目", "1000000", "800000");
        subcontractId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/subcontracts")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractBody("SUB-TEST-001", "华东劳务",
                                        "主体结构劳务分包", "300000", "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.retentionRate").value(0.05))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/subcontracts")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractBody("SUB-TEST-002", "华南劳务",
                                        "机电安装分包", "600000", "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(2)
    void subcontractMeasurementIsUniqueAndCapped() throws Exception {
        String measurementId = readId(mockMvc.perform(as(post("/api/pm/subcontracts/"
                                + subcontractId + "/measurements")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractMeasureBody("2026-12", "100000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.retentionAmount").value(5000.0))
                .andExpect(jsonPath("$.data.payableAmount").value(95000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/subcontracts/" + subcontractId + "/measurements")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractMeasureBody("2026-12", "1000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/subcontract-measurements/" + measurementId + "/confirm"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mockMvc.perform(as(post("/api/pm/subcontract-measurements/" + measurementId + "/confirm"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/subcontracts/" + subcontractId + "/measurements")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractMeasureBody("2027-01", "250000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.subcontract.measurement.confirmed.v1"));

        String second = readId(mockMvc.perform(as(post("/api/pm/subcontracts/" + subcontractId
                                + "/measurements")
                                .contentType("application/json")
                                .content(PmTestSupport.subcontractMeasureBody("2027-01", "200000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/subcontract-measurements/" + second + "/confirm"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
    }

    @Test
    @Order(3)
    void settlementCannotExceedConfirmedMeasurementAndPublishesPayableEvent() throws Exception {
        String settlementId = readId(mockMvc.perform(as(post("/api/pm/subcontracts/"
                                + subcontractId + "/settlements")
                                .contentType("application/json")
                                .content(PmTestSupport.settlementBody("2026-12", "100000", "0",
                                        "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.retentionAmount").value(5000.0))
                .andExpect(jsonPath("$.data.payableAmount").value(95000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/subcontracts/" + subcontractId + "/settlements")
                                .contentType("application/json")
                                .content(PmTestSupport.settlementBody("2026-12", "1000", "0",
                                        "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/settlements/" + settlementId + "/confirm"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        assertEquals(1, eventCount("fl.pm.settlement.confirmed.v1"));

        mockMvc.perform(as(post("/api/pm/settlements/" + settlementId + "/confirm"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/subcontracts/" + subcontractId + "/settlements")
                                .contentType("application/json")
                                .content(PmTestSupport.settlementBody("2027-01", "250000", "0",
                                        "0.05")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        String finalSettlement = readId(mockMvc.perform(as(post("/api/pm/settlements")
                                .contentType("application/json")
                                .content("""
                                        {"subcontractId":"%s","period":"2027-01","amount":200000,
                                         "deductionAmount":1000,"retentionRate":0.05,
                                         "remark":"尾款结算"}
                                        """.formatted(subcontractId)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.payableAmount").value(189000.0))
                .andReturn());
        mockMvc.perform(as(post("/api/pm/settlements/" + finalSettlement + "/confirm"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        assertEquals(2, eventCount("fl.pm.settlement.confirmed.v1"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/output-value"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subcontractAmount").value(300000.0))
                .andExpect(jsonPath("$.data.subcontractMeasuredAmount").value(300000.0))
                .andExpect(jsonPath("$.data.subcontractSettledAmount").value(300000.0))
                .andExpect(jsonPath("$.data.subcontractPayableAmount").value(284000.0));
    }

    private String createApprovedProject(String name, String contract, String budget)
            throws Exception {
        String id = readId(mockMvc.perform(as(post("/api/pm/projects")
                                .contentType("application/json")
                                .content(PmTestSupport.projectBody(name, contract, budget,
                                        "MILESTONE")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/projects/" + id + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/projects/" + id + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        return id;
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
