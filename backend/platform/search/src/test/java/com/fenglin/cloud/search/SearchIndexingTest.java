package com.fenglin.cloud.search;

import java.sql.Timestamp;
import java.time.Instant;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static com.fenglin.cloud.search.SearchTestSupport.as;
import static com.fenglin.cloud.search.SearchTestSupport.doc;
import static com.fenglin.cloud.search.SearchTestSupport.event;
import static com.fenglin.cloud.search.SearchTestSupport.upsert;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 索引幂等与外部版本控制：重复写入、乱序旧版本、墓碑删除与事件重放。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:search_indexing;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SearchIndexingTest {

    private static final String TENANT = "tnt_x";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void duplicateUpsertKeepsSingleDocumentAtMaxVersion() throws Exception {
        mockMvc.perform(upsert(TENANT, "crm.customer", "crm.customer:X001", "idem-x-v3",
                        doc(TENANT, "crm.customer", "crm.customer:X001", "客户 版本三", "摘要",
                                "正文", "FL-CRM-01", "crm.account.read", "u_x",
                                "/root/sales/", "fl-crm", "OPEN", 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(true))
                .andExpect(jsonPath("$.data.version").value(3));

        // 同版本重复写入（不同幂等键）：幂等，不产生重复文档
        mockMvc.perform(upsert(TENANT, "crm.customer", "crm.customer:X001", "idem-x-dup",
                        doc(TENANT, "crm.customer", "crm.customer:X001", "客户 版本三", "摘要",
                                "正文", "FL-CRM-01", "crm.account.read", "u_x",
                                "/root/sales/", "fl-crm", "OPEN", 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(true));

        assertEquals(1, countDocuments("crm.customer:X001"));
        search("客户")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("客户 版本三"));
    }

    @Test
    @Order(2)
    void staleVersionIsRejectedWithFL150104() throws Exception {
        mockMvc.perform(upsert(TENANT, "crm.customer", "crm.customer:X001", "idem-x-v2",
                        doc(TENANT, "crm.customer", "crm.customer:X001", "客户 旧版本", "摘要",
                                "正文", "FL-CRM-01", "crm.account.read", "u_x",
                                "/root/sales/", "fl-crm", "OPEN", 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL150104"));
    }

    @Test
    @Order(3)
    void repeatedIdempotencyKeyReturnsFirstResult() throws Exception {
        String body = doc(TENANT, "crm.customer", "crm.customer:X002", "客户 幂等", "摘要",
                "正文", "FL-CRM-01", "crm.account.read", "u_x", "/root/sales/", "fl-crm",
                "OPEN", 1);
        mockMvc.perform(upsert(TENANT, "crm.customer", "crm.customer:X002", "idem-fixed-key", body))
                .andExpect(status().isOk());
        mockMvc.perform(upsert(TENANT, "crm.customer", "crm.customer:X002", "idem-fixed-key", body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));
        assertEquals(1, countDocuments("crm.customer:X002"));
    }

    @Test
    @Order(4)
    void unknownTypeAndMissingIdempotencyKeyAreRejected() throws Exception {
        mockMvc.perform(upsert(TENANT, "unknown.type", "unknown.type:1", "idem-unknown",
                        doc(TENANT, "unknown.type", "unknown.type:1", "未知", "", "", "FL-CRM-01",
                                "crm.account.read", "u_x", "/root/sales/", "fl-crm", "OPEN", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL150101"));

        mockMvc.perform(SearchTestSupport.internal(
                                MockMvcRequestBuilders.put(
                                        "/api/internal/search/documents/{type}/{docId}",
                                        "crm.customer", "crm.customer:X003"), TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(doc(TENANT, "crm.customer", "crm.customer:X003", "缺少键", "", "",
                                "FL-CRM-01", "crm.account.read", "u_x", "/root/sales/",
                                "fl-crm", "OPEN", 1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(5)
    void eventCreatedIndexesAndDuplicateEventIsSkipped() throws Exception {
        mockMvc.perform(event(post("/internal/events"), TENANT, "fl.crm.lead.created.v1")
                        .content(createEvent("evt_lead_1", "created", 1, "线索 上海展会")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true))
                .andExpect(jsonPath("$.data.duplicated").value(false));

        search("线索").andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(event(post("/internal/events"), TENANT, "fl.crm.lead.created.v1")
                        .content(createEvent("evt_lead_1", "created", 1, "线索 上海展会")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(false))
                .andExpect(jsonPath("$.data.duplicated").value(true));

        assertEquals(1, countDocuments("crm.lead:L001"));
    }

    @Test
    @Order(6)
    void deleteWritesTombstoneAndOldVersionCannotRevive() throws Exception {
        mockMvc.perform(event(post("/internal/events"), TENANT, "fl.crm.lead.deleted.v1")
                        .content("""
                                {"eventId":"evt_del_1","eventType":"fl.crm.lead.deleted.v1",
                                 "schemaVersion":1,"source":"test","tenantId":"tnt_x",
                                 "occurredAt":"2026-12-03T00:00:00Z",
                                 "payload":{"docId":"crm.lead:L001","type":"crm.lead","version":2}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true));

        search("线索").andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(event(post("/internal/events"), TENANT, "fl.crm.lead.updated.v1")
                        .content(createEvent("evt_lead_old", "updated", 1, "线索 旧版本复活")))
                .andExpect(status().isOk());
        search("线索").andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(event(post("/internal/events"), TENANT, "fl.crm.lead.updated.v1")
                        .content(createEvent("evt_lead_new", "updated", 3, "线索 北京新版本")))
                .andExpect(status().isOk());
        search("北京新版本").andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @Order(7)
    void runningTaskBlocksNewRebuildAndDryRunDoesNotSwitchAlias() throws Exception {
        jdbc.update("""
                        INSERT INTO search_index_task (task_id, tenant_id, mode, status, types,
                            target_alias, created_at, progress_json, started_at, finished_at,
                            error_message)
                        VALUES ('it_running', ?, 'FULL_REBUILD', 'RUNNING', '', 'fl-search-doc',
                                ?, NULL, NULL, NULL, NULL)
                        """, TENANT, Timestamp.from(Instant.now()));

        mockMvc.perform(as(post("/api/admin/search/index-tasks"), TENANT, "u_admin",
                        "FL-CRM-01", "ALL", "/root/sales/", "search:index:admin")
                        .header("Idempotency-Key", "idem-task-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"DRY_RUN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL150102"));

        jdbc.update("UPDATE search_index_task SET status = 'SUCCEEDED' WHERE task_id = 'it_running'");

        mockMvc.perform(as(post("/api/admin/search/index-tasks"), TENANT, "u_admin",
                        "FL-CRM-01", "ALL", "/root/sales/", "search:index:admin")
                        .header("Idempotency-Key", "idem-task-dry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"DRY_RUN\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.progress.percent").value(100.0));

        Integer version = jdbc.queryForObject(
                "SELECT version_no FROM search_index_alias WHERE alias_name = 'fl-search-doc'",
                Integer.class);
        assertEquals(1, version);

        mockMvc.perform(as(post("/api/admin/search/index-tasks"), TENANT, "u_admin",
                        "FL-CRM-01", "ALL", "/root/sales/", "search:index:admin")
                        .header("Idempotency-Key", "idem-task-full")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"FULL_REBUILD\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        Integer bumped = jdbc.queryForObject(
                "SELECT version_no FROM search_index_alias WHERE alias_name = 'fl-search-doc'",
                Integer.class);
        assertEquals(2, bumped);
    }

    private ResultActions search(String q) throws Exception {
        return mockMvc.perform(as(get("/api/search").param("q", q), TENANT, "u_x",
                        "FL-CRM-01,FL-CRM-02", "ALL", "/root/sales/", "search:read",
                        "crm.account.read", "crm.lead.read"))
                .andExpect(status().isOk());
    }

    private int countDocuments(String docId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM search_document WHERE tenant_id = ? AND doc_id = ?",
                Integer.class, TENANT, docId);
        return count == null ? 0 : count;
    }

    private static String createEvent(String eventId, String action, int version, String title) {
        return """
                {"eventId":"%s","eventType":"fl.crm.lead.%s.v1","schemaVersion":1,
                 "source":"test","tenantId":"tnt_x","occurredAt":"2026-12-02T00:00:00Z",
                 "payload":{"docId":"crm.lead:L001","type":"crm.lead","title":"%s",
                   "unitCode":"FL-CRM-02","permissionCode":"crm.lead.read","ownerId":"u_x",
                   "orgPath":"/root/sales/","appId":"fl-crm","status":"NEW","version":%d}}
                """.formatted(eventId, action, title, version);
    }
}
