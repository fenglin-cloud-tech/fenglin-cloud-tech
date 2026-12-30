package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：手工订单 → 确认 → 分配 → 发货 → 签收 → 退货 → 关闭；
 * 会员建档 → 积分升级 → 客群 → 活动 → ROI。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_member_smoke;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderMemberSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_order_member_smoke";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void orderFulfillmentSmoke() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("冒烟履约订单", "acc_demo_001", 4,
                                        50000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(200000.0))
                .andReturn();
        String orderId = CrmTestSupport.readId(created);
        String lineId = CrmTestSupport.readPath(created, "lines", 0, "id");

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content(CrmTestSupport.allocateBody("wh_smoke")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ALLOCATED"));
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json")
                                .content(CrmTestSupport.shipBody("wh_smoke", "顺丰速运")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/receive")
                                .contentType("application/json")
                                .content(CrmTestSupport.receiveBody("冒烟收货人")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/returns")
                                .contentType("application/json")
                                .content(CrmTestSupport.returnBody(lineId, 1, "冒烟退货")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.returns.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].returnedQuantity").value(1.0));
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/close"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }

    @Test
    void quoteAndContractToOrderSmoke() throws Exception {
        MvcResult fromQuote = mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content("{\"quoteId\":\"quote_demo_002\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("QUOTE"))
                .andExpect(jsonPath("$.data.quoteId").value("quote_demo_002"))
                .andExpect(jsonPath("$.data.totalAmount").value(368000.0))
                .andExpect(jsonPath("$.data.discountAmount").value(32000.0))
                .andExpect(jsonPath("$.data.lines.length()").value(2))
                .andReturn();
        String quoteOrderId = CrmTestSupport.readId(fromQuote);
        String quoteLineId = CrmTestSupport.readPath(fromQuote, "lines", 0, "id");

        mockMvc.perform(as(post("/api/crm/orders/" + quoteOrderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + quoteOrderId + "/allocate")
                                .contentType("application/json")
                                .content(CrmTestSupport.allocateBody("wh_quote")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + quoteOrderId + "/ship")
                                .contentType("application/json")
                                .content(CrmTestSupport.shipBody("wh_quote", "顺丰速运")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));
        mockMvc.perform(as(post("/api/crm/orders/" + quoteOrderId + "/receive")
                                .contentType("application/json")
                                .content(CrmTestSupport.receiveBody("报价转订单收货人")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));
        mockMvc.perform(as(post("/api/crm/orders/" + quoteOrderId + "/returns")
                                .contentType("application/json")
                                .content(CrmTestSupport.returnBody(quoteLineId, 1, "报价转订单退货")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.returns.length()").value(1))
                .andExpect(jsonPath("$.data.returns[0].amount").value(15000.0));

        mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content("{\"contractId\":\"ctr_demo_003\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("CONTRACT"))
                .andExpect(jsonPath("$.data.contractId").value("ctr_demo_003"))
                .andExpect(jsonPath("$.data.totalAmount").value(680000.0))
                .andExpect(jsonPath("$.data.lines.length()").value(1));
    }

    @Test
    void memberMarketingSmoke() throws Exception {
        String memberId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.memberBody("冒烟会员", "13800009903")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("BRONZE"))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("EARN", 6000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("GOLD"))
                .andExpect(jsonPath("$.data.pointsBalance").value(6000));

        String segmentId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/segments")
                                .contentType("application/json")
                                .content(CrmTestSupport.segmentBody("冒烟客群")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        String campaignId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/campaigns")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignBody("冒烟营销活动", segmentId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignMemberBody(memberId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/launch"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LAUNCHED"));

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/metrics")
                                .contentType("application/json")
                                .content(CrmTestSupport.metricBody(3000, 260, 40, 10, 10000,
                                        30000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(MockMvcRequestBuilders
                                .get("/api/crm/campaigns/" + campaignId + "/roi"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roi").value(2.0))
                .andExpect(jsonPath("$.data.conversions").value(10))
                .andExpect(jsonPath("$.data.memberCount").value(1));
    }
}
