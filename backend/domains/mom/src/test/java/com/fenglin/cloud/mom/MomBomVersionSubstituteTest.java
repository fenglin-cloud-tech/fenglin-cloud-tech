package com.fenglin.cloud.mom;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * BOM 版本与替代料：版本发布使旧版本失效、替代料分组校验、多级展开。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_bom;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomBomVersionSubstituteTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_bom";
    private static final String[] PERMS = {"mom:bom:read", "mom:bom:write", "mom:bom:release"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void releaseNewVersionObsoletesPreviousAndKeepsSubstitutes() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms?materialId=mat_demo_fg"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].version").value(2))
                .andExpect(jsonPath("$.data[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.data[1].status").value("RELEASED"));

        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/boms")
                                .contentType("application/json")
                                .content(MomTestSupport.bomBody("mat_demo_sf", "2026-01-01",
                                        MomTestSupport.bomLine("mat_demo_chip", 8, 0, null, 0),
                                        MomTestSupport.bomLine("mat_demo_box", 1, 0, null, 0),
                                        MomTestSupport.bomLine("mat_demo_steel", 2, 1.5,
                                                "SG-STEEL", 0),
                                        MomTestSupport.bomLine("mat_demo_steel_alt", 2, 1.5,
                                                "SG-STEEL", 1))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lineCount").value(4))
                .andExpect(jsonPath("$.data.lines[3].substitute").value(true))
                .andReturn();
        String bomId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms/" + bomId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已发布"));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms/bom_demo_sf_v1"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OBSOLETE"));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms/bom_demo_fg_v1/tree?maxLevel=3"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.children.length()").value(3))
                .andExpect(jsonPath("$.data.children[0].materialCode").value("SF-CTRL-MOD"))
                .andExpect(jsonPath("$.data.children[0].bomVersion").value(2))
                .andExpect(jsonPath("$.data.children[0].children.length()").value(4));
    }

    @Test
    void substituteGroupWithoutMainLineIsRejected() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/boms")
                                .contentType("application/json")
                                .content(MomTestSupport.bomBody("mat_demo_sf", "2026-01-01",
                                        MomTestSupport.bomLine("mat_demo_steel_alt", 3, 0,
                                                "SG-ONLY-ALT", 1))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String bomId = MomTestSupport.readId(created);
        MvcResult release = mockMvc.perform(MomTestSupport.as(
                                post("/api/mom/boms/" + bomId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertTrue(release.getResponse().getContentAsString(StandardCharsets.UTF_8)
                .contains("缺少主料行"));
    }
}
