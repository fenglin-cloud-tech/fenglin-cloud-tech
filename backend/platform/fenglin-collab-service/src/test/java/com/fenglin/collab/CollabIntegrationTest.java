package com.fenglin.collab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.collab.client.WorkflowClient;
import com.fenglin.collab.client.FileServiceClient;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 云协主链端到端集成测试：真实 PostgreSQL（独立 schema fenglin_collab + RLS）+ 真实服务端口。
 *
 * <p>覆盖 IM → 文档 → 日历 → 会议 → OKR → 审批 → 工作台主链、租户隔离、消息幂等、
 * 会议室时段冲突、OKR 对齐防环、审批幂等与撤销。</p>
 *
 * <p>工作流中心在测试中以 @Primary 替身记录提单调用，审批引擎本身由工作流服务集成测试覆盖。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CollabIntegrationTest {

    private static final long TENANT_A = 8701L;
    private static final long TENANT_B = 8702L;
    private static final long USER_OWNER = 5001L;
    private static final long USER_MEMBER = 5002L;
    private static final long USER_EDITOR = 5003L;

    private static final String ALL_PERMISSIONS = String.join(",",
            "biz:collab:im:chat", "biz:collab:im:group:manage",
            "biz:collab:doc:read", "biz:collab:doc:edit", "biz:collab:doc:comment", "biz:collab:doc:manage",
            "biz:collab:calendar:read", "biz:collab:calendar:manage", "biz:collab:calendar:self:read",
            "biz:collab:meeting:join", "biz:collab:meeting:manage", "tenant:collab:meeting:room:manage",
            "biz:collab:okr:read", "biz:collab:okr:manage", "tenant:collab:okr:period:manage",
            "biz:collab:approval:read", "biz:collab:approval:submit", "biz:collab:approval:handle",
            "tenant:collab:approval:template:manage", "biz:collab:okr:progress",
            "biz:collab:workbench:personal", "tenant:collab:workbench:template:manage",
            "tenant:collab:im:sensitive:manage", "tenant:collab:im:govern", "tenant:collab:doc:policy",
            "tenant:collab:calendar:public:manage", "tenant:collab:ona:dept", "tenant:collab:ona:tenant",
            "tenant:collab:ona:config", "biz:collab:ona:self", "biz:collab:im:self:chat");

    private static final String JDBC_URL;
    private static final List<AuditEvent> AUDIT_EVENTS = new CopyOnWriteArrayList<>();
    private static final List<String> WORKFLOW_CALLS = new CopyOnWriteArrayList<>();
    private static final FakeFileClient FILE_CLIENT = new FakeFileClient();

    static {
        EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start();
        JDBC_URL = postgres.jdbcUrl();
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_collab")
                .defaultSchema("fenglin_collab")
                .locations("classpath:db/collab-migration")
                .load()
                .migrate();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> JDBC_URL + (JDBC_URL.contains("?") ? "&" : "?") + "currentSchema=fenglin_collab");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE fl_collab_app");
        registry.add("fenglin.collab.ws-ticket-secret", () -> "collab-integration-ws-ticket-secret");
        registry.add("fenglin.collab.rt-ticket-secret", () -> "collab-integration-rt-ticket-secret");
        registry.add("fenglin.collab.rt-internal-token", () -> "collab-integration-rt-internal-token");
    }

    @TestConfiguration
    static class TestDoublesConfig {

        @Bean
        @Primary
        AuditSink recordingAuditSink() {
            return AUDIT_EVENTS::add;
        }

        @Bean
        @Primary
        WorkflowClient recordingWorkflowClient() {
            return (permissions, requestId, processKey, businessKey, businessType, title, formData) -> {
                WORKFLOW_CALLS.add(processKey + ":" + businessKey);
                return "WF-" + businessKey;
            };
        }

        @Bean
        @Primary
        FileServiceClient fakeFileServiceClient() {
            return FILE_CLIENT;
        }
    }

    /** 文件服务替身：记录上传的密文字节，读取时按 fileId 返回。 */
    static class FakeFileClient extends FileServiceClient {

        private final Map<Long, byte[]> objects = new java.util.concurrent.ConcurrentHashMap<>();
        private final java.util.concurrent.atomic.AtomicLong sequence =
                new java.util.concurrent.atomic.AtomicLong(900000L);

        FakeFileClient() {
            super("http://localhost:1");
        }

        @Override
        public long upload(long tenantId, Long userId, String fileName, java.nio.file.Path cipherFile, String docId) {
            try {
                long id = sequence.incrementAndGet();
                objects.put(id, java.nio.file.Files.readAllBytes(cipherFile));
                return id;
            } catch (java.io.IOException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public String downloadUrl(long tenantId, Long userId, long fileId) {
            return "fake://file/" + fileId;
        }

        @Override
        public java.io.InputStream openStream(String url) {
            long fileId = Long.parseLong(url.substring(url.lastIndexOf('/') + 1));
            byte[] bytes = objects.get(fileId);
            if (bytes == null) {
                throw new IllegalStateException("文件不存在: " + fileId);
            }
            return new java.io.ByteArrayInputStream(bytes);
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        AUDIT_EVENTS.clear();
        WORKFLOW_CALLS.clear();
        try (Connection connection = DriverManager.getConnection(JDBC_URL, "postgres", "");
             Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE fenglin_collab.collab_conversation, "
                    + "fenglin_collab.collab_conversation_member, fenglin_collab.collab_message, "
                    + "fenglin_collab.collab_message_read, fenglin_collab.collab_message_reaction, "
                    + "fenglin_collab.collab_document, fenglin_collab.collab_document_version, "
                    + "fenglin_collab.collab_document_collaborator, fenglin_collab.collab_document_comment, "
                    + "fenglin_collab.collab_calendar, fenglin_collab.collab_calendar_share, "
                    + "fenglin_collab.collab_event, "
                    + "fenglin_collab.collab_event_attendee, fenglin_collab.collab_meeting_room, "
                    + "fenglin_collab.collab_meeting, fenglin_collab.collab_meeting_minutes, "
                    + "fenglin_collab.collab_meeting_action, fenglin_collab.collab_meeting_checkin, "
                    + "fenglin_collab.collab_room_reservation, fenglin_collab.collab_okr_period, "
                    + "fenglin_collab.collab_okr_objective, fenglin_collab.collab_okr_key_result, "
                    + "fenglin_collab.collab_okr_alignment, fenglin_collab.collab_okr_progress, "
                    + "fenglin_collab.collab_approval_template, fenglin_collab.collab_approval_cc, "
                    + "fenglin_collab.collab_approval_instance, "
                    + "fenglin_collab.collab_approval_task, fenglin_collab.collab_workbench_widget, "
                    + "fenglin_collab.collab_workbench_layout, fenglin_collab.collab_notification, "
                    + "fenglin_collab.collab_todo, fenglin_collab.collab_ona_graph, fenglin_collab.collab_ona_edge, "
                    + "fenglin_collab.collab_ona_metric, fenglin_collab.collab_ona_snapshot, "
                    + "fenglin_collab.collab_ona_config, fenglin_collab.collab_file, fenglin_collab.collab_setting");
        }
    }

    // ---------- IM 主链 ----------

    @Test
    void completesImMainChainWithIdempotencyCipherUnreadAndRevoke() throws Exception {
        JsonNode detail = read(post("/api/collab/v1/im/conversations", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("conv_type", "SINGLE", "member_ids", List.of(USER_MEMBER))).getBody()).get("data");
        String convId = detail.get("conversation").get("conversation_id").asText();
        assertThat(convId).isNotBlank();
        assertThat(detail.get("conversation").get("member_count").asInt()).isEqualTo(2);
        assertThat(detail.get("conversation").get("status").asText()).isEqualTo("ACTIVE");
        assertThat(detail.get("members").size()).isEqualTo(2);

        Map<String, Object> first = new LinkedHashMap<>();
        first.put("client_msg_id", "msg-1");
        first.put("msg_type", "TEXT");
        first.put("content", "早会改到十点");
        JsonNode message = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, first).getBody()).get("data");
        long messageId = message.get("message_id").asLong();
        assertThat(message.get("seq").asLong()).isEqualTo(1L);
        assertThat(message.get("summary").asText()).isEqualTo("早会改到十点");
        assertThat(message.get("revoked").asBoolean()).isFalse();

        JsonNode duplicated = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, first).getBody()).get("data");
        assertThat(duplicated.get("message_id").asLong()).isEqualTo(messageId);
        assertThat(duplicated.get("seq").asLong()).isEqualTo(1L);

        assertThat(read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS, Map.of("client_msg_id", "msg-2", "content", "收到"))
                .getBody()).get("data").get("seq").asLong()).isEqualTo(2L);

        JsonNode third = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("client_msg_id", "msg-3", "content", "项目周报已更新"))
                .getBody()).get("data");
        assertThat(third.get("seq").asLong()).isEqualTo(3L);

        JsonNode page = read(get("/api/collab/v1/im/conversations/" + convId + "/messages?size=50", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(page.get("records").size()).isEqualTo(3);
        assertThat(page.get("records").get(0).get("seq").asLong()).isEqualTo(1L);
        assertThat(page.get("next_cursor").asLong()).isEqualTo(1L);

        JsonNode unread = read(get("/api/collab/v1/im/conversations/" + convId, TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(unread.get("conversation").get("unread_count").asLong()).isEqualTo(1L);

        JsonNode readResult = read(post("/api/collab/v1/im/messages/" + third.get("message_id").asLong()
                + "/read?conversationId=" + convId, TENANT_A, USER_MEMBER, ALL_PERMISSIONS, Map.of())
                .getBody()).get("data");
        assertThat(readResult.get("unread_count").asLong()).isZero();

        assertThat(post("/api/collab/v1/im/messages/" + messageId + "/reactions", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS, Map.of("emoji", "👍")).getStatusCode().value()).isEqualTo(200);

        ResponseEntity<String> revokeByOther = post("/api/collab/v1/im/messages/" + messageId + "/revoke",
                TENANT_A, USER_MEMBER, ALL_PERMISSIONS, Map.of("reason", "无权撤回"));
        assertThat(revokeByOther.getStatusCode().value()).isEqualTo(403);
        assertThat(read(revokeByOther.getBody()).get("code").asText()).isEqualTo("2000002");

        assertThat(post("/api/collab/v1/im/messages/" + messageId + "/revoke", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("reason", "内容有误")).getStatusCode().value()).isEqualTo(200);

        JsonNode afterRevoke = read(get("/api/collab/v1/im/conversations/" + convId + "/messages?size=50",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(afterRevoke.get("records").get(0).get("revoked").asBoolean()).isTrue();

        JsonNode searched = read(get("/api/collab/v1/im/messages/search?conversationId=" + convId
                + "&keyword=周报", TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(searched.get("total").asLong()).isEqualTo(1L);

        String cipher = queryString("SELECT content_cipher FROM fenglin_collab.collab_message WHERE id = "
                + messageId);
        assertThat(cipher).doesNotContain("早会改到十点");
        assertThat(cipher.length()).isGreaterThan(20);
        assertThat(queryString("SELECT content_hash FROM fenglin_collab.collab_message WHERE id = " + messageId))
                .hasSize(64);

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_MESSAGE_SENT".equals(event.eventType())
                && event.tenantId() == TENANT_A);
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_MESSAGE_REVOKED".equals(event.eventType()));
    }

    @Test
    void exposesMessageAttachmentMetadataAndDownloadUrl() throws Exception {
        JsonNode detail = read(post("/api/collab/v1/im/conversations", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("conv_type", "SINGLE", "member_ids", List.of(USER_MEMBER))).getBody()).get("data");
        String convId = detail.get("conversation").get("conversation_id").asText();
        String fileId = "11111111-2222-3333-4444-555555555555";
        execute("INSERT INTO fenglin_collab.collab_file (id, tenant_id, name, ext, size, mime, storage_key, "
                + "sha256, owner_id, dlp_status) VALUES ('" + fileId + "', " + TENANT_A
                + ", '报价单.pdf', 'pdf', 20480, 'application/pdf', "
                + "'https://files.example.com/quote.pdf', '" + "a".repeat(64) + "', " + USER_OWNER
                + ", 'PASS')");

        JsonNode message = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("client_msg_id", "file-1", "msg_type", "FILE",
                        "file_id", fileId, "content", "报价单")).getBody()).get("data");
        long messageId = message.get("message_id").asLong();
        assertThat(message.get("file_id").asText()).isEqualTo(fileId);

        JsonNode attachment = read(get("/api/collab/v1/im/conversations/" + convId + "/messages/" + messageId
                + "/attachment/self", TENANT_A, USER_MEMBER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(attachment.get("file_name").asText()).isEqualTo("报价单.pdf");
        assertThat(attachment.get("size").asLong()).isEqualTo(20480L);
        assertThat(attachment.get("mime").asText()).isEqualTo("application/pdf");
        assertThat(attachment.get("download_url").asText()).isEqualTo("https://files.example.com/quote.pdf");

        JsonNode text = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("client_msg_id", "text-1", "content", "无附件"))
                .getBody()).get("data");
        ResponseEntity<String> noFile = get("/api/collab/v1/im/conversations/" + convId + "/messages/"
                + text.get("message_id").asLong() + "/attachment/self", TENANT_A, USER_MEMBER, ALL_PERMISSIONS);
        assertThat(noFile.getStatusCode().value()).isEqualTo(400);

        ResponseEntity<String> notMember = get("/api/collab/v1/im/conversations/" + convId + "/messages/"
                + messageId + "/attachment/self", TENANT_A, USER_EDITOR, ALL_PERMISSIONS);
        assertThat(notMember.getStatusCode().value()).isEqualTo(403);
    }

    // ---------- 文档主链 ----------

    @Test
    void completesDocumentVersionRollbackCollaborationCommentsAndShareLink() throws Exception {
        JsonNode created = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "云协协作规范", "doc_type", "RICH", "secret_level", "INTERNAL"))
                .getBody()).get("data");
        String docId = created.get("doc_id").asText();
        assertThat(created.get("current_version").asInt()).isEqualTo(1);
        assertThat(created.get("my_permission").asText()).isEqualTo("MANAGE");

        JsonNode updated = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("title", "云协协作规范 v2", "content", "第一版正文", "version", 1))
                .getBody()).get("data");
        assertThat(updated.get("current_version").asInt()).isEqualTo(2);
        assertThat(updated.get("content").asText()).isEqualTo("第一版正文");

        ResponseEntity<String> stale = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("content", "并发写入", "version", 1));
        assertThat(stale.getStatusCode().value()).isEqualTo(409);
        assertThat(read(stale.getBody()).get("code").asText()).isEqualTo("2000004");

        JsonNode versions = read(get("/api/collab/v1/docs/" + docId + "/versions", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(versions.get("total").asLong()).isEqualTo(1L);
        assertThat(versions.get("records").get(0).get("version_no").asInt()).isEqualTo(2);
        assertThat(versions.get("records").get(0).get("version_type").asText()).isEqualTo("AUTO");

        JsonNode manual = read(post("/api/collab/v1/docs/" + docId + "/versions", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("version_type", "MANUAL")).getBody()).get("data");
        assertThat(manual.get("version_no").asInt()).isEqualTo(2);

        JsonNode rolledBack = read(post("/api/collab/v1/docs/" + docId + "/rollback/2", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of()).getBody()).get("data");
        assertThat(rolledBack.get("current_version").asInt()).isEqualTo(3);
        assertThat(rolledBack.get("rolled_back_from").asInt()).isEqualTo(2);
        assertThat(read(get("/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").get("content").asText()).isEqualTo("第一版正文");

        JsonNode collaborator = read(post("/api/collab/v1/docs/" + docId + "/collaborators", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("subject_type", "USER", "subject_id", USER_EDITOR,
                        "permission", "EDIT")).getBody()).get("data");
        assertThat(collaborator.get("permission").asText()).isEqualTo("EDIT");

        JsonNode editorView = read(get("/api/collab/v1/docs/" + docId, TENANT_A, USER_EDITOR, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(editorView.get("my_permission").asText()).isEqualTo("EDIT");

        JsonNode editedByCollaborator = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                USER_EDITOR, ALL_PERMISSIONS, Map.of("content", "协作者修订", "version", 3))
                .getBody()).get("data");
        assertThat(editedByCollaborator.get("current_version").asInt()).isEqualTo(4);

        JsonNode comment = read(post("/api/collab/v1/docs/" + docId + "/comments", TENANT_A, USER_EDITOR,
                ALL_PERMISSIONS, Map.of("content", "这里需要补充示例", "anchor", Map.of("block", 3)))
                .getBody()).get("data");
        assertThat(comment.get("content").asText()).isEqualTo("这里需要补充示例");
        JsonNode comments = read(get("/api/collab/v1/docs/" + docId + "/comments", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(comments.size()).isEqualTo(1);
        assertThat(comments.get(0).get("content").asText()).isEqualTo("这里需要补充示例");

        JsonNode shareLink = read(post("/api/collab/v1/docs/" + docId + "/share-link", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("expire_days", 7)).getBody()).get("data");
        String token = shareLink.get("link_token").asText();
        assertThat(token).isNotBlank();

        ResponseEntity<String> anonymous = get("/api/collab/v1/docs/shared/" + token, TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS);
        assertThat(anonymous.getStatusCode().value()).isEqualTo(200);
        assertThat(read(anonymous.getBody()).get("data").get("content").asText()).isEqualTo("协作者修订");

        JsonNode confidential = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "机密方案", "secret_level", "CONFIDENTIAL")).getBody()).get("data");
        ResponseEntity<String> forbidden = post("/api/collab/v1/docs/" + confidential.get("doc_id").asText()
                + "/share-link", TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("expire_days", 7));
        assertThat(forbidden.getStatusCode().value()).isEqualTo(403);
        assertThat(read(forbidden.getBody()).get("code").asText()).isEqualTo("2002010");

        assertThat(queryString("SELECT content_cipher FROM fenglin_collab.collab_document WHERE id = '"
                + docId + "'")).doesNotContain("协作者修订");
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_DOC_ROLLED_BACK".equals(event.eventType()));
    }

    // ---------- 文档实时在线状态 + 版本冲突 ----------

    @Test
    void broadcastsDocumentPresenceAndBlocksStaleVersionOverwrite() throws Exception {
        JsonNode created = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "实时协同验证", "doc_type", "RICH", "secret_level", "INTERNAL"))
                .getBody()).get("data");
        String docId = created.get("doc_id").asText();
        read(post("/api/collab/v1/docs/" + docId + "/collaborators", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("subject_type", "USER", "subject_id", USER_EDITOR, "permission", "EDIT")).getBody());

        BlockingQueue<JsonNode> ownerMessages = new LinkedBlockingQueue<>();
        String ownerTicket = wsTicket(docId, TENANT_A, USER_OWNER);
        WebSocketSession owner = connectPresence(docId, ownerTicket, ownerMessages);
        try {
            assertThat(awaitMemberIds(ownerMessages, ids -> ids.contains(USER_OWNER)))
                    .containsExactly(USER_OWNER);

            BlockingQueue<JsonNode> editorMessages = new LinkedBlockingQueue<>();
            String editorTicket = wsTicket(docId, TENANT_A, USER_EDITOR);
            WebSocketSession editor = connectPresence(docId, editorTicket, editorMessages);
            try {
                assertThat(awaitMemberIds(ownerMessages,
                        ids -> ids.contains(USER_OWNER) && ids.contains(USER_EDITOR)))
                        .containsExactlyInAnyOrder(USER_OWNER, USER_EDITOR);
                assertThat(awaitMemberIds(editorMessages,
                        ids -> ids.contains(USER_OWNER) && ids.contains(USER_EDITOR)))
                        .containsExactlyInAnyOrder(USER_OWNER, USER_EDITOR);

                // 所有者先保存到 v2；编辑器仍持 v1 保存必须收到 409，且不能覆盖 v2 正文。
                JsonNode saved = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                        USER_OWNER, ALL_PERMISSIONS, Map.of("content", "所有者最新正文", "version", 1))
                        .getBody()).get("data");
                assertThat(saved.get("current_version").asInt()).isEqualTo(2);
                ResponseEntity<String> stale = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                        USER_EDITOR, ALL_PERMISSIONS, Map.of("content", "编辑器旧版本覆盖", "version", 1));
                assertThat(stale.getStatusCode().value()).isEqualTo(409);
                assertThat(read(stale.getBody()).get("code").asText()).isEqualTo("2000004");
                JsonNode latest = read(get("/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                        .getBody()).get("data");
                assertThat(latest.get("current_version").asInt()).isEqualTo(2);
                assertThat(latest.get("content").asText()).isEqualTo("所有者最新正文");

                // 正文更新省略 version 视为非法请求，不能静默覆盖。
                ResponseEntity<String> missingVersion = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId,
                        TENANT_A, USER_EDITOR, ALL_PERMISSIONS, Map.of("content", "缺版本覆盖"));
                assertThat(missingVersion.getStatusCode().value()).isEqualTo(400);
                assertThat(read(missingVersion.getBody()).get("code").asText()).isEqualTo("2000001");
            } finally {
                editor.close();
            }

            // 关闭编辑器连接后，所有者在线列表必须移除该成员（断线不留下幽灵在线）。
            assertThat(awaitMemberIds(ownerMessages, ids -> !ids.contains(USER_EDITOR)))
                    .containsExactly(USER_OWNER);
        } finally {
            owner.close();
        }

        // 跨租户：不属于该租户的文档拿不到票据，握手更不可能建立。
        ResponseEntity<String> crossTenant = post("/api/collab/v1/docs/" + docId + "/ws-ticket",
                TENANT_B, USER_OWNER, ALL_PERMISSIONS, Map.of("client_type", "ADMIN"));
        assertThat(crossTenant.getStatusCode().value()).isEqualTo(404);
    }

    private String wsTicket(String docId, long tenantId, long userId) {
        JsonNode data = read(post("/api/collab/v1/docs/" + docId + "/ws-ticket", tenantId, userId,
                ALL_PERMISSIONS, Map.of("client_type", "ADMIN")).getBody()).get("data");
        assertThat(data.get("ticket").asText()).isNotBlank();
        return data.get("ticket").asText();
    }

    private WebSocketSession connectPresence(String docId, String ticket, BlockingQueue<JsonNode> messages)
            throws Exception {
        StandardWebSocketClient client = new StandardWebSocketClient();
        String url = "ws://localhost:" + port + "/ws/collab/v1/docs/" + docId
                + "?ticket=" + URLEncoder.encode(ticket, StandardCharsets.UTF_8);
        return client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                messages.add(objectMapper.readTree(message.getPayload()));
            }
        }, url).get(5, TimeUnit.SECONDS);
    }

    private Set<Long> awaitMemberIds(BlockingQueue<JsonNode> messages, Predicate<Set<Long>> condition)
            throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        Set<Long> latest = new LinkedHashSet<>();
        while (System.nanoTime() < deadline) {
            JsonNode message = messages.poll(200, TimeUnit.MILLISECONDS);
            if (message == null || !message.path("members").isArray()) {
                continue;
            }
            Set<Long> ids = new LinkedHashSet<>();
            message.path("members").forEach(member -> ids.add(member.path("user_id").asLong()));
            latest = ids;
            if (condition.test(ids)) {
                return ids;
            }
        }
        return latest;
    }

    // ---------- COL-07 富文本正文格式 ----------

    @Test
    void keepsContentFormatAcrossPlainRichTitleOnlyVersionRollbackAndShare() throws Exception {
        JsonNode created = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "富文本格式验证", "doc_type", "RICH", "secret_level", "INTERNAL"))
                .getBody()).get("data");
        String docId = created.get("doc_id").asText();
        assertThat(created.get("content_format").asText()).isEqualTo("PLAIN");

        // 旧纯文本文档：请求不携带 content_format，仍按 PLAIN 落库。
        JsonNode plain = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("title", "旧纯文本文档", "content", "第一段\n第二段", "version", 1))
                .getBody()).get("data");
        assertThat(plain.get("content_format").asText()).isEqualTo("PLAIN");
        assertThat(plain.get("content").asText()).isEqualTo("第一段\n第二段");

        String richJson = "{\"version\":1,\"blocks\":["
                + "{\"type\":\"heading\",\"level\":1,\"runs\":[{\"text\":\"标题\"}]},"
                + "{\"type\":\"paragraph\",\"runs\":[{\"text\":\"富文本正文\",\"bold\":true}]}]}";
        JsonNode rich = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("content", richJson, "content_format", "RICH_JSON", "version", 2))
                .getBody()).get("data");
        assertThat(rich.get("content_format").asText()).isEqualTo("RICH_JSON");
        assertThat(rich.get("current_version").asInt()).isEqualTo(3);
        assertThat(read(rich.get("content").asText()).get("blocks").size()).isEqualTo(2);

        // 只改标题：不传正文与格式，必须保住 RICH_JSON。
        JsonNode titleOnly = read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("title", "只改标题", "version", 3)).getBody()).get("data");
        assertThat(titleOnly.get("content_format").asText()).isEqualTo("RICH_JSON");
        assertThat(titleOnly.get("content").asText()).isEqualTo(richJson);
        assertThat(titleOnly.get("current_version").asInt()).isEqualTo(4);

        // 回滚到富文本版本：格式随内容一起复制。
        JsonNode rolledBack = read(post("/api/collab/v1/docs/" + docId + "/rollback/3", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of()).getBody()).get("data");
        assertThat(rolledBack.get("current_version").asInt()).isEqualTo(5);
        JsonNode afterRollback = read(get("/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(afterRollback.get("content_format").asText()).isEqualTo("RICH_JSON");
        assertThat(afterRollback.get("content").asText()).isEqualTo(richJson);

        JsonNode shareLink = read(post("/api/collab/v1/docs/" + docId + "/share-link", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("expire_days", 7)).getBody()).get("data");
        JsonNode shared = read(get("/api/collab/v1/docs/shared/" + shareLink.get("link_token").asText(),
                TENANT_A, USER_MEMBER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(shared.get("content_format").asText()).isEqualTo("RICH_JSON");
        assertThat(shared.get("content").asText()).isEqualTo(richJson);

        // 超过 2 MB：接口层 400，并说明具体上限。
        String oversized = "x".repeat(2 * 1024 * 1024 + 16);
        ResponseEntity<String> tooLarge = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("content", oversized, "content_format", "PLAIN", "version", 5));
        assertThat(tooLarge.getStatusCode().value()).isEqualTo(400);
        JsonNode limitError = read(tooLarge.getBody());
        assertThat(limitError.get("code").asText()).isEqualTo("2000001");
        assertThat(limitError.get("message").asText()).contains("2 MB").contains("2097152");

        ResponseEntity<String> invalidRich = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS,
                Map.of("content", "not-json", "content_format", "RICH_JSON", "version", 5));
        assertThat(invalidRich.getStatusCode().value()).isEqualTo(400);
        assertThat(read(invalidRich.getBody()).get("message").asText()).contains("合法 JSON");

        ResponseEntity<String> invalidFormat = exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("content", "纯文本", "content_format", "HTML", "version", 5));
        assertThat(invalidFormat.getStatusCode().value()).isEqualTo(400);
        assertThat(read(invalidFormat.getBody()).get("message").asText()).contains("PLAIN").contains("RICH_JSON");

        assertThat(queryString("SELECT content_format FROM fenglin_collab.collab_document WHERE id = '"
                + docId + "'")).isEqualTo("RICH_JSON");
        assertThat(queryString("SELECT content_format FROM fenglin_collab.collab_document_version "
                + "WHERE document_id = '" + docId + "' AND version_no = 2")).isEqualTo("PLAIN");
        assertThat(queryString("SELECT content_format FROM fenglin_collab.collab_document_version "
                + "WHERE document_id = '" + docId + "' AND version_no = 3")).isEqualTo("RICH_JSON");
        assertThat(queryString("SELECT content_format FROM fenglin_collab.collab_document_version "
                + "WHERE document_id = '" + docId + "' AND version_no = 4")).isEqualTo("RICH_JSON");
        assertThat(queryString("SELECT content_cipher FROM fenglin_collab.collab_document WHERE id = '"
                + docId + "'")).doesNotContain("富文本正文");
    }

    // ---------- 文档图片（COL-07） ----------

    @Test
    void uploadsStrippedEncryptedImagesAndServesThemThroughShareTokens() throws Exception {
        JsonNode created = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "图片文档", "doc_type", "RICH", "secret_level", "INTERNAL")).getBody()).get("data");
        String docId = created.get("doc_id").asText();

        byte[] png = pngWithMetadata(64, 48);
        JsonNode uploaded = read(uploadImage(docId, png, "gps.png").getBody()).get("data");
        String fileId = uploaded.get("file_id").asText();
        assertThat(uploaded.get("width").asInt()).isEqualTo(64);
        assertThat(uploaded.get("height").asInt()).isEqualTo(48);
        assertThat(uploaded.get("mime").asText()).isEqualTo("image/png");
        assertThat(uploaded.get("sha256").asText()).hasSize(64);

        // 文件服务里只有密文：不包含 PNG 签名，也不包含原图文本块
        byte[] stored = FILE_CLIENT.objects.get(Long.parseLong(fileId));
        assertThat(new String(stored, 0, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("FLIM");
        assertThat(new String(stored, java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain("GPSDATA").doesNotContain("\u0089PNG");

        String rich = "{\"version\":1,\"blocks\":[{\"type\":\"image\",\"fileId\":\"" + fileId
                + "\",\"width\":64,\"height\":48}]}";
        read(exchange(HttpMethod.PUT, "/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("content", rich, "content_format", "RICH_JSON", "version", 1)).getBody()).get("data");

        JsonNode detail = read(get("/api/collab/v1/docs/" + docId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        String assetToken = detail.get("image_tokens").get(fileId).asText();
        ResponseEntity<byte[]> image = rawGet("/api/collab/v1/docs/images/" + fileId + "?asset_token=" + assetToken);
        assertThat(image.getStatusCode().value()).isEqualTo(200);
        assertThat(image.getHeaders().getContentType().toString()).isEqualTo("image/png");
        assertThat(image.getHeaders().getCacheControl()).contains("private");
        assertThat(new String(image.getBody(), java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain("GPSDATA");
        assertThat(image.getBody()[0] & 0xFF).isEqualTo(0x89);

        // 分享链接：未登录可打开详情与图片
        JsonNode share = read(post("/api/collab/v1/docs/" + docId + "/share-link", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("expire_days", 7)).getBody()).get("data");
        String link = share.get("link_token").asText();
        assertThat(link).startsWith("v2-" + TENANT_A + "-");
        JsonNode sharedDoc = read(rawGetString("/api/collab/v1/docs/shared/" + link)).get("data");
        String sharedToken = sharedDoc.get("image_tokens").get(fileId).asText();
        ResponseEntity<byte[]> sharedImage = rawGet("/api/collab/v1/docs/shared/" + link + "/images/" + fileId
                + "?asset_token=" + sharedToken);
        assertThat(sharedImage.getStatusCode().value()).isEqualTo(200);
        assertThat(sharedImage.getBody()[0] & 0xFF).isEqualTo(0x89);

        // 拿别的文档的 fileId 拼同一令牌：403
        JsonNode otherDoc = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "另一篇图片文档", "doc_type", "RICH", "secret_level", "INTERNAL"))
                .getBody()).get("data");
        String otherFileId = read(uploadImage(otherDoc.get("doc_id").asText(), pngWithMetadata(32, 32), "other.png")
                .getBody()).get("data").get("file_id").asText();
        ResponseEntity<String> crossDoc = restTemplate.exchange(
                url("/api/collab/v1/docs/shared/" + link + "/images/" + otherFileId + "?asset_token=" + sharedToken),
                HttpMethod.GET, new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(crossDoc.getStatusCode().value()).isEqualTo(403);

        // 链接过期后同一个图片 URL：403
        execute("UPDATE fenglin_collab.collab_document SET link_expire_at = now() - interval '1 day' "
                + "WHERE link_token = '" + link + "'");
        ResponseEntity<String> expired = restTemplate.exchange(
                url("/api/collab/v1/docs/shared/" + link + "/images/" + fileId + "?asset_token=" + sharedToken),
                HttpMethod.GET, new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(expired.getStatusCode().value()).isEqualTo(403);

        // 超过 10 MB：400 且错误信息带具体上限
        ResponseEntity<String> tooBig = uploadImage(docId, new byte[(int) com.fenglin.collab.support.ImageProcessor
                .MAX_BYTES + 1], "big.png");
        assertThat(tooBig.getStatusCode().value()).isEqualTo(400);
        assertThat(read(tooBig.getBody()).get("message").asText())
                .contains("10 MB").contains(String.valueOf(com.fenglin.collab.support.ImageProcessor.MAX_BYTES));

        // 元数据落库且未影响正文格式
        assertThat(queryString("SELECT count(1) FROM fenglin_collab.collab_doc_image WHERE file_id = "
                + fileId)).isEqualTo("1");
        assertThat(queryString("SELECT content_format FROM fenglin_collab.collab_document WHERE id = '"
                + docId + "'")).isEqualTo("RICH_JSON");
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_DOC_IMAGE_UPLOADED".equals(event.eventType()));
    }

    private ResponseEntity<String> uploadImage(String docId, byte[] bytes, String filename) {
        HttpHeaders headers = headers(TENANT_A, USER_OWNER, ALL_PERMISSIONS);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        org.springframework.util.LinkedMultiValueMap<String, Object> body =
                new org.springframework.util.LinkedMultiValueMap<>();
        body.add("file", new org.springframework.core.io.ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        return restTemplate.exchange(url("/api/collab/v1/docs/" + docId + "/images"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<byte[]> rawGet(String path) {
        return restTemplate.exchange(url(path), HttpMethod.GET, new HttpEntity<>(new HttpHeaders()), byte[].class);
    }

    private String rawGetString(String path) {
        return restTemplate.exchange(url(path), HttpMethod.GET, new HttpEntity<>(new HttpHeaders()), String.class)
                .getBody();
    }

    /** 构造带 tEXt 元数据的最小 PNG 头（足够被图片处理器识别尺寸与剥离文本块）。 */
    private byte[] pngWithMetadata(int width, int height) throws Exception {
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        png.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        byte[] ihdr = new byte[]{(byte) (width >>> 24), (byte) (width >>> 16), (byte) (width >>> 8),
                (byte) width, (byte) (height >>> 24), (byte) (height >>> 16), (byte) (height >>> 8),
                (byte) height, 0x08, 0x02, 0x00, 0x00, 0x00};
        writePngChunk(png, "IHDR", ihdr);
        writePngChunk(png, "tEXt", "GPSDATA".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        writePngChunk(png, "IEND", new byte[0]);
        return png.toByteArray();
    }

    private void writePngChunk(java.io.ByteArrayOutputStream out, String type, byte[] data) throws Exception {
        int length = data.length;
        out.write((length >>> 24) & 0xFF);
        out.write((length >>> 16) & 0xFF);
        out.write((length >>> 8) & 0xFF);
        out.write(length & 0xFF);
        out.write(type.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        out.write(data);
        out.write(new byte[4]);
    }

    // ---------- 日历 + 会议 + 待办 ----------

    @Test
    void completesCalendarAndMeetingChainIncludingRoomBookingAndTodoCallback() throws Exception {
        JsonNode calendar = read(post("/api/collab/v1/calendars", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "产品团队日历", "cal_type", "TEAM", "visible_scope", "DEPT"))
                .getBody()).get("data");
        String calendarId = calendar.get("calendar_id").asText();
        assertThat(calendar.get("cal_type").asText()).isEqualTo("TEAM");

        Map<String, Object> eventBody = new LinkedHashMap<>();
        eventBody.put("calendar_id", calendarId);
        eventBody.put("title", "需求评审");
        eventBody.put("start_at", time(1, 10));
        eventBody.put("end_at", time(1, 11));
        eventBody.put("attendee_ids", List.of(USER_MEMBER));
        JsonNode event = read(post("/api/collab/v1/events", TENANT_A, USER_OWNER, ALL_PERMISSIONS, eventBody)
                .getBody()).get("data");
        String eventId = event.get("event_id").asText();
        assertThat(event.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(event.get("attendees").size()).isEqualTo(2);
        assertThat(event.get("attendees").get(0).get("organizer").asBoolean()).isTrue();

        ResponseEntity<String> conflict = post("/api/collab/v1/events", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("calendar_id", calendarId, "title", "冲突评审",
                        "start_at", time(1, 10), "end_at", time(1, 11)));
        assertThat(conflict.getStatusCode().value()).isEqualTo(409);
        assertThat(read(conflict.getBody()).get("code").asText()).isEqualTo("2003001");

        Map<String, Object> busyBody = new LinkedHashMap<>();
        busyBody.put("user_ids", List.of(USER_MEMBER));
        busyBody.put("start_time", time(1, 0));
        busyBody.put("end_time", time(1, 23));
        JsonNode busy = read(post("/api/collab/v1/events/free-busy", TENANT_A, USER_MEMBER, ALL_PERMISSIONS,
                busyBody).getBody()).get("data");
        assertThat(busy.get("busy").get(String.valueOf(USER_MEMBER)).size()).isEqualTo(1);

        JsonNode slots = read(post("/api/collab/v1/events/suggest-slots", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("user_ids", List.of(USER_OWNER), "duration_minutes", 30,
                        "search_days", 2)).getBody()).get("data");
        assertThat(slots.get("slots").size()).isEqualTo(5);
        assertThat(slots.get("slots").get(0).get("available_count").asInt()).isEqualTo(1);

        JsonNode room = read(post("/api/collab/v1/admin/meeting-rooms", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "A301", "location", "3F", "capacity", 12, "equipments", List.of("TV"),
                        "bookable", true)).getBody()).get("data");
        long roomId = room.get("room_id").asLong();
        assertThat(room.get("capacity").asInt()).isEqualTo(12);

        Map<String, Object> meetingBody = new LinkedHashMap<>();
        meetingBody.put("title", "方案评审会");
        meetingBody.put("start_at", time(2, 14));
        meetingBody.put("end_at", time(2, 15));
        meetingBody.put("meeting_mode", "OFFLINE");
        meetingBody.put("room_id", roomId);
        meetingBody.put("external_allowed", false);
        JsonNode meeting = read(post("/api/collab/v1/meetings", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                meetingBody).getBody()).get("data");
        String meetingId = meeting.get("meeting_id").asText();
        assertThat(meeting.get("status").asText()).isEqualTo("SCHEDULED");
        assertThat(meeting.get("join_code").asText()).matches("\\d{6}");

        JsonNode availableRooms = read(get("/api/collab/v1/meeting-rooms/available?startTime="
                + time(2, 14) + "&endTime=" + time(2, 15), TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(availableRooms.size()).isZero();

        ResponseEntity<String> occupied = post("/api/collab/v1/meeting-rooms/" + roomId + "/reserve", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("start_at", time(2, 14), "end_at", time(2, 16)));
        assertThat(occupied.getStatusCode().value()).isEqualTo(409);
        assertThat(read(occupied.getBody()).get("code").asText()).isEqualTo("2006005");

        JsonNode checkin = read(post("/api/collab/v1/meetings/" + meetingId + "/checkin", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS, Map.of("method", "SCAN")).getBody()).get("data");
        assertThat(checkin.get("checked_in").asBoolean()).isTrue();

        JsonNode minutes = read(post("/api/collab/v1/meetings/" + meetingId + "/minutes", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("topics", List.of("本期范围"),
                        "conclusions", List.of("按计划推进"), "publish", true)).getBody()).get("data");
        assertThat(minutes.get("status").asText()).isEqualTo("PUBLISHED");
        String minutesId = minutes.get("minutes_id").asText();

        Map<String, Object> actionItem = new LinkedHashMap<>();
        actionItem.put("content", "补充接口契约文档");
        actionItem.put("assignee_id", USER_MEMBER);
        actionItem.put("due_at", time(3, 18));
        JsonNode actions = read(post("/api/collab/v1/meetings/" + meetingId + "/actions", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("minutes_id", minutesId,
                        "actions", List.of(actionItem))).getBody()).get("data");
        assertThat(actions.get("todo_ids").size()).isEqualTo(1);
        long todoId = actions.get("todo_ids").get(0).asLong();

        JsonNode meetingDetail = read(get("/api/collab/v1/meetings/" + meetingId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(meetingDetail.get("checkins").get("checked_in").asInt()).isEqualTo(1);
        assertThat(meetingDetail.get("minutes").get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(meetingDetail.get("actions").size()).isEqualTo(1);
        assertThat(meetingDetail.get("actions").get(0).get("todo_id").asLong()).isEqualTo(todoId);
        assertThat(meetingDetail.get("actions").get(0).get("status").asText()).isEqualTo("OPEN");

        JsonNode todos = read(get("/api/collab/v1/workbench/todos?status=OPEN", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(todos.get("total").asLong()).isEqualTo(1L);
        assertThat(todos.get("records").get(0).get("source_type").asText()).isEqualTo("MEETING_ACTION");

        assertThat(post("/api/collab/v1/workbench/todos/" + todoId + "/done", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS, Map.of()).getStatusCode().value()).isEqualTo(200);

        JsonNode afterDone = read(get("/api/collab/v1/meetings/" + meetingId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(afterDone.get("actions").get(0).get("status").asText()).isEqualTo("DONE");

        assertThat(post("/api/collab/v1/meetings/" + meetingId + "/cancel", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of()).getStatusCode().value()).isEqualTo(200);
        assertThat(read(get("/api/collab/v1/meetings/" + meetingId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").get("meeting").get("status").asText()).isEqualTo("CANCELLED");
        JsonNode statusHistory = read(get("/api/collab/v1/meetings/" + meetingId + "/status-history", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(statusHistory.size()).isEqualTo(2);
        assertThat(statusHistory.get(0).get("to_status").asText()).isEqualTo("SCHEDULED");
        assertThat(statusHistory.get(0).hasNonNull("from_status")).isFalse();
        assertThat(statusHistory.get(1).get("from_status").asText()).isEqualTo("SCHEDULED");
        assertThat(statusHistory.get(1).get("to_status").asText()).isEqualTo("CANCELLED");
        assertThat(statusHistory.get(1).get("reason").asText()).contains("取消");
        assertThat(read(get("/api/collab/v1/meeting-rooms/available?startTime=" + time(2, 14) + "&endTime="
                + time(2, 15), TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data").size()).isEqualTo(1);

        assertThat(post("/api/collab/v1/events/" + eventId + "/cancel", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of()).getStatusCode().value()).isEqualTo(200);
        assertThat(read(get("/api/collab/v1/events/" + eventId, TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").get("status").asText()).isEqualTo("CANCELLED");

        assertThat(AUDIT_EVENTS).anyMatch(audit -> "COLLAB_MEETING_ACTIONS_CREATED".equals(audit.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(audit -> "COLLAB_TODO_COMPLETED".equals(audit.eventType()));
    }

    @Test
    void supportsCalendarSharingSubscriptionAndRoomSearch() throws Exception {
        JsonNode calendar = read(post("/api/collab/v1/calendars", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "B22 共享日历", "cal_type", "TEAM", "visible_scope", "DEPT"))
                .getBody()).get("data");
        String calendarId = calendar.get("calendar_id").asText();
        assertThat(calendar.get("permission").asText()).isEqualTo("WRITE");

        JsonNode room = read(post("/api/collab/v1/admin/meeting-rooms", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "B22 大会议室", "location", "5F", "capacity", 20,
                        "equipments", List.of("TV", "投影仪"), "bookable", true)).getBody()).get("data");
        long roomId = room.get("room_id").asLong();

        JsonNode roomSearch = read(get("/api/collab/v1/meeting-rooms/search?capacityMin=15&equipment=TV"
                + "&page=1&size=1", TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(roomSearch.get("total").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(roomSearch.get("records").get(0).get("room_id").asLong()).isEqualTo(roomId);
        assertThat(roomSearch.get("records").get(0).get("equipments").toString()).contains("TV");

        assertThat(post("/api/collab/v1/calendars/" + calendarId + "/shares", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("user_id", USER_MEMBER, "permission", "READ"))
                .getStatusCode().value()).isEqualTo(200);
        JsonNode memberCalendars = read(get("/api/collab/v1/calendars", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        JsonNode sharedCalendar = null;
        for (JsonNode item : memberCalendars) {
            if (calendarId.equals(item.get("calendar_id").asText())) {
                sharedCalendar = item;
            }
        }
        assertThat(sharedCalendar).isNotNull();
        assertThat(sharedCalendar.get("permission").asText()).isEqualTo("READ");

        ResponseEntity<String> readOnlyDenied = post("/api/collab/v1/events", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS, Map.of("calendar_id", calendarId, "title", "只读日程",
                        "start_at", time(9, 9), "end_at", time(9, 10)));
        assertThat(readOnlyDenied.getStatusCode().value()).isEqualTo(403);

        assertThat(post("/api/collab/v1/calendars/" + calendarId + "/shares", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("user_id", USER_MEMBER, "permission", "WRITE"))
                .getStatusCode().value()).isEqualTo(200);
        JsonNode sharedEvent = read(post("/api/collab/v1/events", TENANT_A, USER_MEMBER, ALL_PERMISSIONS,
                Map.of("calendar_id", calendarId, "title", "共享日历日程",
                        "start_at", time(9, 9), "end_at", time(9, 10))).getBody()).get("data");
        String sharedEventId = sharedEvent.get("event_id").asText();

        JsonNode memberEvents = read(get("/api/collab/v1/events?startTime=" + time(9, 0)
                + "&endTime=" + time(9, 23), TENANT_A, USER_MEMBER, ALL_PERMISSIONS)
                .getBody()).get("data");
        boolean eventVisible = false;
        for (JsonNode item : memberEvents) {
            if (sharedEventId.equals(item.get("event_id").asText())) {
                eventVisible = true;
            }
        }
        assertThat(eventVisible).isTrue();

        JsonNode subscription = read(post("/api/collab/v1/calendars/" + calendarId + "/subscribe", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS, Map.of()).getBody()).get("data");
        assertThat(subscription.get("subscribed").asBoolean()).isTrue();
        JsonNode subscribedCalendars = read(get("/api/collab/v1/calendars", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        boolean subscribed = false;
        for (JsonNode item : subscribedCalendars) {
            if (calendarId.equals(item.get("calendar_id").asText())) {
                subscribed = item.get("subscribed").asBoolean();
            }
        }
        assertThat(subscribed).isTrue();

        assertThat(exchange(HttpMethod.DELETE, "/api/collab/v1/calendars/" + calendarId + "/subscribe",
                TENANT_A, USER_MEMBER, ALL_PERMISSIONS, null).getStatusCode().value()).isEqualTo(200);
        JsonNode afterUnsubscribe = read(get("/api/collab/v1/calendars", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        boolean stillShared = false;
        boolean stillSubscribed = false;
        for (JsonNode item : afterUnsubscribe) {
            if (calendarId.equals(item.get("calendar_id").asText())) {
                stillShared = true;
                stillSubscribed = item.get("subscribed").asBoolean();
            }
        }
        assertThat(stillShared).isTrue();
        assertThat(stillSubscribed).isFalse();

        assertThat(exchange(HttpMethod.DELETE, "/api/collab/v1/calendars/" + calendarId + "/shares/" + USER_MEMBER,
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, null).getStatusCode().value()).isEqualTo(200);
        JsonNode afterUnshare = read(get("/api/collab/v1/calendars", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        boolean visibleAfterUnshare = false;
        for (JsonNode item : afterUnshare) {
            if (calendarId.equals(item.get("calendar_id").asText())) {
                visibleAfterUnshare = true;
            }
        }
        assertThat(visibleAfterUnshare).isFalse();
    }

    // ---------- OKR 主链 ----------

    @Test
    void completesOkrChainWithAlignmentCycleDetectionAndPeriodClose() throws Exception {
        JsonNode period = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/okr/periods", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("name", "2026 Q4", "start_date", "2026-10-01",
                        "end_date", "2026-12-31", "score_policy", "AVG_KR")).getBody()).get("data");
        String periodId = period.get("period_id").asText();
        assertThat(period.get("status").asText()).isEqualTo("OPEN");

        JsonNode company = read(post("/api/collab/v1/okr/objectives", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("period_id", periodId, "obj_type", "COMPANY", "title", "提升组织协同效率"))
                .getBody()).get("data");
        String companyObjectiveId = company.get("objective_id").asText();

        JsonNode personal = read(post("/api/collab/v1/okr/objectives", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("period_id", periodId, "obj_type", "PERSONAL", "title", "完成文档迁移"))
                .getBody()).get("data");
        String personalObjectiveId = personal.get("objective_id").asText();

        JsonNode kr = read(post("/api/collab/v1/okr/objectives/" + companyObjectiveId + "/key-results",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("title", "周活跃提升", "metric_type", "PERCENT",
                        "target_value", 100, "current_value", 20, "confidence", "MID"))
                .getBody()).get("data");
        String krId = kr.get("kr_id").asText();
        assertThat(new BigDecimal(kr.get("progress").asText())).isEqualByComparingTo("20.00");

        JsonNode aligned = read(post("/api/collab/v1/okr/objectives/" + personalObjectiveId + "/align",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("parent_objective_id", companyObjectiveId,
                        "align_type", "VERTICAL", "weight", 0.5)).getBody()).get("data");
        assertThat(aligned.get("alignment_id").asLong()).isPositive();

        ResponseEntity<String> cycle = post("/api/collab/v1/okr/objectives/" + companyObjectiveId + "/align",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("parent_objective_id", personalObjectiveId,
                        "align_type", "VERTICAL"));
        assertThat(cycle.getStatusCode().value()).isEqualTo(400);
        assertThat(read(cycle.getBody()).get("code").asText()).isEqualTo("2005001");

        ResponseEntity<String> selfCycle = post("/api/collab/v1/okr/objectives/" + companyObjectiveId + "/align",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("parent_objective_id", companyObjectiveId));
        assertThat(selfCycle.getStatusCode().value()).isEqualTo(400);

        JsonNode progress = read(post("/api/collab/v1/okr/key-results/" + krId + "/progress", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("progress", 60, "confidence", "HIGH",
                        "note", "周会推进中")).getBody()).get("data");
        assertThat(new BigDecimal(progress.get("progress").asText())).isEqualByComparingTo("60");

        ResponseEntity<String> outOfRange = post("/api/collab/v1/okr/key-results/" + krId + "/progress",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("progress", 120));
        assertThat(outOfRange.getStatusCode().value()).isEqualTo(400);
        assertThat(read(outOfRange.getBody()).get("code").asText()).isEqualTo("2005003");

        JsonNode graph = read(get("/api/collab/v1/okr/alignment-graph?periodId=" + periodId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(graph.get("nodes").size()).isEqualTo(2);
        assertThat(graph.get("edges").size()).isEqualTo(1);
        assertThat(graph.get("edges").get(0).get("child_id").asText()).isEqualTo(personalObjectiveId);
        assertThat(graph.get("edges").get(0).get("parent_id").asText()).isEqualTo(companyObjectiveId);

        assertThat(post("/api/collab/v1/okr/periods/" + periodId + "/close", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of()).getStatusCode().value()).isEqualTo(200);
        assertThat(read(get("/api/collab/v1/okr/periods", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").get(0).get("status").asText()).isEqualTo("CLOSED");

        ResponseEntity<String> closedPeriod = post("/api/collab/v1/okr/objectives", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("period_id", periodId, "title", "关闭后目标"));
        assertThat(closedPeriod.getStatusCode().value()).isEqualTo(409);
        assertThat(read(closedPeriod.getBody()).get("code").asText()).isEqualTo("2005002");

        ResponseEntity<String> closedProgress = post("/api/collab/v1/okr/key-results/" + krId + "/progress",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("progress", 70));
        assertThat(closedProgress.getStatusCode().value()).isEqualTo(409);

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_OKR_ALIGNED".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_OKR_PERIOD_CLOSED".equals(event.eventType()));
    }

    @Test
    void privateObjectiveOnlyVisibleToOwnerAndRejectsInvalidPeriodStatus() {
        JsonNode period = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/okr/periods", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("name", "2027 Q1", "start_date", "2027-01-01",
                        "end_date", "2027-03-31")).getBody()).get("data");
        String periodId = period.get("period_id").asText();

        JsonNode created = read(post("/api/collab/v1/okr/objectives", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("period_id", periodId, "obj_type", "PERSONAL", "title", "个人隐私目标",
                        "visibility", "PRIVATE")).getBody()).get("data");
        String objectiveId = created.get("objective_id").asText();

        JsonNode ownerView = read(get("/api/collab/v1/okr/objectives?periodId=" + periodId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(ownerView.toString()).contains(objectiveId);

        JsonNode memberView = read(get("/api/collab/v1/okr/objectives?periodId=" + periodId, TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(memberView.toString()).doesNotContain(objectiveId);
        JsonNode memberGraph = read(get("/api/collab/v1/okr/alignment-graph?periodId=" + periodId, TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(memberGraph.get("nodes").size()).isZero();

        ResponseEntity<String> invalidStatus = exchange(HttpMethod.PUT, "/api/collab/v1/admin/okr/periods",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("name", "2027 Q2", "start_date", "2027-04-01",
                        "end_date", "2027-06-30", "status", "ARCHIVED"));
        assertThat(invalidStatus.getStatusCode().value()).isEqualTo(400);
    }

    // ---------- 审批 + 通知 ----------

    @Test
    void completesApprovalChainWithIdempotencyNotificationAndCancel() throws Exception {
        JsonNode template = read(post("/api/collab/v1/admin/approvals/templates", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("code", "COLLAB_LEAVE", "name", "请假审批", "category", "HR",
                        "form_schema", Map.of("fields", List.of("days")), "process_key", "collab_approval"))
                .getBody()).get("data");
        String templateId = template.get("template_id").asText();
        assertThat(template.get("enabled").asBoolean()).isTrue();

        Map<String, Object> submitBody = new LinkedHashMap<>();
        submitBody.put("template_id", templateId);
        submitBody.put("form_data", Map.of("days", 2, "reason", "家中有事"));
        submitBody.put("approver_id", USER_MEMBER);
        submitBody.put("idempotency_key", "idem-1");
        JsonNode instance = read(post("/api/collab/v1/approvals/instances", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, submitBody).getBody()).get("data");
        String instanceId = instance.get("instance_id").asText();
        assertThat(instance.get("instance_no").asText()).matches("APV\\d{12}");
        assertThat(instance.get("status").asText()).isEqualTo("RUNNING");
        assertThat(instance.get("form_data").get("days").asInt()).isEqualTo(2);
        assertThat(instance.get("tasks").size()).isEqualTo(1);
        long taskId = instance.get("tasks").get(0).get("task_id").asLong();
        assertThat(instance.get("tasks").get(0).get("status").asText()).isEqualTo("PENDING");
        assertThat(WORKFLOW_CALLS).hasSize(1);

        JsonNode duplicated = read(post("/api/collab/v1/approvals/instances", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, submitBody).getBody()).get("data");
        assertThat(duplicated.get("instance_id").asText()).isEqualTo(instanceId);
        assertThat(WORKFLOW_CALLS).hasSize(1);

        JsonNode myTasks = read(get("/api/collab/v1/approvals/tasks/my", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(myTasks.size()).isEqualTo(1);
        assertThat(myTasks.get(0).get("taskId").asLong()).isEqualTo(taskId);
        assertThat(myTasks.get(0).get("instanceStatus").asText()).isEqualTo("RUNNING");

        JsonNode notifications = read(get("/api/collab/v1/notifications?unreadOnly=true", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(notifications.get("total").asLong()).isEqualTo(1L);
        long notificationId = notifications.get("records").get(0).get("notification_id").asLong();
        assertThat(notifications.get("records").get(0).get("category").asText()).isEqualTo("APPROVAL");

        JsonNode readResult = read(post("/api/collab/v1/notifications/" + notificationId + "/read", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS, Map.of()).getBody()).get("data");
        assertThat(readResult.get("read").asBoolean()).isTrue();
        assertThat(read(get("/api/collab/v1/notifications?unreadOnly=true", TENANT_A, USER_MEMBER,
                ALL_PERMISSIONS).getBody()).get("data").get("total").asLong()).isZero();

        JsonNode approved = read(post("/api/collab/v1/approvals/tasks/" + taskId + "/approve", TENANT_A,
                USER_MEMBER, ALL_PERMISSIONS, Map.of("comment", "同意")).getBody()).get("data");
        assertThat(approved.get("task_status").asText()).isEqualTo("DONE");
        assertThat(approved.get("instance_status").asText()).isEqualTo("APPROVED");

        JsonNode detail = read(get("/api/collab/v1/approvals/instances/" + instanceId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(detail.get("status").asText()).isEqualTo("APPROVED");
        assertThat(detail.get("tasks").get(0).get("action").asText()).isEqualTo("APPROVE");

        ResponseEntity<String> handledAgain = post("/api/collab/v1/approvals/tasks/" + taskId + "/approve",
                TENANT_A, USER_MEMBER, ALL_PERMISSIONS, Map.of());
        assertThat(handledAgain.getStatusCode().value()).isEqualTo(409);
        assertThat(read(handledAgain.getBody()).get("code").asText()).isEqualTo("2007002");

        Map<String, Object> second = new LinkedHashMap<>();
        second.put("template_id", templateId);
        second.put("form_data", Map.of("days", 1));
        second.put("approver_id", USER_MEMBER);
        second.put("idempotency_key", "idem-2");
        String cancelInstanceId = read(post("/api/collab/v1/approvals/instances", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, second).getBody()).get("data").get("instance_id").asText();

        ResponseEntity<String> cancelByOther = post("/api/collab/v1/approvals/instances/" + cancelInstanceId
                + "/cancel", TENANT_A, USER_MEMBER, ALL_PERMISSIONS, Map.of());
        assertThat(cancelByOther.getStatusCode().value()).isEqualTo(403);

        assertThat(post("/api/collab/v1/approvals/instances/" + cancelInstanceId + "/cancel", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of()).getStatusCode().value()).isEqualTo(200);
        assertThat(read(get("/api/collab/v1/approvals/instances/" + cancelInstanceId, TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data").get("status").asText()).isEqualTo("CANCELLED");

        assertThat(read(get("/api/collab/v1/approvals/instances/my", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").size()).isEqualTo(2);

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_APPROVAL_SUBMITTED".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_APPROVAL_APPROVE".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_APPROVAL_CANCELLED".equals(event.eventType()));
    }

    // ---------- 工作台 ----------

    @Test
    void savesWorkbenchLayoutAndRegistersWidgets() throws Exception {
        JsonNode created = read(post("/api/collab/v1/admin/workbench/widgets", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("code", "TODO_CARD", "name", "待办卡片", "widget_type", "CARD",
                        "default_size", "MEDIUM")).getBody()).get("data");
        assertThat(created).isNull();

        JsonNode widgets = read(get("/api/collab/v1/workbench/widgets", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(widgets.size()).isEqualTo(1);
        assertThat(widgets.get(0).get("code").asText()).isEqualTo("TODO_CARD");

        JsonNode emptyLayout = read(get("/api/collab/v1/workbench/layout", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(emptyLayout.get("widgets").size()).isZero();

        Map<String, Object> placement = new LinkedHashMap<>();
        placement.put("code", "TODO_CARD");
        placement.put("position", Map.of("x", 0, "y", 0, "w", 6, "h", 4));
        placement.put("config", Map.of("limit", 10));
        JsonNode saved = read(exchange(HttpMethod.PUT, "/api/collab/v1/workbench/layout", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("widgets", List.of(placement))).getBody()).get("data");
        assertThat(saved.get("widgets").size()).isEqualTo(1);
        assertThat(saved.get("layout_type").asText()).isEqualTo("PERSONAL");

        JsonNode reloaded = read(get("/api/collab/v1/workbench/layout", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS).getBody()).get("data");
        assertThat(reloaded.get("widgets").size()).isEqualTo(1);
        assertThat(reloaded.get("widgets").get(0).get("code").asText()).isEqualTo("TODO_CARD");

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_WORKBENCH_LAYOUT_SAVED".equals(event.eventType()));
    }

    // ---------- 隔离与权限 ----------

    @Test
    void isolatesTenantsAndEnforcesPermissions() throws Exception {
        JsonNode conversation = read(post("/api/collab/v1/im/conversations", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("conv_type", "SINGLE", "member_ids", List.of(USER_MEMBER)))
                .getBody()).get("data");
        String convId = conversation.get("conversation").get("conversation_id").asText();

        JsonNode listB = read(get("/api/collab/v1/im/conversations", TENANT_B, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(listB.get("total").asLong()).isZero();
        assertThat(get("/api/collab/v1/im/conversations/" + convId, TENANT_B, USER_OWNER, ALL_PERMISSIONS)
                .getStatusCode().value()).isEqualTo(404);

        JsonNode doc = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "租户内文档")).getBody()).get("data");
        assertThat(get("/api/collab/v1/docs/" + doc.get("doc_id").asText(), TENANT_B, USER_OWNER,
                ALL_PERMISSIONS).getStatusCode().value()).isEqualTo(404);

        assertThat(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, null, Map.of("title", "无权限文档"))
                .getStatusCode().value()).isEqualTo(403);
        assertThat(get("/api/collab/v1/workbench/todos", TENANT_A, USER_OWNER, null)
                .getStatusCode().value()).isEqualTo(403);

        assertThat(queryString("SELECT count(1) FROM fenglin_collab.collab_conversation WHERE tenant_id = "
                + TENANT_A)).isEqualTo("1");
    }

    // ---------- 管理端收口 ----------

    @Test
    void enforcesSensitiveWordsDocPolicyAndAdminConfiguration() throws Exception {
        JsonNode sensitive = read(post("/api/collab/v1/admin/im/sensitive-words", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("words", List.of("泄密"), "action", "BLOCK", "scope", "TENANT",
                        "enabled", true)).getBody()).get("data");
        assertThat(sensitive.get("word_count").asInt()).isEqualTo(1);
        assertThat(sensitive.get("action").asText()).isEqualTo("BLOCK");

        String convId = read(post("/api/collab/v1/im/conversations", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("conv_type", "SINGLE", "title", "项目讨论", "member_ids", List.of(USER_MEMBER)))
                .getBody()).get("data").get("conversation").get("conversation_id").asText();

        ResponseEntity<String> blocked = post("/api/collab/v1/im/conversations/" + convId + "/messages",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("client_msg_id", "sensitive-1", "msg_type", "TEXT", "content", "这里包含泄密内容"));
        assertThat(blocked.getStatusCode().value()).isEqualTo(400);
        assertThat(read(blocked.getBody()).get("code").asText()).isEqualTo("2001007");

        read(post("/api/collab/v1/admin/im/sensitive-words", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("words", List.of("泄密"), "action", "REPLACE", "enabled", true)).getBody());
        JsonNode replaced = read(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("client_msg_id", "sensitive-2", "msg_type", "TEXT",
                        "content", "这里包含泄密内容")).getBody()).get("data");
        assertThat(replaced.get("summary").asText()).isEqualTo("这里包含***内容");

        JsonNode audit = read(get("/api/collab/v1/admin/im/audit/conversations?keyword=项目", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(audit.get("total").asLong()).isEqualTo(1L);
        assertThat(audit.get("records").get(0).get("msg_count").asLong()).isEqualTo(1L);
        assertThat(audit.get("records").get(0).get("banned").asBoolean()).isFalse();

        JsonNode exported = read(get("/api/collab/v1/admin/im/conversations/" + convId + "/export", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(exported.get("conv_id").asText()).isEqualTo(convId);
        assertThat(exported.get("message_stats").get("total").asLong()).isEqualTo(1L);
        assertThat(exported.get("members").size()).isEqualTo(2);
        assertThat(exported.toString()).doesNotContain("这里包含");

        JsonNode banned = read(post("/api/collab/v1/admin/im/conversations/" + convId + "/ban", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("reason", "合规冻结")).getBody()).get("data");
        assertThat(banned.get("banned").asBoolean()).isTrue();
        assertThat(banned.get("reason").asText()).isEqualTo("合规冻结");
        ResponseEntity<String> bannedSend = post("/api/collab/v1/im/conversations/" + convId + "/messages",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("client_msg_id", "banned-1", "msg_type", "TEXT", "content", "封禁后消息"));
        assertThat(bannedSend.getStatusCode().value()).isEqualTo(403);
        assertThat(read(bannedSend.getBody()).get("code").asText()).isEqualTo("2001012");
        JsonNode bannedExport = read(get("/api/collab/v1/admin/im/conversations/" + convId + "/export", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(bannedExport.get("banned").asBoolean()).isTrue();
        assertThat(bannedExport.get("ban_reason").asText()).isEqualTo("合规冻结");
        JsonNode bannedAudit = read(get("/api/collab/v1/admin/im/audit/conversations", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(bannedAudit.get("records").get(0).get("banned").asBoolean()).isTrue();

        JsonNode unbanned = read(post("/api/collab/v1/admin/im/conversations/" + convId + "/unban", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of()).getBody()).get("data");
        assertThat(unbanned.get("banned").asBoolean()).isFalse();
        assertThat(post("/api/collab/v1/im/conversations/" + convId + "/messages", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("client_msg_id", "unbanned-1", "msg_type", "TEXT",
                        "content", "解封后消息")).getStatusCode().value()).isEqualTo(200);

        JsonNode docPolicy = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/docs/policy", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("confidential_no_link", false,
                        "max_concurrent_editors", 20)).getBody()).get("data");
        assertThat(docPolicy.get("confidential_no_link").asBoolean()).isFalse();
        assertThat(docPolicy.get("max_concurrent_editors").asInt()).isEqualTo(20);

        String confidentialDoc = read(post("/api/collab/v1/docs", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("title", "可外链机密文档", "secret_level", "CONFIDENTIAL")).getBody())
                .get("data").get("doc_id").asText();
        assertThat(post("/api/collab/v1/docs/" + confidentialDoc + "/share-link", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("expire_days", 3)).getStatusCode().value()).isEqualTo(200);

        JsonNode holiday = read(post("/api/collab/v1/admin/calendars", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "公司假期", "cal_type", "HOLIDAY", "visible_scope", "ALL"))
                .getBody()).get("data");
        assertThat(holiday.get("cal_type").asText()).isEqualTo("HOLIDAY");

        ResponseEntity<String> invalidCalendar = post("/api/collab/v1/admin/calendars", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("name", "非法日历", "cal_type", "TEAM"));
        assertThat(invalidCalendar.getStatusCode().value()).isEqualTo(400);

        JsonNode room = read(post("/api/collab/v1/admin/meeting-rooms", TENANT_A, USER_OWNER, ALL_PERMISSIONS,
                Map.of("name", "B201", "capacity", 8)).getBody()).get("data");
        assertThat(room.get("room_id").asLong()).isPositive();

        JsonNode firstPeriod = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/okr/periods", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("name", "2026 Q3", "start_date", "2026-07-01",
                        "end_date", "2026-09-30", "status", "OPEN")).getBody()).get("data");
        JsonNode secondPeriod = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/okr/periods", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("name", "2026 Q3", "start_date", "2026-07-01",
                        "end_date", "2026-10-15", "status", "OPEN")).getBody()).get("data");
        assertThat(secondPeriod.get("period_id").asText()).isEqualTo(firstPeriod.get("period_id").asText());
        assertThat(secondPeriod.get("end_date").asText()).isEqualTo("2026-10-15");
        assertThat(queryString("SELECT count(1) FROM fenglin_collab.collab_okr_period WHERE name = '2026 Q3'"))
                .isEqualTo("1");

        JsonNode firstTemplate = read(post("/api/collab/v1/admin/approvals/templates", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("code", "COLLAB_EXPENSE", "name", "报销审批", "category", "FIN",
                        "process_key", "collab_approval")).getBody()).get("data");
        JsonNode secondTemplate = read(post("/api/collab/v1/admin/approvals/templates", TENANT_A, USER_OWNER,
                ALL_PERMISSIONS, Map.of("code", "COLLAB_EXPENSE", "name", "报销审批", "category", "FIN",
                        "process_key", "collab_approval")).getBody()).get("data");
        assertThat(secondTemplate.get("template_id").asText())
                .isEqualTo(firstTemplate.get("template_id").asText());

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_SENSITIVE_WORD_HIT".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_IM_CONVERSATION_AUDITED".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_DOC_POLICY_UPDATED".equals(event.eventType()));
    }

    // ---------- ONA 收口 ----------

    @Test
    void exposesOnaGraphMetricsDeptNetworkSelfProfileAndMeetingEfficiency() throws Exception {
        String graphId = "11111111-1111-1111-1111-111111111111";
        String snapshotId = "22222222-2222-2222-2222-222222222222";
        String meetingId = "33333333-3333-3333-3333-333333333333";
        String minutesId = "44444444-4444-4444-4444-444444444444";
        execute("INSERT INTO fenglin_collab.collab_ona_graph "
                + "(id, tenant_id, name, scope_type, period_start, period_end, node_count, edge_count, status) "
                + "VALUES ('" + graphId + "', " + TENANT_A + ", '2026-10 协作网络', 'TENANT', "
                + "'2026-10-01', '2026-10-31', 8, 7, 'READY')");
        execute("INSERT INTO fenglin_collab.collab_ona_edge "
                + "(id, tenant_id, graph_id, source_type, source_id, target_type, target_id, weight, cross_dept) "
                + "VALUES (9001, " + TENANT_A + ", '" + graphId + "', 'USER', 5001, 'USER', 5002, 0.9, 0),"
                + "(9002, " + TENANT_A + ", '" + graphId + "', 'USER', 5001, 'USER', 5003, 0.5, 1),"
                + "(9003, " + TENANT_A + ", '" + graphId + "', 'DEPT', 10, 'DEPT', 11, 0.6, 1),"
                + "(9004, " + TENANT_A + ", '" + graphId + "', 'DEPT', 11, 'DEPT', 12, 0.5, 1),"
                + "(9005, " + TENANT_A + ", '" + graphId + "', 'DEPT', 12, 'DEPT', 13, 0.4, 1),"
                + "(9006, " + TENANT_A + ", '" + graphId + "', 'DEPT', 13, 'DEPT', 14, 0.3, 1),"
                + "(9007, " + TENANT_A + ", '" + graphId + "', 'DEPT', 10, 'DEPT', 14, 0.2, 1)");
        execute("INSERT INTO fenglin_collab.collab_ona_snapshot "
                + "(id, tenant_id, period_type, period_key, graph_id, network_density, avg_degree, "
                + "cross_dept_ratio, key_connector_count, silo_count) VALUES ('" + snapshotId + "', " + TENANT_A
                + ", 'MONTH', '2026-10', '" + graphId + "', 0.35, 2.5, 0.3, 2, 1)");
        execute("INSERT INTO fenglin_collab.collab_ona_metric "
                + "(id, tenant_id, snapshot_id, node_type, node_id, degree_centrality, betweenness, "
                + "is_key_connector, cross_dept_ratio) VALUES "
                + "(9101, " + TENANT_A + ", '" + snapshotId + "', 'USER', 5001, 0.9, 0.4, 1, 0.5),"
                + "(9102, " + TENANT_A + ", '" + snapshotId + "', 'USER', 5002, 0.6, 0.2, 1, 0.25)");
        execute("INSERT INTO fenglin_collab.collab_meeting "
                + "(id, tenant_id, title, organizer_id, start_at, end_at, meeting_mode, status, "
                + "dept_id, planned_attendee_count, actual_end_at) VALUES ('"
                + meetingId + "', " + TENANT_A + ", '十月复盘', 5001, '2026-10-10T10:00:00Z', "
                + "'2026-10-10T11:00:00Z', 'ONLINE', 'ENDED', 10, 2, '2026-10-10T11:30:00Z')");
        execute("INSERT INTO fenglin_collab.collab_meeting_minutes "
                + "(id, tenant_id, meeting_id, summary, status, published_at) VALUES ('" + minutesId + "', "
                + TENANT_A + ", '" + meetingId + "', '达成结论', 'PUBLISHED', now())");
        execute("INSERT INTO fenglin_collab.collab_meeting_checkin "
                + "(id, tenant_id, meeting_id, user_id, checkin_at) VALUES (9201, " + TENANT_A + ", '"
                + meetingId + "', 5002, '2026-10-10T10:03:00Z')");
        execute("INSERT INTO fenglin_collab.collab_meeting_action "
                + "(id, tenant_id, minutes_id, content, status) VALUES (9202, " + TENANT_A + ", '"
                + minutesId + "', '补充复盘结论', 'DONE')");

        JsonNode graph = read(get("/api/collab/v1/ona/graph", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(graph.get("summary").get("node_count").asInt()).isEqualTo(8);
        assertThat(graph.get("summary").get("edge_count").asInt()).isEqualTo(7);
        assertThat(graph.get("summary").get("density").asDouble()).isEqualTo(0.25);
        assertThat(graph.get("nodes").get(0).get("id").asLong()).isEqualTo(5001L);
        assertThat(graph.get("nodes").get(0).get("type").asText()).isEqualTo("USER");

        JsonNode metric = read(get("/api/collab/v1/ona/metrics?snapshotId=" + snapshotId
                + "&nodeType=USER&nodeId=5001", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(metric.get("key_connector").asBoolean()).isTrue();
        assertThat(metric.get("degree_centrality").asDouble()).isEqualTo(0.9);

        JsonNode connectors = read(get("/api/collab/v1/ona/key-connectors?snapshotId=" + snapshotId, TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(connectors.size()).isEqualTo(2);
        assertThat(connectors.get(0).get("node_id").asLong()).isEqualTo(5001L);
        assertThat(connectors.get(0).get("connections").asLong()).isEqualTo(2L);

        JsonNode snapshots = read(get("/api/collab/v1/ona/snapshots?periodType=MONTH", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(snapshots.get("total").asLong()).isEqualTo(1L);
        assertThat(snapshots.get("records").size()).isEqualTo(1);

        JsonNode efficiency = read(get("/api/collab/v1/ona/meeting-efficiency?periodKey=2026-10", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(efficiency.get("efficiency_score").asDouble()).isEqualTo(1.0);
        assertThat(efficiency.get("decision_rate").asDouble()).isEqualTo(1.0);
        assertThat(efficiency.get("on_time_rate").asDouble()).isEqualTo(1.0);
        assertThat(efficiency.get("action_completion_rate").asDouble()).isEqualTo(1.0);
        // 计划 2 人、实际签到 1 人，超额参会率 0；计划 60 分钟、实际 90 分钟，超时率 1
        assertThat(efficiency.get("over_staff_rate").asDouble()).isEqualTo(0.0);
        assertThat(efficiency.get("over_time_rate").asDouble()).isEqualTo(1.0);
        // 实际 90 分钟 × 2 人 / 60 × 默认 100 元/人时
        assertThat(efficiency.get("cost_estimate").asDouble()).isEqualTo(300.0);
        assertThat(efficiency.get("warnings").size()).isGreaterThanOrEqualTo(1);

        JsonNode deptEfficiency = read(get("/api/collab/v1/ona/meeting-efficiency?periodKey=2026-10&deptId=10",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(deptEfficiency.get("over_time_rate").asDouble()).isEqualTo(1.0);
        JsonNode otherDeptEfficiency = read(get("/api/collab/v1/ona/meeting-efficiency?periodKey=2026-10&deptId=99",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(otherDeptEfficiency.get("cost_estimate").asDouble()).isEqualTo(0.0);

        JsonNode deptNetwork = read(get("/api/collab/v1/ona/dept-network?level=DEPT", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(deptNetwork.get("dept_count").asInt()).isEqualTo(5);
        assertThat(deptNetwork.get("sample_sufficient").asBoolean()).isTrue();
        assertThat(deptNetwork.get("links").size()).isEqualTo(5);

        JsonNode self = read(get("/api/collab/v1/ona/self-profile", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data");
        assertThat(self.get("my_degree").asInt()).isEqualTo(2);
        assertThat(self.get("my_cross_dept_ratio").asDouble()).isEqualTo(0.5);
        assertThat(self.get("top_collaborators").size()).isEqualTo(2);
        assertThat(self.get("top_collaborators").get(0).get("user_id").asLong()).isEqualTo(5002L);

        JsonNode config = read(exchange(HttpMethod.PUT, "/api/collab/v1/admin/ona/config", TENANT_A,
                USER_OWNER, ALL_PERMISSIONS, Map.of("weight_im", 0.2, "weight_doc", 0.2, "weight_meeting", 0.2,
                        "weight_approval", 0.2, "weight_okr", 0.2, "anonymity_threshold", 5,
                        "key_connector_top_ratio", 0.05, "profile_visible_scope", "DEPT",
                        "cost_per_person_hour", 150))
                .getBody()).get("data");
        assertThat(config.get("anonymity_threshold").asInt()).isEqualTo(5);
        assertThat(config.get("cost_per_person_hour").asDouble()).isEqualTo(150.0);
        JsonNode configuredEfficiency = read(get("/api/collab/v1/ona/meeting-efficiency?periodKey=2026-10",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS).getBody()).get("data");
        assertThat(configuredEfficiency.get("cost_estimate").asDouble()).isEqualTo(450.0);
        assertThat(read(get("/api/collab/v1/admin/ona/config", TENANT_A, USER_OWNER, ALL_PERMISSIONS)
                .getBody()).get("data").get("profile_visible_scope").asText()).isEqualTo("DEPT");

        ResponseEntity<String> badWeights = exchange(HttpMethod.PUT, "/api/collab/v1/admin/ona/config",
                TENANT_A, USER_OWNER, ALL_PERMISSIONS, Map.of("weight_im", 0.6, "weight_doc", 0.6));
        assertThat(badWeights.getStatusCode().value()).isEqualTo(400);

        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_ONA_GRAPH_QUERIED".equals(event.eventType()));
        assertThat(AUDIT_EVENTS).anyMatch(event -> "COLLAB_ONA_CONFIG_UPDATED".equals(event.eventType()));
    }

    // ---------- helpers ----------

    private String time(int plusDays, int hour) {
        return OffsetDateTime.now(ZoneOffset.UTC).toLocalDate().plusDays(plusDays)
                .atTime(hour, 0).atOffset(ZoneOffset.UTC).toString();
    }

    private ResponseEntity<String> post(String path, long tenantId, long userId, String permissions, Object body) {
        return exchange(HttpMethod.POST, path, tenantId, userId, permissions, body);
    }

    private ResponseEntity<String> get(String path, long tenantId, long userId, String permissions) {
        return exchange(HttpMethod.GET, path, tenantId, userId, permissions, null);
    }

    private ResponseEntity<String> exchange(HttpMethod method, String path, long tenantId, long userId,
                                            String permissions, Object body) {
        return restTemplate.exchange(url(path), method,
                new HttpEntity<>(body == null ? null : write(body), headers(tenantId, userId, permissions)),
                String.class);
    }

    private HttpHeaders headers(long tenantId, long userId, String permission) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Tenant-Id", String.valueOf(tenantId));
        headers.set("X-User-Id", String.valueOf(userId));
        headers.set("X-Client-Type", "ADMIN");
        headers.set("X-Request-Id", "test-" + System.nanoTime());
        if (permission != null) {
            headers.set("X-Permissions", permission);
        }
        return headers;
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private String write(Object body) {
        try {
            return objectMapper.writeValueAsString(body == null ? Map.of() : body);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private JsonNode read(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception ex) {
            throw new IllegalStateException("响应不是合法 JSON: " + body, ex);
        }
    }

    private void execute(String sql) throws Exception {
        try (Connection connection = DriverManager.getConnection(JDBC_URL, "postgres", "");
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private String queryString(String sql) throws Exception {
        try (Connection connection = DriverManager.getConnection(JDBC_URL, "postgres", "");
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getString(1);
        }
    }
}
