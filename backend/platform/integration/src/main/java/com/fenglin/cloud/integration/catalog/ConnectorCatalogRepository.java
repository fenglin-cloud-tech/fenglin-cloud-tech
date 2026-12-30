package com.fenglin.cloud.integration.catalog;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorObject;
import com.fenglin.cloud.integration.catalog.CatalogModels.ObjectField;
import com.fenglin.cloud.integration.support.Json;

/**
 * 连接器目录读取。目录由迁移 V2 种子写入，运行时只读（平台治理见设计 02 §9.1）。
 */
@Repository
public class ConnectorCatalogRepository {

    private final JdbcTemplate jdbc;
    private final Json json;

    public ConnectorCatalogRepository(JdbcTemplate jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<ConnectorDefinition> search(String domain, String protocol, String direction,
                                            int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = where(domain, protocol, direction, args);
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT connector_code, name, vendor, domain, protocol, direction, auth_types, version, "
                + "certification, status, description, objects_json, object_count, "
                + "created_at FROM connector_definition " + where
                        + " ORDER BY connector_code LIMIT ? OFFSET ?",
                this::map, args.toArray());
    }

    /**
     * 统计相关数据，入参依次为领域、protocol 入参、direction 入参。
     *
     * @param domain 领域
     *
     * @param protocol protocol 入参
     *
     * @param direction direction 入参
     *
     * @return 相关数据
     */
    public long count(String domain, String protocol, String direction) {
        List<Object> args = new ArrayList<>();
        String where = where(domain, protocol, direction, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM connector_definition " + where,
                Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    /**
     * 查询相关数据，入参依次为连接器编码。
     *
     * @param connectorCode 连接器编码
     *
     * @return 相关数据
     */
    public Optional<ConnectorDefinition> find(String connectorCode) {
        return jdbc.query("SELECT connector_code, name, vendor, domain, protocol, direction, auth_types, version, "
                + "certification, status, description, objects_json, object_count, "
                + "created_at FROM connector_definition WHERE connector_code = ?",
                this::map, connectorCode).stream().findFirst();
    }

    private String where(String domain, String protocol, String direction, List<Object> args) {
        StringBuilder where = new StringBuilder("WHERE 1 = 1");
        if (domain != null && !domain.isBlank()) {
            where.append(" AND domain = ?");
            args.add(domain.trim().toUpperCase());
        }
        if (protocol != null && !protocol.isBlank()) {
            where.append(" AND protocol = ?");
            args.add(protocol.trim().toUpperCase());
        }
        if (direction != null && !direction.isBlank()) {
            where.append(" AND direction = ?");
            args.add(direction.trim().toUpperCase());
        }
        return where.toString();
    }

    private ConnectorDefinition map(ResultSet rs, int rowNum) throws SQLException {
        String objectsJson = rs.getString("objects_json");
        List<ConnectorObject> objects = new ArrayList<>();
        if (objectsJson != null && !objectsJson.isBlank()) {
            objects = Arrays.asList(json.mapper().convertValue(
                    json.read(objectsJson), ConnectorObject[].class));
        }
        List<String> authTypes = rs.getString("auth_types") == null
                ? List.of()
                : Arrays.stream(rs.getString("auth_types").split(","))
                        .map(String::trim).filter(item -> !item.isEmpty()).toList();
        return new ConnectorDefinition(
                rs.getString("connector_code"), rs.getString("name"), rs.getString("vendor"),
                rs.getString("domain"), rs.getString("protocol"), rs.getString("direction"),
                authTypes, rs.getString("version"), rs.getString("certification"),
                rs.getString("status"), rs.getString("description"), objects);
    }

    /** 供映射校验使用：对象字段是否存在。 */
    public ObjectField field(String connectorCode, String objectCode, String path) {
        return find(connectorCode).map(definition -> definition.object(objectCode))
                .map(object -> object.fieldByPath(path)).orElse(null);
    }
}
