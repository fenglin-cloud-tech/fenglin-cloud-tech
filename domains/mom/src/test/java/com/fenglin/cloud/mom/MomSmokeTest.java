package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：BOM → 工艺路线 → MPS → MRP → 产能负荷 → APS 排程 → 工单下达。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_smoke";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void bomRoutingMpsMrpScheduleAndWorkOrder() throws Exception {
        // 1. 工艺与 BOM：为半成品新增版本并发布
        MvcResult bom = mockMvc.perform(MomTestSupport.as(post("/api/mom/boms")
                                .contentType("application/json")
                                .content(MomTestSupport.bomBody("mat_demo_sf", "2026-01-01",
                                        MomTestSupport.bomLine("mat_demo_chip", 9, 0.5, null, 0),
                                        MomTestSupport.bomLine("mat_demo_box", 1, 0, null, 0))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String bomId = MomTestSupport.readId(bom);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms/" + bomId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        // 2. 工艺路线：新增版本并发布
        MvcResult routing = mockMvc.perform(MomTestSupport.as(post("/api/mom/routings")
                                .contentType("application/json")
                                .content(MomTestSupport.routingBody("mat_demo_sf",
                                        MomTestSupport.operation(10, "OP10", "贴片", "wc_demo_cut",
                                                20, 0.9,
                                                MomTestSupport.parameter("SOLDER_TEMP", "250", "℃")),
                                        MomTestSupport.operation(20, "OP20", "组装", "wc_demo_assy",
                                                10, 2.6))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operations.length()").value(2))
                .andExpect(jsonPath("$.data.operations[0].parameters[0].key").value("SOLDER_TEMP"))
                .andReturn();
        String routingId = MomTestSupport.readId(routing);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/routings/" + routingId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        // 3. 主生产计划
        MvcResult mps = mockMvc.perform(MomTestSupport.as(post("/api/mom/mps")
                                .contentType("application/json")
                                .content(MomTestSupport.mpsBody("冒烟主生产计划", "plant_demo_001",
                                        "mat_demo_fg", "2026-12-28", 20)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String mpsId = MomTestSupport.readId(mps);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/mps/" + mpsId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        // 4. MRP：逐层展开并生成计划订单
        MvcResult run = mockMvc.perform(MomTestSupport.as(post("/api/mom/mrp/runs")
                                .contentType("application/json")
                                .content(MomTestSupport.mrpBody(mpsId)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.demands.length()").value(5))
                .andReturn();
        String runId = MomTestSupport.readPath(run, "run", "id");

        // 5. 产能负荷
        mockMvc.perform(MomTestSupport.as(post("/api/mom/capacity/loads")
                                .contentType("application/json")
                                .content(MomTestSupport.capacityBody(runId)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/capacity/loads?runId=" + runId),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].loadRate").isNumber());

        // 6. APS 排程
        mockMvc.perform(MomTestSupport.as(post("/api/mom/schedules")
                                .contentType("application/json")
                                .content(MomTestSupport.scheduleBody(runId, "2026-12-21")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderCount").value(2))
                .andExpect(jsonPath("$.data.operationCount").value(5));

        // 7. 工单下达
        String plannedOrderId = MomTestSupport.readPath(run, "plannedOrders", 0, "id");
        MvcResult order = mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.workOrderFromPlanned(plannedOrderId)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String orderId = MomTestSupport.readId(order);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/production-orders?status=RELEASED"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("RELEASED"));
    }

    /**
     * 冒烟链路一：派工 → 报工 → 不良 → NCR → 8D。
     */
    @Test
    void dispatchReportDefectNcrAndEightD() throws Exception {
        MvcResult order = mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.manualWorkOrder("mat_demo_fg",
                                        "plant_demo_001", 20, "2026-12-18", "2026-12-19")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = MomTestSupport.readId(order);
        mockMvc.perform(MomTestSupport.as(
                        post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());

        MvcResult dispatch = mockMvc.perform(MomTestSupport.as(post("/api/mom/dispatches")
                                .contentType("application/json")
                                .content(MomTestSupport.dispatchBody(orderId, 10,
                                        "wst_demo_cut_01", "team_demo_cut", 20)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPATCHED")).andReturn();
        String dispatchId = MomTestSupport.readId(dispatch);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/dispatches/" + dispatchId + "/start"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-reports")
                                .contentType("application/json")
                                .content(MomTestSupport.reportBody(dispatchId, 8, 2, 120,
                                        "eq_demo_cut", "SMOKE-BATCH-001")),
                        TENANT, USER, "OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.goodQty").value(8.0))
                .andExpect(jsonPath("$.data.defectQty").value(2.0));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/execution/dashboard?plantId=plant_demo_001"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.achievementRate").isNumber())
                .andExpect(jsonPath("$.data.items[?(@.orderId=='" + orderId + "')]").isArray());

        MvcResult inspection = mockMvc.perform(MomTestSupport.as(post("/api/mom/inspections")
                                .contentType("application/json")
                                .content(MomTestSupport.inspectionBody("IPQC", orderId,
                                        "mat_demo_fg", "SMOKE-BATCH-001", null,
                                        MomTestSupport.inspectionItem("外观", "VISUAL", "无毛刺",
                                                "2 件毛刺", 5, 2))),
                        TENANT, USER, "QUALITY_INSPECTOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("FAIL")).andReturn();
        String inspectionId = MomTestSupport.readId(inspection);

        MvcResult ncr = mockMvc.perform(MomTestSupport.as(post("/api/mom/ncrs")
                                .contentType("application/json")
                                .content(MomTestSupport.ncrBody(inspectionId, 2, "冒烟毛刺不良")),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN")).andReturn();
        String ncrId = MomTestSupport.readId(ncr);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/8d-reports")
                                .contentType("application/json")
                                .content(MomTestSupport.eightDBody(ncrId, "冒烟 8D 分析")),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/traceability?batchNo=SMOKE-BATCH-001"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    /**
     * 冒烟链路二：点检 → 保养 → 停机 → OEE。
     */
    @Test
    void checkMaintenanceDowntimeAndOee() throws Exception {
        MvcResult equipment = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment")
                                .contentType("application/json")
                                .content(MomTestSupport.equipmentBody("EQ-SMOKE-01",
                                        "冒烟测试设备", "ast_demo_012", "wc_demo_cut")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String equipmentId = MomTestSupport.readId(equipment);

        for (String planType : new String[]{"CHECK", "MAINTENANCE"}) {
            MvcResult plan = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-plans")
                                    .contentType("application/json")
                                    .content(MomTestSupport.checkPlanBody(equipmentId, planType,
                                            "冒烟" + planType + "计划", "2026-12-19")),
                            TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                    .andExpect(status().isOk()).andReturn();
            String planId = MomTestSupport.readId(plan);
            MvcResult task = mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks")
                                    .contentType("application/json")
                                    .content(MomTestSupport.checkTaskBody(planId, "2026-12-18")),
                            TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                    .andExpect(status().isOk()).andReturn();
            mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-check-tasks/"
                                            + MomTestSupport.readId(task) + "/execute")
                                    .contentType("application/json")
                                    .content(MomTestSupport.checkResultBody("OK", 30)),
                            TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("DONE"));
        }

        MvcResult maintenance = mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.maintenanceBody(equipmentId, "冒烟主轴异响")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String maintenanceId = MomTestSupport.readId(maintenance);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders/" + maintenanceId
                                        + "/start"), TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/maintenance-orders/" + maintenanceId
                                        + "/complete").contentType("application/json")
                                .content(MomTestSupport.maintenanceCompleteBody(60)),
                        TENANT, USER, "MAINTENANCE_TECHNICIAN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/equipment-downtimes")
                                .contentType("application/json")
                                .content(MomTestSupport.downtimeBody(equipmentId,
                                        "2026-12-18T08:00:00Z", "2026-12-18T09:00:00Z")),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minutes").value(60.0));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/equipment/oee?equipmentId=" + equipmentId
                                + "&from=2026-12-18&to=2026-12-18"),
                        TENANT, USER, "EQUIPMENT_ENGINEER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plannedMinutes").value(480.0))
                .andExpect(jsonPath("$.data.downtimeMinutes").value(60.0))
                .andExpect(jsonPath("$.data.runMinutes").value(420.0))
                .andExpect(jsonPath("$.data.availability").value(87.5))
                .andExpect(jsonPath("$.data.oee").isNumber());
    }
}
