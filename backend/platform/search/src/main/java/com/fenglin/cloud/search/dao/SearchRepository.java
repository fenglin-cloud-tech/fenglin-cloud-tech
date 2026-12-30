package com.fenglin.cloud.search.dao;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.search.dto.SearchDocumentRecord;
import com.fenglin.cloud.search.dto.SearchIndexDef;

/**
 * 索引与注册表数据访问：全部语句显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 */
@Repository
public class SearchRepository {

    private static final String DOC_COLUMNS = """
            tenant_id, doc_id, doc_type, index_family, app_id, app_name, unit_code,
            permission_code, owner_id, org_id, org_path, status, tags, title, summary, body_text,
            keywords, url, amount, currency, version, doc_updated_at, doc_created_at, deleted,
            truncated, extra_json
            """;

    private final JdbcTemplate jdbc;

    public SearchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 对象注册表

    /**
     * 查询索引，入参依次为objectType 入参。
     *
     * @param objectType objectType 入参
     *
     * @return 索引
     */
    public Optional<SearchIndexDef> findIndexDef(String objectType) {
        return jdbc.query("""
                        SELECT object_type, index_family, app_id, unit_code, filterable_fields,
                               default_sort, status
                        FROM search_index_def WHERE object_type = ? AND status = 'ACTIVE'
                        """,
                (rs, i) -> new SearchIndexDef(rs.getString("object_type"),
                        rs.getString("index_family"), rs.getString("app_id"),
                        rs.getString("unit_code"), rs.getString("filterable_fields"),
                        rs.getString("default_sort"), rs.getString("status")),
                objectType).stream().findFirst();
    }

    // ---------------------------------------------------------------- 文档

    /**
     * 查询文档，入参依次为租户标识、docId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docId docId 入参
     *
     * @return 文档
     */
    public Optional<SearchDocumentRecord> findDocument(String tenantId, String docId) {
        return jdbc.query("SELECT " + DOC_COLUMNS + " FROM search_document"
                        + " WHERE tenant_id = ? AND doc_id = ?",
                docMapper(), tenantId, docId).stream().findFirst();
    }

    /**
     * 查询文档，入参依次为租户标识、docId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docId docId 入参
     *
     * @return 文档
     */
    public Optional<SearchDocumentRecord> findDocumentForUpdate(String tenantId, String docId) {
        return jdbc.query("SELECT " + DOC_COLUMNS + " FROM search_document"
                        + " WHERE tenant_id = ? AND doc_id = ? FOR UPDATE",
                docMapper(), tenantId, docId).stream().findFirst();
    }

    /**
     * 写入文档，入参依次为doc 入参、tokens 入参、pinyin 入参。
     *
     * @param doc doc 入参
     *
     * @param tokens tokens 入参
     *
     * @param pinyin pinyin 入参
     *
     * @return 文档
     */
    public int insertDocument(SearchDocumentRecord doc, String tokens, String pinyin) {
        return jdbc.update("""
                        INSERT INTO search_document (tenant_id, doc_id, doc_type, index_family,
                            app_id, app_name, unit_code, permission_code, owner_id, org_id, org_path,
                            status, tags, title, title_tokens, title_pinyin, summary, body_text,
                            keywords, url, amount, currency, version, doc_updated_at,
                            doc_created_at, deleted, truncated, extra_json, indexed_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                doc.tenantId(), doc.docId(), doc.type(), doc.indexFamily(), doc.appId(),
                doc.appName(), doc.unitCode(), doc.permissionCode(), doc.ownerId(), doc.orgId(),
                doc.orgPath(), doc.status(), tagsColumn(doc.tags()), clip(doc.title(), 500), tokens,
                pinyin, clip(doc.summary(), 2000), clip(doc.body(), 20000),
                keywordsColumn(doc.keywords()), clip(doc.url(), 500), doc.amount(), doc.currency(),
                doc.version(), Timestamp.from(doc.updatedAt()), timestamp(doc.createdAt()),
                doc.deleted(), doc.truncated(), clip(doc.extraJson(), 4000),
                Timestamp.from(Instant.now()));
    }

    /**
     * 更新文档，入参依次为doc 入参、tokens 入参、pinyin 入参。
     *
     * @param doc doc 入参
     *
     * @param tokens tokens 入参
     *
     * @param pinyin pinyin 入参
     *
     * @return 文档
     */
    public int updateDocument(SearchDocumentRecord doc, String tokens, String pinyin) {
        return jdbc.update("""
                        UPDATE search_document SET doc_type = ?, index_family = ?, app_id = ?,
                            app_name = ?, unit_code = ?, permission_code = ?, owner_id = ?, org_id = ?,
                            org_path = ?, status = ?, tags = ?, title = ?, title_tokens = ?,
                            title_pinyin = ?, summary = ?, body_text = ?, keywords = ?, url = ?,
                            amount = ?, currency = ?, version = ?, doc_updated_at = ?,
                            doc_created_at = ?, deleted = ?, truncated = ?, extra_json = ?,
                            indexed_at = ?
                        WHERE tenant_id = ? AND doc_id = ?
                        """,
                doc.type(), doc.indexFamily(), doc.appId(), doc.appName(), doc.unitCode(),
                doc.permissionCode(), doc.ownerId(), doc.orgId(), doc.orgPath(), doc.status(),
                tagsColumn(doc.tags()), clip(doc.title(), 500), tokens, pinyin,
                clip(doc.summary(), 2000), clip(doc.body(), 20000), keywordsColumn(doc.keywords()),
                clip(doc.url(), 500), doc.amount(), doc.currency(), doc.version(),
                Timestamp.from(doc.updatedAt()), timestamp(doc.createdAt()), doc.deleted(),
                doc.truncated(), clip(doc.extraJson(), 4000), Timestamp.from(Instant.now()),
                doc.tenantId(), doc.docId());
    }

    /** 墓碑：版本至少 +1，保证删除后旧事件无法把文档“复活”。 */
    public int tombstone(String tenantId, String docId, long version) {
        return jdbc.update("""
                        UPDATE search_document SET deleted = TRUE, version = ?, indexed_at = ?,
                            doc_updated_at = ?
                        WHERE tenant_id = ? AND doc_id = ?
                        """,
                version, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()),
                tenantId, docId);
    }

    /**
     * 更新相关数据，入参依次为租户标识、docId 入参、tokens 入参、pinyin 入参。
     *
     * @param tenantId 租户标识
     *
     * @param docId docId 入参
     *
     * @param tokens tokens 入参
     *
     * @param pinyin pinyin 入参
     */
    public void updateTokens(String tenantId, String docId, String tokens, String pinyin) {
        jdbc.update("""
                UPDATE search_document SET title_tokens = ?, title_pinyin = ?, indexed_at = ?
                WHERE tenant_id = ? AND doc_id = ?
                """, tokens, pinyin, Timestamp.from(Instant.now()), tenantId, docId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、类型、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param type 类型
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<SearchDocumentRecord> scanDocuments(String tenantId, String type, int limit) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + DOC_COLUMNS + " FROM search_document"
                + " WHERE tenant_id = ?");
        params.add(tenantId);
        if (type != null && !type.isBlank()) {
            sql.append(" AND doc_type = ?");
            params.add(type);
        }
        sql.append(" ORDER BY doc_id LIMIT ?");
        params.add(limit);
        return jdbc.query(sql.toString(), docMapper(), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、类型。
     *
     * @param tenantId 租户标识
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    public long countDocuments(String tenantId, String type) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM search_document WHERE tenant_id = ?");
        params.add(tenantId);
        if (type != null && !type.isBlank()) {
            sql.append(" AND doc_type = ?");
            params.add(type);
        }
        Long count = jdbc.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 索引任务

    public void insertTask(String taskId, String tenantId, String mode, String status,
                           String types, String targetAlias, String createdBy, Instant createdAt) {
        jdbc.update("""
                        INSERT INTO search_index_task (task_id, tenant_id, mode, status, types,
                            target_alias, progress_json, started_at, finished_at, error_message,
                            created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, NULL, NULL, NULL, NULL, ?, ?)
                        """,
                taskId, tenantId, mode, status, types, targetAlias, createdBy,
                Timestamp.from(createdAt));
    }

    /**
     * 处理任务，入参依次为任务、startedAt 入参。
     *
     * @param taskId 任务
     *
     * @param startedAt startedAt 入参
     */
    public void markTaskRunning(String taskId, Instant startedAt) {
        jdbc.update("UPDATE search_index_task SET status = 'RUNNING', started_at = ?"
                + " WHERE task_id = ?", Timestamp.from(startedAt), taskId);
    }

    public void finishTask(String taskId, String status, String progressJson, String errorMessage,
                           Instant finishedAt) {
        jdbc.update("""
                UPDATE search_index_task SET status = ?, progress_json = ?, error_message = ?,
                    finished_at = ? WHERE task_id = ?
                """, status, progressJson, clip(errorMessage, 1000), Timestamp.from(finishedAt), taskId);
    }

    /**
     * 查询任务，入参依次为任务。
     *
     * @param taskId 任务
     *
     * @return 任务
     */
    public Optional<TaskRow> findTask(String taskId) {
        return jdbc.query("""
                        SELECT task_id, tenant_id, mode, status, types, target_alias, progress_json,
                               started_at, finished_at, error_message, created_at
                        FROM search_index_task WHERE task_id = ?
                        """, taskMapper(), taskId).stream().findFirst();
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countRunningTasks(String tenantId) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM search_index_task WHERE status IN ('PENDING','RUNNING')");
        if (tenantId == null) {
            sql.append(" AND tenant_id IS NULL");
        } else {
            sql.append(" AND tenant_id = ?");
            params.add(tenantId);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    /** 全量重建：别名原子前滚到新版本物理索引，查询无感知。 */
    public void bumpAlias(String alias) {
        List<AliasRow> rows = jdbc.query(
                "SELECT alias_name, physical_index, version_no FROM search_index_alias"
                        + " WHERE alias_name = ? FOR UPDATE",
                (rs, i) -> new AliasRow(rs.getString("alias_name"),
                        rs.getString("physical_index"), rs.getInt("version_no")), alias);
        if (rows.isEmpty()) {
            jdbc.update("""
                            INSERT INTO search_index_alias (alias_name, physical_index, version_no,
                                updated_at) VALUES (?, ?, 1, ?)
                            """, alias, alias + "-v1", Timestamp.from(Instant.now()));
            return;
        }
        int next = rows.get(0).versionNo() + 1;
        jdbc.update("""
                UPDATE search_index_alias SET physical_index = ?, version_no = ?, updated_at = ?
                WHERE alias_name = ?
                """, alias + "-v" + next, next, Timestamp.from(Instant.now()), alias);
    }

    // ---------------------------------------------------------------- 联想热词

    /**
     * 处理相关数据，入参依次为租户标识、term 入参。
     *
     * @param tenantId 租户标识
     *
     * @param term term 入参
     */
    public void recordTerm(String tenantId, String term) {
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE search_suggest_term SET hit_count = hit_count + 1, updated_at = ?
                WHERE tenant_id = ? AND term = ?
                """, now, tenantId, term);
        if (updated == 0) {
            try {
                jdbc.update("""
                                INSERT INTO search_suggest_term (tenant_id, term, hit_count, updated_at)
                                VALUES (?, ?, 1, ?)
                                """, tenantId, term, now);
            } catch (DuplicateKeyException ignored) {
                jdbc.update("""
                        UPDATE search_suggest_term SET hit_count = hit_count + 1, updated_at = ?
                        WHERE tenant_id = ? AND term = ?
                        """, now, tenantId, term);
            }
        }
    }

    // ---------------------------------------------------------------- 幂等

    /**
     * 查询相关数据，入参依次为租户标识、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     *
     * @return 相关数据
     */
    public Optional<String> findIdempotent(String tenantId, String key) {
        return jdbc.query("SELECT response FROM search_idempotency"
                                + " WHERE tenant_id = ? AND idem_key = ?",
                (rs, i) -> rs.getString("response"), tenantId, key).stream().findFirst();
    }

    /**
     * 保存相关数据，入参依次为租户标识、幂等键、scope 入参、响应体。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     *
     * @param scope scope 入参
     *
     * @param response 响应体
     */
    public void saveIdempotent(String tenantId, String key, String scope, String response) {
        try {
            jdbc.update("""
                            INSERT INTO search_idempotency (tenant_id, idem_key, scope, response,
                                created_at) VALUES (?, ?, ?, ?, ?)
                            """, tenantId, key, scope, clip(response, 4000),
                    Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ignored) {
            // 并发同键：首次写入者生效，后来者读取首次结果
        }
    }

    // ---------------------------------------------------------------- 映射

    private RowMapper<SearchDocumentRecord> docMapper() {
        return (rs, i) -> new SearchDocumentRecord(
                rs.getString("tenant_id"), rs.getString("doc_id"), rs.getString("doc_type"),
                rs.getString("index_family"), rs.getString("app_id"), rs.getString("app_name"),
                rs.getString("unit_code"), rs.getString("permission_code"),
                rs.getString("owner_id"), rs.getString("org_id"), rs.getString("org_path"),
                rs.getString("status"), split(rs.getString("tags")), rs.getString("title"),
                rs.getString("summary"), rs.getString("body_text"),
                split(rs.getString("keywords")), rs.getString("url"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getLong("version"),
                instant(rs.getTimestamp("doc_updated_at")),
                instant(rs.getTimestamp("doc_created_at")), rs.getBoolean("deleted"),
                rs.getBoolean("truncated"), rs.getString("extra_json"));
    }

    private RowMapper<TaskRow> taskMapper() {
        return (rs, i) -> new TaskRow(rs.getString("task_id"), rs.getString("tenant_id"),
                rs.getString("mode"), rs.getString("status"), rs.getString("types"),
                rs.getString("target_alias"), rs.getString("progress_json"),
                instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("finished_at")),
                rs.getString("error_message"), instant(rs.getTimestamp("created_at")));
    }

    static String tagsColumn(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return "," + String.join(",", values) + ",";
    }

    static String keywordsColumn(List<String> values) {
        return values == null || values.isEmpty() ? "" : String.join(",", values);
    }

    public static List<String> split(String column) {
        if (column == null || column.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : column.split(",")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return List.copyOf(values);
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * 任务记录，作为统一搜索域内部传递的数据载体。
     */
    public record TaskRow(String taskId, String tenantId, String mode, String status,
                          String types, String targetAlias, String progressJson,
                          Instant startedAt, Instant finishedAt, String errorMessage,
                          Instant createdAt) {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record AliasRow(String aliasName, String physicalIndex, int versionNo) {
    }
}
