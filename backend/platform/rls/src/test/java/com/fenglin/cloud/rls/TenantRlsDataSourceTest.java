package com.fenglin.cloud.rls;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.rls.service.TenantRlsDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantRlsDataSourceTest {

    @AfterEach
    void cleanUp() {
        TenantContext.clear();
    }

    @Test
    void writesTenantAndPlatformAdminIntoSession() throws Exception {
        DataSource delegate = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        TenantContext.set("req-1", "tnt_demo", "u_zhangsan", "张三",
                Set.of("EMPLOYEE"), Set.of("expense.report.read"), "fl-work");

        Connection result = new TenantRlsDataSource(delegate).getConnection();

        assertSame(connection, result);
        verify(statement).setString(1, "tnt_demo");
        verify(statement).setString(2, "u_zhangsan");
        verify(statement).setString(3, "false");
        verify(statement).execute();
    }

    @Test
    void emptyContextFailsClosedToEmptyTenant() throws Exception {
        DataSource delegate = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        new TenantRlsDataSource(delegate).getConnection();

        verify(statement).setString(1, "");
        verify(statement).setString(2, "");
        verify(statement).setString(3, "false");
    }

    @Test
    void platformAdminFlagIsForwarded() throws Exception {
        DataSource delegate = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        TenantContext.set("req-2", "", "u_platform", "平台管理员",
                Set.of("PLATFORM_ADMIN"), Set.of(), "fl-admin");

        new TenantRlsDataSource(delegate).getConnection();

        verify(statement).setString(1, "");
        verify(statement).setString(3, "true");
    }

    @Test
    void sessionSetupFailurePropagatesAndClosesConnection() throws Exception {
        DataSource delegate = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(delegate.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString()))
                .thenThrow(new SQLException("set_config not supported"));

        assertThrows(SQLException.class, () -> new TenantRlsDataSource(delegate).getConnection());
        verify(connection).close();
    }

    @Test
    void setContextSqlUsesAllThreeSessionVariables() {
        List<String> variables = List.of("app.tenant_id", "app.user_id", "app.platform_admin");

        variables.forEach(variable -> assertEquals(true,
                TenantRlsDataSource.SET_CONTEXT_SQL.contains(variable)));
    }
}
