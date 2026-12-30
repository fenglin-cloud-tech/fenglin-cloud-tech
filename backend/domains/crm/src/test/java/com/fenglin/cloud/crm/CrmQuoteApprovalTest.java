package com.fenglin.cloud.crm;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 报价折扣审批与多版本：≤10% 自动审批、>10% 必须审批人批准；
 * 仅最新版本可提交/审批；升版后原版本保留审批痕迹；审批事件只投递一次。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_quote;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CrmQuoteApprovalTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_quote";
    private static final String[] PERMS = {"crm:quote:read", "crm:quote:write",
            "crm:quote:approve", "crm:account:read"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void lowDiscountAutoApprovesOnSubmit() throws Exception {
        String quoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody("acc_demo_001", "opp_demo_001",
                                        "0.05", 10, 1000, 900)),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.latest").value(true))
                .andExpect(jsonPath("$.data.subtotalAmount").value(9000.0))
                .andExpect(jsonPath("$.data.discountAmount").value(450.0))
                .andExpect(jsonPath("$.data.totalAmount").value(8550.0))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").value(USER))
                .andExpect(jsonPath("$.data.approvalNote").value("折扣未超 10%，系统自动审批"));

        assertEquals(1, eventCount("fl.crm.quote.approved.v1"));

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.quote.approved.v1"));
    }

    @Test
    @Order(2)
    void highDiscountRequiresApprovalAndVersionIsLatestOnly() throws Exception {
        String quoteId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/quotes")
                                .contentType("application/json")
                                .content(CrmTestSupport.quoteBody("acc_demo_001", "opp_demo_001",
                                        "0.20", 10, 1000, 1000)),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(8000.0))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        assertEquals(1, eventCount("fl.crm.quote.approved.v1"));

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/approve")
                                .contentType("application/json")
                                .content("{\"comment\":\"折扣 20% 经销售总监批准\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvalNote").value("折扣 20% 经销售总监批准"));
        assertEquals(2, eventCount("fl.crm.quote.approved.v1"));

        MvcResult version2 = mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/versions"),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.latest").value(true))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(8000.0))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andReturn();
        String version2Id = CrmTestSupport.readId(version2);

        mockMvc.perform(as(get("/api/crm/quotes/" + quoteId), TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.latest").value(false))
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(as(post("/api/crm/quotes/" + quoteId + "/submit"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/quotes/" + version2Id + "/submit"), TENANT, USER,
                        "SALES_REP", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(as(post("/api/crm/quotes/" + version2Id + "/reject")
                                .contentType("application/json")
                                .content(CrmTestSupport.actionBody("客户预算未确认")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("客户预算未确认"));
        assertEquals(2, eventCount("fl.crm.quote.approved.v1"));
    }

    @Test
    @Order(3)
    void quoteLinesAreValidated() throws Exception {
        mockMvc.perform(as(post("/api/crm/quotes").contentType("application/json")
                                .content("""
                                        {"accountId":"acc_demo_001","discountRate":0.05,"lines":[]}
                                        """),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/crm/quotes").contentType("application/json")
                                .content(CrmTestSupport.quoteBody("acc_demo_001", null, "0.05",
                                        1, 1000, 1200)),
                        TENANT, USER, "SALES_REP", PERMS))
                .andExpect(status().isBadRequest());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
