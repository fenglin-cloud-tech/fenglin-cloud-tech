package com.fenglin.cloud.iam.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
/**
 * iam 持久化访问层（JdbcTemplate），租户隔离由数据库 RLS 策略强制。
 */
import org.springframework.stereotype.Repository;

/**
 * 身份与权限数据访问层：身份的 SQL 读写，语句显式带 tenant_id 以配合行级安全。
 */
@Repository
public class IamRepository {

    /**
     * 演示/种子账号的“不可用口令”占位串：不是 BCrypt 摘要，任何口令都无法匹配。
     * 迁移 V106 用它覆盖内置摘要，部署侧须通过环境变量注入真实口令后才能登录。
     */
    public static final String SEED_CREDENTIAL_DISABLED = "!seed-credential-disabled";

    private final JdbcTemplate jdbc;

    public IamRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 查询相关数据，入参依次为username 入参。
     *
     * @param username username 入参
     *
     * @return 相关数据
     */
    public Optional<UserRow> findUser(String username) {
        return jdbc.query("""
                        SELECT id, username, password_hash, display_name, status, token_version,
                               must_change_password, password_changed_at, failed_login_count,
                               locked_until
                        FROM app_user WHERE username = ?
                        """,
                (rs, i) -> mapUser(rs), username).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Optional<UserRow> findUserById(String userId) {
        return jdbc.query("""
                        SELECT id, username, password_hash, display_name, status, token_version,
                               must_change_password, password_changed_at, failed_login_count,
                               locked_until
                        FROM app_user WHERE id = ?
                        """,
                (rs, i) -> mapUser(rs), userId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public List<Membership> memberships(String userId) {
        return jdbc.query("""
                        SELECT tenant_id, tenant_name, roles
                        FROM tenant_membership WHERE user_id = ? ORDER BY tenant_name
                        """,
                (rs, i) -> new Membership(rs.getString("tenant_id"), rs.getString("tenant_name"),
                        splitRoles(rs.getString("roles"))),
                userId);
    }

    /**
     * 处理相关数据，入参依次为用户标识、租户标识。
     *
     * @param userId 用户标识
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<Membership> membership(String userId, String tenantId) {
        return memberships(userId).stream()
                .filter(m -> m.tenantId().equals(tenantId))
                .findFirst();
    }

    /**
     * 处理相关数据，入参依次为roles 入参。
     *
     * @param roles roles 入参
     *
     * @return 相关数据
     */
    public Set<String> permissions(List<String> roles) {
        Set<String> result = new LinkedHashSet<>();
        for (String role : roles) {
            jdbc.query("SELECT permission FROM role_permission WHERE role = ?",
                    rs -> {
                        result.add(rs.getString("permission"));
                    }, role);
        }
        return result;
    }

    /**
     * 租户上下文权限：全局角色权限 + 该租户角色权限（设计 01 §2.2）。
     * 租户角色为 ORPHANED/DISABLED 时不参与合并。
     */
    public Set<String> permissions(String tenantId, List<String> roles) {
        Set<String> result = permissions(roles);
        if (tenantId == null || tenantId.isBlank() || roles == null || roles.isEmpty()) {
            return result;
        }
        for (String role : roles) {
            jdbc.query("""
                            SELECT p.permission FROM iam_tenant_role_permission p
                              JOIN iam_tenant_role r ON r.tenant_id = p.tenant_id
                               AND r.role_code = p.role_code
                             WHERE p.tenant_id = ? AND p.role_code = ? AND r.status = 'ACTIVE'
                            """,
                    (RowCallbackHandler)
                            rs -> result.add(rs.getString("permission")), tenantId, role);
        }
        return result;
    }

    /**
     * 处理租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public List<UserRow> usersOfTenant(String tenantId) {
        return jdbc.query("""
                        SELECT u.id, u.username, u.password_hash, u.display_name, u.status,
                               u.token_version, u.must_change_password, u.password_changed_at,
                               u.failed_login_count, u.locked_until
                        FROM app_user u
                        JOIN tenant_membership m ON m.user_id = u.id
                        WHERE m.tenant_id = ?
                        ORDER BY u.username
                        """,
                (rs, i) -> mapUser(rs),
                tenantId);
    }

    /**
     * 平台控制台账号列表：按平台角色（含 PLATFORM_ADMIN）过滤，供三员管理页展示。
     */
    public List<PlatformUserRow> platformUsers(String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.username, u.display_name, u.status, u.token_version,
                       m.tenant_id, m.roles
                FROM app_user u
                JOIN tenant_membership m ON m.user_id = u.id
                WHERE (m.roles LIKE '%PLATFORM_ADMIN%' OR m.roles LIKE '%SYSTEM_ADMIN%'
                       OR m.roles LIKE '%SECURITY_ADMIN%' OR m.roles LIKE '%SECURITY_AUDITOR%')
                """);
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(u.username) LIKE ? OR LOWER(u.display_name) LIKE ?)");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY u.username, m.tenant_id");
        List<PlatformUserRow> rows = jdbc.query(sql.toString(), (rs, i) -> new PlatformUserRow(
                rs.getString("id"), rs.getString("username"), rs.getString("display_name"),
                rs.getString("status"), rs.getInt("token_version"), rs.getString("tenant_id"),
                splitRoles(rs.getString("roles"))), params.toArray());
        // 同一账号可能属于多个租户（如平台账号同时挂在平台租户与演示租户），
        // 控制台按账号维度展示，角色取并集，避免同一账号重复出现多行。
        Map<String, PlatformUserRow> merged = new LinkedHashMap<>();
        for (PlatformUserRow row : rows) {
            PlatformUserRow existing = merged.get(row.userId());
            if (existing == null) {
                merged.put(row.userId(), row);
                continue;
            }
            Set<String> roles = new LinkedHashSet<>(existing.roles());
            roles.addAll(row.roles());
            String tenantId = "tnt_platform".equals(row.tenantId()) ? row.tenantId()
                    : existing.tenantId();
            merged.put(row.userId(), new PlatformUserRow(existing.userId(), existing.username(),
                    existing.displayName(), existing.status(), existing.tokenVersion(),
                    tenantId, List.copyOf(roles)));
        }
        return List.copyOf(merged.values());
    }

    public void insertUser(String id, String username, String passwordHash, String displayName,
                           String status) {
        jdbc.update("""
                INSERT INTO app_user (id, username, password_hash, display_name, status)
                VALUES (?, ?, ?, ?, ?)
                """, id, username, passwordHash, displayName, status);
    }

    /**
     * 写入相关数据，入参依次为用户标识、租户标识、租户、roles 入参。
     *
     * @param userId 用户标识
     *
     * @param tenantId 租户标识
     *
     * @param tenantName 租户
     *
     * @param roles roles 入参
     */
    public void insertMembership(String userId, String tenantId, String tenantName, String roles) {
        jdbc.update("""
                INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
                VALUES (?, ?, ?, ?)
                """, userId, tenantId, tenantName, roles);
    }

    /**
     * 更新相关数据，入参依次为用户标识、租户标识、roles 入参。
     *
     * @param userId 用户标识
     *
     * @param tenantId 租户标识
     *
     * @param roles roles 入参
     */
    public void updateMembershipRoles(String userId, String tenantId, String roles) {
        jdbc.update("""
                UPDATE tenant_membership SET roles = ? WHERE user_id = ? AND tenant_id = ?
                """, roles, userId, tenantId);
    }

    /**
     * 更新相关数据，入参依次为用户标识、状态。
     *
     * @param userId 用户标识
     *
     * @param status 状态
     */
    public void updateStatus(String userId, String status) {
        jdbc.update("UPDATE app_user SET status = ? WHERE id = ?", status, userId);
    }

    /**
     * 更新相关数据，入参依次为用户标识、passwordHash 入参、mustChangePassword 入参。
     *
     * @param userId 用户标识
     *
     * @param passwordHash passwordHash 入参
     *
     * @param mustChangePassword mustChangePassword 入参
     */
    public void updatePassword(String userId, String passwordHash, boolean mustChangePassword) {
        jdbc.update("""
                UPDATE app_user
                SET password_hash = ?, password_changed_at = ?, must_change_password = ?,
                    failed_login_count = 0, locked_until = NULL, last_failed_login_at = NULL,
                    token_version = token_version + 1
                WHERE id = ?
                """, passwordHash, Timestamp.from(Instant.now()), mustChangePassword, userId);
    }

    /** 改密前先把当前摘要压入历史表，供“最近 N 次不可复用”校验。 */
    public void insertPasswordHistory(String userId, String passwordHash) {
        jdbc.update("""
                INSERT INTO iam_password_history (user_id, password_hash, created_at)
                VALUES (?, ?, ?)
                """, userId, passwordHash, Timestamp.from(Instant.now()));
    }

    /** 最近 N 次口令摘要（新→旧）。 */
    public List<String> recentPasswordHashes(String userId, int limit) {
        return jdbc.query("""
                        SELECT password_hash FROM iam_password_history
                        WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT ?
                        """,
                (rs, i) -> rs.getString("password_hash"), userId, limit);
    }

    /** 只保留最近 N 条历史，避免表无限增长（历史深度本身可由配置放宽）。 */
    public void trimPasswordHistory(String userId, int keep) {
        jdbc.update("""
                DELETE FROM iam_password_history
                WHERE user_id = ? AND id NOT IN (
                    SELECT id FROM iam_password_history WHERE user_id = ?
                    ORDER BY created_at DESC, id DESC LIMIT ?)
                """, userId, userId, keep);
    }

    /**
     * 登录失败计数 +1（单条语句原子递增），返回自增后的计数。
     * 便于在并发下仍能准确触发锁定阈值。
     */
    public int incrementFailedLogin(String userId) {
        jdbc.update("""
                UPDATE app_user
                SET failed_login_count = failed_login_count + 1, last_failed_login_at = ?
                WHERE id = ?
                """, Timestamp.from(Instant.now()), userId);
        Integer value = jdbc.queryForObject(
                "SELECT failed_login_count FROM app_user WHERE id = ?", Integer.class, userId);
        return value == null ? 0 : value;
    }

    /**
     * 锁定相关数据，入参依次为用户标识、until 入参。
     *
     * @param userId 用户标识
     *
     * @param until until 入参
     */
    public void lockUntil(String userId, Instant until) {
        jdbc.update("UPDATE app_user SET locked_until = ? WHERE id = ?",
                Timestamp.from(until), userId);
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     */
    public void clearLock(String userId) {
        jdbc.update("""
                UPDATE app_user
                SET failed_login_count = 0, locked_until = NULL, last_failed_login_at = NULL
                WHERE id = ?
                """, userId);
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     */
    public void resetFailedLogin(String userId) {
        jdbc.update("""
                UPDATE app_user SET failed_login_count = 0, last_failed_login_at = NULL
                WHERE id = ? AND failed_login_count > 0
                """, userId);
    }

    /** 仅更新口令摘要（用于部署侧凭据注入，不计入口令历史）。 */
    public void updatePasswordHashOnly(String userId, String passwordHash) {
        jdbc.update("""
                UPDATE app_user
                SET password_hash = ?, password_changed_at = ?, must_change_password = FALSE,
                    failed_login_count = 0, locked_until = NULL
                WHERE id = ?
                """, passwordHash, Timestamp.from(Instant.now()), userId);
    }

    /**
     * 处理凭据。
     *
     * @return 凭据
     */
    public List<String> usernamesWithDisabledSeedCredential() {
        return jdbc.query("""
                        SELECT username FROM app_user WHERE password_hash = ?
                        ORDER BY username
                        """, (rs, i) -> rs.getString("username"), SEED_CREDENTIAL_DISABLED);
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     */
    public void clearMustChangePassword(String userId) {
        jdbc.update("UPDATE app_user SET must_change_password = FALSE WHERE id = ?", userId);
    }

    /**
     * 处理相关数据，入参依次为username 入参。
     *
     * @param username username 入参
     */
    public void setMustChangePassword(String username) {
        jdbc.update("UPDATE app_user SET must_change_password = TRUE WHERE username = ?", username);
    }

    /**
     * 处理令牌，入参依次为用户标识。
     *
     * @param userId 用户标识
     */
    public void bumpTokenVersion(String userId) {
        jdbc.update("UPDATE app_user SET token_version = token_version + 1 WHERE id = ?",
                userId);
    }

    /**
     * 处理令牌，入参依次为用户标识。
     *
     * @param userId 用户标识
     *
     * @return 令牌
     */
    public int tokenVersion(String userId) {
        Integer value = jdbc.queryForObject(
                "SELECT token_version FROM app_user WHERE id = ?", Integer.class, userId);
        return value == null ? 0 : value;
    }

    /**
     * 令牌吊销纪元：全部账号 token_version 之和。版本号只增不减，因此该值对任何
     * 停用/改密/改角色都单调增大，可作为网关「主动失效」的轻量信号（一次聚合，不按用户展开）。
     */
    public long tokenEpoch() {
        Long value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(token_version), 0) FROM app_user", Long.class);
        return value == null ? 0L : value;
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public String usernameOf(String userId) {
        return jdbc.query("SELECT username FROM app_user WHERE id = ?",
                (rs, i) -> rs.getString("username"), userId).stream().findFirst().orElse(null);
    }

    /**
     * 费用域审批回退候选：租户管理员优先，其次 HR 管理员；排除当前申请人，避免自审批。
     */
    public List<ApproverRow> findApprovers(String tenantId, String excludeUserId) {
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.display_name, m.roles
                FROM app_user u
                JOIN tenant_membership m ON m.user_id = u.id
                WHERE m.tenant_id = ? AND u.status = 'ACTIVE'
                  AND (m.roles LIKE '%TENANT_ADMIN%' OR m.roles LIKE '%HR_ADMIN%')
                """);
        if (excludeUserId != null && !excludeUserId.isBlank()) {
            sql.append(" AND u.id <> ?");
            params.add(excludeUserId);
        }
        sql.append(" ORDER BY CASE WHEN m.roles LIKE '%TENANT_ADMIN%' THEN 0 ELSE 1 END, u.username");
        return jdbc.query(sql.toString(), (rs, i) -> {
            String roles = rs.getString("roles");
            String role = roles != null && roles.contains("TENANT_ADMIN") ? "TENANT_ADMIN"
                    : "HR_ADMIN";
            return new ApproverRow(rs.getString("id"), rs.getString("display_name"), role);
        }, params.toArray());
    }

    private static UserRow mapUser(ResultSet rs) throws SQLException {
        Timestamp changedAt = rs.getTimestamp("password_changed_at");
        Timestamp lockedUntil = rs.getTimestamp("locked_until");
        return new UserRow(rs.getString("id"), rs.getString("username"),
                rs.getString("password_hash"), rs.getString("display_name"),
                rs.getString("status"), rs.getInt("token_version"),
                rs.getBoolean("must_change_password"),
                changedAt == null ? null : changedAt.toInstant(),
                rs.getInt("failed_login_count"),
                lockedUntil == null ? null : lockedUntil.toInstant());
    }

    static List<String> splitRoles(String roles) {
        if (roles == null || roles.isBlank()) {
            return List.of();
        }
        return Arrays.stream(roles.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record UserRow(String id, String username, String passwordHash,
                          String displayName, String status, int tokenVersion,
                          boolean mustChangePassword, Instant passwordChangedAt,
                          int failedLoginCount, Instant lockedUntil) {

        /** 锁定窗口内（未到期）。 */
        public boolean lockedNow() {
            return lockedUntil != null && lockedUntil.isAfter(Instant.now());
        }
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record Membership(String tenantId, String tenantName, List<String> roles) {
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record ApproverRow(String userId, String displayName, String role) {
    }

    /**
     * 平台记录，作为身份与权限域内部传递的数据载体。
     */
    public record PlatformUserRow(String userId, String username, String displayName, String status,
                                  int tokenVersion, String tenantId, List<String> roles) {
    }
}
