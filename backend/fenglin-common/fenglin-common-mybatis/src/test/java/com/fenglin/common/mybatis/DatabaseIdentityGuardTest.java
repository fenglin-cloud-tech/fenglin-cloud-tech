package com.fenglin.common.mybatis;

import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DatabaseIdentityGuardTest {

    @Test
    void productionRejectsSuperuserSessionUser() throws Exception {
        DatabaseIdentityGuard guard = guard("fl_app", "fenglin",
                false, false, true, true, true, false);

        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("最小权限");
    }

    @Test
    void productionAcceptsLeastPrivilegeLoginRole() throws Exception {
        DatabaseIdentityGuard guard = guard("fl_app", "fl_login_hub",
                false, false, false, false, true, false);

        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void localCanWarnWithoutFailing() throws Exception {
        DatabaseIdentityGuard guard = guard("fl_app", "fenglin",
                false, false, true, true, false, false);

        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    private DatabaseIdentityGuard guard(String currentUser, String sessionUser,
                                        boolean currentSuper, boolean currentBypass,
                                        boolean sessionSuper, boolean sessionBypass,
                                        boolean production, boolean failFast) throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet rows = mock(ResultSet.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(org.mockito.ArgumentMatchers.anyString())).thenReturn(rows);
        when(rows.next()).thenReturn(true);
        when(rows.getString("current_user")).thenReturn(currentUser);
        when(rows.getString("session_user")).thenReturn(sessionUser);
        when(rows.getBoolean("current_super")).thenReturn(currentSuper);
        when(rows.getBoolean("current_bypass")).thenReturn(currentBypass);
        when(rows.getBoolean("session_super")).thenReturn(sessionSuper);
        when(rows.getBoolean("session_bypass")).thenReturn(sessionBypass);
        return new DatabaseIdentityGuard(dataSource, false, failFast, production);
    }
}
