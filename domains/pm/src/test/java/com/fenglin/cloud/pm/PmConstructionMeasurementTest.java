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
import static com.fenglin.cloud.pm.PmTestSupport.readPath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 月度计量：清单工程量上限、同一计量期唯一、清单行不重复、审批幂等、审批阶段二次校验超计量，
 * 以及产值汇总口径与计量/产值事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_construction_measurement;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PmConstructionMeasurementTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_pm_measure";
    private static final String[] PERMS = PmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String projectId;
    private static String boqA;
    private static String boqB;

    @Test
    @Order(1)
    void boqItemsAreCreatedAgainstContractAmount() throws Exception {
        projectId = createApprovedProject("建筑计量项目", "1000000", "800000");
        boqA = createBoq("A-001", "土方开挖", "m3", "100", "1000");
        boqB = createBoq("B-002", "混凝土浇筑", "m3", "200", "500");

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].remainingQuantity").value(100.0));

        mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/boq-items")
                                .contentType("application/json")
                                .content(PmTestSupport.boqBody("A-001", "重复编码", "m3", "1", "1")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(2)
    void measurementIsUniquePerPeriodAndApprovedOnce() throws Exception {
        String sheetId = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2026-12",
                                        "0.05", PmTestSupport.boqLine(boqA, "60"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.boqAmount").value(60000.0))
                .andExpect(jsonPath("$.data.retentionAmount").value(3000.0))
                .andExpect(jsonPath("$.data.payableAmount").value(57000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2026-12",
                                        "0.05", PmTestSupport.boqLine(boqB, "10"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/submit"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").value(USER));
        assertEquals(1, eventCount("fl.pm.measurement.approved.v1"));
        assertEquals(1, eventCount("fl.pm.output_value.recognized.v1"));

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.pm.measurement.approved.v1"));

        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/boq-items"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].measuredQuantity").value(60.0))
                .andExpect(jsonPath("$.data[0].remainingQuantity").value(40.0));
    }

    @Test
    @Order(3)
    void overMeasurementBeyondContractQuantityIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-01",
                                        "0.05", PmTestSupport.boqLine(boqA, "50"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-01",
                                        "0.05", PmTestSupport.boqLine(boqA, "10") + ","
                                                + PmTestSupport.boqLine(boqA, "10"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        String invalid = """
                {"projectId":"%s","period":"2027-01","retentionRate":0.05,"lines":[]}
                """.formatted(projectId);
        mockMvc.perform(as(post("/api/pm/measurement/sheets").contentType("application/json")
                                .content(invalid), TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(4)
    void approvalRechecksCumulativeQuantityAfterOtherSheets() throws Exception {
        String january = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-01",
                                        "0.05", PmTestSupport.boqLine(boqB, "100"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + january + "/submit"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        String february = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-02",
                                        "0.05", PmTestSupport.boqLine(boqB, "150"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + february + "/submit"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + january + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + february + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get("/api/pm/measurement/sheets/" + february), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
        assertEquals(2, eventCount("fl.pm.measurement.approved.v1"));
    }

    @Test
    @Order(5)
    void outputValueAggregatesApprovedMeasurement() throws Exception {
        mockMvc.perform(as(get("/api/pm/projects/" + projectId + "/output-value"), TENANT, USER,
                        "PROJECT_MANAGER", "pm:project:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contractAmount").value(1000000.0))
                .andExpect(jsonPath("$.data.budgetAmount").value(800000.0))
                .andExpect(jsonPath("$.data.boqAmount").value(200000.0))
                .andExpect(jsonPath("$.data.measuredBoqAmount").value(110000.0))
                .andExpect(jsonPath("$.data.measuredChangeAmount").value(0.0))
                .andExpect(jsonPath("$.data.cumulativeMeasuredAmount").value(110000.0))
                .andExpect(jsonPath("$.data.measuredPercent").value(0.11))
                .andExpect(jsonPath("$.data.boqItems.length()").value(2));
    }

    @Test
    @Order(6)
    void rejectedMeasurementCanBeRecompiledInSamePeriod() throws Exception {
        String sheetId = readId(mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-03",
                                        "0.05", PmTestSupport.boqLine(boqA, "10"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/submit"), TENANT,
                        USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/pm/measurement/sheets/" + sheetId + "/reject")
                                .contentType("application/json")
                                .content(PmTestSupport.actionBody("工程量计算书缺失")),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(as(post("/api/pm/measurement/sheets")
                                .contentType("application/json")
                                .content(PmTestSupport.measurementSheetBody(projectId, "2027-03",
                                        "0.05", PmTestSupport.boqLine(boqA, "10"))),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sheetId))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines.length()").value(1));
    }

    private String createBoq(String code, String name, String unit, String quantity,
                             String unitPrice) throws Exception {
        return readId(mockMvc.perform(as(post("/api/pm/projects/" + projectId + "/boq-items")
                                .contentType("application/json")
                                .content(PmTestSupport.boqBody(code, name, unit, quantity,
                                        unitPrice)),
                        TENANT, USER, "PROJECT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());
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
