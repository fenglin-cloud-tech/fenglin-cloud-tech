package com.fenglin.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import com.fenglin.search.service.SearchIndexTaskJob;
import com.sun.net.httpserver.HttpServer;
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

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 搜索中心集成测试：真实 PostgreSQL（含 RLS）+ 真实 Elasticsearch 8.11 容器。
 * 覆盖 901 统一检索（租户/密级过滤）、902 建议、903 索引任务、904 分析报表。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "fenglin.search.index-task-job-enabled=false",
                "fenglin.search.index-reconcile-enabled=false",
                "fenglin.search.es-uri=http://localhost:9200"
        })
class SearchIntegrationTest {

    private static final long TENANT_A = 7401L;
    private static final long TENANT_B = 7402L;
    private static final String QUERY_PERMISSION = "biz:search:query";
    private static final String MANAGE_PERMISSION = "platform:search:index:manage";
    private static final String DOMAIN_INDEX = "hub_hub";
    private static final String JDBC_URL;
    private static final List<AuditEvent> AUDIT_EVENTS = new CopyOnWriteArrayList<>();
    private static final HttpServer EXPORT_STUB;
    private static final long COMPARE_TENANT = 7409L;
    private static final ObjectMapper STUB_MAPPER = new ObjectMapper();
    /** AI-16：桩内保存的 ai_vector_index_meta.index_params 与最近一次写入请求。 */
    private static final Map<String, Object> STUB_META_PARAMS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Map<String, Object> STUB_LAST_META_POST = new HashMap<>();

    /**
     * PLAT-26 二期对比语料（本仓自造的、可复现的云智分块语料，非真实业务数据）。
     * 每行：[doc_id, title, content]。
     */
    private static final List<String[]> CORPUS = List.of(
            new String[]{"fin-travel", "差旅报销标准", "出差住宿费用上限每晚五百元，超标需审批。"},
            new String[]{"fin-claim", "费用报销流程", "费用发生后三十天内提交单据，经主管审批后由财务付款。"},
            new String[]{"fin-invoice", "发票与票据要求", "报销须提供合规发票，票据抬头必须与公司一致。"},
            new String[]{"hr-leave", "年假与休假规定", "员工每年可休年假五天，申请休假需提前提交。"},
            new String[]{"hr-salary", "薪资发放说明", "工资于每月十日发放，薪酬明细可在员工自助查询。"},
            new String[]{"it-deploy", "系统上线发布规范", "生产部署上线前需完成安全评审与回滚预案。"},
            new String[]{"proc-buy", "采购管理办法", "采购金额超五万需三家供应商比价，签订合同后执行。"},
            new String[]{"hr-attend", "考勤打卡制度", "员工每日上下班打卡，迟到早退按考勤规则处理。"},
            new String[]{"sec-data", "数据保密要求", "涉密数据不得外传，保密要求纳入合规培训。"}
    );

    /** 评测查询集：query 与相关文档使用同义表述，构造“关键词漏召回、向量能召回”的场景。 */
    private static final List<QueryCase> QUERY_CASES = List.of(
            new QueryCase("出行开支最高额度是多少", "fin-travel"),
            new QueryCase("带薪假期能休几天", "hr-leave"),
            new QueryCase("系统发布前要做什么审查", "it-deploy"),
            new QueryCase("购置物品要几家厂商对比价格", "proc-buy"),
            new QueryCase("费用凭据有什么要求", "fin-invoice"),
            new QueryCase("差旅报销标准", "fin-travel")
    );

    static {
        EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start();
        JDBC_URL = postgres.jdbcUrl();
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_hub")
                .defaultSchema("fenglin_hub")
                .locations("classpath:db/migration")
                .load()
                .migrate();
        EXPORT_STUB = startExportStub();
    }

    @SuppressWarnings("unchecked")
    private static HttpServer startExportStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/search-export", exchange -> {
                exchange.getRequestBody().readAllBytes();
                respond(exchange, exportBody());
            });
            server.createContext("/internal/vector-index-meta", exchange -> {
                if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                    byte[] raw = exchange.getRequestBody().readAllBytes();
                    Map<?, ?> body = STUB_MAPPER.readValue(raw, Map.class);
                    Object params = body.get("index_params");
                    if (params instanceof Map<?, ?> map) {
                        map.forEach((key, value) -> STUB_META_PARAMS.put(String.valueOf(key), value));
                    }
                    STUB_LAST_META_POST = (Map<String, Object>) body;
                    StringBuilder json = new StringBuilder("{\"code\":\"0\",\"message\":\"success\",\"data\":{")
                            .append("\"collection_name\":\"").append(body.get("collection_name"))
                            .append("\",\"vector_count\":").append(body.get("vector_count"))
                            .append(",\"index_params\":").append(STUB_MAPPER.writeValueAsString(STUB_META_PARAMS))
                            .append("}}");
                    respond(exchange, json.toString());
                } else {
                    boolean known = !STUB_META_PARAMS.isEmpty();
                    String data = known
                            ? "{\"collection_name\":\"hub_intelligence\",\"index_params\":"
                            + STUB_MAPPER.writeValueAsString(STUB_META_PARAMS) + "}"
                            : "null";
                    respond(exchange, "{\"code\":\"0\",\"message\":\"success\",\"data\":" + data + "}");
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("云智检索导出桩启动失败", ex);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String exportBody() {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < CORPUS.size(); i++) {
            if (i > 0) {
                items.append(",");
            }
            String[] row = CORPUS.get(i);
            items.append("{\"doc_id\":\"").append(row[0]).append("\",\"chunk_id\":").append(1000 + i)
                    .append(",\"title\":\"").append(row[1]).append("\",\"content\":\"").append(row[2])
                    .append("\",\"secret_level\":0,\"updated_at\":\"2026-11-08T00:00:0")
                    .append(i).append(".000000Z\"}");
        }
        return "{\"code\":\"0\",\"message\":\"success\",\"data\":{\"items\":[" + items
                + "],\"next_cursor\":null,\"next_updated_at\":null,\"has_more\":false}}";
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> JDBC_URL + (JDBC_URL.contains("?") ? "&" : "?") + "currentSchema=fenglin_hub");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE fl_app");
        registry.add("fenglin.search.intelligence-export-url",
                () -> "http://127.0.0.1:" + EXPORT_STUB.getAddress().getPort());
        // 默认用离线确定性向量跑对比；-Dfenglin.embedding.http=true 可切到真实外部 embedding 模型。
        final boolean httpEmbedding = Boolean.parseBoolean(
                System.getProperty("fenglin.embedding.http", "false"));
        registry.add("fenglin.search.embedding.provider", () -> httpEmbedding ? "http" : "local");
        registry.add("fenglin.search.embedding.endpoint", () -> System.getProperty(
                "fenglin.embedding.endpoint", "http://127.0.0.1:11434/v1/embeddings"));
        registry.add("fenglin.search.embedding.model", () -> System.getProperty(
                "fenglin.embedding.model", "bge-m3"));
        registry.add("fenglin.search.embedding.dimensions", () -> System.getProperty(
                "fenglin.embedding.dimensions", httpEmbedding ? "1024" : "256"));
        registry.add("fenglin.search.embedding.timeout-ms", () -> httpEmbedding ? "60000" : "3000");
    }

    @TestConfiguration
    static class RecordingAuditConfig {

        @Bean
        @Primary
        AuditSink recordingAuditSink() {
            return AUDIT_EVENTS::add;
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ElasticsearchClient client;

    @Autowired
    private SearchIndexTaskJob indexTaskJob;

    @Autowired
    private com.fenglin.search.service.SearchIndexReconcileJob reconcileJob;

    @BeforeEach
    void resetData() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        AUDIT_EVENTS.clear();
        STUB_META_PARAMS.clear();
        STUB_LAST_META_POST = new HashMap<>();
        try (Connection connection = DriverManager.getConnection(JDBC_URL, "postgres", "");
             Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE fenglin_hub.hub_search_index_task, fenglin_hub.hub_search_query_log");
        }
        deleteIndex(DOMAIN_INDEX);
        deleteIndex("hub_" + TENANT_A + "_crm_lead");
        // 索引任务物理名为 {prefix}_{indexName}（非租户维度），需一并清理，保证用例可重复执行
        deleteIndex("hub_crm_lead");
        deleteIndex("hub_intelligence");
        seedDocument("D1", TENANT_A, "差旅报销标准", "差旅报销制度与标准说明", 0, 200L);
        seedDocument("D2", TENANT_A, "差旅申请流程", "差旅申请流程指引", 2, 201L);
        seedDocument("D3", TENANT_B, "差旅报销标准", "差旅报销制度", 0, 200L);
        client.indices().refresh(r -> r.index(DOMAIN_INDEX));
    }

    @Test
    void searchesWithinTenantAndSecretLevel() {
        ResponseEntity<String> forbidden = query(TENANT_A, null, 0, "差旅报销");
        assertThat(forbidden.getStatusCode().value()).isEqualTo(403);

        JsonNode publicResult = read(query(TENANT_A, QUERY_PERMISSION, 0, "差旅报销").getBody()).get("data");
        JsonNode groups = publicResult.get("groups");
        assertThat(groups).hasSize(1);
        JsonNode hubGroup = findGroup(groups, "hub");
        assertThat(hubGroup.get("records")).hasSize(1);
        JsonNode record = hubGroup.get("records").get(0);
        assertThat(record.get("doc_id").asText()).isEqualTo("D1");
        assertThat(record.get("title").asText()).isEqualTo("差旅报销标准");
        assertThat(record.get("highlight").asText()).contains("<em>");
        assertThat(publicResult.get("latency_ms").asLong()).isGreaterThanOrEqualTo(0);

        JsonNode secretResult = read(query(TENANT_A, QUERY_PERMISSION, 2, "差旅报销").getBody()).get("data");
        assertThat(findGroup(secretResult.get("groups"), "hub").get("records")).hasSize(2);

        JsonNode otherTenant = read(query(TENANT_B, QUERY_PERMISSION, 0, "差旅报销").getBody()).get("data");
        assertThat(findGroup(otherTenant.get("groups"), "hub").get("records")).hasSize(1);
        assertThat(findGroup(otherTenant.get("groups"), "hub").get("records").get(0).get("doc_id").asText())
                .isEqualTo("D3");
    }

    @Test
    void filtersByKnowledgeBaseScopeInEsFallback() {
        JsonNode kb200 = read(query(TENANT_A, QUERY_PERMISSION, 2, "差旅报销", List.of(200L)).getBody())
                .get("data");
        JsonNode records200 = findGroup(kb200.get("groups"), "hub").get("records");
        assertThat(records200).hasSize(1);
        assertThat(records200.get(0).get("doc_id").asText()).isEqualTo("D1");

        JsonNode kb201 = read(query(TENANT_A, QUERY_PERMISSION, 2, "差旅报销", List.of(201L)).getBody())
                .get("data");
        JsonNode records201 = findGroup(kb201.get("groups"), "hub").get("records");
        assertThat(records201).hasSize(1);
        assertThat(records201.get(0).get("doc_id").asText()).isEqualTo("D2");

        JsonNode both = read(query(TENANT_A, QUERY_PERMISSION, 2, "差旅报销", List.of(200L, 201L)).getBody())
                .get("data");
        assertThat(findGroup(both.get("groups"), "hub").get("records")).hasSize(2);
    }

    @Test
    void suggestsTitlesWithinSecretLevel() {
        JsonNode data = read(suggest(TENANT_A, "差旅").getBody()).get("data");
        assertThat(data.get("suggestions")).hasSize(1);
        assertThat(data.get("suggestions").get(0).asText()).isEqualTo("差旅报销标准");

        JsonNode deep = read(suggestWithLevel(TENANT_A, "差旅", 2).getBody()).get("data");
        assertThat(deep.get("suggestions")).hasSize(2);
    }

    @Test
    void createsIndexTaskIdempotentlyAndExecutes() {
        ResponseEntity<String> missing = createIndexTask(TENANT_A, "crm_lead", "INCREMENTAL");
        assertThat(missing.getStatusCode().value()).isEqualTo(404);
        assertThat(read(missing.getBody()).get("message").asText()).contains("0008001");

        ResponseEntity<String> created = createIndexTask(TENANT_A, "crm_lead", "FULL");
        assertThat(created.getStatusCode().value()).isEqualTo(200);
        JsonNode first = read(created.getBody()).get("data");
        assertThat(first.get("status").asText()).isEqualTo("PENDING");
        long taskId = first.get("task_id").asLong();

        JsonNode duplicated = read(createIndexTask(TENANT_A, "crm_lead", "FULL").getBody()).get("data");
        assertThat(duplicated.get("task_id").asLong()).isEqualTo(taskId);

        assertThat(indexTaskJob.runOnce()).isEqualTo(1);

        JsonNode task = read(get("/api/hub/v1/admin/search/index-tasks/" + taskId,
                TENANT_A, MANAGE_PERMISSION).getBody()).get("data");
        assertThat(task.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(task.get("doc_count").asLong()).isZero();

        ResponseEntity<String> otherTenant = get("/api/hub/v1/admin/search/index-tasks/" + taskId,
                TENANT_B, MANAGE_PERMISSION);
        assertThat(otherTenant.getStatusCode().value()).isEqualTo(404);

        assertThat(AUDIT_EVENTS)
                .anyMatch(event -> "SEARCH_INDEX_TASK_CREATED".equals(event.eventType())
                        && event.tenantId() == TENANT_A);
    }

    @Test
    void reportsHotAndZeroResultKeywords() {
        query(TENANT_A, QUERY_PERMISSION, 0, "差旅报销");
        query(TENANT_A, QUERY_PERMISSION, 0, "不存在的词");

        JsonNode hot = read(get("/api/hub/v1/admin/search/analytics?type=HOT", TENANT_A, MANAGE_PERMISSION)
                .getBody()).get("data");
        assertThat(hot.get("type").asText()).isEqualTo("HOT");
        assertThat(hot.get("items")).hasSize(2);

        JsonNode zero = read(get("/api/hub/v1/admin/search/analytics?type=ZERO_RESULT", TENANT_A, MANAGE_PERMISSION)
                .getBody()).get("data");
        assertThat(zero.get("items")).hasSize(1);
        assertThat(zero.get("items").get(0).get("keyword").asText()).isEqualTo("不存在的词");

        assertThat(read(get("/api/hub/v1/admin/search/analytics?type=HOT", TENANT_B, MANAGE_PERMISSION)
                .getBody()).get("data").get("items")).isEmpty();
    }

    @Test
    void comparesKeywordVersusHybridOnReproducibleCorpus() {
        ResponseEntity<String> created = createIndexTask(COMPARE_TENANT, "intelligence", "FULL");
        assertThat(created.getStatusCode().value()).isEqualTo(200);
        long taskId = read(created.getBody()).get("data").get("task_id").asLong();

        assertThat(indexTaskJob.runOnce()).isGreaterThanOrEqualTo(1);

        JsonNode task = read(get("/api/hub/v1/admin/search/index-tasks/" + taskId,
                COMPARE_TENANT, MANAGE_PERMISSION).getBody()).get("data");
        assertThat(task.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(task.get("doc_count").asLong()).isEqualTo(CORPUS.size());

        int bm25Hit1 = 0;
        int hybridHit1 = 0;
        int bm25Hit3 = 0;
        int hybridHit3 = 0;
        double bm25Mrr = 0d;
        double hybridMrr = 0d;
        StringBuilder table = new StringBuilder("\n[PLAT-26 二期] 纯关键词 vs hybrid 命中对比\n")
                .append(String.format("%-24s %-12s %-8s %-8s%n", "query", "relevant", "BM25", "HYBRID"));

        for (QueryCase queryCase : QUERY_CASES) {
            List<String> bm25 = queryDocIds(COMPARE_TENANT, "BM25", queryCase.query());
            List<String> hybrid = queryDocIds(COMPARE_TENANT, "HYBRID", queryCase.query());
            int bm25Rank = rankOf(bm25, queryCase.relevant());
            int hybridRank = rankOf(hybrid, queryCase.relevant());
            bm25Mrr += reciprocal(bm25Rank);
            hybridMrr += reciprocal(hybridRank);
            if (bm25Rank == 1) {
                bm25Hit1++;
            }
            if (hybridRank == 1) {
                hybridHit1++;
            }
            if (bm25Rank >= 1 && bm25Rank <= 3) {
                bm25Hit3++;
            }
            if (hybridRank >= 1 && hybridRank <= 3) {
                hybridHit3++;
            }
            table.append(String.format("%-24s %-12s %-8s %-8s%n", queryCase.query(),
                    queryCase.relevant(), rankText(bm25Rank), rankText(hybridRank)));
        }
        int total = QUERY_CASES.size();
        table.append(String.format("Hit@1: BM25=%d/%d, HYBRID=%d/%d%n", bm25Hit1, total, hybridHit1, total));
        table.append(String.format("Hit@3: BM25=%d/%d, HYBRID=%d/%d%n", bm25Hit3, total, hybridHit3, total));
        table.append(String.format("MRR@10: BM25=%.4f, HYBRID=%.4f%n", bm25Mrr / total, hybridMrr / total));
        System.out.println(table);

        boolean httpEmbedding = Boolean.parseBoolean(System.getProperty("fenglin.embedding.http", "false"));
        if (!httpEmbedding) {
            // 离线确定性向量基线：同义改写场景应显著优于纯关键词
            assertThat(hybridMrr).isGreaterThan(bm25Mrr);
            assertThat(hybridHit3).isGreaterThanOrEqualTo(bm25Hit3);
        } else {
            assertThat(hybridMrr).isGreaterThan(0d);
        }
    }

    @Test
    void incrementallyUpdatesIntelligenceIndexAndPersistsCursor() {
        long fullTaskId = read(createIndexTask(COMPARE_TENANT, "intelligence", "FULL").getBody())
                .get("data").get("task_id").asLong();
        assertThat(indexTaskJob.runOnce()).isGreaterThanOrEqualTo(1);
        JsonNode full = read(get("/api/hub/v1/admin/search/index-tasks/" + fullTaskId,
                COMPARE_TENANT, MANAGE_PERMISSION).getBody()).get("data");
        assertThat(full.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(STUB_META_PARAMS.get("cursor_id")).isNotNull();
        STUB_LAST_META_POST = new HashMap<>();

        ResponseEntity<String> created = createIndexTask(COMPARE_TENANT, "intelligence", "INCREMENTAL");
        assertThat(created.getStatusCode().value()).isEqualTo(200);
        long taskId = read(created.getBody()).get("data").get("task_id").asLong();
        assertThat(indexTaskJob.runOnce()).isGreaterThanOrEqualTo(1);

        JsonNode task = read(get("/api/hub/v1/admin/search/index-tasks/" + taskId,
                COMPARE_TENANT, MANAGE_PERMISSION).getBody()).get("data");
        assertThat(task.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(task.get("doc_count").asLong()).isEqualTo(CORPUS.size());

        Map<?, ?> params = (Map<?, ?>) STUB_LAST_META_POST.get("index_params");
        assertThat(params.get("last_mode")).isEqualTo("INCREMENTAL");
        assertThat(((Number) params.get("changed_docs")).intValue()).isEqualTo(CORPUS.size());
        assertThat(((Number) params.get("cursor_id")).longValue()).isEqualTo(1008L);
        assertThat(params.get("cursor_updated_at")).isEqualTo("2026-11-08T00:00:08.000000Z");
    }

    @Test
    void reconcileRemovesStaleVectorDocuments() throws Exception {
        long taskId = read(createIndexTask(COMPARE_TENANT, "intelligence", "FULL").getBody())
                .get("data").get("task_id").asLong();
        assertThat(indexTaskJob.runOnce()).isGreaterThanOrEqualTo(1);
        JsonNode task = read(get("/api/hub/v1/admin/search/index-tasks/" + taskId,
                COMPARE_TENANT, MANAGE_PERMISSION).getBody()).get("data");
        assertThat(task.get("status").asText()).isEqualTo("SUCCEEDED");

        Map<String, Object> stale = new HashMap<>();
        stale.put("doc_id", "stale-doc");
        stale.put("tenant_id", COMPARE_TENANT);
        stale.put("title", "已软删除文档");
        stale.put("content", "源端已删除，索引仍需存在直到对账");
        stale.put("secret_level", 0);
        client.index(i -> i.index("hub_intelligence").id("stale-doc").document(stale));
        client.indices().refresh(r -> r.index("hub_intelligence"));

        assertThat(reconcileJob.runOnce()).isGreaterThanOrEqualTo(1);
        assertThat(client.exists(e -> e.index("hub_intelligence").id("stale-doc")).value()).isFalse();
        assertThat(client.exists(e -> e.index("hub_intelligence").id("fin-travel")).value()).isTrue();
        assertThat(STUB_META_PARAMS.get("last_mode")).isEqualTo("RECONCILE");
    }

    private List<String> queryDocIds(long tenantId, String mode, String keyword) {
        Map<String, Object> body = new HashMap<>();
        body.put("query", keyword);
        body.put("domains", List.of("intelligence"));
        body.put("mode", mode);
        body.put("page", 1);
        body.put("size", 10);
        ResponseEntity<String> response = restTemplate.exchange(
                "http://localhost:" + port + "/api/hub/v1/search/query",
                HttpMethod.POST, new HttpEntity<>(body, headers(tenantId, QUERY_PERMISSION, 0)), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        List<String> ids = new ArrayList<>();
        for (JsonNode group : read(response.getBody()).get("data").get("groups")) {
            if ("intelligence".equals(group.get("domain").asText())) {
                for (JsonNode record : group.get("records")) {
                    ids.add(record.get("doc_id").asText());
                }
            }
        }
        return ids;
    }

    private static int rankOf(List<String> ids, String docId) {
        int index = ids.indexOf(docId);
        return index < 0 ? 0 : index + 1;
    }

    private static double reciprocal(int rank) {
        return rank <= 0 ? 0d : 1d / rank;
    }

    private static String rankText(int rank) {
        return rank <= 0 ? "miss" : String.valueOf(rank);
    }

    private record QueryCase(String query, String relevant) {
    }

    // ---------- helpers ----------

    private void seedDocument(String docId, long tenantId, String title, String content, int secretLevel,
                              long knowledgeBaseId) throws Exception {
        Map<String, Object> document = new HashMap<>();
        document.put("doc_id", docId);
        document.put("tenant_id", tenantId);
        document.put("knowledge_base_id", knowledgeBaseId);
        document.put("title", title);
        document.put("content", content);
        document.put("secret_level", secretLevel);
        document.put("updated_at", "2026-11-08T00:00:00Z");
        client.index(i -> i.index(DOMAIN_INDEX).id(docId).document(document));
    }

    private void deleteIndex(String index) throws Exception {
        client.indices().delete(d -> d.index(index).ignoreUnavailable(true));
    }

    private ResponseEntity<String> query(long tenantId, String permission, int secretLevel, String keyword) {
        return query(tenantId, permission, secretLevel, keyword, null);
    }

    private ResponseEntity<String> query(long tenantId, String permission, int secretLevel, String keyword,
                                         List<Long> kbIds) {
        Map<String, Object> body = new HashMap<>();
        body.put("query", keyword);
        body.put("domains", List.of("hub"));
        body.put("mode", "HYBRID");
        body.put("page", 1);
        body.put("size", 10);
        if (kbIds != null) {
            body.put("kb_ids", kbIds);
        }
        return restTemplate.exchange("http://localhost:" + port + "/api/hub/v1/search/query",
                HttpMethod.POST, new HttpEntity<>(body, headers(tenantId, permission, secretLevel)), String.class);
    }

    private ResponseEntity<String> suggest(long tenantId, String keyword) {
        return suggestWithLevel(tenantId, keyword, 0);
    }

    private ResponseEntity<String> suggestWithLevel(long tenantId, String keyword, int secretLevel) {
        return restTemplate.exchange("http://localhost:" + port + "/api/hub/v1/search/suggest?q=" + keyword,
                HttpMethod.GET, new HttpEntity<>(headers(tenantId, null, secretLevel)), String.class);
    }

    private ResponseEntity<String> createIndexTask(long tenantId, String indexName, String taskType) {
        Map<String, Object> body = new HashMap<>();
        body.put("index_name", indexName);
        body.put("task_type", taskType);
        return restTemplate.exchange("http://localhost:" + port + "/api/hub/v1/admin/search/index-tasks",
                HttpMethod.POST, new HttpEntity<>(body, headers(tenantId, MANAGE_PERMISSION, 0)), String.class);
    }

    private ResponseEntity<String> get(String path, long tenantId, String permission) {
        return restTemplate.exchange("http://localhost:" + port + path, HttpMethod.GET,
                new HttpEntity<>(headers(tenantId, permission, 0)), String.class);
    }

    private HttpHeaders headers(long tenantId, String permission, int secretLevel) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Tenant-Id", String.valueOf(tenantId));
        headers.set("X-User-Id", "2001");
        headers.set("X-Secret-Level", String.valueOf(secretLevel));
        if (permission != null) {
            headers.set("X-Permissions", permission);
        }
        return headers;
    }

    private JsonNode findGroup(JsonNode groups, String domain) {
        for (JsonNode group : groups) {
            if (domain.equals(group.get("domain").asText())) {
                return group;
            }
        }
        throw new IllegalStateException("未找到检索域: " + domain);
    }

    private JsonNode read(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException("响应不是合法 JSON: " + body, e);
        }
    }
}
