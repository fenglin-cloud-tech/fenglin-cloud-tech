package com.fenglin.cloud.crm;

import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static com.fenglin.cloud.crm.CrmTestSupport.daycloseBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posLine;
import static com.fenglin.cloud.crm.CrmTestSupport.posOrderBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posPayment;
import static com.fenglin.cloud.crm.CrmTestSupport.shiftCloseBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 班次交班与门店日结：现金长短款、订单数、退款汇总按营业日聚合；
 * 同一门店同一营业日重复日结返回 409 且不重复投递事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_shift;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailShiftDaycloseTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_shift";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void shiftCloseAndDaycloseAggregateCash() throws Exception {
        LocalDate businessDate = LocalDate.now();
        String businessInstant = businessDate.atTime(10, 0)
                .atZone(ZoneId.systemDefault()).toInstant().toString();
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-SH-001", "班次测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String registerId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores/" + storeId + "/registers")
                                .contentType("application/json")
                                .content(CrmTestSupport.registerBody("POS-SH-01", "班次测试台")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String shiftId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/shifts").contentType("application/json")
                                .content(CrmTestSupport.shiftBody(storeId, registerId, 500)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content(CrmTestSupport.stockBody(storeId, "SKU-SH-001",
                                        "班次测试商品", 5)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/pos/orders").contentType("application/json")
                                .content(posOrderBody("SH-ORDER-0001", storeId, registerId, shiftId,
                                        false, posLine("SKU-SH-001", "班次测试商品", 2, 100),
                                        "[" + posPayment("PAY-SH-0001", "CASH", 200, null,
                                                businessInstant) + "]", businessInstant)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        mockMvc.perform(as(post("/api/crm/pos/shifts/close").contentType("application/json")
                                .content(shiftCloseBody(shiftId, 700)), TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.cashSales").value(200.0))
                .andExpect(jsonPath("$.data.cashRefunds").value(0.0))
                .andExpect(jsonPath("$.data.expectedCash").value(700.0))
                .andExpect(jsonPath("$.data.differenceAmount").value(0.0))
                .andExpect(jsonPath("$.data.orderCount").value(1));

        mockMvc.perform(as(post("/api/crm/pos/shifts/close").contentType("application/json")
                                .content(shiftCloseBody(shiftId, 700)), TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/pos/dayclose").contentType("application/json")
                                .content(daycloseBody(storeId, businessDate.toString(), 700)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderCount").value(1))
                .andExpect(jsonPath("$.data.grossAmount").value(200.0))
                .andExpect(jsonPath("$.data.refundAmount").value(0.0))
                .andExpect(jsonPath("$.data.netAmount").value(200.0))
                .andExpect(jsonPath("$.data.cashAmount").value(200.0))
                .andExpect(jsonPath("$.data.nonCashAmount").value(0.0))
                .andExpect(jsonPath("$.data.openingCash").value(500.0))
                .andExpect(jsonPath("$.data.expectedCash").value(700.0))
                .andExpect(jsonPath("$.data.differenceAmount").value(0.0));

        mockMvc.perform(as(post("/api/crm/pos/dayclose").contentType("application/json")
                                .content(daycloseBody(storeId, businessDate.toString(), 700)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.pos.dayclose.completed.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
