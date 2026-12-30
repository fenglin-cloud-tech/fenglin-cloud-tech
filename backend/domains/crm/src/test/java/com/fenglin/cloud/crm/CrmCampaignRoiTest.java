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
 * 客群分群、营销活动、活动成员、ROI 指标与营销事件：
 * 启动事件只发布一次，成员不可重复加入，ROI =（收入 − 成本）/ 成本。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_campaign;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmCampaignRoiTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_campaign";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void campaignLaunchMembersMetricsAndRoi() throws Exception {
        String segmentId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/segments")
                                .contentType("application/json")
                                .content(CrmTestSupport.segmentBody("集成测试客群")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.segmentNo").exists())
                .andExpect(jsonPath("$.data.memberCount").value(2))
                .andReturn());

        MvcResult campaignCreated = mockMvc.perform(as(post("/api/crm/campaigns")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignBody("集成测试营销活动", segmentId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.budget").value(30000.0))
                .andExpect(jsonPath("$.data.typeLabel").value("促销活动"))
                .andReturn();
        String campaignId = CrmTestSupport.readId(campaignCreated);

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/launch"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LAUNCHED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已启动"))
                .andExpect(jsonPath("$.data.launchedAt").exists());
        assertEquals(1, eventCount("fl.crm.campaign.launched.v1"));

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/launch"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.campaign.launched.v1"));

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignMemberBody("mem_demo_001")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberName").value("张伟"))
                .andExpect(jsonPath("$.data.status").value("JOINED"));

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.campaignMemberBody("mem_demo_001")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/metrics")
                                .contentType("application/json")
                                .content(CrmTestSupport.metricBody(5000, 400, 60, 12, 8000, 36000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cost").value(8000.0));
        mockMvc.perform(as(post("/api/crm/campaigns/" + campaignId + "/metrics")
                                .contentType("application/json")
                                .content(CrmTestSupport.metricBody(4000, 300, 40, 8, 7000, 24000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(get("/api/crm/campaigns/" + campaignId + "/roi"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cost").value(15000.0))
                .andExpect(jsonPath("$.data.revenue").value(60000.0))
                .andExpect(jsonPath("$.data.roi").value(3.0))
                .andExpect(jsonPath("$.data.memberCount").value(1))
                .andExpect(jsonPath("$.data.impressions").value(9000))
                .andExpect(jsonPath("$.data.clicks").value(700))
                .andExpect(jsonPath("$.data.leads").value(100))
                .andExpect(jsonPath("$.data.conversions").value(20))
                .andExpect(jsonPath("$.data.metrics.length()").value(2));

        mockMvc.perform(as(post("/api/crm/marketing-events")
                                .contentType("application/json")
                                .content(CrmTestSupport.marketingEventBody("mem_demo_001",
                                        campaignId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eventType").value("CLICKED"));

        mockMvc.perform(as(get("/api/crm/marketing-events?campaignId=" + campaignId), TENANT,
                        USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(as(get("/api/crm/campaigns?keyword=" + campaignId), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
