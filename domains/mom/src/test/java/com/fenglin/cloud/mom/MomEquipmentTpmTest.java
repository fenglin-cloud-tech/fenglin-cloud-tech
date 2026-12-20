package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MOM-04 设备与 TPM：设备台账 → 点检 → 保养 → 维修 → 备件 → 停机 → OEE → IoT。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_equipment;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomEquipmentTpmTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_tpm";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void checkMaintenanceDowntimeAndOee() throws Exception {
        // 1. 设备台账：关联 EAM 资产 id，不复制资产主数据
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment")
                                .contentType("application/json")
                                .content(MomTestSupport.equipmentBody("EQ-TPM-01", "集成测试加工中心",
                                        "ast_demo_010", "wc_demo_cut")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eamAssetId").value("ast_demo_010"))
                .andExpect(jsonPath("$.data.status").value("IDLE"))
                .andReturn();
        String equipmentId = MomTestSupport.readId(created);
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment/" + equipmentId),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.equipmentNo").value("EQ-TPM-01"));

        // 2. 点检计划 → 生成任务 → 回填结果
        MvcResult checkPlan = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-plans")
                                .contentType("application/json")
                                .content(MomTestSupport.checkPlanBody(equipmentId, "CHECK",
                                        "集成测试日点检", "2026-12-19")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planType").value("点检"))
                .andReturn();
        String checkPlanId = MomTestSupport.readId(checkPlan);
        MvcResult checkTask = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks")
                                .contentType("application/json")
                                .content(MomTestSupport.checkTaskBody(checkPlanId, "2026-12-18")),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING")).andReturn();
        String checkTaskId = MomTestSupport.readId(checkTask);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks/" + checkTaskId
                                        + "/execute")
                                .contentType("application/json")
                                .content(MomTestSupport.checkResultBody("OK", 12)),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.result").value("OK"))
                .andExpect(jsonPath("$.data.resultLabel").value("正常"));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment-check-plans?equipmentId="
                                + equipmentId), TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].nextDueDate").value("2026-12-25"));

        // 3. 保养计划 → 任务 → 执行
        MvcResult maintPlan = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-plans")
                                .contentType("application/json")
                                .content(MomTestSupport.checkPlanBody(equipmentId, "MAINTENANCE",
                                        "集成测试月度保养", "2026-12-31")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planType").value("保养")).andReturn();
        String maintPlanId = MomTestSupport.readId(maintPlan);
        MvcResult maintTask = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks")
                                .contentType("application/json")
                                .content(MomTestSupport.checkTaskBody(maintPlanId, "2026-12-18")),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk()).andReturn();
        mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks/"
                                        + MomTestSupport.readId(maintTask) + "/execute")
                                .contentType("application/json")
                                .content(MomTestSupport.checkResultBody("OK", 60)),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"));

        // 4. 维修工单：报修 → 开工 → 完工
        MvcResult maintenance = mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.maintenanceBody(equipmentId, "主轴温升异常")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN")).andReturn();
        String maintenanceId = MomTestSupport.readId(maintenance);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders/" + maintenanceId
                                        + "/start"), TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment/" + equipmentId),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MAINTENANCE"));
        mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders/" + maintenanceId
                                        + "/complete").contentType("application/json")
                                .content(MomTestSupport.maintenanceCompleteBody(90)),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.downtimeMinutes").value(90.0));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment/" + equipmentId),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RUNNING"));

        // 5. 备件领用（引用 SCM 物料 id）
        mockMvc.perform(MomTestSupport.as(post("/api/mom/spare-part-issues")
                                .contentType("application/json")
                                .content(MomTestSupport.sparePartBody(equipmentId, maintenanceId)),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scmMaterialId").value("scm_sp_test"))
                .andExpect(jsonPath("$.data.status").value("ISSUED"));

        // 6. 停机记录：08:00 - 09:30 = 90 分钟（日期相对当前时间，避免跨零点后 OEE 窗口落空）
        String today = LocalDate.now().toString();
        MvcResult downtime = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-downtimes")
                                .contentType("application/json")
                                .content(MomTestSupport.downtimeBody(equipmentId,
                                        today + "T08:00:00Z", today + "T09:30:00Z")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minutes").value(90.0))
                .andExpect(jsonPath("$.data.reasonCode").value("TEST")).andReturn();
        String downtimeId = MomTestSupport.readId(downtime);
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment-downtimes?equipmentId="
                                + equipmentId), TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(downtimeId));

        // 7. 报工数据供 OEE 性能与质量计算（复用已下达的装配派工）
        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-reports")
                                .contentType("application/json")
                                .content(MomTestSupport.reportBody("dsp_demo_002", 9, 1, 60,
                                        equipmentId, "TPM-BATCH-001")),
                        TENANT, USER, "OPERATOR", PERMS))
                .andExpect(status().isOk());

        // 8. OEE：计划 480，停机 90，可用率 81.25%，质量 90%（窗口取当天）
        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment/oee?equipmentId=" + equipmentId
                                + "&from=" + today + "&to=" + today),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plannedMinutes").value(480.0))
                .andExpect(jsonPath("$.data.downtimeMinutes").value(90.0))
                .andExpect(jsonPath("$.data.runMinutes").value(390.0))
                .andExpect(jsonPath("$.data.availability").value(81.25))
                .andExpect(jsonPath("$.data.quality").value(90.0))
                .andExpect(jsonPath("$.data.oee").isNumber());

        // 9. IoT 采集接入与查询
        mockMvc.perform(MomTestSupport.as(post("/api/mom/iot/readings")
                                .contentType("application/json")
                                .content(MomTestSupport.iotBody(equipmentId, "SPINDLE_TEMP", 66.8)),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metric").value("SPINDLE_TEMP"))
                .andExpect(jsonPath("$.data.value").value(66.8));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/iot/readings?equipmentId=" + equipmentId
                                + "&metric=SPINDLE_TEMP"), TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // 10. 停机事件 Outbox
        assertEquals(0, new BigDecimal("1.00").compareTo(new BigDecimal(count(
                "fl.mom.equipment.downtime.v1")).setScale(2)));
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?"
                + " AND payload LIKE ?", String.class, "fl.mom.equipment.downtime.v1",
                "%" + equipmentId + "%");
        assertEquals(equipmentId,
                objectMapper.readTree(payload).path("payload").path("equipmentId").asText());
        assertEquals(0, new BigDecimal("90").compareTo(
                objectMapper.readTree(payload).path("payload").path("minutes").decimalValue()));
    }

    private int count(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
