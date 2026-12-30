package com.fenglin.cloud.oac;

import java.util.HashSet;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 档案借阅闭环：建档 → 归档 → 借阅申请 → 审批 → 归还，以及驳回与状态机冲突。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_borrow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacArchiveBorrowFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void archivesBorrowsApprovesAndReturns() throws Exception {
        assertEquals(3, read(mockMvc, get("/api/oac/archive-categories"), null).size());
        assertEquals(7, read(mockMvc, get("/api/oac/archives"), null).path("total").asInt());

        JsonNode created = read(mockMvc, post("/api/oac/archives"), """
                {"categoryId":"acat_demo_rd","archiveNo":"AR-2026-RD-900","title":"借阅闭环测试档案",
                 "description":"用于验证归档与借阅归还闭环","archiveLevel":"DOCUMENT",
                 "securityLevel":"INTERNAL","retentionYears":5,"changeNote":"建档"}
                """);
        String recordId = created.path("id").asText();
        assertEquals("DRAFT", created.path("status").asText());
        assertEquals(1, created.path("currentVersion").asInt());

        JsonNode archived = read(mockMvc, post("/api/oac/archives/" + recordId + "/archive"), null);
        assertEquals("ARCHIVED", archived.path("status").asText());
        assertFalse(archived.path("retentionUntil").asText().isBlank());
        expectError(mockMvc, post("/api/oac/archives/" + recordId + "/archive"), null, 409);

        JsonNode requested = read(mockMvc, post("/api/oac/archive-borrows"), """
                {"recordId":"%s","departmentId":"dept_demo_rd","reason":"年度审计需要查阅",
                 "dueDate":"2027-01-31"}
                """.formatted(recordId));
        String borrowId = requested.path("id").asText();
        assertEquals("PENDING", requested.path("status").asText());
        assertFalse(requested.path("overdue").asBoolean());

        JsonNode approved = read(mockMvc,
                post("/api/oac/archive-borrows/" + borrowId + "/approve"), null);
        assertEquals("APPROVED", approved.path("status").asText());
        assertEquals("2027-01-31", approved.path("dueDate").asText());
        assertFalse(approved.path("overdue").asBoolean());
        expectError(mockMvc, post("/api/oac/archive-borrows/" + borrowId + "/approve"), null, 409);

        JsonNode returned = read(mockMvc,
                post("/api/oac/archive-borrows/" + borrowId + "/return"), null);
        assertEquals("RETURNED", returned.path("status").asText());
        assertFalse(returned.path("returnedAt").asText().isBlank());
        expectError(mockMvc, post("/api/oac/archive-borrows/" + borrowId + "/return"), null, 409);

        JsonNode logs = read(mockMvc,
                get("/api/oac/archives/" + recordId + "/access-logs"), null);
        assertTrue(actions(logs).contains("ARCHIVE"));
        assertTrue(actions(logs).contains("BORROW_REQUEST"));
        assertTrue(actions(logs).contains("BORROW_APPROVE"));
        assertTrue(actions(logs).contains("RETURN"));

        JsonNode borrows = read(mockMvc, get("/api/oac/archive-borrows?status=RETURNED"), null);
        assertEquals(2, borrows.path("total").asInt());
    }

    @Test
    void rejectsPendingBorrowAndBlocksConcurrentBorrow() throws Exception {
        JsonNode requested = read(mockMvc, post("/api/oac/archive-borrows"), """
                {"recordId":"arc_demo_002","reason":"核对年度资产负债表"}
                """);
        String borrowId = requested.path("id").asText();
        assertEquals("PENDING", requested.path("status").asText());

        expectError(mockMvc, post("/api/oac/archive-borrows"),
                "{\"recordId\":\"arc_demo_002\",\"reason\":\"重复借阅\"}", 409);

        JsonNode rejected = read(mockMvc,
                post("/api/oac/archive-borrows/" + borrowId + "/reject"),
                "{\"reason\":\"该档案为机要原件，请走线下审批\"}");
        assertEquals("REJECTED", rejected.path("status").asText());
        assertEquals("该档案为机要原件，请走线下审批", rejected.path("rejectReason").asText());
        expectError(mockMvc, post("/api/oac/archive-borrows/" + borrowId + "/return"), null, 409);
    }

    @Test
    void flaggedOverdueBorrowForExpiredDueDate() throws Exception {
        JsonNode borrows = read(mockMvc, get("/api/oac/archive-borrows?status=APPROVED"), null);
        boolean overdue = false;
        for (JsonNode item : borrows.path("items")) {
            if ("bor_demo_004".equals(item.path("id").asText())) {
                overdue = item.path("overdue").asBoolean();
            }
        }
        assertTrue(overdue, "到期日早于当天的借阅应标记逾期");
    }

    private Set<String> actions(JsonNode logs) {
        Set<String> actions = new HashSet<>();
        for (JsonNode log : logs) {
            actions.add(log.path("action").asText());
        }
        return actions;
    }
}
