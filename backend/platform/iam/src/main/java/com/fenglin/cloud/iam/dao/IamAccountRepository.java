package com.fenglin.cloud.iam.dao;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 员工账号绑定数据访问：绑定关系按 tenant_id 隔离，与 HCM 花名册的 employee_id 对应。
 */
@Repository
public class IamAccountRepository {

    private final JdbcTemplate jdbc;

    public IamAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 查询相关数据，入参依次为租户标识、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public Optional<Binding> findBinding(String tenantId, String employeeId) {
        return jdbc.query("""
                        SELECT user_id, tenant_id, employee_id, department_id, position_id, status
                        FROM iam_employee_account WHERE tenant_id = ? AND employee_id = ?
                        """,
                (rs, i) -> new Binding(rs.getString("user_id"), rs.getString("tenant_id"),
                        rs.getString("employee_id"), rs.getString("department_id"),
                        rs.getString("position_id"), rs.getString("status")),
                tenantId, employeeId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、用户标识。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @return 相关数据
     */
    public Optional<Binding> findBindingByUser(String tenantId, String userId) {
        return jdbc.query("""
                        SELECT user_id, tenant_id, employee_id, department_id, position_id, status
                        FROM iam_employee_account WHERE tenant_id = ? AND user_id = ?
                        """,
                (rs, i) -> new Binding(rs.getString("user_id"), rs.getString("tenant_id"),
                        rs.getString("employee_id"), rs.getString("department_id"),
                        rs.getString("position_id"), rs.getString("status")),
                tenantId, userId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为username 入参。
     *
     * @param username username 入参
     *
     * @return 相关数据
     */
    public boolean usernameExists(String username) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM app_user WHERE username = ?", Integer.class, username);
        return count != null && count > 0;
    }

    /**
     * 租户占席数：ACTIVE + PENDING 都占用席位（PENDING 待激活也需预留，避免并发超卖）。
     */
    public int countSeats(String tenantId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT u.id) FROM app_user u
                JOIN tenant_membership m ON m.user_id = u.id
                WHERE m.tenant_id = ? AND u.status IN ('ACTIVE','PENDING')
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 处理租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public String tenantName(String tenantId) {
        return jdbc.query("SELECT tenant_name FROM tenant_membership WHERE tenant_id = ?",
                (rs, i) -> rs.getString("tenant_name"), tenantId).stream().findFirst()
                .orElse(tenantId);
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

    public void insertBinding(String userId, String tenantId, String employeeId,
                              String departmentId, String positionId, String status) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO iam_employee_account (user_id, tenant_id, employee_id,
                            department_id, position_id, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, userId, tenantId, employeeId, departmentId, positionId, status, now, now);
    }

    /**
     * 更新相关数据，入参依次为用户标识、状态。
     *
     * @param userId 用户标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int updateUserStatus(String userId, String status) {
        return jdbc.update("UPDATE app_user SET status = ? WHERE id = ?", status, userId);
    }

    /** 停用/改密即时生效：自增令牌版本，网关随后的 token-status 校验会拒绝旧令牌。 */
    public int bumpTokenVersion(String userId) {
        return jdbc.update("UPDATE app_user SET token_version = token_version + 1 WHERE id = ?",
                userId);
    }

    /**
     * 更新相关数据，入参依次为用户标识、passwordHash 入参。
     *
     * @param userId 用户标识
     *
     * @param passwordHash passwordHash 入参
     */
    public void updatePassword(String userId, String passwordHash) {
        jdbc.update("""
                UPDATE app_user SET password_hash = ?, password_changed_at = ?,
                    must_change_password = FALSE, token_version = token_version + 1
                WHERE id = ?
                """, passwordHash, Timestamp.from(Instant.now()), userId);
    }

    /**
     * 写入令牌，入参依次为令牌、用户标识、expiresAt 入参。
     *
     * @param tokenHash 令牌
     *
     * @param userId 用户标识
     *
     * @param expiresAt expiresAt 入参
     */
    public void insertActivationToken(String tokenHash, String userId, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO iam_activation_token (token_hash, user_id, expires_at, created_at)
                VALUES (?, ?, ?, ?)
                """, tokenHash, userId, Timestamp.from(expiresAt), Timestamp.from(Instant.now()));
    }

    /**
     * 查询令牌，入参依次为令牌。
     *
     * @param tokenHash 令牌
     *
     * @return 令牌
     */
    public Optional<ActivationToken> findActivationToken(String tokenHash) {
        return jdbc.query("""
                        SELECT token_hash, user_id, expires_at, used_at, created_at
                        FROM iam_activation_token WHERE token_hash = ?
                        """,
                (rs, i) -> new ActivationToken(rs.getString("token_hash"),
                        rs.getString("user_id"),
                        rs.getTimestamp("expires_at") == null ? null
                                : rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("used_at") == null ? null
                                : rs.getTimestamp("used_at").toInstant(),
                        rs.getTimestamp("created_at").toInstant()),
                tokenHash).stream().findFirst();
    }

    /**
     * 消费一次性激活令牌：仅未使用且未过期时返回受影响行数 1。
     */
    public int consumeActivationToken(String tokenHash, Instant now) {
        return jdbc.update("""
                UPDATE iam_activation_token SET used_at = ?
                WHERE token_hash = ? AND used_at IS NULL AND expires_at > ?
                """, Timestamp.from(now), tokenHash, Timestamp.from(now));
    }

    /**
     * 令牌记录，作为身份与权限域内部传递的数据载体。
     */
    public record ActivationToken(String tokenHash, String userId, Instant expiresAt,
                                  Instant usedAt, Instant createdAt) {
    }

    /**
     * 处理相关数据，入参依次为用户标识。
     *
     * @param userId 用户标识
     */
    public void invalidateActivationTokens(String userId) {
        jdbc.update("""
                UPDATE iam_activation_token SET used_at = ?
                WHERE user_id = ? AND used_at IS NULL
                """, Timestamp.from(Instant.now()), userId);
    }

    /**
     * 更新相关数据，入参依次为用户标识、状态。
     *
     * @param userId 用户标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int updateBindingStatus(String userId, String status) {
        return jdbc.update("""
                UPDATE iam_employee_account SET status = ?, updated_at = ? WHERE user_id = ?
                """, status, Timestamp.from(Instant.now()), userId);
    }

    /**
     * 更新组织，入参依次为用户标识、departmentId 入参、positionId 入参。
     *
     * @param userId 用户标识
     *
     * @param departmentId departmentId 入参
     *
     * @param positionId positionId 入参
     *
     * @return 组织
     */
    public int updateBindingOrg(String userId, String departmentId, String positionId) {
        return jdbc.update("""
                UPDATE iam_employee_account SET department_id = ?, position_id = ?, updated_at = ?
                WHERE user_id = ?
                """, departmentId, positionId, Timestamp.from(Instant.now()), userId);
    }

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record Binding(String userId, String tenantId, String employeeId, String departmentId,
                          String positionId, String status) {
    }
}
