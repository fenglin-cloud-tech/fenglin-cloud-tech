package com.fenglin.cloud.tenant.suite;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.tenant.isolation.SchemaNaming;

/**
 * 租户状态、权益快照与功能开关。
 *
 * <p>权益聚合规则（设计 01 §2.2）：单元来自 {@code tenant_unit_subscription} 的有效行，
 * 多来源互不覆盖；快照按租户维度保存版本号，写入时自增 {@code tenant.entitlement_version}，
 * 网关按版本失效本地缓存。</p>
 */
@Repository
public class TenantStateRepository {

    private final JdbcTemplate jdbc;

    public TenantStateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 租户记录，作为租户平台域内部传递的数据载体。
     */
    public record TenantRow(String tenantId, String tenantCode, String tenantName,
                            String industryCode, int isolationLevel, String planCode,
                            String status, int seatQuota, int entitlementVersion,
                            Instant trialExpireAt, Instant serviceExpireAt, Instant createdAt,
                            String subscriptionId) {
    }

    /**
     * 查询租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public Optional<TenantRow> findTenant(String tenantId) {
        return jdbc.query("""
                        SELECT tenant_id, tenant_code, tenant_name, industry_code, isolation_level,
                               plan_code, status, seat_quota, entitlement_version, trial_expire_at,
                               service_expire_at, created_at, subscription_id
                          FROM tenant WHERE tenant_id = ?
                        """,
                this::mapTenant, tenantId).stream().findFirst();
    }

    /**
     * 查询租户编码，入参依次为租户编码。
     *
     * @param tenantCode 租户编码
     *
     * @return 租户编码
     */
    public Optional<TenantRow> findTenantByCode(String tenantCode) {
        return jdbc.query("""
                        SELECT tenant_id, tenant_code, tenant_name, industry_code, isolation_level,
                               plan_code, status, seat_quota, entitlement_version, trial_expire_at,
                               service_expire_at, created_at, subscription_id
                          FROM tenant WHERE tenant_code = ?
                        """,
                this::mapTenant, tenantCode).stream().findFirst();
    }

    public void insertTenant(String tenantId, String tenantCode, String tenantName,
                             String industryCode, int isolationLevel, String planCode,
                             String status, int seatQuota, Instant trialExpireAt) {
        Instant now = Instant.now();
        jdbc.update("""
                        INSERT INTO tenant (tenant_id, tenant_code, tenant_name, industry_code,
                            isolation_level, plan_code, status, seat_quota, entitlement_version,
                            trial_expire_at, updated_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                        """,
                tenantId, tenantCode, tenantName, industryCode, isolationLevel, planCode,
                status, seatQuota,
                trialExpireAt == null ? null : Timestamp.from(trialExpireAt),
                Timestamp.from(now), Timestamp.from(now));
        jdbc.update("""
                        INSERT INTO tenant_db_route (route_id, tenant_id, level, cluster_code,
                            database_name, schema_name, shard_key, dsn_secret_ref, max_pool_size,
                            status, decision_reason, data_region, version, updated_at)
                        VALUES (?, ?, 0, 'pg-cluster-a', 'fl_tenant', NULL, ?, '', 8, 'ACTIVE',
                            '新租户默认 L0 路由', 'cn-east-1', 1, ?)
                        """,
                "rte_l0_" + tenantId, tenantId,
                SchemaNaming.shardKey(tenantId),
                Timestamp.from(now));
    }

    /**
     * 更新租户，入参依次为租户标识、状态。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     */
    public void updateTenantStatus(String tenantId, String status) {
        jdbc.update("UPDATE tenant SET status = ?, updated_at = ? WHERE tenant_id = ?",
                status, Timestamp.from(Instant.now()), tenantId);
    }

    /**
     * 计费订阅回写：订阅号、套餐、席位数与周期到期时间（P6 合并：计费为订阅事实源）。
     */
    public void updateTenantSubscription(String tenantId, String subscriptionId, String planCode,
                                         int seatQuota, Instant trialExpireAt,
                                         Instant serviceExpireAt) {
        jdbc.update("""
                        UPDATE tenant SET subscription_id = ?, plan_code = ?, seat_quota = ?,
                               trial_expire_at = ?, service_expire_at = ?, updated_at = ?
                         WHERE tenant_id = ?
                        """,
                subscriptionId, planCode, seatQuota,
                trialExpireAt == null ? null : Timestamp.from(trialExpireAt),
                serviceExpireAt == null ? null : Timestamp.from(serviceExpireAt),
                Timestamp.from(Instant.now()), tenantId);
    }

    /** 权益对账扫描：已进入服务期的租户（含停用/冻结，便于恢复后纠偏）。 */
    public List<String> billingLinkedTenantIds() {
        return jdbc.queryForList("""
                SELECT tenant_id FROM tenant
                 WHERE subscription_id IS NOT NULL AND status <> 'PROVISIONING'
                 ORDER BY tenant_id
                """, String.class);
    }

    /**
     * 处理权益，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 权益
     */
    public int bumpEntitlementVersion(String tenantId) {
        jdbc.update("""
                        UPDATE tenant SET entitlement_version = entitlement_version + 1,
                               updated_at = ? WHERE tenant_id = ?
                        """, Timestamp.from(Instant.now()), tenantId);
        Integer version = jdbc.queryForObject(
                "SELECT entitlement_version FROM tenant WHERE tenant_id = ?",
                Integer.class, tenantId);
        return version == null ? 0 : version;
    }

    // ---------------------------------------------------------------- 权益快照

    public void putEntitlement(String tenantId, String key, String valueJson, String valueType,
                               String source, int version) {
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                        UPDATE tenant_entitlement
                           SET value_json = ?, value_type = ?, source = ?, effective_at = ?,
                               version = ?, updated_at = ?
                         WHERE tenant_id = ? AND entitlement_key = ?
                        """,
                valueJson, valueType, source, now, version, now, tenantId, key);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO tenant_entitlement (tenant_id, entitlement_key, value_json,
                                value_type, source, effective_at, version, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    tenantId, key, valueJson, valueType, source, now, version, now);
        }
    }

    /**
     * 处理权益，入参依次为租户标识、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     *
     * @return 权益
     */
    public Optional<String> entitlement(String tenantId, String key) {
        return jdbc.query("""
                        SELECT value_json FROM tenant_entitlement
                         WHERE tenant_id = ? AND entitlement_key = ?
                        """,
                (rs, i) -> rs.getString("value_json"), tenantId, key).stream().findFirst();
    }

    /**
     * 删除权益，入参依次为租户标识、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     */
    public void deleteEntitlement(String tenantId, String key) {
        jdbc.update("DELETE FROM tenant_entitlement WHERE tenant_id = ? AND entitlement_key = ?",
                tenantId, key);
    }

    /**
     * 删除来源，入参依次为租户标识、来源。
     *
     * @param tenantId 租户标识
     *
     * @param source 来源
     */
    public void deleteEntitlementsBySource(String tenantId, String source) {
        jdbc.update("""
                        DELETE FROM tenant_entitlement
                         WHERE tenant_id = ? AND source = ? AND entitlement_key LIKE 'feature.%'
                        """, tenantId, source);
    }

    // ---------------------------------------------------------------- 功能开关

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record FeatureFlagRow(String tenantId, String flagKey, boolean enabled,
                                 String source, String suiteCode) {
    }

    public void putFeatureFlag(String tenantId, String flagKey, boolean enabled,
                               String source, String suiteCode, String updatedBy) {
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                        UPDATE tenant_feature_flag
                           SET enabled = ?, source = ?, suite_code = ?, updated_by = ?, updated_at = ?
                         WHERE tenant_id = ? AND flag_key = ?
                        """,
                enabled, source, suiteCode, updatedBy, now, tenantId, flagKey);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO tenant_feature_flag (tenant_id, flag_key, enabled, source,
                                suite_code, updated_by, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """,
                    tenantId, flagKey, enabled, source, suiteCode, updatedBy, now);
        }
    }

    /**
     * 处理相关数据，入参依次为租户标识、密钥。
     *
     * @param tenantId 租户标识
     *
     * @param flagKey 密钥
     *
     * @return 相关数据
     */
    public Optional<FeatureFlagRow> featureFlag(String tenantId, String flagKey) {
        return jdbc.query("""
                        SELECT tenant_id, flag_key, enabled, source, suite_code
                          FROM tenant_feature_flag WHERE tenant_id = ? AND flag_key = ?
                        """,
                (rs, i) -> new FeatureFlagRow(rs.getString("tenant_id"),
                        rs.getString("flag_key"), rs.getBoolean("enabled"),
                        rs.getString("source"), rs.getString("suite_code")),
                tenantId, flagKey).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Map<String, Boolean> featureFlags(String tenantId) {
        Map<String, Boolean> flags = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT flag_key, enabled FROM tenant_feature_flag
                         WHERE tenant_id = ? ORDER BY flag_key
                        """,
                rs -> {
                    flags.put(rs.getString("flag_key"), rs.getBoolean("enabled"));
                }, tenantId);
        return flags;
    }

    /**
     * 处理来源，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 来源
     */
    public List<FeatureFlagRow> featureFlagsWithSource(String tenantId) {
        return jdbc.query("""
                        SELECT tenant_id, flag_key, enabled, source, suite_code
                          FROM tenant_feature_flag WHERE tenant_id = ? ORDER BY flag_key
                        """,
                (rs, i) -> new FeatureFlagRow(rs.getString("tenant_id"),
                        rs.getString("flag_key"), rs.getBoolean("enabled"),
                        rs.getString("source"), rs.getString("suite_code")), tenantId);
    }

    /**
     * 停用套件，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     */
    public void disableSuiteFlags(String tenantId, String suiteCode) {
        jdbc.update("""
                        UPDATE tenant_feature_flag SET enabled = FALSE, updated_at = ?
                         WHERE tenant_id = ? AND suite_code = ? AND source = 'SUITE'
                        """, Timestamp.from(Instant.now()), tenantId, suiteCode);
    }

    private TenantRow mapTenant(ResultSet rs, int index) throws SQLException {
        return new TenantRow(rs.getString("tenant_id"), rs.getString("tenant_code"),
                rs.getString("tenant_name"), rs.getString("industry_code"),
                rs.getInt("isolation_level"), rs.getString("plan_code"), rs.getString("status"),
                rs.getInt("seat_quota"), rs.getInt("entitlement_version"),
                instant(rs, "trial_expire_at"), instant(rs, "service_expire_at"),
                instant(rs, "created_at"), rs.getString("subscription_id"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
