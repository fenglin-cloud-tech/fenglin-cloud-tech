package com.fenglin.cloud.scm;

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
 * 供应商管理状态机：草稿 → 待审核 → 准入 → 冻结/解冻 → 黑名单 → 恢复；
 * 绩效评估加权评级与同期间唯一；准入事件只投递一次。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_supplier;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmSupplierFlowTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void supplierAdmissionFreezeBlacklistAndEvaluation() throws Exception {
        MvcResult created = mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers")
                                .contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-TEST-0001",
                                        "集成测试供应商", "supcat_demo_raw", "KEY")),
                        TENANT, USER, "PROCUREMENT_MANAGER",
                        "scm:supplier:read", "scm:supplier:write", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.levelLabel").value("重点供应商"))
                .andReturn();
        String supplierId = ScmTestSupport.readId(created);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json")
                                .content(ScmTestSupport.actionBody("准入资料齐全")),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").value(USER));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.supplier.approved.v1'", Integer.class));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.supplier.approved.v1'", Integer.class));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/evaluations")
                                .contentType("application/json")
                                .content(ScmTestSupport.evaluationBody("2026-Q4", 92, 88, 85, 90)),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalScore").value(89.0))
                .andExpect(jsonPath("$.data.grade").value("A"))
                .andExpect(jsonPath("$.data.gradeLabel").value("A 良好"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/evaluations")
                                .contentType("application/json")
                                .content(ScmTestSupport.evaluationBody("2026-Q4", 80, 80, 80, 80)),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/freeze")
                                .contentType("application/json")
                                .content(ScmTestSupport.actionBody("质量整改")),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FROZEN"))
                .andExpect(jsonPath("$.data.freezeReason").value("质量整改"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/unfreeze")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/blacklist")
                                .contentType("application/json")
                                .content(ScmTestSupport.actionBody("批次性质量事故")),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BLACKLISTED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/reinstate")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/qualifications")
                                .contentType("application/json")
                                .content("""
                                        {"type":"QUALITY_CERT","name":"ISO9001 质量体系认证",
                                         "fileRef":"oss://fl-scm/test/iso9001.pdf",
                                         "fileName":"ISO9001.pdf","issuedAt":"2025-01-01",
                                         "expiresAt":"2028-01-01","status":"VALID"}
                                        """),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("QUALITY_CERT"))
                .andExpect(jsonPath("$.data.fileRef").value("oss://fl-scm/test/iso9001.pdf"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers/" + supplierId),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:supplier:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualifications.length()").value(1))
                .andExpect(jsonPath("$.data.evaluations.length()").value(1))
                .andExpect(jsonPath("$.data.supplier.latestGrade").value("A"));
    }
}
