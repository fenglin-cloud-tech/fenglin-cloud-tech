package com.fenglin.cloud.search;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.search.SearchTestSupport.as;
import static com.fenglin.cloud.search.SearchTestSupport.doc;
import static com.fenglin.cloud.search.SearchTestSupport.upsert;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 超时降级：超过预算（测试开关模拟）后改为「标题 + 近 90 天」检索并返回 partial=true。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:search_degrade;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.search.test.forced-degradation=true"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchDegradationTest {

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    void seed() throws Exception {
        mockMvc.perform(upsert("tnt_d", "crm.customer", "crm.customer:D001", "idem-d-1",
                        doc("tnt_d", "crm.customer", "crm.customer:D001", "客户 标题命中", "摘要", "正文",
                                "FL-CRM-01", "crm.account.read", "u_d", "/root/sales/", "fl-crm",
                                "OPEN", 1)))
                .andExpect(status().isOk());
        mockMvc.perform(upsert("tnt_d", "crm.customer", "crm.customer:D002", "idem-d-2",
                        doc("tnt_d", "crm.customer", "crm.customer:D002", "无关标题", "摘要",
                                "客户 只出现在正文", "FL-CRM-01", "crm.account.read", "u_d",
                                "/root/sales/", "fl-crm", "OPEN", 1)))
                .andExpect(status().isOk());
    }

    @Test
    void timeoutDegradesToTitleOnlyAndMarksPartial() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_d", "u_d",
                        "FL-CRM-01", "ALL", "/root/sales/", "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.partial").value(true))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].docId").value("crm.customer:D001"));
    }
}
