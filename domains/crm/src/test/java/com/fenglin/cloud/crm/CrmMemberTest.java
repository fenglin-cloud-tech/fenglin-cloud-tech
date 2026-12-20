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
 * 会员档案、积分台账与等级：累计积分达到阈值自动升级并发布等级变更事件，
 * 兑换只扣减可用余额且不得透支；人工调整等级同等级重复提交返回 409。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_member;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmMemberTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_member";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void pointsDriveLevelUpgradeAndLedgerBalance() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/members")
                                .contentType("application/json")
                                .content(CrmTestSupport.memberBody("等级测试会员", "13800009901")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("BRONZE"))
                .andExpect(jsonPath("$.data.levelName").value("青铜会员"))
                .andExpect(jsonPath("$.data.pointsBalance").value(0))
                .andReturn();
        String memberId = CrmTestSupport.readId(created);

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("EARN", 1200)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("SILVER"))
                .andExpect(jsonPath("$.data.pointsBalance").value(1200))
                .andExpect(jsonPath("$.data.totalPoints").value(1200));
        assertEquals(1, eventCount("fl.crm.member.level_changed.v1"));

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("EARN", 4000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("GOLD"))
                .andExpect(jsonPath("$.data.pointsBalance").value(5200))
                .andExpect(jsonPath("$.data.totalPoints").value(5200));
        assertEquals(2, eventCount("fl.crm.member.level_changed.v1"));

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("REDEEM", 200)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pointsBalance").value(5000))
                .andExpect(jsonPath("$.data.totalPoints").value(5200))
                .andExpect(jsonPath("$.data.levelCode").value("GOLD"));
        assertEquals(2, eventCount("fl.crm.member.level_changed.v1"));

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/points")
                                .contentType("application/json")
                                .content(CrmTestSupport.pointsBody("REDEEM", 999999)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(get("/api/crm/members/" + memberId + "/points/ledger"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].balanceAfter").value(5000));

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/level")
                                .contentType("application/json")
                                .content(CrmTestSupport.levelBody("BRONZE", "人工下调测试")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.levelCode").value("BRONZE"));
        assertEquals(3, eventCount("fl.crm.member.level_changed.v1"));

        mockMvc.perform(as(post("/api/crm/members/" + memberId + "/level")
                                .contentType("application/json")
                                .content(CrmTestSupport.levelBody("BRONZE", "重复调整")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(3, eventCount("fl.crm.member.level_changed.v1"));
    }

    @Test
    void memberListAndLevelsAreAvailable() throws Exception {
        mockMvc.perform(as(get("/api/crm/member-levels"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].code").value("BRONZE"))
                .andExpect(jsonPath("$.data[3].code").value("PLATINUM"));

        mockMvc.perform(as(get("/api/crm/members?levelCode=GOLD"), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("张伟"))
                .andExpect(jsonPath("$.data.levelCounts.GOLD").value(1));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
