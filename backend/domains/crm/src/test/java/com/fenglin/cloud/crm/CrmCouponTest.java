package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 优惠券：发放、按会员查询、核销状态流转；重复核销、过期券与不存在的会员均被拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_coupon;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmCouponTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_coupon";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void couponIssueAndRedeemLifecycle() throws Exception {
        String couponId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/coupons")
                                .contentType("application/json")
                                .content(CrmTestSupport.couponBody("集成测试满减券",
                                        "mem_demo_001", "2027-01-31")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNUSED"))
                .andExpect(jsonPath("$.data.statusLabel").value("未使用"))
                .andExpect(jsonPath("$.data.typeLabel").value("满减券"))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/coupons/" + couponId + "/redeem"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("USED"))
                .andExpect(jsonPath("$.data.usedAt").exists());

        mockMvc.perform(as(post("/api/crm/coupons/" + couponId + "/redeem"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/coupons/cp_demo_003/redeem"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/coupons")
                                .contentType("application/json")
                                .content(CrmTestSupport.couponBody("未知会员券", "mem_missing",
                                        "2027-01-31")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void couponsCanBeFilteredByMember() throws Exception {
        mockMvc.perform(as(get("/api/crm/coupons?memberId=mem_demo_003"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].couponCode").value("CP-2026-0003"))
                .andExpect(jsonPath("$.data.items[0].status").value("EXPIRED"));
    }
}
