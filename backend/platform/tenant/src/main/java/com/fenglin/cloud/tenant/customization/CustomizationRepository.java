package com.fenglin.cloud.tenant.customization;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 租户套件自定义仓储（tenant_suite_customization + history）。
 */
@Repository
public class CustomizationRepository {

    private final JdbcTemplate jdbc;

    public CustomizationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Row(String customizationId, String tenantId, String suiteCode,
                      String objectType, String targetUnitCode, String status, int version,
                      Instant effectiveAt, String payloadJson, String validationJson,
                      String description, String createdBy, String updatedBy, Instant createdAt,
                      Instant updatedAt) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record HistoryRow(String historyId, String customizationId, String tenantId,
                             String suiteCode, String objectType, int version, String status,
                             String payloadJson, String validationJson, String changeSummary,
                             Instant publishedAt, String publishedBy, Instant createdAt) {
    }

    /**
     * 查询相关数据，入参依次为租户定制。
     *
     * @param customizationId 租户定制
     *
     * @return 相关数据
     */
    public Optional<Row> find(String customizationId) {
        return jdbc.query("""
                        SELECT customization_id, tenant_id, suite_code, object_type,
                               target_unit_code, status, version, effective_at, payload_json,
                               validation_json, description, created_by, updated_by, created_at,
                               updated_at
                          FROM tenant_suite_customization WHERE customization_id = ?
                        """, rowMapper(), customizationId).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、objectType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param objectType objectType 入参
     *
     * @return 相关数据
     */
    public List<Row> list(String tenantId, String objectType) {
        if (objectType == null || objectType.isBlank()) {
            return jdbc.query("""
                    SELECT customization_id, tenant_id, suite_code, object_type, target_unit_code,
                           status, version, effective_at, payload_json, validation_json,
                           description, created_by, updated_by, created_at, updated_at
                      FROM tenant_suite_customization
                     WHERE tenant_id = ? ORDER BY updated_at DESC
                    """, rowMapper(), tenantId);
        }
        return jdbc.query("""
                SELECT customization_id, tenant_id, suite_code, object_type, target_unit_code,
                       status, version, effective_at, payload_json, validation_json,
                       description, created_by, updated_by, created_at, updated_at
                  FROM tenant_suite_customization
                 WHERE tenant_id = ? AND object_type = ? ORDER BY updated_at DESC
                """, rowMapper(), tenantId, objectType);
    }

    /**
     * 查询相关数据，入参依次为租户标识、套件编码、objectType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @param objectType objectType 入参
     *
     * @return 相关数据
     */
    public Optional<Row> findDraft(String tenantId, String suiteCode, String objectType) {
        return jdbc.query("""
                        SELECT customization_id, tenant_id, suite_code, object_type,
                               target_unit_code, status, version, effective_at, payload_json,
                               validation_json, description, created_by, updated_by, created_at,
                               updated_at
                          FROM tenant_suite_customization
                         WHERE tenant_id = ? AND suite_code = ? AND object_type = ?
                           AND status = 'DRAFT'
                        """, rowMapper(), tenantId, suiteCode, objectType).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、套件编码、objectType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @param objectType objectType 入参
     *
     * @return 相关数据
     */
    public int maxVersion(String tenantId, String suiteCode, String objectType) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version), 0) FROM tenant_suite_customization
                 WHERE tenant_id = ? AND suite_code = ? AND object_type = ?
                """, Integer.class, tenantId, suiteCode, objectType);
        return max == null ? 0 : max;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insert(Row row) {
        jdbc.update("""
                INSERT INTO tenant_suite_customization (customization_id, tenant_id, suite_code,
                    object_type, target_unit_code, status, version, effective_at, payload_json,
                    validation_json, description, created_by, updated_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.customizationId(), row.tenantId(), row.suiteCode(), row.objectType(),
                row.targetUnitCode(), row.status(), row.version(), timestamp(row.effectiveAt()),
                row.payloadJson(), row.validationJson(), row.description(), row.createdBy(),
                row.updatedBy(), timestamp(row.createdAt()), timestamp(row.updatedAt()));
    }

    public void updateDraft(String customizationId, String payloadJson, String validationJson,
                            String description, String updatedBy, Instant updatedAt) {
        jdbc.update("""
                UPDATE tenant_suite_customization
                   SET payload_json = ?, validation_json = ?, description = ?, updated_by = ?,
                       updated_at = ?
                 WHERE customization_id = ? AND status = 'DRAFT'
                """, payloadJson, validationJson, description, updatedBy,
                timestamp(updatedAt), customizationId);
    }

    /**
     * 处理相关数据，入参依次为租户定制、effectiveAt 入参、updatedBy 入参。
     *
     * @param customizationId 租户定制
     *
     * @param effectiveAt effectiveAt 入参
     *
     * @param updatedBy updatedBy 入参
     */
    public void markPublished(String customizationId, Instant effectiveAt, String updatedBy) {
        jdbc.update("""
                UPDATE tenant_suite_customization
                   SET status = 'PUBLISHED', effective_at = ?, updated_by = ?, updated_at = ?
                 WHERE customization_id = ? AND status = 'DRAFT'
                """, timestamp(effectiveAt), updatedBy, timestamp(Instant.now()), customizationId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertHistory(HistoryRow row) {
        jdbc.update("""
                INSERT INTO tenant_suite_customization_history (history_id, customization_id,
                    tenant_id, suite_code, object_type, version, status, payload_json,
                    validation_json, change_summary, published_at, published_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.historyId(), row.customizationId(), row.tenantId(), row.suiteCode(),
                row.objectType(), row.version(), row.status(), row.payloadJson(),
                row.validationJson(), row.changeSummary(), timestamp(row.publishedAt()),
                row.publishedBy(), timestamp(row.createdAt()));
    }

    /**
     * 处理相关数据，入参依次为租户定制。
     *
     * @param customizationId 租户定制
     *
     * @return 相关数据
     */
    public List<HistoryRow> history(String customizationId) {
        return jdbc.query("""
                SELECT history_id, customization_id, tenant_id, suite_code, object_type, version,
                       status, payload_json, validation_json, change_summary, published_at,
                       published_by, created_at
                  FROM tenant_suite_customization_history
                 WHERE customization_id = ? ORDER BY version
                """, historyMapper(), customizationId);
    }

    public Optional<HistoryRow> historyVersion(String tenantId, String suiteCode,
                                               String objectType, int version) {
        return jdbc.query("""
                        SELECT history_id, customization_id, tenant_id, suite_code, object_type,
                               version, status, payload_json, validation_json, change_summary,
                               published_at, published_by, created_at
                          FROM tenant_suite_customization_history
                         WHERE tenant_id = ? AND suite_code = ? AND object_type = ? AND version = ?
                         ORDER BY created_at DESC
                        """, historyMapper(), tenantId, suiteCode, objectType, version)
                .stream().findFirst();
    }

    /** 每个对象类型的最新已发布版本（生效配置的覆盖层来源）。 */
    public List<Row> latestPublished(String tenantId, String suiteCode) {
        return jdbc.query("""
                SELECT c.customization_id, c.tenant_id, c.suite_code, c.object_type,
                       c.target_unit_code, c.status, c.version, c.effective_at, c.payload_json,
                       c.validation_json, c.description, c.created_by, c.updated_by, c.created_at,
                       c.updated_at
                  FROM tenant_suite_customization c
                 WHERE c.tenant_id = ? AND c.suite_code = ? AND c.status = 'PUBLISHED'
                   AND c.version = (
                       SELECT MAX(x.version) FROM tenant_suite_customization x
                        WHERE x.tenant_id = c.tenant_id AND x.suite_code = c.suite_code
                          AND x.object_type = c.object_type AND x.status = 'PUBLISHED')
                 ORDER BY c.object_type
                """, rowMapper(), tenantId, suiteCode);
    }

    private static RowMapper<Row> rowMapper() {
        return (rs, i) -> new Row(rs.getString("customization_id"), rs.getString("tenant_id"),
                rs.getString("suite_code"), rs.getString("object_type"),
                rs.getString("target_unit_code"), rs.getString("status"), rs.getInt("version"),
                instant(rs, "effective_at"), rs.getString("payload_json"),
                rs.getString("validation_json"), rs.getString("description"),
                rs.getString("created_by"), rs.getString("updated_by"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static RowMapper<HistoryRow> historyMapper() {
        return (rs, i) -> new HistoryRow(rs.getString("history_id"),
                rs.getString("customization_id"), rs.getString("tenant_id"),
                rs.getString("suite_code"), rs.getString("object_type"), rs.getInt("version"),
                rs.getString("status"), rs.getString("payload_json"),
                rs.getString("validation_json"), rs.getString("change_summary"),
                instant(rs, "published_at"), rs.getString("published_by"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column)
            throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
