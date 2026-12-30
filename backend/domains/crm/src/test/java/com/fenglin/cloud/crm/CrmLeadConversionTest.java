package com.fenglin.cloud.crm;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 线索转化：既有客户关联转化、按线索自动建档转化、无效线索不可转化；
 * 转化事件只投递一次，重复转化返回 409。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_lead;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CrmLeadConversionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_lead";
    private static final String[] PERMS = {"crm:lead:read", "crm:lead:write",
            "crm:opportunity:read", "crm:opportunity:write", "crm:account:read"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void convertWithExistingAccountCreatesOpportunityOnly() throws Exception {
        String leadId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/leads")
                                .contentType("application/json")
                                .content(CrmTestSupport.leadBody("老客户新需求线索", "PHONE",
                                        "300000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEW"))
                .andExpect(jsonPath("$.data.sourceLabel").value("电话"))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/qualify"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("QUALIFIED"));

        MvcResult conversion = mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody("acc_demo_001", "老客户扩容商机",
                                        "300000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.leadStatus").value("CONVERTED"))
                .andExpect(jsonPath("$.data.account.id").value("acc_demo_001"))
                .andExpect(jsonPath("$.data.opportunity.stage").value("QUALIFICATION"))
                .andExpect(jsonPath("$.data.opportunity.amount").value(300000.0))
                .andExpect(jsonPath("$.data.opportunity.probability").value(20))
                .andReturn();
        String opportunityId = CrmTestSupport.readPath(conversion, "opportunity", "id");
        assertFalse(opportunityId.isBlank());

        mockMvc.perform(as(get("/api/crm/leads/" + leadId), TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONVERTED"))
                .andExpect(jsonPath("$.data.accountId").value("acc_demo_001"))
                .andExpect(jsonPath("$.data.opportunityId").value(opportunityId));

        assertEquals(1, eventCount("fl.crm.lead.converted.v1"));
        assertEquals(0, eventCount("fl.crm.account.created.v1"));

        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody("acc_demo_001", "重复转化", "1")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.lead.converted.v1"));
    }

    @Test
    @Order(2)
    void convertWithoutAccountCreatesAccountFromLead() throws Exception {
        String leadId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/leads")
                                .contentType("application/json")
                                .content(CrmTestSupport.leadBody("新客户自动建档线索", "WEBSITE",
                                        "260000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk()).andReturn());

        MvcResult conversion = mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody(null, "新客户商机", "260000")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.name").value("新客户自动建档线索"))
                .andExpect(jsonPath("$.data.account.level").value("B"))
                .andExpect(jsonPath("$.data.account.tags[0]").value("线索转化"))
                .andReturn();
        String accountId = CrmTestSupport.readPath(conversion, "account", "id");
        assertEquals(accountId, CrmTestSupport.readPath(conversion, "opportunity", "accountId"));

        mockMvc.perform(as(get("/api/crm/accounts/" + accountId), TENANT, USER, "SALES_REP",
                        "crm:account:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(Matchers.startsWith("ACC-")))
                .andExpect(jsonPath("$.data.source").value("WEBSITE"));

        assertEquals(2, eventCount("fl.crm.lead.converted.v1"));
        assertEquals(1, eventCount("fl.crm.account.created.v1"));
    }

    @Test
    @Order(3)
    void invalidLeadCannotBeQualifiedOrConverted() throws Exception {
        String leadId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/leads")
                                .contentType("application/json")
                                .content(CrmTestSupport.leadBody("无效联系方式线索", "OTHER", "0")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/invalid")
                                .contentType("application/json")
                                .content(CrmTestSupport.actionBody("联系方式无效")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INVALID"))
                .andExpect(jsonPath("$.data.invalidReason").value("联系方式无效"));

        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/qualify"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/leads/" + leadId + "/convert")
                                .contentType("application/json")
                                .content(CrmTestSupport.convertBody(null, "无效转化", "1")),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        assertEquals(2, eventCount("fl.crm.lead.converted.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
