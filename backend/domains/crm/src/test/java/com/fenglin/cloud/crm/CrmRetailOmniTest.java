package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static com.fenglin.cloud.crm.CrmTestSupport.omniLine;
import static com.fenglin.cloud.crm.CrmTestSupport.omniOrderBody;
import static com.fenglin.cloud.crm.CrmTestSupport.routeBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全渠道订单：渠道接入幂等、门店路由锁库、拆单多门店履约、自提核销。
 * 路由/拆单库存不足返回 409 且不产生部分预留；全部履约只投递一次 fulfilled 事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_omni;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailOmniTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_omni";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void pickupOrderRoutesToStoreAndVerifiesWithIdempotency() throws Exception {
        String storeA = createStore("ST-OM-A", "全渠道 A 店");
        String storeB = createStore("ST-OM-B", "全渠道 B 店");
        stock(storeA, "SKU-OM-001", "全渠道商品", 2);
        stock(storeB, "SKU-OM-001", "全渠道商品", 5);
        createChannel("CH-OM-PICKUP", "全渠道自提", "PICKUP");

        String body = omniOrderBody("OM-EXT-0001", "CH-OM-PICKUP", null, true,
                omniLine("SKU-OM-001", "全渠道商品", 4, 100));
        MvcResult accepted = mockMvc.perform(as(post("/api/crm/omni/orders")
                                .contentType("application/json").content(body),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.pickupRequired").value(true))
                .andExpect(jsonPath("$.data.pickup.status").value("PENDING"))
                .andReturn();
        String orderId = CrmTestSupport.readId(accepted);
        String pickupCode = CrmTestSupport.readPath(accepted, "pickup", "pickupCode");

        mockMvc.perform(as(post("/api/crm/omni/orders").contentType("application/json")
                                .content(body), TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));
        assertEquals(1, eventCount("fl.crm.omni.order.accepted.v1", orderId));
        assertEquals(0, new BigDecimal("2.0000").compareTo(available(storeA, "SKU-OM-001")));

        mockMvc.perform(as(post("/api/crm/omni/orders/" + orderId + "/route")
                                .contentType("application/json").content(routeBody(storeA)),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isConflict());
        assertEquals(0, new BigDecimal("2.0000").compareTo(available(storeA, "SKU-OM-001")));

        MvcResult routed = mockMvc.perform(as(post("/api/crm/omni/orders/" + orderId + "/route")
                                .contentType("application/json").content(routeBody(storeB)),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ROUTED"))
                .andExpect(jsonPath("$.data.splits.length()").value(1))
                .andExpect(jsonPath("$.data.splits[0].storeId").value(storeB))
                .andReturn();
        String fulfillmentId = CrmTestSupport.readPath(routed, "splits", 0, "fulfillments", 0, "id");
        assertEquals(0, new BigDecimal("1.0000").compareTo(available(storeB, "SKU-OM-001")));
        assertEquals(0, new BigDecimal("4.0000").compareTo(reserved(storeB, "SKU-OM-001")));

        mockMvc.perform(as(post("/api/crm/omni/fulfillments/" + fulfillmentId + "/ready-pickup"),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.splits[0].fulfillments[0].status").value("READY"));

        mockMvc.perform(as(post("/api/crm/omni/pickup/" + pickupCode + "/verify"), TENANT, USER,
                        "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FULFILLED"))
                .andExpect(jsonPath("$.data.pickup.status").value("VERIFIED"))
                .andExpect(jsonPath("$.data.splits[0].fulfillments[0].status").value("FULFILLED"));
        assertEquals(0, new BigDecimal("1.0000").compareTo(onHand(storeB, "SKU-OM-001")));
        assertEquals(0, BigDecimal.ZERO.compareTo(reserved(storeB, "SKU-OM-001")));
        assertEquals(0, new BigDecimal("4.0000").compareTo(sold(storeB, "SKU-OM-001")));

        mockMvc.perform(as(post("/api/crm/omni/pickup/" + pickupCode + "/verify"), TENANT, USER,
                        "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FULFILLED"));
        assertEquals(1, eventCount("fl.crm.omni.order.routed.v1", orderId));
        assertEquals(1, eventCount("fl.crm.omni.order.fulfilled.v1", orderId));
        assertEquals(0, new BigDecimal("4.0000").compareTo(sold(storeB, "SKU-OM-001")));
    }

    @Test
    void splitOrderFulfillsAcrossTwoStores() throws Exception {
        String storeC = createStore("ST-OM-C", "全渠道 C 店");
        String storeD = createStore("ST-OM-D", "全渠道 D 店");
        stock(storeC, "SKU-OM-002", "拆单商品", 2);
        stock(storeD, "SKU-OM-002", "拆单商品", 4);
        createChannel("CH-OM-SHIP", "全渠道快递", "ONLINE");

        MvcResult accepted = mockMvc.perform(as(post("/api/crm/omni/orders")
                                .contentType("application/json")
                                .content(omniOrderBody("OM-EXT-0002", "CH-OM-SHIP", null, false,
                                        omniLine("SKU-OM-002", "拆单商品", 6, 100))),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String orderId = CrmTestSupport.readId(accepted);
        String lineId = CrmTestSupport.readPath(accepted, "lines", 0, "id");

        String splitBody = """
                {"splits":[
                  {"storeId":"%s","lines":[{"orderLineId":"%s","quantity":2}]},
                  {"storeId":"%s","lines":[{"orderLineId":"%s","quantity":4}]}
                ]}
                """.formatted(storeC, lineId, storeD, lineId);
        MvcResult split = mockMvc.perform(as(post("/api/crm/omni/orders/" + orderId + "/split")
                                .contentType("application/json").content(splitBody),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SPLIT"))
                .andExpect(jsonPath("$.data.splits.length()").value(2))
                .andReturn();
        String firstFulfillment = CrmTestSupport.readPath(split, "splits", 0, "fulfillments", 0, "id");
        String secondFulfillment = CrmTestSupport.readPath(split, "splits", 1, "fulfillments", 0, "id");
        assertEquals(0, BigDecimal.ZERO.compareTo(available(storeC, "SKU-OM-002")));
        assertEquals(0, BigDecimal.ZERO.compareTo(available(storeD, "SKU-OM-002")));

        mockMvc.perform(as(post("/api/crm/omni/fulfillments/" + firstFulfillment + "/ship")
                                .contentType("application/json")
                                .content("{\"carrier\":\"顺丰速运\",\"trackingNo\":\"SF-0001\"}"),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FULFILLING"));
        assertEquals(0, eventCount("fl.crm.omni.order.fulfilled.v1", orderId));

        mockMvc.perform(as(post("/api/crm/omni/fulfillments/" + secondFulfillment + "/ship")
                                .contentType("application/json")
                                .content("{\"carrier\":\"顺丰速运\",\"trackingNo\":\"SF-0002\"}"),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FULFILLED"))
                .andExpect(jsonPath("$.data.splits[0].status").value("FULFILLED"))
                .andExpect(jsonPath("$.data.splits[1].status").value("FULFILLED"));
        assertEquals(1, eventCount("fl.crm.omni.order.fulfilled.v1", orderId));
        assertEquals(0, new BigDecimal("6.0000").compareTo(jdbc.queryForObject("""
                SELECT SUM(sold_quantity) FROM crm_retail_inventory WHERE tenant_id = ?
                    AND store_id IN (?, ?) AND sku_code = 'SKU-OM-002'
                """, BigDecimal.class, TENANT, storeC, storeD)));
    }

    private String createStore(String storeNo, String name) throws Exception {
        return CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/retail/stores")
                                .contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody(storeNo, name)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
    }

    private void stock(String storeId, String skuCode, String skuName, double quantity)
            throws Exception {
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content(CrmTestSupport.stockBody(storeId, skuCode, skuName, quantity)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());
    }

    private void createChannel(String code, String name, String type) throws Exception {
        mockMvc.perform(as(post("/api/crm/omni/channels").contentType("application/json")
                                .content(CrmTestSupport.channelBody(code, name, type)),
                        TENANT, USER, "OMNI_OPERATOR", PERMS))
                .andExpect(status().isOk());
    }

    private BigDecimal available(String storeId, String skuCode) {
        return quantity(storeId, skuCode, "available_quantity");
    }

    private BigDecimal reserved(String storeId, String skuCode) {
        return quantity(storeId, skuCode, "reserved_quantity");
    }

    private BigDecimal onHand(String storeId, String skuCode) {
        return quantity(storeId, skuCode, "on_hand_quantity");
    }

    private BigDecimal sold(String storeId, String skuCode) {
        return quantity(storeId, skuCode, "sold_quantity");
    }

    private BigDecimal quantity(String storeId, String skuCode, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM crm_retail_inventory"
                + " WHERE tenant_id = ? AND store_id = ? AND sku_code = ?", BigDecimal.class,
                TENANT, storeId, skuCode);
    }

    private int eventCount(String topic, String marker) {
        Integer value = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return value == null ? 0 : value;
    }
}
