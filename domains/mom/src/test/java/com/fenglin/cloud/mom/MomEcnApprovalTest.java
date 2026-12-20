package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设计变更 ECN：发起 → 提交 → 审批 → 生效（变更落到目标 BOM），驳回与非法生效路径。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_ecn;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomEcnApprovalTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_ecn";
    private static final String[] PERMS = {"mom:bom:read", "mom:bom:write", "mom:bom:release"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void approvedChangeAppliesToDraftBom() throws Exception {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM mom_bom_line"
                + " WHERE tenant_id = ? AND bom_id = 'bom_demo_fg_v2'", Integer.class, TENANT);

        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns")
                                .contentType("application/json")
                                .content(MomTestSupport.ecnBody("新增主控芯片到控制柜 BOM",
                                        "mat_demo_fg", "bom_demo_fg_v2",
                                        MomTestSupport.ecnAddLine("mat_demo_chip", 2))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andReturn();
        String ecnId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/apply"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EFFECTIVE"))
                .andExpect(jsonPath("$.data.effectiveAt").isNotEmpty());

        assertEquals(before + 1, jdbc.queryForObject("SELECT COUNT(*) FROM mom_bom_line"
                + " WHERE tenant_id = ? AND bom_id = 'bom_demo_fg_v2'", Integer.class, TENANT));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mom_bom_line WHERE tenant_id = ?"
                + " AND bom_id = 'bom_demo_fg_v2' AND component_material_id = 'mat_demo_chip'",
                Integer.class, TENANT));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/apply"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectedChangeCannotBecomeEffective() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns")
                                .contentType("application/json")
                                .content(MomTestSupport.ecnBody("调整钢板用量", "mat_demo_fg",
                                        "bom_demo_fg_v2",
                                        MomTestSupport.ecnUpdateLine("boml_demo_fg_v2_2", 5))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String ecnId = MomTestSupport.readId(created);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/reject")
                                .contentType("application/json")
                                .content("{\"reason\":\"用量依据不足\"}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("用量依据不足"));

        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/apply"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    void releasedBomCannotReceiveEcnChanges() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns")
                                .contentType("application/json")
                                .content(MomTestSupport.ecnBody("已发布版本变更", "mat_demo_fg",
                                        "bom_demo_fg_v1",
                                        MomTestSupport.ecnAddLine("mat_demo_chip", 1))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String ecnId = MomTestSupport.readId(created);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/ecns/" + ecnId + "/apply"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/ecns?status=APPROVED"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].targetBomId").value("bom_demo_fg_v1"));
    }
}
