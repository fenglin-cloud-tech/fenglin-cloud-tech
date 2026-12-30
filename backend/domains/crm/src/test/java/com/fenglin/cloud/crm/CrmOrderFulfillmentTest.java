package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 发货、签收与退货：发货数量不得超过已分配数量，退货数量不得超过已签收数量；
 * 签收回写发货单状态与订单行签收数量，退货回写退货数量。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_fulfillment;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderFulfillmentTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_order_fulfillment";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shippingReceivingAndReturningAreValidatedAndRecorded() throws Exception {
        mockMvc.perform(as(post("/api/crm/orders/so_demo_004/ship")
                                .contentType("application/json")
                                .content("{\"lines\":[{\"orderLineId\":\"sol_demo_0041\","
                                        + "\"quantity\":11}]}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/orders/so_demo_004/ship")
                                .contentType("application/json")
                                .content(CrmTestSupport.shipBody("wh_demo_01", "顺丰速运")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"))
                .andExpect(jsonPath("$.data.shipments.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].shippedQuantity").value(10.0));

        mockMvc.perform(as(post("/api/crm/orders/so_demo_004/receive")
                                .contentType("application/json")
                                .content(CrmTestSupport.receiveBody("测试收货人")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.receivedAt").exists())
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(10.0));

        mockMvc.perform(as(post("/api/crm/orders/so_demo_004/returns")
                                .contentType("application/json")
                                .content(CrmTestSupport.returnBody("sol_demo_0041", 11,
                                        "超出签收数量")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/orders/so_demo_004/returns")
                                .contentType("application/json")
                                .content(CrmTestSupport.returnBody("sol_demo_0041", 2,
                                        "部分备件外观不良")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.returns.length()").value(1))
                .andExpect(jsonPath("$.data.returns[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.returns[0].quantity").value(2.0))
                .andExpect(jsonPath("$.data.returns[0].amount").value(16000.0))
                .andExpect(jsonPath("$.data.returns[0].lines.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].returnedQuantity").value(2.0));
    }

    @Test
    void allocationCannotExceedOrderedQuantity() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("分配校验订单", "acc_demo_001", 2,
                                        3000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = CrmTestSupport.readId(created);
        String lineId = CrmTestSupport.readPath(created, "lines", 0, "id");
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content("{\"warehouseId\":\"wh_check\",\"lines\":"
                                        + "[{\"orderLineId\":\"" + lineId
                                        + "\",\"quantity\":3}]}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content(CrmTestSupport.allocateBody("wh_check")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ALLOCATED"))
                .andExpect(jsonPath("$.data.lines[0].allocatedQuantity").value(2.0));
    }
}
