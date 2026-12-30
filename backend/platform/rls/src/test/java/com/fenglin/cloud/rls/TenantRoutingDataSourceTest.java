package com.fenglin.cloud.rls;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.rls.dto.TenantRoute;
import com.fenglin.cloud.rls.service.TenantConnectionBudget;
import com.fenglin.cloud.rls.service.TenantRoutingDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * L1/L2 数据源路由与事务级 search_path 的 H2 多 schema 验证。
 *
 * <p>边界：H2 不支持 {@code SET LOCAL search_path} 与 {@code set_config}，
 * 测试用 {@code SET SCHEMA} 模拟并在连接归还前复位；PostgreSQL 分支的
 * {@code SET LOCAL} + {@code set_config(..., true)} 需真实 PG/Testcontainers
 * 环境验证（本环境无 Docker）。</p>
 */
class TenantRoutingDataSourceTest {

    private static final String TENANT_A = "tnt_a";
    private static final String TENANT_B = "tnt_b";

    @AfterEach
    void cleanUp() {
        TenantContext.clear();
    }

    @Test
    void routesL1QueriesToTenantSchemaInsideTransaction() throws Exception {
        DataSource shared = h2("l1_" + System.nanoTime());
        execute(shared, "CREATE SCHEMA t_a");
        execute(shared, "CREATE SCHEMA t_b");
        execute(shared, "CREATE TABLE t_a.doc (id VARCHAR(20), tenant_id VARCHAR(32), title VARCHAR(50))");
        execute(shared, "CREATE TABLE t_b.doc (id VARCHAR(20), tenant_id VARCHAR(32), title VARCHAR(50))");
        TenantRoutingDataSource dataSource = routing(shared, route("r_a", TENANT_A, 1, "t_a"),
                route("r_b", TENANT_B, 1, "t_b"), new TenantConnectionBudget(10, 10, 20,
                        Duration.ofMillis(300)));

        TenantContext.set("r1", TENANT_A, "u1", "A", Set.of("EMPLOYEE"), Set.of(), "test");
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("INSERT INTO doc VALUES ('a1', 'tnt_a', 'A 的数据')");
            }
            connection.commit();
        }

        TenantContext.set("r2", TENANT_B, "u2", "B", Set.of("EMPLOYEE"), Set.of(), "test");
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM doc")) {
            rs.next();
            assertEquals(0, rs.getInt(1), "租户 B 不得看到租户 A 的行");
        }
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("INSERT INTO doc VALUES ('b1', 'tnt_b', 'B 的数据')");
            }
            connection.commit();
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT title FROM doc")) {
            assertTrue(rs.next());
            assertEquals("B 的数据", rs.getString(1));
        }
    }

    @Test
    void sessionSchemaIsResetBeforeConnectionReturnsToPool() throws Exception {
        HikariDataSource shared = new HikariDataSource();
        shared.setJdbcUrl(url("reset_" + System.nanoTime()));
        shared.setMaximumPoolSize(1);
        shared.setMinimumIdle(1);
        try {
            execute(shared, "CREATE SCHEMA t_a");
            execute(shared, "CREATE TABLE t_a.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
            execute(shared, "CREATE TABLE public.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
            execute(shared, "INSERT INTO t_a.doc VALUES ('a1', 'tnt_a')");
            execute(shared, "INSERT INTO public.doc VALUES ('p1', 'p'), ('p2', 'p')");
            TenantRoutingDataSource dataSource = routing(shared,
                    route("r_a", TENANT_A, 1, "t_a"), null,
                    new TenantConnectionBudget(10, 10, 20, Duration.ofMillis(300)));

            TenantContext.set("r1", TENANT_A, "u1", "A", Set.of("EMPLOYEE"), Set.of(), "test");
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM doc")) {
                rs.next();
                assertEquals(1, rs.getInt(1));
            }

            TenantContext.clear();
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM doc")) {
                rs.next();
                assertEquals(2, rs.getInt(1), "连接归还前必须复位到 public，禁止串租户");
            }
        } finally {
            shared.close();
        }
    }

    @Test
    void transactionSchemaIsResetBeforePooledConnectionIsReused() throws Exception {
        HikariDataSource shared = new HikariDataSource();
        shared.setJdbcUrl(url("tx_reset_" + System.nanoTime()));
        shared.setMaximumPoolSize(1);
        shared.setMinimumIdle(1);
        try {
            execute(shared, "CREATE SCHEMA t_a");
            execute(shared, "CREATE SCHEMA t_b");
            execute(shared, "CREATE TABLE t_a.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
            execute(shared, "CREATE TABLE t_b.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
            TenantRoutingDataSource dataSource = routing(shared,
                    route("r_a", TENANT_A, 1, "t_a"), route("r_b", TENANT_B, 1, "t_b"),
                    new TenantConnectionBudget(10, 10, 20, Duration.ofMillis(300)));

            TenantContext.set("r1", TENANT_A, "u1", "A", Set.of(), Set.of(), "test");
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (Statement statement = connection.createStatement()) {
                    statement.execute("INSERT INTO doc VALUES ('a1', 'tnt_a')");
                }
                connection.commit();
            }

            TenantContext.set("r2", TENANT_B, "u2", "B", Set.of(), Set.of(), "test");
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (Statement statement = connection.createStatement();
                     ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM doc")) {
                    rs.next();
                    assertEquals(0, rs.getInt(1), "事务路径的 H2 会话 schema 必须复位");
                }
                connection.rollback();
            }
        } finally {
            shared.close();
        }
    }

    @Test
    void l2RouteUsesDedicatedDataSource() throws Exception {
        DataSource shared = h2("shared_" + System.nanoTime());
        DataSource dedicated = h2("dedicated_" + System.nanoTime());
        execute(dedicated, "CREATE TABLE doc (id VARCHAR(20), tenant_id VARCHAR(32), title VARCHAR(50))");
        execute(dedicated, "INSERT INTO doc VALUES ('d1', 'tnt_l2', '独立实例数据')");
        TenantRoutingDataSource dataSource = new TenantRoutingDataSource(shared,
                tenantId -> route("r_l2", "tnt_l2", 2, null),
                route -> dedicated,
                new TenantConnectionBudget(10, 10, 20, Duration.ofMillis(300)),
                Duration.ofSeconds(60), 100);

        TenantContext.set("r1", "tnt_l2", "u1", "L2", Set.of("EMPLOYEE"), Set.of(), "test");
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT title FROM doc")) {
            assertTrue(rs.next());
            assertEquals("独立实例数据", rs.getString(1));
        }
    }

    @Test
    void missingRouteFailsClosedInsteadOfFallingBackToShared() {
        DataSource shared = h2("missing_" + System.nanoTime());
        TenantRoutingDataSource dataSource = routing(shared, null, null,
                new TenantConnectionBudget(10, 10, 20, Duration.ofMillis(300)));
        TenantContext.set("r1", "tnt_unknown", "u1", "U", Set.of(), Set.of(), "test");

        SQLException error = assertThrows(SQLException.class, dataSource::getConnection);
        assertEquals("FL104", error.getSQLState());
        assertTrue(error.getMessage().contains("路由不存在"));
    }

    @Test
    void connectionBudgetRejectsConcurrentOverLimit() throws Exception {
        DataSource shared = h2("budget_" + System.nanoTime());
        execute(shared, "CREATE SCHEMA t_a");
        execute(shared, "CREATE TABLE t_a.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
        TenantRoutingDataSource dataSource = routing(shared,
                route("r_a", TENANT_A, 1, "t_a"), null,
                new TenantConnectionBudget(10, 1, 20, Duration.ofMillis(200)));
        TenantContext.set("r1", TENANT_A, "u1", "A", Set.of(), Set.of(), "test");

        Connection first = dataSource.getConnection();
        SQLException error = assertThrows(SQLException.class, dataSource::getConnection);
        assertEquals(TenantConnectionBudget.CAPACITY_SQL_STATE, error.getSQLState());
        first.close();
        try (Connection again = dataSource.getConnection()) {
            assertTrue(!again.isClosed());
        }
    }

    @Test
    void routeCacheUsesTtlAndInvalidation() throws Exception {
        DataSource shared = h2("cache_" + System.nanoTime());
        execute(shared, "CREATE SCHEMA t_a");
        execute(shared, "CREATE TABLE t_a.doc (id VARCHAR(20), tenant_id VARCHAR(32))");
        AtomicInteger calls = new AtomicInteger();
        TenantRoutingDataSource dataSource = new TenantRoutingDataSource(shared, tenantId -> {
            calls.incrementAndGet();
            return route("r_a", TENANT_A, 1, "t_a");
        }, route -> shared, new TenantConnectionBudget(10, 10, 20, Duration.ofMillis(300)),
                Duration.ofSeconds(60), 100);
        TenantContext.set("r1", TENANT_A, "u1", "A", Set.of(), Set.of(), "test");

        dataSource.getConnection().close();
        dataSource.getConnection().close();
        assertEquals(1, calls.get(), "TTL 内应命中本地缓存");
        dataSource.routeCache().invalidate(TENANT_A);
        dataSource.getConnection().close();
        assertEquals(2, calls.get(), "失效后必须回源");
    }

    private static TenantRoutingDataSource routing(DataSource shared, TenantRoute a, TenantRoute b,
                                                   TenantConnectionBudget budget) {
        return new TenantRoutingDataSource(shared, tenantId -> {
            if (TENANT_A.equals(tenantId)) {
                return a;
            }
            if (TENANT_B.equals(tenantId)) {
                return b;
            }
            return null;
        }, route -> shared, budget, Duration.ofSeconds(60), 100);
    }

    private static TenantRoute route(String id, String tenantId, int level, String schema) {
        return new TenantRoute(id, tenantId, level, "cluster", "fl_tenant", schema, 1,
                level >= 2 ? "secret://dedicated" : "", 10, "ACTIVE", 1);
    }

    private static DataSource h2(String name) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url(name));
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUsername("sa");
        dataSource.setPassword("");
        return dataSource;
    }

    private static String url(String name) {
        return "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
    }

    private static void execute(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
