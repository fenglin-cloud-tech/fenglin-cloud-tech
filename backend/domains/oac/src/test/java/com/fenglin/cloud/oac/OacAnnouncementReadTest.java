package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.announcementDetail;
import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 公告：置顶排序、已读回执幂等、草稿发布与撤回状态机。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_announcement;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacAnnouncementReadTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void listPutsPinnedFirstAndCountsStatuses() throws Exception {
        JsonNode page = read(mockMvc, get("/api/oac/announcements"), null);
        assertEquals(5, page.path("total").asInt());
        assertEquals("ann_demo_001", page.path("items").get(0).path("id").asText());
        assertTrue(page.path("items").get(0).path("pinned").asBoolean());
        assertEquals("ann_demo_002", page.path("items").get(1).path("id").asText());
        assertEquals(3, page.path("statusCounts").path("PUBLISHED").asInt());
        assertEquals(1, page.path("statusCounts").path("DRAFT").asInt());
        assertEquals(1, page.path("statusCounts").path("WITHDRAWN").asInt());

        JsonNode pinned = read(mockMvc, get("/api/oac/announcements?pinnedFirst=false"), null);
        assertEquals(5, pinned.path("total").asInt());
        JsonNode draft = read(mockMvc, get("/api/oac/announcements?status=DRAFT"), null);
        assertEquals(1, draft.path("total").asInt());
        assertEquals("ann_demo_004", draft.path("items").get(0).path("id").asText());
    }

    @Test
    @Order(2)
    void readReceiptIsIdempotentAndReceiptsListed() throws Exception {
        JsonNode first = read(mockMvc, post("/api/oac/announcements/ann_demo_003/read"), null);
        assertFalse(first.path("alreadyRead").asBoolean());
        assertEquals(1, first.path("readCount").asInt());
        assertFalse(first.path("readAt").asText().isBlank());

        JsonNode second = read(mockMvc, post("/api/oac/announcements/ann_demo_003/read"), null);
        assertTrue(second.path("alreadyRead").asBoolean());
        assertEquals(1, second.path("readCount").asInt(), "重复已读不得重复计数");
        assertEquals(first.path("readAt").asText(), second.path("readAt").asText());

        JsonNode receipts = read(mockMvc,
                get("/api/oac/announcements/ann_demo_003/receipts"), null);
        assertEquals(1, receipts.size());
        assertEquals("u_zhangsan", receipts.get(0).path("userId").asText());

        JsonNode detail = announcementDetail(mockMvc, "ann_demo_003");
        assertTrue(detail.path("readByCurrentUser").asBoolean());
        assertEquals(1, detail.path("readCount").asInt());
    }

    @Test
    @Order(3)
    void publishAndWithdrawFollowStateMachine() throws Exception {
        JsonNode published = read(mockMvc,
                post("/api/oac/announcements/ann_demo_004/publish"), null);
        assertEquals("PUBLISHED", published.path("status").asText());
        assertEquals("已发布", published.path("statusLabel").asText());
        assertEquals("u_zhangsan", published.path("publisherId").asText());
        assertEquals(1, countEvents(OacTopics.ANNOUNCEMENT_PUBLISHED));

        expectError(mockMvc, post("/api/oac/announcements/ann_demo_004/publish"), null, 409);
        assertEquals(1, countEvents(OacTopics.ANNOUNCEMENT_PUBLISHED), "重复发布不得重复发事件");

        JsonNode withdrawn = read(mockMvc, post("/api/oac/announcements/ann_demo_004/withdraw"),
                "{\"reason\":\"内容需重新确认\"}");
        assertEquals("WITHDRAWN", withdrawn.path("status").asText());
        assertFalse(withdrawn.path("withdrawnAt").asText().isBlank());

        expectError(mockMvc, post("/api/oac/announcements/ann_demo_004/withdraw"), null, 409);
        expectError(mockMvc, post("/api/oac/announcements/ann_demo_004/publish"), null, 409);
        expectError(mockMvc, put("/api/oac/announcements/ann_demo_004"),
                "{\"title\":\"撤回后编辑\"}", 409);
    }

    @Test
    @Order(4)
    void pinAndCreateDraft() throws Exception {
        JsonNode pinned = read(mockMvc, post("/api/oac/announcements/ann_demo_003/pin"),
                "{\"pinned\":true}");
        assertTrue(pinned.path("pinned").asBoolean());

        JsonNode created = read(mockMvc, post("/api/oac/announcements"), """
                {"categoryId":"cat_ann_notice","title":"新建协同公告","summary":"测试摘要",
                 "content":"测试公告正文","pinned":false}
                """);
        assertEquals("DRAFT", created.path("status").asText());
        assertEquals("公司通知", created.path("categoryName").asText());
        expectError(mockMvc, post("/api/oac/announcements"),
                "{\"categoryId\":\"cat_missing\",\"title\":\"x\",\"content\":\"y\"}", 400);
    }

    @Test
    @Order(5)
    void readOnlyUserCannotPublish() throws Exception {
        expectError(mockMvc, "tnt_demo", "u_reader", "EMPLOYEE", OacTestSupport.READ_ONLY,
                post("/api/oac/announcements/ann_demo_004/publish"), null, 403);
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
