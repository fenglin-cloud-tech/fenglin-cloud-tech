package com.fenglin.cloud.mom;

import java.math.BigDecimal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MOM-02 车间执行 + MOM-03 质量管理：派工 → 报工 → 不良 → NCR → 8D 全链路。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_exec_quality;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomExecutionQualityTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_exec";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void dispatchReportDefectNcrAndEightD() throws Exception {
        // 1. 班组与工位
        mockMvc.perform(MomTestSupport.as(get("/api/mom/teams"), TENANT, USER, "WORKSHOP_SUPERVISOR",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/workstations?workCenterId=wc_demo_cut"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("ST-CUT-01"));

        // 2. 新建并下达工单，准备派工
        MvcResult orderCreated = mockMvc.perform(MomTestSupport.as(
                                post("/api/mom/production-orders").contentType("application/json")
                                        .content(MomTestSupport.manualWorkOrder("mat_demo_fg",
                                                "plant_demo_001", 20, "2026-12-18", "2026-12-19")),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = MomTestSupport.readId(orderCreated);
        String orderNo = MomTestSupport.readField(orderCreated, "orderNo");
        mockMvc.perform(MomTestSupport.as(
                        post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk());

        // 3. 派工到工位/班组 → 开工
        MvcResult dispatched = mockMvc.perform(MomTestSupport.as(
                                post("/api/mom/dispatches").contentType("application/json")
                                        .content(MomTestSupport.dispatchBody(orderId, 10,
                                                "wst_demo_cut_01", "team_demo_cut", 20)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPATCHED"))
                .andExpect(jsonPath("$.data.workstationCode").value("ST-CUT-01"))
                .andExpect(jsonPath("$.data.teamCode").value("TM-CUT"))
                .andReturn();
        String dispatchId = MomTestSupport.readId(dispatched);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/dispatches/" + dispatchId + "/start"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        // 重复派工被拒绝（幂等语义）
        mockMvc.perform(MomTestSupport.as(post("/api/mom/dispatches").contentType("application/json")
                                .content(MomTestSupport.dispatchBody(orderId, 10,
                                        "wst_demo_cut_01", "team_demo_cut", 20)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isConflict());

        // 4. 工序报工：良品 8 / 不良 2 / 工时 120
        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-reports")
                                .contentType("application/json")
                                .content(MomTestSupport.reportBody(dispatchId, 8, 2, 120,
                                        "eq_demo_cut", "TEST-BATCH-001")),
                        TENANT, USER, "OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.goodQty").value(8.0))
                .andExpect(jsonPath("$.data.defectQty").value(2.0))
                .andExpect(jsonPath("$.data.reportedBy").value(USER));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/production-orders/" + orderId),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        // 5. 条码：工单 / 批次 / 工序
        mockMvc.perform(MomTestSupport.as(post("/api/mom/barcodes").contentType("application/json")
                                .content(MomTestSupport.barcodeBody("ORDER", orderId, null, null, 20)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.barcode").value(orderNo));
        mockMvc.perform(MomTestSupport.as(post("/api/mom/barcodes").contentType("application/json")
                                .content(MomTestSupport.barcodeBody("BATCH", orderId,
                                        "TEST-BATCH-001", null, 10)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.barcode").value("TEST-BATCH-001"));
        mockMvc.perform(MomTestSupport.as(post("/api/mom/barcodes").contentType("application/json")
                                .content(MomTestSupport.barcodeBody("OPERATION", orderId,
                                        "TEST-BATCH-001", 10, 10)),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.barcode").value(orderNo + "-OP10"));
        mockMvc.perform(MomTestSupport.as(get("/api/mom/barcodes?orderId=" + orderId),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        // 6. 在制 WIP
        mockMvc.perform(MomTestSupport.as(get("/api/mom/wip?orderId=" + orderId),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].wipQty").value(8.0))
                .andExpect(jsonPath("$.data[0].status").value("WIP"));

        // 7. 安灯：发起 → 响应 → 解决
        MvcResult andon = mockMvc.perform(MomTestSupport.as(post("/api/mom/andon-calls")
                                .contentType("application/json")
                                .content(MomTestSupport.andonBody(orderId, dispatchId, "QUALITY",
                                        "L2", "来料尺寸偏差，请求质量确认")),
                        TENANT, USER, "OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN")).andReturn();
        String andonId = MomTestSupport.readId(andon);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/andon-calls/" + andonId + "/respond"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESPONDED"));
        mockMvc.perform(MomTestSupport.as(post("/api/mom/andon-calls/" + andonId + "/resolve")
                                .contentType("application/json")
                                .content("{\"reason\":\"已调整夹具并复检\"}"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        // 8. 生产看板：计划 vs 实际达成率
        MvcResult dashboard = mockMvc.perform(MomTestSupport.as(
                        get("/api/mom/execution/dashboard?plantId=plant_demo_001"),
                        TENANT, USER, "WORKSHOP_SUPERVISOR", PERMS))
                .andExpect(status().isOk()).andReturn();
        JsonNode items = objectMapper.readTree(dashboard.getResponse().getContentAsString())
                .path("data").path("items");
        JsonNode target = null;
        for (JsonNode item : items) {
            if (orderId.equals(item.path("orderId").asText())) {
                target = item;
            }
        }
        assertTrue(target != null, "看板应包含新建工单");
        assertEquals(0, new BigDecimal("40.00")
                .compareTo(target.path("achievementRate").decimalValue()));
        assertEquals(0, new BigDecimal("8.0000")
                .compareTo(target.path("goodQty").decimalValue()));

        // 9. 质量管理：抽样方案 → IPQC 检验（不合格）→ NCR → 8D
        MvcResult plan = mockMvc.perform(MomTestSupport.as(post("/api/mom/sampling-plans")
                                .contentType("application/json")
                                .content("""
                                        {"name":"集成测试抽样方案","inspectionType":"IPQC",
                                         "lotSizeMin":1,"lotSizeMax":50,"sampleSize":5,
                                         "aql":1.0,"acceptQty":0,"rejectQty":1}
                                        """),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inspectionType").value("过程检验")).andReturn();
        String planId = MomTestSupport.readId(plan);

        MvcResult inspection = mockMvc.perform(MomTestSupport.as(post("/api/mom/inspections")
                                .contentType("application/json")
                                .content(MomTestSupport.inspectionBody("IPQC", orderId,
                                        "mat_demo_fg", "TEST-BATCH-001", planId,
                                        MomTestSupport.inspectionItem("外观", "VISUAL", "无毛刺",
                                                "2 件毛刺", 5, 2),
                                        MomTestSupport.inspectionItem("尺寸", "MEASURE",
                                                "1200×800×400", "合格", 5, 0))),
                        TENANT, USER, "QUALITY_INSPECTOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("FAIL"))
                .andExpect(jsonPath("$.data.resultLabel").value("不合格"))
                .andExpect(jsonPath("$.data.defectQty").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andReturn();
        String inspectionId = MomTestSupport.readId(inspection);

        MvcResult ncr = mockMvc.perform(MomTestSupport.as(post("/api/mom/ncrs")
                                .contentType("application/json")
                                .content(MomTestSupport.ncrBody(inspectionId, 2, "下料毛刺不良")),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.inspectionNo").isNotEmpty()).andReturn();
        String ncrId = MomTestSupport.readId(ncr);
        String ncrNo = MomTestSupport.readField(ncr, "ncrNo");

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ncrs/" + ncrId + "/dispose")
                                .contentType("application/json")
                                .content("{\"disposition\":\"REWORK\",\"comment\":\"返工去毛刺\"}"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPOSED"))
                .andExpect(jsonPath("$.data.disposition").value("REWORK"));
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ncrs/" + ncrId + "/close"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
        // 重复关闭被拒绝
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ncrs/" + ncrId + "/close"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isConflict());

        MvcResult eightD = mockMvc.perform(MomTestSupport.as(post("/api/mom/8d-reports")
                                .contentType("application/json")
                                .content(MomTestSupport.eightDBody(ncrId, "毛刺不良 8D 分析")),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.ncrNo").value(ncrNo)).andReturn();
        String reportId = MomTestSupport.readId(eightD);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/8d-reports/" + reportId + "/close"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        // 10. 批次追溯与 SPC
        mockMvc.perform(MomTestSupport.as(get("/api/mom/traceability?batchNo=TEST-BATCH-001"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].eventType").value("生产"))
                .andExpect(jsonPath("$.data[1].eventType").value("检验"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/spc/samples")
                                .contentType("application/json")
                                .content(MomTestSupport.spcBody("柜体尺寸", "1199.8", "1200.0",
                                        "1200.2", "1199.9", "1200.1")),
                        TENANT, USER, "QUALITY_INSPECTOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sampleSize").value(5))
                .andExpect(jsonPath("$.data.cl").value(1200.0))
                .andExpect(jsonPath("$.data.ucl").isNumber())
                .andExpect(jsonPath("$.data.lcl").isNumber());
        mockMvc.perform(MomTestSupport.as(get("/api/mom/spc/samples?itemName=柜体尺寸"),
                        TENANT, USER, "QUALITY_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        // 11. Outbox 事件：报工与 NCR 各一条
        assertEquals(1, count("fl.mom.production.reported.v1"));
        assertEquals(1, count("fl.mom.quality.ncr.v1"));
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, "fl.mom.quality.ncr.v1");
        assertEquals(ncrNo, objectMapper.readTree(payload).path("payload").path("ncrNo").asText());
    }

    private int count(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
