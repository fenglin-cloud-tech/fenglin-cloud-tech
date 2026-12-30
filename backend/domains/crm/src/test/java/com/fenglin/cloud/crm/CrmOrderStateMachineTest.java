package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 订单状态机：草稿 → 已确认 → 已分配 → 已发货 → 已签收 → 已关闭，
 * 非法流转返回 409，未发货前可取消；确认、发货、关闭各发布一次事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_state;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderStateMachineTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_order_state";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void orderRunsThroughFullStateMachine() throws Exception {
        int confirmedBefore = eventCount("fl.crm.order.confirmed.v1");
        int shippedBefore = eventCount("fl.crm.order.shipped.v1");
        int closedBefore = eventCount("fl.crm.order.closed.v1");
        MvcResult created = mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("状态机测试订单", "acc_demo_001", 2,
                                        1000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.statusLabel").value("草稿"))
                .andExpect(jsonPath("$.data.totalAmount").value(2000.0))
                .andReturn();
        String orderId = CrmTestSupport.readId(created);
        String lineId = CrmTestSupport.readPath(created, "lines", 0, "id");

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已确认"));
        assertEquals(confirmedBefore + 1, eventCount("fl.crm.order.confirmed.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(confirmedBefore + 1, eventCount("fl.crm.order.confirmed.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/allocate")
                                .contentType("application/json")
                                .content("{\"warehouseId\":\"wh_state_01\",\"warehouseName\":"
                                        + "\"集成测试仓\",\"lines\":[{\"orderLineId\":\"" + lineId
                                        + "\",\"quantity\":2}]}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ALLOCATED"))
                .andExpect(jsonPath("$.data.lines[0].allocatedQuantity").value(2.0))
                .andExpect(jsonPath("$.data.lines[0].warehouseId").value("wh_state_01"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json")
                                .content(CrmTestSupport.shipBody("wh_state_01", "顺丰速运")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已发货"))
                .andExpect(jsonPath("$.data.shipments.length()").value(1))
                .andExpect(jsonPath("$.data.shipments[0].status").value("SHIPPED"));
        assertEquals(shippedBefore + 1, eventCount("fl.crm.order.shipped.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(shippedBefore + 1, eventCount("fl.crm.order.shipped.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/receive")
                                .contentType("application/json")
                                .content(CrmTestSupport.receiveBody("测试签收人")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.shipments[0].status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(2.0));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/close"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已关闭"));
        assertEquals(closedBefore + 1, eventCount("fl.crm.order.closed.v1"));

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/close"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(closedBefore + 1, eventCount("fl.crm.order.closed.v1"));

        mockMvc.perform(as(get("/api/crm/orders/" + orderId), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].returnedQuantity").value(0.0));
    }

    @Test
    void draftAndConfirmedOrdersCanBeCancelledWithReason() throws Exception {
        String draftId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("取消草稿订单", "acc_demo_001", 1,
                                        500)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/orders/" + draftId + "/cancel")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(post("/api/crm/orders/" + draftId + "/cancel")
                                .contentType("application/json")
                                .content("{\"reason\":\"客户取消\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("客户取消"));

        String confirmedId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("取消已确认订单", "acc_demo_001", 1,
                                        800)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/orders/" + confirmedId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/orders/" + confirmedId + "/cancel")
                                .contentType("application/json")
                                .content("{\"reason\":\"订单信息有误\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
