package com.fenglin.cloud.oac;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.service.OacEamFacilityClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OAC → EAM 联动：报修工单创建 EAM 工单并回写单号，完成时关闭 EAM 工单；
 * 资产领用生成 OAC 申请单并引用 EAM 领用记录。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.oac.eam-repair-linkage-enabled=true",
        "fl.oac.eam-asset-linkage-enabled=true",
        "spring.main.allow-bean-definition-overriding=true"
})
@AutoConfigureMockMvc
class OacEamLinkageTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_oac_cross";
    private static final String PERMS = "oac:admin:read,oac:admin:write";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StubEamClient stub;

    @BeforeEach
    void reset() {
        stub.workOrders.clear();
        stub.closed.clear();
        stub.issues.clear();
    }

    @Test
    void repairTicketCreatesAndClosesEamWorkOrder() throws Exception {
        String catalogId = jdbc.query("""
                SELECT id FROM oac_admin_service_catalog WHERE tenant_id = ? AND status = 'ACTIVE'
                ORDER BY id LIMIT 1
                """, (rs, i) -> rs.getString(1), TENANT).stream().findFirst().orElseThrow();
        String response = mockMvc.perform(post("/api/oac/admin/tickets")
                        .header("X-FL-User", USER).header("X-FL-User-Name", "行政测试用户")
                        .header("X-FL-Tenant", TENANT).header("X-FL-Perms", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"catalogId":"%s","title":"报修-空调漏水",
                                 "description":"三楼会议室空调漏水","priority":"HIGH",
                                 "location":"A 座 3F"}
                                """.formatted(catalogId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String ticketId = MAPPER.readTree(response).path("data").path("id").asText();
        assertEquals(1, stub.workOrders.size());
        assertEquals("wo_oac_001", jdbc.queryForObject("""
                SELECT eam_work_order_id FROM oac_admin_ticket WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, ticketId));
        assertEquals("CREATED", jdbc.queryForObject("""
                SELECT eam_sync_status FROM oac_admin_ticket WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, ticketId));

        jdbc.update("UPDATE oac_admin_ticket SET status = 'ACCEPTED'"
                + " WHERE tenant_id = ? AND id = ?", TENANT, ticketId);
        mockMvc.perform(post("/api/oac/admin/tickets/" + ticketId + "/complete")
                        .header("X-FL-User", USER).header("X-FL-User-Name", "行政测试用户")
                        .header("X-FL-Tenant", TENANT).header("X-FL-Perms", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"solution":"已更换排水管"}
                                """))
                .andExpect(status().isOk());
        assertEquals(1, stub.closed.size());
        assertEquals("CLOSED", jdbc.queryForObject("""
                SELECT eam_sync_status FROM oac_admin_ticket WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, ticketId));
    }

    @Test
    void assetIssueReferencesEamIssue() throws Exception {
        String response = mockMvc.perform(post("/api/oac/admin/asset-issues")
                        .header("X-FL-User", USER).header("X-FL-User-Name", "行政测试用户")
                        .header("X-FL-Tenant", TENANT).header("X-FL-Perms", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assetId":"asset_cross_001","assetNo":"EAM-A-001",
                                 "departmentId":"dept_demo_rd","departmentName":"研发中心",
                                 "custodianId":"emp_demo_001","custodianName":"张三"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode data = MAPPER.readTree(response).path("data");
        assertEquals("EAM_ISSUED", data.path("status").asText());
        assertEquals("eai_oac_001", data.path("eamIssueId").asText());
        assertTrue(jdbc.queryForObject("""
                SELECT COUNT(*) FROM oac_admin_asset_issue WHERE tenant_id = ? AND eam_issue_id = ?
                """, Integer.class, TENANT, "eai_oac_001") == 1);
    }

    @TestConfiguration
    static class StubConfig {
        @Bean
        @Primary
        StubEamClient stubEamClient() {
            return new StubEamClient();
        }
    }

    static class StubEamClient extends OacEamFacilityClient {

        final List<Map<String, Object>> workOrders = new ArrayList<>();
        final List<String> closed = new ArrayList<>();
        final List<Map<String, Object>> issues = new ArrayList<>();

        StubEamClient() {
            super("", 500, null);
        }

        @Override
        public boolean configured() {
            return true;
        }

        @Override
        public JsonNode createWorkOrder(String tenantId, Map<String, Object> body) {
            workOrders.add(body);
            return MAPPER.valueToTree(Map.of("id", "wo_oac_001", "orderNo", "WO-OAC-001",
                    "status", "SUBMITTED"));
        }

        @Override
        public JsonNode closeWorkOrder(String tenantId, String workOrderId) {
            closed.add(workOrderId);
            return MAPPER.valueToTree(Map.of("id", workOrderId, "status", "CLOSED"));
        }

        @Override
        public JsonNode issueAsset(String tenantId, String assetId, Map<String, Object> body) {
            issues.add(body);
            return MAPPER.valueToTree(Map.of("issueId", "eai_oac_001", "assetId", assetId,
                    "assetNo", "EAM-A-001", "duplicated", false));
        }
    }
}
