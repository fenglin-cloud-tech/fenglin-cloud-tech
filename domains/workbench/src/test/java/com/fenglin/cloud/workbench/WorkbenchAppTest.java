package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应用中心：应用清单、启动统一跳转地址、未订阅拦截与 mock 订阅开通记录。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_app_center;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchAppTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void catalogReturnsSubscribedAndAvailableApps() throws Exception {
        mockMvc.perform(as(get("/api/workbench/apps"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscribedCount").value(54))
                .andExpect(jsonPath("$.data.availableCount").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(56))
                .andExpect(jsonPath("$.data.subscribed[0].appId").value("fl-exp"))
                .andExpect(jsonPath("$.data.subscribed[0].availability").value("READY"))
                .andExpect(jsonPath("$.data.subscribed[0].entryPath").value("/apps/expense"))
                .andExpect(jsonPath("$.data.subscribed[2].appId").value("fl-hcm-att"))
                .andExpect(jsonPath("$.data.subscribed[2].name").value("考勤与排班"))
                .andExpect(jsonPath("$.data.subscribed[2].entryPath")
                        .value("/apps/hcm?tab=attendance"))
                .andExpect(jsonPath("$.data.subscribed[3].appId").value("fl-hcm-recruit"))
                .andExpect(jsonPath("$.data.subscribed[3].name").value("招聘与人才"))
                .andExpect(jsonPath("$.data.subscribed[3].entryPath")
                        .value("/apps/hcm?tab=recruit"))
                .andExpect(jsonPath("$.data.subscribed[4].appId").value("fl-hcm-perf"))
                .andExpect(jsonPath("$.data.subscribed[4].name").value("绩效与目标"))
                .andExpect(jsonPath("$.data.subscribed[4].entryPath")
                        .value("/apps/hcm?tab=performance"))
                .andExpect(jsonPath("$.data.subscribed[5].appId").value("fl-hcm-training"))
                .andExpect(jsonPath("$.data.subscribed[5].name").value("培训与学习"))
                .andExpect(jsonPath("$.data.subscribed[5].entryPath")
                        .value("/apps/hcm?tab=training"))
                .andExpect(jsonPath("$.data.recent.length()").value(1))
                .andExpect(jsonPath("$.data.available[0].subscription").value("NOT_SUBSCRIBED"))
                .andExpect(jsonPath("$.data.available[0].entryPath").doesNotExist());
    }

    @Test
    @Order(2)
    void keywordMatchesNameBrandAndDomain() throws Exception {
        mockMvc.perform(as(get("/api/workbench/apps?keyword=资产"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.subscribed[0].appId").value("fl-bi-metric"))
                .andExpect(jsonPath("$.data.subscribed[0].name").value("指标与数据资产"))
                .andExpect(jsonPath("$.data.subscribed[0].entryPath")
                        .value("/apps/bi?tab=metric"))
                .andExpect(jsonPath("$.data.subscribed[1].appId").value("fl-asset"))
                .andExpect(jsonPath("$.data.subscribed[1].name").value("固定资产"))
                .andExpect(jsonPath("$.data.subscribed[1].entryPath").value("/apps/eam"))
                .andExpect(jsonPath("$.data.subscribed[2].appId").value("fl-eam-facility"))
                .andExpect(jsonPath("$.data.subscribed[2].name").value("设施与空间"))
                .andExpect(jsonPath("$.data.subscribed[2].entryPath")
                        .value("/apps/eam?tab=facility"));
    }

    @Test
    @Order(3)
    void launchReturnsUnifiedWorkbenchEntryPath() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-exp/launch"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appId").value("fl-exp"))
                .andExpect(jsonPath("$.data.entryPath").value("/apps/expense"));
    }

    @Test
    @Order(4)
    void launchRejectsUnsubscribedAppAndOpensHcmEntry() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-mkt/launch"), "tnt_demo", "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/workbench/apps/fl-hcm/launch"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appId").value("fl-hcm"))
                .andExpect(jsonPath("$.data.entryPath").value("/apps/hcm"));
    }

    @Test
    @Order(5)
    void subscribeCreatesMockActivationRecord() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-mkt/subscribe"), "tnt_demo",
                        "workbench:app:subscribe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appId").value("fl-mkt"))
                .andExpect(jsonPath("$.data.subscription").value("SUBSCRIBED"))
                .andExpect(jsonPath("$.data.availability").value("PLANNED"));

        mockMvc.perform(as(get("/api/workbench/apps"), "tnt_demo", "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscribedCount").value(55))
                .andExpect(jsonPath("$.data.availableCount").value(1));
    }

    @Test
    @Order(6)
    void subscribingTwiceReturnsConflict() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-mkt/subscribe"), "tnt_demo",
                        "workbench:app:subscribe"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));
    }

    @Test
    @Order(7)
    void unknownAppReturnsNotFound() throws Exception {
        mockMvc.perform(as(post("/api/workbench/apps/fl-unknown/subscribe"), "tnt_demo",
                        "workbench:app:subscribe"))
                .andExpect(status().isNotFound());
    }
}
