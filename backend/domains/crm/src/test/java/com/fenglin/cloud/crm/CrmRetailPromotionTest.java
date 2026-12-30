package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static com.fenglin.cloud.crm.CrmTestSupport.promotionBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 促销价格引擎：满减优先、非叠加活动阻断后续活动，优惠按行金额比例分摊；
 * 重复发布返回 409 且不重复投递事件；同门店同优先级时间重叠的活动发布冲突。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_promo;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPromotionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_promo";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void fullReductionWinsByPriorityAndAllocatesByLineAmount() throws Exception {
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-PR-001", "促销测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String fullReductionId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/promotions").contentType("application/json")
                                .content(promotionBody("PR-TEST-0001", "满 1000 减 100",
                                        "FULL_REDUCTION", storeId, 100, 1000, null, "100.00",
                                        "2026-12-19T00:00:00Z", "2026-12-21T23:59:59Z")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String percentId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/promotions").contentType("application/json")
                                .content(promotionBody("PR-TEST-0002", "全场 8 折",
                                        "PERCENT_DISCOUNT", storeId, 50, 0, "0.2000", null,
                                        "2026-12-19T00:00:00Z", "2026-12-21T23:59:59Z")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/promotions/" + fullReductionId + "/publish"), TENANT,
                        USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mockMvc.perform(as(post("/api/crm/promotions/" + percentId + "/publish"), TENANT, USER,
                        "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/promotions/" + fullReductionId + "/publish"), TENANT,
                        USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.promotion.published.v1", "PR-TEST-0001"));

        String calcBody = """
                {"storeId":"%s","memberId":"member_demo_001","at":"2026-12-20T10:00:00Z",
                 "lines":[{"skuCode":"SKU-P1","skuName":"商品一","quantity":1,
                 "unitPrice":600,"listPrice":600},
                 {"skuCode":"SKU-P2","skuName":"商品二","quantity":1,
                 "unitPrice":600,"listPrice":600}]}
                """.formatted(storeId);
        mockMvc.perform(as(post("/api/crm/pricing/calculate").contentType("application/json")
                                .content(calcBody), TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subtotalAmount").value(1200.0))
                .andExpect(jsonPath("$.data.discountAmount").value(100.0))
                .andExpect(jsonPath("$.data.totalAmount").value(1100.0))
                .andExpect(jsonPath("$.data.lines[0].discountAmount").value(50.0))
                .andExpect(jsonPath("$.data.lines[1].discountAmount").value(50.0))
                .andExpect(jsonPath("$.data.appliedCampaignIds.length()").value(1))
                .andExpect(jsonPath("$.data.appliedCampaignIds[0]").value(fullReductionId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_price_calc_log WHERE tenant_id = ?", Integer.class,
                TENANT));
        assertEquals(1, eventCount("fl.crm.price.calculated.v1"));
    }

    @Test
    void publishingOverlappingSamePriorityCampaignIsRejected() throws Exception {
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-PR-002", "冲突测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String first = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/promotions").contentType("application/json")
                                .content(promotionBody("PR-CONFLICT-0001", "冲突活动一",
                                        "FULL_REDUCTION", storeId, 100, 500, null, "50.00",
                                        "2026-12-19T00:00:00Z", "2026-12-21T23:59:59Z")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String second = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/promotions").contentType("application/json")
                                .content(promotionBody("PR-CONFLICT-0002", "冲突活动二",
                                        "FULL_REDUCTION", storeId, 100, 600, null, "60.00",
                                        "2026-12-20T00:00:00Z", "2026-12-22T23:59:59Z")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/promotions/" + first + "/publish"), TENANT, USER,
                        "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/promotions/" + second + "/publish"), TENANT, USER,
                        "STORE_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.promotion.published.v1", "PR-CONFLICT-0001"));
    }

    private int eventCount(String topic, String marker) {
        Integer value = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return value == null ? 0 : value;
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
