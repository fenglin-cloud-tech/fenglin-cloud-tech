package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：工单重复关闭、返利重复结算均返回 409，且 Outbox 中对应 topic 只有一条记录。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_service_channel_event;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmServiceChannelEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_service_channel_event";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedServiceCloseDoesNotDuplicateEvent() throws Exception {
        String requestId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/service-requests")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.serviceRequestBody("事件幂等工单",
                                                "acc_demo_001", null, "NORMAL", null)),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/dispatch")
                                .contentType("application/json")
                                .content(CrmTestSupport.dispatchBody("eng_demo_001")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/start"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/complete")
                                .contentType("application/json")
                                .content(CrmTestSupport.completeBody("事件幂等完工")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/follow-ups")
                                .contentType("application/json")
                                .content(CrmTestSupport.followUpBody(4)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/close")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/service-requests/" + requestId + "/close")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.service.request.closed.v1"));
    }

    @Test
    void repeatedRebateSettleDoesNotDuplicateEvent() throws Exception {
        String dealerId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/dealers")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.dealerBody("事件幂等经销商", "A")),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/channel/dealers/" + dealerId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/channel/orders").contentType("application/json")
                                .content(CrmTestSupport.channelOrderBody(dealerId, 150000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        String settlementId = CrmTestSupport.readId(mockMvc.perform(as(
                                post("/api/crm/channel/rebate-settlements")
                                        .contentType("application/json")
                                        .content(CrmTestSupport.settlementBody(dealerId,
                                                "rr_demo_001")),
                                TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/channel/rebate-settlements/" + settlementId
                                + "/settle"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.channel.rebate.settled.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
