package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：报修 → 派单 → 完工 → 回访 → 关闭（含备件领用与 SLA 升级）；
 * 经销商准入 → 渠道订单 → 返利结算（含渠道库存与门户视图）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_service_channel_smoke;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmServiceChannelSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_service_channel_smoke";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void serviceRequestFlowSmoke() throws Exception {
        String requestId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/service-requests")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.serviceRequestBody("冒烟报修工单",
                                                "acc_demo_001", "sc_demo_001", "URGENT", null)),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEW"))
                .andExpect(jsonPath("$.data.responseMinutes").value(30))
                .andExpect(jsonPath("$.data.resolveMinutes").value(240))
                .andExpect(jsonPath("$.data.slaStatus").value("NORMAL"))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/dispatch")
                                .contentType("application/json")
                                .content(CrmTestSupport.dispatchBody("eng_demo_001")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.data.engineerName").value("张建国"));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/parts")
                                .contentType("application/json")
                                .content(CrmTestSupport.partBody("PRD-SPARE-001",
                                        "产线备件包", 2)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parts.length()").value(1))
                .andExpect(jsonPath("$.data.parts[0].stockRef")
                        .value("scm_stock_demo_001"))
                .andExpect(jsonPath("$.data.parts[0].amount").value(1600.0));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/start"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/complete")
                                .contentType("application/json")
                                .content(CrmTestSupport.completeBody("更换备件并恢复运行")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/follow-ups")
                                .contentType("application/json")
                                .content(CrmTestSupport.followUpBody(5)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FOLLOW_UP"))
                .andExpect(jsonPath("$.data.satisfactionScore").value(5))
                .andExpect(jsonPath("$.data.followUps.length()").value(1));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/close")
                                .contentType("application/json")
                                .content(CrmTestSupport.closeBody("客户确认关闭")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.satisfactionScore").value(5));

        assertEquals(1, eventCount("fl.crm.service.request.closed.v1"));
    }

    @Test
    void slaBreachAndEscalationSmoke() throws Exception {
        String requestId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/service-requests")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.serviceRequestBody("超时补录工单",
                                                "acc_demo_001", "sc_demo_001", "URGENT",
                                                "2026-12-01T00:00:00Z")),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(as(get("/api/crm/service-requests/" + requestId + "/sla"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slaStatus").value("BREACHED"))
                .andExpect(jsonPath("$.data.responseBreached").value(true))
                .andExpect(jsonPath("$.data.resolveBreached").value(true));

        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/escalate"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.escalationLevel").value(2))
                .andExpect(jsonPath("$.data.slaStatus").value("ESCALATED"));
    }

    @Test
    void channelDealerRebateFlowSmoke() throws Exception {
        String dealerId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/dealers")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.dealerBody("冒烟经销商", "B")),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/channel/dealers/" + dealerId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.approvedBy").value(USER));

        String orderId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/orders")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.channelOrderBody(dealerId,
                                                200000)),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.totalAmount").value(200000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/channel/orders/" + orderId + "/confirm"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        String ruleId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/rebate-rules")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.rebateRuleBody("B", 0.04,
                                                100000)),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn());

        String settlementId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/rebate-settlements")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.settlementBody(dealerId, ruleId)),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.orderAmount").value(200000.0))
                .andExpect(jsonPath("$.data.rebateAmount").value(8000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SETTLED"));
        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.channel.rebate.settled.v1"));

        mockMvc.perform(as(post("/api/crm/channel/inventory-reports")
                                .contentType("application/json")
                                .content(CrmTestSupport.inventoryBody(dealerId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].quantityOnHand").value(30.0));

        mockMvc.perform(as(get("/api/crm/channel/dealers/" + dealerId + "/portal"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderCount").value(1))
                .andExpect(jsonPath("$.data.orderAmount").value(200000.0))
                .andExpect(jsonPath("$.data.settledRebate").value(8000.0))
                .andExpect(jsonPath("$.data.latestInventory.length()").value(1));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
