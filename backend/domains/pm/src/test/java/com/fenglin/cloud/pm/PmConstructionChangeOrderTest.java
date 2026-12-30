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
 * 变更签证：草稿不可直接审批、审批权限独立、批准后增加清单可用工程量、
 * 驳回不改变工程量、变更计量不得超过批准工程量。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_construction_change;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmConstructionChangeOrderTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_change";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String projectId;
    private static String boqId;
    private static String approvedChangeId;

    @Test
    @Order(1)
    void changeOrderMustBeSubmittedAndApprovedByApprover() throws Exception {
        projectId = createApprovedProject("建筑变更签证项目", "1000000", "800000");
        boqId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/boq-items")
                                .contentType("application/json")
                                .content(PmTestSupport.boqBody("A-001", "桩基工程", "m", "100",
                                        "1000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());

        approvedChangeId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/change-orders")
                                .contentType("application/json")
                                .content(PmTestSupport.changeOrderBody("VISA", "桩基增补",
                                        boqId, "20", "20000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.changeTypeLabel").value("现场签证"))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/change-orders/" + approvedChangeId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/change-orders/" + approvedChangeId + "/submit"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(as(post("/api/pm/change-orders/" + approvedChangeId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, "u_pm_writer", "PROJECT_MANAGER", "pm:project:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/pm/change-orders/" + approvedChangeId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.quantityDelta").value(20.0));
        assertEquals(1, eventCount("fl.pm.change_order.approved.v1"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].changeQuantity").value(20.0))
                .andExpect(jsonPath("$.data[0].remainingQuantity").value(120.0));

        mockMvc.perform(as(post("/api/pm/change-orders/" + approvedChangeId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(2)
    void approvedChangeQuantityCanBeMeasuredWithinApprovedLimit() throws Exception {
        String contractSheet = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2026-12",
                                        "0.05", PmTestSupport.boqLine(boqId, "100"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + contractSheet + "/submit"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + contractSheet + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        String changeSheet = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-01",
                                        "0.05", PmTestSupport.changeLine(boqId, approvedChangeId,
                                                "20"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changeAmount").value(20000.0))
                .andReturn());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + changeSheet + "/submit"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + changeSheet + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].measuredQuantity").value(100.0))
                .andExpect(jsonPath("$.data[0].remainingQuantity").value(20.0));

        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-02",
                                        "0.05", PmTestSupport.changeLine(boqId, approvedChangeId,
                                                "10"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void rejectedChangeOrderDoesNotIncreaseQuantity() throws Exception {
        String changeId = readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId
                                + "/change-orders")
                                .contentType("application/json")
                                .content(PmTestSupport.changeOrderBody("CHANGE", "设计变更",
                                        boqId, "5", "5000")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/change-orders/" + changeId + "/submit"), TENANT, USER,
                        "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/change-orders/" + changeId + "/reject")
                                .contentType("application/json").content(PmTestSupport.actionBody("")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(post("/api/pm/change-orders/" + changeId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("签证依据不足")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].changeQuantity").value(20.0));
        assertEquals(1, eventCount("fl.pm.change_order.approved.v1"));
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
