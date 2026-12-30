package com.fenglin.cloud.integration.mapping;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.support.Ids;
import com.fenglin.cloud.integration.support.Json;

/**
 * 映射版本化存储：保存即生成草稿版本，校验通过后置 ACTIVE，旧版本保留（设计 02 §5.4）。
 */
@Repository
public class MappingRepository {

    private final JdbcTemplate jdbc;
    private final Json json;

    public MappingRepository(JdbcTemplate jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * 映射记录，作为集成平台域内部传递的数据载体。
     */
    public record MappingRow(String mappingId, String tenantId, String instanceId,
                             String objectCode, String direction, int version, String status,
                             MappingDocument document, String checksum) {
    }

    /**
     * 处理相关数据，入参依次为实例、编码、direction 入参。
     *
     * @param instanceId 实例
     *
     * @param objectCode 编码
     *
     * @param direction direction 入参
     *
     * @return 相关数据
     */
    public int nextVersion(String instanceId, String objectCode, String direction) {
        Integer max = jdbc.queryForObject("""
                        SELECT COALESCE(MAX(version), 0) FROM connector_mapping
                         WHERE instance_id = ? AND object_code = ? AND direction = ?
                        """, Integer.class, instanceId, objectCode, direction);
        return (max == null ? 0 : max) + 1;
    }

    public String insert(String tenantId, String instanceId, MappingDocument document,
                         String checksum, String createdBy) {
        String mappingId = Ids.newId("map_");
        jdbc.update("""
                        INSERT INTO connector_mapping (mapping_id, tenant_id, instance_id,
                            object_code, direction, version, status, mapping_json, checksum,
                            created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)
                        """,
                mappingId, tenantId, instanceId, document.objectCode(), document.direction(),
                document.version(), json.write(document), checksum, createdBy,
                Timestamp.from(Instant.now()));
        return mappingId;
    }

    public Optional<MappingRow> findActive(String tenantId, String instanceId, String objectCode,
                                           String direction) {
        return jdbc.query("""
                        SELECT mapping_id, tenant_id, instance_id, object_code, direction, version, status,
                               mapping_json, checksum, created_by, created_at, activated_at FROM connector_mapping
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND direction = ? AND status = 'ACTIVE'
                         ORDER BY version DESC LIMIT 1
                        """, this::map, tenantId, instanceId, objectCode, direction)
                .stream().findFirst();
    }

    public Optional<MappingRow> findLatest(String tenantId, String instanceId, String objectCode,
                                           String direction) {
        return jdbc.query("""
                        SELECT mapping_id, tenant_id, instance_id, object_code, direction, version, status,
                               mapping_json, checksum, created_by, created_at, activated_at FROM connector_mapping
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND direction = ?
                         ORDER BY version DESC LIMIT 1
                        """, this::map, tenantId, instanceId, objectCode, direction)
                .stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、映射。
     *
     * @param tenantId 租户标识
     *
     * @param mappingId 映射
     *
     * @return 相关数据
     */
    public Optional<MappingRow> findById(String tenantId, String mappingId) {
        return jdbc.query("SELECT mapping_id, tenant_id, instance_id, object_code, direction, version, status, "
                + "mapping_json, checksum, created_by, created_at, "
                + "activated_at FROM connector_mapping WHERE tenant_id = ? AND mapping_id = ?",
                this::map, tenantId, mappingId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、row 入参。
     *
     * @param tenantId 租户标识
     *
     * @param row row 入参
     */
    public void activate(String tenantId, MappingRow row) {
        Instant now = Instant.now();
        jdbc.update("""
                        UPDATE connector_mapping SET status = 'ARCHIVED'
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND direction = ? AND status = 'ACTIVE' AND mapping_id <> ?
                        """,
                tenantId, row.instanceId(), row.objectCode(), row.direction(), row.mappingId());
        jdbc.update("""
                        UPDATE connector_mapping SET status = 'ACTIVE', activated_at = ?
                         WHERE tenant_id = ? AND mapping_id = ?
                        """, Timestamp.from(now), tenantId, row.mappingId());
        jdbc.update("""
                        UPDATE sync_job SET mapping_version = ?, updated_at = ?
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND direction = ?
                        """,
                row.version(), Timestamp.from(now), tenantId, row.instanceId(),
                row.objectCode(), row.direction());
    }

    private MappingRow map(ResultSet rs, int rowNum) throws SQLException {
        MappingDocument document = json.mapper().convertValue(json.read(rs.getString("mapping_json")),
                MappingDocument.class);
        return new MappingRow(rs.getString("mapping_id"), rs.getString("tenant_id"),
                rs.getString("instance_id"), rs.getString("object_code"),
                rs.getString("direction"), rs.getInt("version"), rs.getString("status"),
                document, rs.getString("checksum"));
    }
}
