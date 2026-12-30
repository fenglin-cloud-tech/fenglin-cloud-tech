package com.fenglin.cloud.rls.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * PostgreSQL 行级安全（RLS）会话注入：每次从连接池取连接时，
 * 把当前请求的租户/用户/平台管理员标识写入会话变量，供 RLS 策略使用。
 *
 * <p>与业务层 {@code WHERE tenant_id = ?} 形成双保险；写变量失败直接抛错（fail-closed），
 * 不允许在缺少租户上下文的情况下继续执行 SQL。</p>
 */
public class TenantRlsDataSource extends DelegatingDataSource {

    public static final String SET_CONTEXT_SQL = """
            select set_config('app.tenant_id', ?, false),
                   set_config('app.user_id', ?, false),
                   set_config('app.platform_admin', ?, false)
            """;

    public TenantRlsDataSource(DataSource delegate) {
        super(delegate);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return prepare(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return prepare(super.getConnection(username, password));
    }

    private Connection prepare(Connection connection) throws SQLException {
        try {
            applySessionContext(connection);
            return connection;
        } catch (SQLException ex) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // 保留原始异常
            }
            throw ex;
        }
    }

    /**
     * 提交相关数据，入参依次为connection 入参。
     *
     * @param connection connection 入参
     */
    public void applySessionContext(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SET_CONTEXT_SQL)) {
            statement.setString(1, nullToEmpty(TenantContext.tenantId()));
            statement.setString(2, nullToEmpty(TenantContext.userId()));
            statement.setString(3, TenantContext.isPlatformOperator() ? "true" : "false");
            statement.execute();
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
