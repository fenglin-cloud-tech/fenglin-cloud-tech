package com.fenglin.cloud.rls.service;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.AbstractDataSource;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.rls.config.TenantRoutingProperties;
import com.fenglin.cloud.rls.dao.TenantDataSourceRegistry;
import com.fenglin.cloud.rls.dto.TenantRoute;

/**
 * 多租户数据源路由（设计 04 §5.2、§8.1）：
 *
 * <pre>
 * 请求 → TenantContext(tenantId) → 路由解析（本地缓存 60s）
 *      ├── L0：共享 DataSource，仅注入会话变量
 *      ├── L1：共享 DataSource + 事务级 search_path = t_{tenant_code}, public
 *      └── L2：独立 DataSource（按实例复用池）
 * </pre>
 *
 * <p><b>事务级上下文</b>：PostgreSQL 下在连接进入事务（{@code setAutoCommit(false)}）
 * 后执行 {@code SET LOCAL search_path} 与 {@code set_config(..., true)}，事务结束自动失效；
 * 自动提交路径退化为会话级设置，并在连接归还前复位（私有化/PgBouncer transaction
 * 模式必须使用事务模板，见设计 04 §3.3）。H2 无 {@code SET LOCAL}，使用
 * {@code SET SCHEMA} 模拟，连接归还前复位到 PUBLIC。</p>
 *
 * <p><b>fail-closed</b>：有租户上下文但路由缺失时拒绝取连接（FL170104），
 * 不允许回退共享库造成跨租户读写；无租户上下文（登录、平台任务）按空租户注入，
 * 与现有 RLS 策略保持一致。</p>
 */
public class TenantRoutingDataSource extends AbstractDataSource {

    private static final Logger log = LoggerFactory.getLogger(TenantRoutingDataSource.class);

    private static final Pattern SAFE_SCHEMA = Pattern.compile("[a-z][a-z0-9_]{0,62}");

    private static final String SET_CONFIG_LOCAL = """
            select set_config('app.tenant_id', ?, true),
                   set_config('app.user_id', ?, true),
                   set_config('app.platform_admin', ?, true)
            """;

    private static final String SET_CONFIG_SESSION = """
            select set_config('app.tenant_id', ?, false),
                   set_config('app.user_id', ?, false),
                   set_config('app.platform_admin', ?, false)
            """;

    private final DataSource sharedDataSource;
    private final TenantRouteCache routeCache;
    private final TenantDataSourceRegistry dedicatedRegistry;
    private final TenantConnectionBudget budget;

    public TenantRoutingDataSource(DataSource sharedDataSource, TenantRouteProvider provider,
                                   TenantDataSourceRegistry dedicatedRegistry,
                                   TenantConnectionBudget budget, Duration cacheTtl,
                                   int cacheMaxEntries) {
        this.sharedDataSource = Objects.requireNonNull(sharedDataSource, "sharedDataSource");
        this.routeCache = new TenantRouteCache(Objects.requireNonNull(provider, "provider"),
                cacheTtl == null ? Duration.ofSeconds(60) : cacheTtl, cacheMaxEntries);
        this.dedicatedRegistry = Objects.requireNonNull(dedicatedRegistry, "dedicatedRegistry");
        this.budget = Objects.requireNonNull(budget, "budget");
    }

    public TenantRoutingDataSource(DataSource sharedDataSource, TenantRouteProvider provider,
                                   TenantDataSourceRegistry dedicatedRegistry,
                                   TenantConnectionBudget budget,
                                   TenantRoutingProperties properties) {
        this(sharedDataSource, provider, dedicatedRegistry, budget,
                Duration.ofSeconds(properties.getCacheTtlSeconds()),
                properties.getCacheMaxEntries());
    }

    @Override
    public Connection getConnection() throws SQLException {
        return routedConnection(null, null);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return routedConnection(username, password);
    }

    private Connection routedConnection(String username, String password) throws SQLException {
        String tenantId = TenantContext.tenantId();
        TenantRoute route = null;
        if (tenantId != null && !tenantId.isBlank()) {
            route = routeCache.resolve(tenantId);
            if (route == null) {
                throw new SQLException("租户路由不存在，拒绝回退共享库：" + tenantId, "FL104");
            }
            if ("RETIRED".equals(route.status())) {
                throw new SQLException("租户路由已下线：" + tenantId, "FL104");
            }
        }

        DataSource target = route != null && route.isDedicated()
                ? dedicatedRegistry.resolve(route) : sharedDataSource;

        TenantConnectionBudget.Permit permit = budget.acquire(route);
        Connection connection = null;
        try {
            connection = username == null ? target.getConnection()
                    : target.getConnection(username, password);
            return wrap(connection, route, permit);
        } catch (SQLException | RuntimeException ex) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException closeEx) {
                    // 连接关闭失败不覆盖原始异常
                    log.debug("关闭连接失败，保留原始异常", closeEx);
                }
            }
            permit.close();
            throw ex;
        }
    }

    private Connection wrap(Connection delegate, TenantRoute route,
                            TenantConnectionBudget.Permit permit) {
        InvocationHandler handler = new TenantConnectionHandler(delegate, route, permit);
        return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, handler);
    }

    public TenantRouteCache routeCache() {
        return routeCache;
    }

    private static final class TenantConnectionHandler implements InvocationHandler {

        private final Connection delegate;
        private final TenantRoute route;
        private final TenantConnectionBudget.Permit permit;
        private Boolean postgres;
        private boolean sessionContextApplied;
        private boolean transactionContextApplied;
        private boolean closed;

        private TenantConnectionHandler(Connection delegate, TenantRoute route,
                                        TenantConnectionBudget.Permit permit) {
            this.delegate = delegate;
            this.route = route;
            this.permit = permit;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "close":
                    return close();
                case "isClosed":
                    return closed || delegate.isClosed();
                case "equals":
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "toString":
                    return "TenantRoutingConnection[" + (route == null ? "L0/PLATFORM"
                            : "L" + route.level() + ":" + route.schemaName()) + "]";
                case "setAutoCommit":
                    return setAutoCommit((Boolean) args[0]);                case "commit":
                case "rollback":
                    Object result = invokeDelegate(method, args);
                    transactionContextApplied = false;
                    return result;
                case "prepareStatement":
                case "prepareCall":
                case "createStatement":
                    ensureContext();
                    return invokeDelegate(method, args);
                case "unwrap":
                    return delegate;
                case "isWrapperFor":
                    return delegate.isWrapperFor((Class<?>) args[0]);
                default:
                    return invokeDelegate(method, args);
            }
        }

        private Object setAutoCommit(boolean autoCommit) throws SQLException {
            delegate.setAutoCommit(autoCommit);
            if (!autoCommit) {
                applyTransactionContext();
            } else {
                transactionContextApplied = false;
            }
            return null;
        }

        private Object close() throws SQLException {
            if (closed) {
                return null;
            }
            closed = true;
            try {
                if (sessionContextApplied) {
                    resetSessionContext();
                }
            } finally {
                try {
                    permit.close();
                } finally {
                    delegate.close();
                }
            }
            return null;
        }

        private void ensureContext() throws SQLException {
            if (closed) {
                throw new SQLException("连接已关闭");
            }
            if (transactionContextApplied || sessionContextApplied) {
                return;
            }
            if (!delegate.getAutoCommit()) {
                applyTransactionContext();
            } else {
                applySessionContext();
                sessionContextApplied = true;
            }
        }

        private void applyTransactionContext() throws SQLException {
            if (transactionContextApplied) {
                return;
            }
            try {
                if (route != null && route.schemaName() != null && !route.schemaName().isBlank()) {
                    setSearchPath(route.schemaName(), true);
                    if (!isPostgres()) {
                        // H2 没有 SET LOCAL：SET SCHEMA 是会话级，必须在归还池前复位。
                        sessionContextApplied = true;
                    }
                }
                if (isPostgres()) {
                    setConfig(true);
                }
                transactionContextApplied = true;
            } catch (SQLException ex) {
                transactionContextApplied = false;
                throw ex;
            }
        }

        private void applySessionContext() throws SQLException {
            if (route != null && route.schemaName() != null && !route.schemaName().isBlank()) {
                setSearchPath(route.schemaName(), false);
            }
            if (isPostgres()) {
                setConfig(false);
            }
        }

        private void resetSessionContext() {
            try {
                if (isPostgres()) {
                    try (Statement statement = delegate.createStatement()) {
                        statement.execute("SET search_path TO public");
                    }
                    setConfig(false, "", "", "false");
                } else {
                    try (Statement statement = delegate.createStatement()) {
                        statement.execute("SET SCHEMA PUBLIC");
                    }
                }
            } catch (SQLException ex) {
                log.warn("复位连接会话上下文失败，连接将不再复用：{}", ex.getMessage());
                try {
                    delegate.close();
                } catch (SQLException closeEx) {
                    // 已尽力：关闭失败不再上抛，连接已标记不复用
                    log.debug("复位失败后关闭连接失败", closeEx);
                }
            } finally {
                sessionContextApplied = false;
            }
        }

        private void setSearchPath(String schema, boolean local) throws SQLException {
            if (!SAFE_SCHEMA.matcher(schema).matches()) {
                throw new SQLException("非法 schema 名称：" + schema);
            }
            String sql = isPostgres()
                    ? "SET " + (local ? "LOCAL " : "") + "search_path TO " + schema + ", public"
                    : "SET SCHEMA " + schema;
            try (Statement statement = delegate.createStatement()) {
                statement.execute(sql);
            }
        }

        private void setConfig(boolean local) throws SQLException {
            setConfig(local, empty(TenantContext.tenantId()), empty(TenantContext.userId()),
                    TenantContext.isPlatformOperator() ? "true" : "false");
        }

        private void setConfig(boolean local, String tenantId, String userId,
                               String platformAdmin) throws SQLException {
            String sql = local ? SET_CONFIG_LOCAL : SET_CONFIG_SESSION;
            try (PreparedStatement statement = delegate.prepareStatement(sql)) {
                statement.setString(1, tenantId);
                statement.setString(2, userId);
                statement.setString(3, platformAdmin);
                statement.execute();
            }
        }

        private boolean isPostgres() throws SQLException {
            if (postgres == null) {
                String product = delegate.getMetaData().getDatabaseProductName();
                postgres = product != null && product.toLowerCase().contains("postgres");
            }
            return postgres;
        }

        private Object invokeDelegate(Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(delegate, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause();
            }
        }

        private static String empty(String value) {
            return value == null ? "" : value;
        }
    }
}
