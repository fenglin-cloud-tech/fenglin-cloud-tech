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
 * 事件幂等：订单确认/发货/关闭、会员等级变更、营销活动启动重复操作均返回 409，
 * 且 Outbox 中对应 topic 只有一条记录。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_member_event;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderMemberEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_order_member_event";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedOrderActionsDoNotDuplicateEvents() throws Exception {
        String orderId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("事件幂等订单", "acc_demo_001", 1,
                                        1000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.order.confirmed.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content(CrmTestSupport.allocateBody("wh_event")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.order.shipped.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/receive")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/close"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/close"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.order.closed.v1"));
    }

    @Test
    void repeatedMemberAndCampaignActionsDoNotDuplicateEvents() throws Exception {
        String memberId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.memberBody("事件幂等会员",
                                        "13800009902")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("EARN", 1200)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/level")
                                .contentType("application/json")
                                .content(CrmTestSupport.levelBody("SILVER", "重复等级调整")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.member.level_changed.v1"));

        String campaignId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/campaigns")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignBody("事件幂等活动", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/launch"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/launch"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.campaign.launched.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
