package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 联系人与活动时间线：主联系人唯一、活动写入后出现在客户 360 时间线首位。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_timeline;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmContactTimelineTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_timeline";
    private static final String[] PERMS = {"crm:account:read", "crm:account:write",
            "crm:opportunity:read", "crm:quote:read", "crm:contract:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contactsAndActivitiesAppendToTimeline() throws Exception {
        MvcResult contact = mockMvc.perform(as(post("/api/crm/accounts/acc_demo_001/contacts")
                                .contentType("application/json")
                                .content(CrmTestSupport.contactBody("新联系人", true)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primary").value(true))
                .andReturn();
        String contactId = CrmTestSupport.readId(contact);

        mockMvc.perform(as(post("/api/crm/accounts/acc_demo_001/activities")
                                .contentType("application/json")
                                .content("""
                                        {"contactId":"%s","type":"MEETING","subject":"集成测试会议",
                                         "content":"确认续约方案"}
                                        """.formatted(contactId)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.typeLabel").value("会议"))
                .andExpect(jsonPath("$.data.contactName").value("新联系人"));

        mockMvc.perform(as(get("/api/crm/accounts/acc_demo_001/contacts"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].name").value("新联系人"))
                .andExpect(jsonPath("$.data[1].primary").value(false));

        mockMvc.perform(as(get("/api/crm/accounts/acc_demo_001/360"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.timeline.length()").value(3))
                .andExpect(jsonPath("$.data.timeline[0].subject").value("集成测试会议"));
    }
}
