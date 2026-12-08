package com.fenglin.common.mybatis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 数据源最小权限自检。
 *
 * <p>连接池初始化后读取 {@code current_user}/{@code session_user} 的
 * {@code rolsuper}/{@code rolbypassrls}。生产 profile 下只要任一为真就启动失败；
 * 本地默认关闭，可通过 {@code fenglin.db.identity-check.enabled=true} 打开，
 * 用 {@code fail-fast} 控制是否中断启动。</p>
 */
public class DatabaseIdentityGuard implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(DatabaseIdentityGuard.class);

    private static final String IDENTITY_SQL = """
            SELECT current_user AS current_user,
                   session_user AS session_user,
                   (SELECT rolsuper FROM pg_roles WHERE rolname = current_user) AS current_super,
                   (SELECT rolbypassrls FROM pg_roles WHERE rolname = current_user) AS current_bypass,
                   (SELECT rolsuper FROM pg_roles WHERE rolname = session_user) AS session_super,
                   (SELECT rolbypassrls FROM pg_roles WHERE rolname = session_user) AS session_bypass
            """;

    private final DataSource dataSource;
    private final boolean enabled;
    private final boolean failFast;
    private final boolean production;

    public DatabaseIdentityGuard(DataSource dataSource, boolean enabled, boolean failFast, boolean production) {
        this.dataSource = dataSource;
        this.enabled = enabled;
        this.failFast = failFast;
        this.production = production;
    }

    @Override
    public void afterPropertiesSet() {
        if (!production && !enabled) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(IDENTITY_SQL)) {
            if (!rows.next()) {
                throw new IllegalStateException("数据库身份自检未返回结果");
            }
            String currentUser = rows.getString("current_user");
            String sessionUser = rows.getString("session_user");
            boolean currentSuper = rows.getBoolean("current_super");
            boolean currentBypass = rows.getBoolean("current_bypass");
            boolean sessionSuper = rows.getBoolean("session_super");
            boolean sessionBypass = rows.getBoolean("session_bypass");

            if (currentSuper || currentBypass || sessionSuper || sessionBypass) {
                String message = "数据库连接身份不是最小权限：session_user=" + sessionUser
                        + " current_user=" + currentUser
                        + " session_super=" + sessionSuper + " session_bypass_rls=" + sessionBypass
                        + " current_super=" + currentSuper + " current_bypass_rls=" + currentBypass
                        + "；请将 FENGLIN_*_DB_USER 切换为 fl_login_* 登录角色";
                if (production || failFast) {
                    throw new IllegalStateException(message);
                }
                log.error("{}（本地未开启 fail-fast，仅告警）", message);
                return;
            }
            log.info("数据库身份自检通过：session_user={} current_user={} rolsuper=false rolbypassrls=false",
                    sessionUser, currentUser);
        } catch (SQLException ex) {
            String message = "数据库身份自检失败：" + ex.getMessage();
            if (production || failFast) {
                throw new IllegalStateException(message, ex);
            }
            log.error(message, ex);
        }
    }
}
