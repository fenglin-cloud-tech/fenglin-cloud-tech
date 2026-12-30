package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 物料主数据同步：SCM 物料变更事件在 MOM 按编码幂等投影。 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_material_sync;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomMaterialSyncTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void materialChangedUpsertsByCode() throws Exception {
        String event = """
                {"eventId":"evt_mat_001","eventType":"fl.scm.material.changed.v1",
                 "schemaVersion":1,"source":"integration-test","tenantId":"tnt_demo",
                 "occurredAt":"2026-12-20T10:00:00Z",
                 "payload":{"materialId":"mat_scm_001","materialCode":"SKU-SYNC-001",
                            "materialName":"同步物料","spec":"10x20","unit":"PCS",
                            "category":"RAW","status":"ACTIVE"}}
                """;
        send(event).andExpect(status().isOk());
        send(event).andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM mom_material WHERE tenant_id = ? AND code = 'SKU-SYNC-001'
                """, Integer.class, TENANT));
        assertEquals("mat_scm_001", jdbc.queryForObject("""
                SELECT scm_material_id FROM mom_material WHERE tenant_id = ? AND code = 'SKU-SYNC-001'
                """, String.class, TENANT));

        send("""
                {"eventId":"evt_mat_002","eventType":"fl.scm.material.changed.v1",
                 "schemaVersion":1,"source":"integration-test","tenantId":"tnt_demo",
                 "occurredAt":"2026-12-20T10:01:00Z",
                 "payload":{"materialId":"mat_scm_001","materialCode":"SKU-SYNC-001",
                            "materialName":"同步物料-改", "unit":"PCS","category":"RAW",
                            "status":"ACTIVE"}}
                """).andExpect(status().isOk());
        assertEquals("同步物料-改", jdbc.queryForObject("""
                SELECT name FROM mom_material WHERE tenant_id = ? AND code = 'SKU-SYNC-001'
                """, String.class, TENANT));
    }

    private ResultActions send(String body) throws Exception {
        return mockMvc.perform(post("/internal/events")
                .header("X-FL-User", "fl-biz-scm").header("X-FL-Tenant", TENANT)
                .header("X-FL-Event-Topic", "fl.scm.material.changed.v1")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
