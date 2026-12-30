package com.fenglin.cloud.eam;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OAC → EAM 内部接口：报修转工单、资产领用，均按来源业务键幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamCrossDomainTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repairTicketBecomesIdempotentWorkOrderAndCanBeClosed() throws Exception {
        String body = """
                {"sourceType":"OAC_REPAIR","sourceRef":"tk_cross_001","orderType":"REPAIR",
                 "title":"[报修] 空调漏水","description":"三楼会议室空调漏水",
                 "locationText":"A 座 3F 会议室","priority":"HIGH","reporterName":"张三"}
                """;
        String first = mockMvc.perform(post("/api/internal/eam/work-orders")
                        .header("X-FL-User", "fl-biz-oac").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(false))
                .andReturn().getResponse().getContentAsString();
        String workOrderId = new ObjectMapper().readTree(first)
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/internal/eam/work-orders")
                        .header("X-FL-User", "fl-biz-oac").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true))
                .andExpect(jsonPath("$.data.id").value(workOrderId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_facility_work_order
                WHERE tenant_id = ? AND source_type = 'OAC_REPAIR' AND source_ref = 'tk_cross_001'
                """, Integer.class, TENANT));

        mockMvc.perform(post("/api/internal/eam/work-orders/" + workOrderId + "/close")
                        .header("X-FL-User", "fl-biz-oac").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
        assertEquals("CLOSED", jdbc.queryForObject("""
                SELECT status FROM eam_facility_work_order WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, workOrderId));
    }

    @Test
    void assetIssueIsIdempotent() throws Exception {
        String assetId = jdbc.query("""
                SELECT id FROM eam_asset WHERE tenant_id = ? AND status = 'IDLE'
                ORDER BY asset_no LIMIT 1
                """, (rs, i) -> rs.getString(1), TENANT).stream().findFirst().orElse(null);
        assertNotNull(assetId, "种子数据应包含闲置资产");
        String body = """
                {"sourceType":"OAC_ASSET","sourceRef":"aiss_cross_001",
                 "departmentId":"dept_demo_rd","departmentName":"研发中心",
                 "custodianId":"emp_demo_001","custodianName":"张三","remark":"跨域资产领用"}
                """;
        mockMvc.perform(post("/api/internal/eam/assets/" + assetId + "/issue")
                        .header("X-FL-User", "fl-biz-oac").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(false));
        mockMvc.perform(post("/api/internal/eam/assets/" + assetId + "/issue")
                        .header("X-FL-User", "fl-biz-oac").header("X-FL-Tenant", TENANT)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicated").value(true));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_external_issue
                WHERE tenant_id = ? AND source_type = 'OAC_ASSET' AND source_ref = 'aiss_cross_001'
                """, Integer.class, TENANT));
        assertEquals("IN_USE", jdbc.queryForObject("""
                SELECT status FROM eam_asset WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, assetId));
    }
}
