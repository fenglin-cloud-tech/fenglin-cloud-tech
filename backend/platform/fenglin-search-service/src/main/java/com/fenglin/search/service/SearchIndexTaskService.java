package com.fenglin.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.cat.IndicesResponse;
import co.elastic.clients.json.JsonData;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.audit.AuditEvent;
import com.fenglin.common.audit.AuditSink;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.search.config.SearchEmbeddingProperties;
import com.fenglin.search.embedding.EmbeddingProvider;
import com.fenglin.search.mapper.SearchIndexTaskMapper;
import com.fenglin.search.web.dto.IndexSummaryView;
import com.fenglin.search.web.dto.IndexTaskRequest;
import com.fenglin.search.web.dto.IndexTaskView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * HUB-API-903 索引任务：创建 PENDING 任务、异步建/刷新索引并统计文档数。
 */
@Service
public class SearchIndexTaskService {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexTaskService.class);
    private static final Pattern INDEX_NAME = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    /** AI-16：云智域增量索引用 (updated_at, id) 游标，并把版本写入 ai_vector_index_meta。 */
    private static final String DOMAIN_INTELLIGENCE = "intelligence";

    private final ElasticsearchClient client;
    private final SearchIndexTaskMapper taskMapper;
    private final AuditSink auditSink;
    private final TransactionTemplate transactionTemplate;
    private final DataSource dataSource;
    private final String indexPrefix;
    /** PLAT-26：各业务域内部导出基址（一期云服，二期云智）。 */
    private final String serviceExportUrl;
    private final String intelligenceExportUrl;
    private final EmbeddingProvider embeddingProvider;
    private final SearchEmbeddingProperties embeddingProperties;
    private final IndexVectorGuard vectorGuard;
    private final VectorIndexMetaClient vectorIndexMeta;
    private final RestClient restClient = RestClient.create();

    public SearchIndexTaskService(ElasticsearchClient client,
                                  SearchIndexTaskMapper taskMapper,
                                  AuditSink auditSink,
                                  PlatformTransactionManager transactionManager,
                                  DataSource dataSource,
                                  EmbeddingProvider embeddingProvider,
                                  SearchEmbeddingProperties embeddingProperties,
                                  IndexVectorGuard vectorGuard,
                                  VectorIndexMetaClient vectorIndexMeta,
                                  @Value("${fenglin.search.index-prefix:hub}") String indexPrefix,
                                  @Value("${fenglin.search.service-export-url:http://localhost:18100}") String serviceExportUrl,
                                  @Value("${fenglin.search.intelligence-export-url:http://localhost:18102}") String intelligenceExportUrl) {
        this.client = client;
        this.taskMapper = taskMapper;
        this.auditSink = auditSink;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.dataSource = dataSource;
        this.embeddingProvider = embeddingProvider;
        this.embeddingProperties = embeddingProperties;
        this.vectorGuard = vectorGuard;
        this.vectorIndexMeta = vectorIndexMeta;
        this.indexPrefix = indexPrefix;
        this.serviceExportUrl = stripSlash(serviceExportUrl);
        this.intelligenceExportUrl = stripSlash(intelligenceExportUrl);
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @Transactional
    public IndexTaskView create(IndexTaskRequest request, Long operatorId) {
        String indexName = normalizeIndexName(request.indexName());
        String taskType = normalizeTaskType(request.taskType());
        long tenantId = TenantContext.requireTenantId();

        if ("INCREMENTAL".equals(taskType)) {
            if (!indexExists(physicalIndex(indexName))) {
                throw new BizException(CommonErrorCode.NOT_FOUND, "0008001 索引不存在: " + indexName);
            }
            // AI-17：维度/模型不一致时拒绝增量写入，提示走 FULL 重建
            vectorGuard.assertWritable(indexName);
        }
        Map<String, Object> active = taskMapper.findActiveTask(tenantId, indexName, taskType);
        if (active != null) {
            return toView(active);
        }
        long id = IdWorker.getId();
        taskMapper.insert(id, tenantId, indexName, taskType, operatorId);
        auditSink.publish(new AuditEvent(UUID.randomUUID().toString(), "SEARCH_INDEX_TASK_CREATED",
                "search", "CREATE", "LOW", tenantId, operatorId, "ADMIN", null,
                "SEARCH_INDEX_TASK", String.valueOf(id), Instant.now()));
        return toView(taskMapper.findById(tenantId, id));
    }

    /**
     * 索引治理：列出平台前缀下的全部物理索引，并还原为任务使用的逻辑索引名。
     */
    public List<IndexSummaryView> listIndices() {
        try {
            IndicesResponse response = client.cat().indices(c -> c.index(indexPrefix + "_*"));
            return response.valueBody().stream()
                    .map(row -> new IndexSummaryView(stripIndexPrefix(row.index()), row.index(),
                            row.health(), row.status(), parseNullableLong(row.docsCount()),
                            row.storeSize(), row.creationDateString()))
                    .sorted((a, b) -> a.indexName().compareTo(b.indexName()))
                    .toList();
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "检索引擎不可用: " + ex.getMessage());
        }
    }

    /**
     * 删除物理索引；只允许删除平台前缀下的索引，避免误删 ES 其他业务索引。
     */
    @Transactional
    public Map<String, Object> deleteIndex(String indexName, Long operatorId) {
        String normalized = normalizeIndexName(indexName);
        String physical = physicalIndex(normalized);
        if (!indexExists(physical)) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "0008001 索引不存在: " + normalized);
        }
        try {
            client.indices().delete(d -> d.index(physical));
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "删除索引失败: " + ex.getMessage());
        }
        long tenantId = TenantContext.requireTenantId();
        auditSink.publish(new AuditEvent(UUID.randomUUID().toString(), "SEARCH_INDEX_DELETED",
                "search", "DELETE", "HIGH", tenantId, operatorId, "ADMIN", null,
                "SEARCH_INDEX", normalized, Instant.now()));
        return Map.of("index_name", normalized, "physical_name", physical, "deleted", true);
    }

    /**
     * 全量重建：FULL 任务会删旧索引、按当前 mapping 重建并重新灌数。
     */
    @Transactional
    public IndexTaskView rebuild(String indexName, Long operatorId) {
        return create(new IndexTaskRequest(indexName, "FULL"), operatorId);
    }

    private String stripIndexPrefix(String physical) {
        String prefix = indexPrefix + "_";
        return physical != null && physical.startsWith(prefix) ? physical.substring(prefix.length()) : physical;
    }

    private Long parseNullableLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public IndexTaskView get(long taskId) {
        Map<String, Object> row = taskMapper.findById(TenantContext.requireTenantId(), taskId);
        if (row == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "索引任务不存在: " + taskId);
        }
        return toView(row);
    }

    /**
     * 由轮询任务执行：FULL 建索引（不存在时）/INCREMENTAL 仅刷新，最后统计文档数。
     */
    public void process(long taskId, long tenantId) {
        TenantContext.set(tenantId, null, "SYSTEM", null, false);
        try {
            Integer started = transactionTemplate.execute(status -> taskMapper.markRunning(taskId));
            if (started == null || started == 0) {
                return;
            }
            try {
                Map<String, Object> task = transactionTemplate.execute(status ->
                        taskMapper.findById(tenantId, taskId));
                if (task == null) {
                    return;
                }
                String indexName = (String) task.get("index_name");
                String physical = physicalIndex(indexName);
                String taskType = (String) task.get("task_type");
                IngestResult result = null;
                if ("FULL".equals(taskType)) {
                    ensureIndex(physical);
                    List<Map<String, Object>> docs = ingest(physical, indexName, tenantId);
                    if (DOMAIN_INTELLIGENCE.equals(indexName)) {
                        result = new IngestResult(docs.size(), cursorOf(docs, VectorIndexMetaClient.Cursor.EMPTY));
                    }
                } else {
                    // AI-17：执行前再校验一次，避免创建后配置变化导致写入错误维度
                    vectorGuard.assertWritable(indexName);
                    if (DOMAIN_INTELLIGENCE.equals(indexName)) {
                        result = incremental(physical, indexName, tenantId);
                    }
                }
                client.indices().refresh(r -> r.index(physical));
                long count = client.count(c -> c.index(physical)).count();
                if (result != null) {
                    writeMeta(tenantId, physical, taskType, result, count);
                }
                long finalCount = count;
                transactionTemplate.executeWithoutResult(status -> taskMapper.markSucceeded(taskId, finalCount));
            } catch (IOException | RuntimeException ex) {
                log.error("索引任务执行失败：taskId={} tenant={}", taskId, tenantId, ex);
                safeMarkFailed(taskId, ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            }
        } finally {
            TenantContext.clear();
        }
    }

    private void ensureIndex(String index) throws IOException {
        // FULL 视为重建：旧 mapping 无法原地修改，先删后建，保证中文分词生效
        if (client.indices().exists(e -> e.index(index)).value()) {
            client.indices().delete(d -> d.index(index));
        }
        int dimensions = Math.max(embeddingProperties.getDimensions(), 1);
        boolean withVector = embeddingProvider.isEnabled();
        client.indices().create(c -> {
            c.index(index).mappings(m -> {
                m.properties("doc_id", p -> p.keyword(k -> k))
                        .properties("tenant_id", p -> p.long_(l -> l))
                        // B19：知识库维度过滤，供 AI 混合检索按 kb_ids 收敛范围
                        .properties("knowledge_base_id", p -> p.long_(l -> l))
                        .properties("title", p -> p.text(t -> t.analyzer("cjk")))
                        .properties("content", p -> p.text(t -> t.analyzer("cjk")))
                        .properties("secret_level", p -> p.integer(i -> i))
                        .properties("updated_at", p -> p.date(d -> d));
                // PLAT-26 二期：向量字段，维度必须与 embedding 提供方一致
                if (withVector) {
                    // AI-17：把模型标识写进 _meta，供后续增量任务校验“换模型”场景
                    m.meta(Map.of(
                            IndexVectorGuard.META_MODEL, JsonData.of(embeddingProperties.getModel()),
                            IndexVectorGuard.META_DIMENSIONS, JsonData.of(dimensions),
                            IndexVectorGuard.META_PROVIDER, JsonData.of(embeddingProperties.getProvider())));
                    m.properties("embedding", p -> p.denseVector(d -> d
                            .dims(dimensions)
                            .index(true)
                            .similarity("cosine")));
                }
                return m;
            });
            return c;
        });
    }

    private void safeMarkFailed(long taskId, String message) {
        String trimmed = message.length() > 500 ? message.substring(0, 500) : message;
        try {
            transactionTemplate.executeWithoutResult(status -> taskMapper.markFailed(taskId, trimmed));
        } catch (RuntimeException ex) {
            log.error("索引任务失败状态回写失败：taskId={}", taskId, ex);
        }
    }

    private boolean indexExists(String index) {
        try {
            return client.indices().exists(e -> e.index(index)).value();
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "检索引擎不可用: " + ex.getMessage());
        }
    }

    private String physicalIndex(String indexName) {
        return indexPrefix + "_" + indexName;
    }

    /**
     * FULL 任务灌数：先清掉该租户旧文档，再按域写入 {@code hub_<domain>}。
     * hub 域同库直读；service 域经云服内部导出拉取（一期）；
     * intelligence 域经云智内部导出拉取（二期）。
     */
    private List<Map<String, Object>> ingest(String index, String indexName, long tenantId) throws IOException {
        List<Map<String, Object>> docs;
        if ("hub".equals(indexName)) {
            docs = loadHubUsers(tenantId);
        } else if ("service".equals(indexName)) {
            docs = loadServiceDocs(tenantId);
        } else if (DOMAIN_INTELLIGENCE.equals(indexName)) {
            docs = fetchExportDocs(intelligenceExportUrl, null, tenantId, "云智检索导出");
        } else {
            log.info("索引 {} 暂无接入数据源，跳过灌数", index);
            return List.of();
        }
        attachEmbeddings(indexName, docs);
        client.deleteByQuery(d -> d.index(index)
                .query(q -> q.term(t -> t.field("tenant_id").value(tenantId))));
        for (Map<String, Object> doc : docs) {
            indexDoc(index, tenantId, doc);
        }
        log.info("索引 {} 灌入 {} 条文档", index, docs.size());
        return docs;
    }

    /**
     * AI-16：按 ai_vector_index_meta 中的 (updated_at, id) 游标拉取云智变更分块并逐条 upsert。
     * 首次增量且无元数据时按全量种子处理；软删除分块不在增量范围，由定期对账清理。
     */
    private IngestResult incremental(String index, String indexName, long tenantId) throws IOException {
        VectorIndexMetaClient.Cursor cursor = vectorIndexMeta.cursor(tenantId, index);
        List<Map<String, Object>> docs = cursor.present()
                ? fetchExportDocsIncremental(intelligenceExportUrl, tenantId, cursor.updatedAt(), cursor.id())
                : fetchExportDocs(intelligenceExportUrl, null, tenantId, "云智检索导出");
        if (docs.isEmpty()) {
            log.info("索引 {} 增量无变更，游标保持 {} / {}", index, cursor.updatedAt(), cursor.id());
            return new IngestResult(0, cursor);
        }
        attachEmbeddings(indexName, docs);
        for (Map<String, Object> doc : docs) {
            indexDoc(index, tenantId, doc);
        }
        VectorIndexMetaClient.Cursor next = cursorOf(docs, cursor);
        log.info("索引 {} 增量写入 {} 条文档，游标推进到 {} / {}", index, docs.size(), next.updatedAt(), next.id());
        return new IngestResult(docs.size(), next);
    }

    private void indexDoc(String index, long tenantId, Map<String, Object> doc) throws IOException {
        Map<String, Object> source = new HashMap<>(doc);
        // chunk_id 只用于增量游标，不写入检索索引
        source.remove("chunk_id");
        source.put("tenant_id", tenantId);
        if (source.get("updated_at") == null) {
            source.put("updated_at", Instant.now().toString());
        }
        source.putIfAbsent("secret_level", 0);
        client.index(i -> i.index(index).id(String.valueOf(source.get("doc_id"))).document(source));
    }

    private VectorIndexMetaClient.Cursor cursorOf(List<Map<String, Object>> docs,
                                                  VectorIndexMetaClient.Cursor fallback) {
        VectorIndexMetaClient.Cursor best = fallback == null ? VectorIndexMetaClient.Cursor.EMPTY : fallback;
        for (Map<String, Object> doc : docs) {
            Object updatedAt = doc.get("updated_at");
            if (updatedAt == null) {
                continue;
            }
            String value = String.valueOf(updatedAt);
            long id = parseLong(doc.get("chunk_id"));
            if (best.updatedAt() == null || value.compareTo(best.updatedAt()) > 0
                    || (value.equals(best.updatedAt()) && id > best.id())) {
                best = new VectorIndexMetaClient.Cursor(value, id);
            }
        }
        return best;
    }

    private long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private void writeMeta(long tenantId, String collection, String mode, IngestResult result, long vectorCount) {
        Map<String, Object> params = new HashMap<>();
        params.put("last_mode", mode);
        params.put("changed_docs", result.changed());
        if (result.cursor() != null && result.cursor().present()) {
            params.put("cursor_updated_at", result.cursor().updatedAt());
            params.put("cursor_id", result.cursor().id());
        }
        vectorIndexMeta.upsert(tenantId, collection, vectorCount, "READY", params);
        log.info("AI-16 向量索引元数据已更新：collection={} mode={} changed={} vector_count={}",
                collection, mode, result.changed(), vectorCount);
    }

    private record IngestResult(int changed, VectorIndexMetaClient.Cursor cursor) {
    }

    /**
     * PLAT-26 二期：为目标域文档生成向量并写入 source。
     * 向量化失败只记 WARN，文档仍按关键词入库（检索侧随后自动降级）。
     */
    private void attachEmbeddings(String indexName, List<Map<String, Object>> docs) {
        if (docs.isEmpty() || !embeddingProvider.isEnabled()
                || !embeddingProperties.indexesDomain(indexName)) {
            return;
        }
        List<String> texts = new ArrayList<>(docs.size());
        for (Map<String, Object> doc : docs) {
            texts.add(truncate(textOf(doc), embeddingProperties.getMaxChars()));
        }
        List<float[]> vectors = embeddingProvider.embed(texts);
        if (vectors.size() != docs.size()) {
            log.warn("向量化不可用，索引 {} 本轮仅写关键词（{} 条）", indexName, docs.size());
            return;
        }
        int maxChars = embeddingProperties.getMaxChars();
        for (int i = 0; i < docs.size(); i++) {
            docs.get(i).put("embedding", toFloatList(vectors.get(i)));
        }
        log.info("索引 {} 写入 {} 条向量（维度 {}，单条上限 {} 字符）",
                indexName, docs.size(), embeddingProvider.dimensions(), maxChars);
    }

    private String textOf(Map<String, Object> doc) {
        Object title = doc.get("title");
        Object content = doc.get("content");
        return (title == null ? "" : String.valueOf(title)) + "\n"
                + (content == null ? "" : String.valueOf(content));
    }

    private String truncate(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        int limit = Math.max(maxChars, 1);
        return text.length() <= limit ? text : text.substring(0, limit);
    }

    private List<Float> toFloatList(float[] vector) {
        List<Float> values = new ArrayList<>(vector.length);
        for (float value : vector) {
            values.add(value);
        }
        return values;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> loadServiceDocs(long tenantId) {
        List<Map<String, Object>> docs = new ArrayList<>();
        docs.addAll(fetchServiceDocs(tenantId, "catalog"));
        docs.addAll(fetchServiceDocs(tenantId, "kb"));
        return docs;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchServiceDocs(long tenantId, String type) {
        return fetchExportDocs(serviceExportUrl, type, tenantId, "云服检索导出 " + type);
    }

    /** 按业务域内部导出接口拉全量，游标分页；type 为 null 时不带 type 参数（云智）。 */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchExportDocs(String baseUrl, String type, long tenantId, String label) {
        List<Map<String, Object>> docs = new ArrayList<>();
        Long cursor = null;
        for (int page = 0; page < 100; page++) {
            String uri = baseUrl + "/internal/search-export?limit=200"
                    + (type == null ? "" : "&type=" + type)
                    + (cursor == null ? "" : "&cursor=" + cursor);
            Map<String, Object> body;
            try {
                body = restClient.get().uri(uri)
                        .header("X-Tenant-Id", String.valueOf(tenantId))
                        .header("X-Client-Type", "SYSTEM")
                        .retrieve()
                        .body(Map.class);
            } catch (RuntimeException ex) {
                throw new IllegalStateException(label + "失败: " + ex.getMessage(), ex);
            }
            Map<String, Object> data = body == null ? null : (Map<String, Object>) body.get("data");
            if (data == null) {
                break;
            }
            Object items = data.get("items");
            if (items instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        docs.add((Map<String, Object>) map);
                    }
                }
            }
            if (!Boolean.TRUE.equals(data.get("has_more")) || data.get("next_cursor") == null) {
                break;
            }
            cursor = parseLong(data.get("next_cursor"));
        }
        log.info("{} 拉取 {} 条", label, docs.size());
        return docs;
    }

    /** AI-16：按 (updated_at, id) 复合游标增量拉取云智导出，游标随每页响应推进。 */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchExportDocsIncremental(String baseUrl, long tenantId,
                                                                 String afterUpdatedAt, long afterId) {
        List<Map<String, Object>> docs = new ArrayList<>();
        String cursorUpdatedAt = afterUpdatedAt;
        long cursorId = afterId;
        for (int page = 0; page < 100; page++) {
            // ISO-8601 的 ':' 在 query 中合法，直接传递避免 RestClient 二次编码
            String uri = baseUrl + "/internal/search-export?limit=200"
                    + "&updated_after=" + cursorUpdatedAt
                    + "&after_id=" + cursorId;
            Map<String, Object> body;
            try {
                body = restClient.get().uri(uri)
                        .header("X-Tenant-Id", String.valueOf(tenantId))
                        .header("X-Client-Type", "SYSTEM")
                        .retrieve()
                        .body(Map.class);
            } catch (RuntimeException ex) {
                throw new IllegalStateException("云智增量检索导出失败: " + ex.getMessage(), ex);
            }
            Map<String, Object> data = body == null ? null : (Map<String, Object>) body.get("data");
            if (data == null) {
                break;
            }
            Object items = data.get("items");
            if (items instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        docs.add((Map<String, Object>) map);
                    }
                }
            }
            Object nextUpdatedAt = data.get("next_updated_at");
            Object nextCursor = data.get("next_cursor");
            if (!Boolean.TRUE.equals(data.get("has_more")) || nextUpdatedAt == null || nextCursor == null) {
                break;
            }
            cursorUpdatedAt = String.valueOf(nextUpdatedAt);
            cursorId = parseLong(nextCursor);
        }
        log.info("云智增量检索导出拉取 {} 条", docs.size());
        return docs;
    }

    private List<Map<String, Object>> loadHubUsers(long tenantId) {
        String sql = "SELECT id, username, real_name, nickname, employee_no FROM fenglin_hub.hub_user "
                + "WHERE tenant_id = ? AND deleted = 0";
        List<Map<String, Object>> docs = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            boolean autoCommit = connection.getAutoCommit();
            // RLS 依赖事务级 GUC，必须在同一事务内设置后再查询
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement set = connection.prepareStatement(
                        "SELECT set_config('app.tenant_id', ?, true), set_config('app.cross_tenant', 'false', true)")) {
                    set.setString(1, String.valueOf(tenantId));
                    set.execute();
                }
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setLong(1, tenantId);
                    try (ResultSet rs = statement.executeQuery()) {
                        while (rs.next()) {
                            String username = rs.getString("username");
                            String display = rs.getString("real_name");
                            if (display == null || display.isBlank()) {
                                display = rs.getString("nickname");
                            }
                            if (display == null || display.isBlank()) {
                                display = username;
                            }
                            String employeeNo = rs.getString("employee_no");
                            Map<String, Object> doc = new HashMap<>();
                            doc.put("doc_id", String.valueOf(rs.getLong("id")));
                            doc.put("tenant_id", tenantId);
                            doc.put("title", display);
                            doc.put("content", username + " " + (employeeNo == null ? "" : employeeNo));
                            doc.put("secret_level", 0);
                            doc.put("updated_at", Instant.now().toString());
                            docs.add(doc);
                        }
                    }
                }
                connection.rollback();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(autoCommit);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("读取 hub 域索引数据失败", ex);
        }
        return docs;
    }

    private String normalizeIndexName(String indexName) {
        if (indexName == null || indexName.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "index_name 不能为空");
        }
        String normalized = indexName.trim().toLowerCase();
        if (!INDEX_NAME.matcher(normalized).matches()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "index_name 仅支持小写字母、数字与下划线");
        }
        return normalized;
    }

    private String normalizeTaskType(String taskType) {
        String normalized = taskType == null || taskType.isBlank() ? "FULL" : taskType.trim().toUpperCase();
        if (!"FULL".equals(normalized) && !"INCREMENTAL".equals(normalized)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "task_type 仅支持 FULL/INCREMENTAL");
        }
        return normalized;
    }

    private IndexTaskView toView(Map<String, Object> row) {
        return new IndexTaskView(
                ((Number) row.get("id")).longValue(),
                (String) row.get("index_name"),
                (String) row.get("task_type"),
                (String) row.get("status"),
                row.get("doc_count") == null ? null : ((Number) row.get("doc_count")).longValue(),
                (String) row.get("error_msg"));
    }
}
