package com.fenglin.cloud.tenant.isolation;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 租户 schema 开通（设计 04 §3.2）：建 schema、幂等、可由 Job 分片执行。
 *
 * <p>业务表的 Flyway 迁移由各域服务自己的 {@code TenantSchemaMigrator} 执行，
 * 避免 fl-mid-tenant 加载 14 个域的迁移脚本；本类只负责命名空间与存在性校验。</p>
 */
@Service
public class TenantSchemaProvisioner {

    private static final Logger log = LoggerFactory.getLogger(TenantSchemaProvisioner.class);
    private static final Pattern SAFE_SCHEMA = Pattern.compile("[a-z][a-z0-9_]{0,62}");

    private final DataSource dataSource;

    public TenantSchemaProvisioner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 处理相关数据，入参依次为schema 入参。
     *
     * @param schema schema 入参
     */
    public void ensureSchema(String schema) {
        if (!SAFE_SCHEMA.matcher(schema).matches()) {
            throw new IllegalArgumentException("非法 schema 名称：" + schema);
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
            log.info("租户 schema 已就绪：{}", schema);
        } catch (SQLException ex) {
            throw new IllegalStateException("创建租户 schema 失败：" + schema, ex);
        }
    }

    /**
     * 处理相关数据，入参依次为schema 入参。
     *
     * @param schema schema 入参
     *
     * @return 相关数据
     */
    public boolean schemaExists(String schema) {
        try (Connection connection = dataSource.getConnection()) {
            Set<String> schemas = new HashSet<>();
            try (var rs = connection.getMetaData().getSchemas()) {
                while (rs.next()) {
                    schemas.add(rs.getString("TABLE_SCHEM"));
                }
            }
            return schemas.stream().anyMatch(name -> name.equalsIgnoreCase(schema));
        } catch (SQLException ex) {
            throw new IllegalStateException("读取 schema 列表失败", ex);
        }
    }
}
