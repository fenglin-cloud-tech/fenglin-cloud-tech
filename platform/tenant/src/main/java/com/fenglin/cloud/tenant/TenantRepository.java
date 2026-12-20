package com.fenglin.cloud.tenant;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 租户开通、套件注册/安装、单元订阅与权益快照仓储。
 */
@Repository
public class TenantRepository {

    private final JdbcTemplate jdbc;

    public TenantRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record TenantRow(String tenantId, String tenantCode, String tenantName, int isolationLevel,
                            String planCode, String status, int seatQuota, String industryCode,
                            String subscriptionId, int entitlementVersion, Instant trialExpireAt,
                            Instant serviceExpireAt) {
    }

    public record ProvisioningRow(String provisioningId, String tenantId, String status,
                                  String currentStep, String lastError, Instant startedAt,
                                  Instant finishedAt, String requestJson) {
    }

    public record StepRow(String stepCode, String status, int attempts, String error,
                          Instant startedAt, Instant finishedAt) {
    }

    public record IdemRecord(String requestHash, String responseJson) {
    }

    public record SuiteRow(String suiteCode, String suiteName, String industryCode, String status,
                           String latestVersion, String description, String vendor) {
    }

    public record SuiteVersionRow(String suiteCode, String version, String manifestJson,
                                  String checksum, String status, Instant publishedAt) {
    }

    public record SuiteUnitRow(String unitCode, String appIds, boolean required,
                               boolean defaultEnabled, String configJson) {
    }

    public record SuiteFlagRow(String flagKey, String defaultValue, String valueType, String unitCode) {
    }

    public record InstallRow(String installId, String tenantId, String suiteCode, String suiteVersion,
                             String status, String mode, String currentStep, String lastError,
                             Instant startedAt, Instant finishedAt, String idempotencyKey) {
    }

    public record UnitSubscriptionRow(String unitCode, String source, String suiteCode,
                                      String appIds, String status) {
    }

    public record EntitlementRow(String entitlementKey, String valueJson, String valueType,
                                 String source) {
    }

    public record FeatureFlagRow(String flagKey, boolean enabled, String source) {
    }

    public Optional<TenantRow> findTenantById(String tenantId) {
        return jdbc.query("SELECT * FROM tenant WHERE tenant_id = ?", (rs, i) -> mapTenant(rs), tenantId)
                .stream().findFirst();
    }

    public Optional<TenantRow> findTenantByCode(String tenantCode) {
        return jdbc.query("SELECT * FROM tenant WHERE tenant_code = ?", (rs, i) -> mapTenant(rs),
                tenantCode).stream().findFirst();
    }

    public void insertTenant(String tenantId, String tenantCode, String tenantName, int isolationLevel,
                             String planCode, int seatQuota, String industryCode, Instant now) {
        jdbc.update("""
                INSERT INTO tenant (tenant_id, tenant_code, tenant_name, isolation_level, plan_code,
                    status, seat_quota, created_at, industry_code, entitlement_version, updated_at)
                VALUES (?, ?, ?, ?, ?, 'PROVISIONING', ?, ?, ?, 0, ?)
                """, tenantId, tenantCode, tenantName, isolationLevel, planCode, seatQuota,
                Timestamp.from(now), industryCode, Timestamp.from(now));
    }

    public void updateTenantStatus(String tenantId, String status, Instant now) {
        jdbc.update("UPDATE tenant SET status = ?, updated_at = ? WHERE tenant_id = ?",
                status, Timestamp.from(now), tenantId);
    }

    public void updateTenantSubscription(String tenantId, String subscriptionId, String planCode,
                                         int seatQuota, Instant trialExpireAt,
                                         Instant serviceExpireAt, Instant now) {
        jdbc.update("""
                UPDATE tenant SET subscription_id = ?, plan_code = ?, seat_quota = ?,
                    trial_expire_at = ?, service_expire_at = ?, updated_at = ?
                WHERE tenant_id = ?
                """, subscriptionId, planCode, seatQuota, ts(trialExpireAt), ts(serviceExpireAt),
                Timestamp.from(now), tenantId);
    }

    public int bumpEntitlementVersion(String tenantId) {
        jdbc.update("""
                UPDATE tenant SET entitlement_version = entitlement_version + 1, updated_at = ?
                WHERE tenant_id = ?
                """, Timestamp.from(Instant.now()), tenantId);
        Integer version = jdbc.queryForObject(
                "SELECT entitlement_version FROM tenant WHERE tenant_id = ?", Integer.class, tenantId);
        return version == null ? 0 : version;
    }

    public void insertProvisioning(String provisioningId, String tenantId, String requestJson,
                                   String idempotencyKey, String requestHash, Instant now) {
        jdbc.update("""
                INSERT INTO tenant_provisioning (provisioning_id, tenant_id, template_code, status,
                    current_step, idempotency_key, request_hash, request_json, revision, started_at)
                VALUES (?, ?, 'STANDARD', 'RUNNING', 'CREATE_TENANT', ?, ?, ?, 1, ?)
                """, provisioningId, tenantId, idempotencyKey, requestHash, requestJson,
                Timestamp.from(now));
    }

    public Optional<ProvisioningRow> findProvisioningByTenant(String tenantId) {
        return jdbc.query("SELECT * FROM tenant_provisioning WHERE tenant_id = ?",
                (rs, i) -> mapProvisioning(rs), tenantId).stream().findFirst();
    }

    public Optional<ProvisioningRow> findProvisioning(String provisioningId) {
        return jdbc.query("SELECT * FROM tenant_provisioning WHERE provisioning_id = ?",
                (rs, i) -> mapProvisioning(rs), provisioningId).stream().findFirst();
    }

    public void updateProvisioning(String provisioningId, String status, String currentStep,
                                   String lastError, Instant finishedAt) {
        jdbc.update("""
                UPDATE tenant_provisioning SET status = ?, current_step = ?, last_error = ?,
                    finished_at = ?, revision = revision + 1
                WHERE provisioning_id = ?
                """, status, currentStep, lastError, ts(finishedAt), provisioningId);
    }

    public void insertProvisioningStep(String provisioningId, String stepCode, String status,
                                       Instant now) {
        jdbc.update("""
                INSERT INTO tenant_provisioning_step (provisioning_id, step_code, status, attempts,
                    error, started_at, finished_at)
                VALUES (?, ?, ?, 0, NULL, ?, NULL)
                """, provisioningId, stepCode, status, Timestamp.from(now));
    }

    public void updateProvisioningStep(String provisioningId, String stepCode, String status,
                                       String error, Instant finishedAt) {
        jdbc.update("""
                UPDATE tenant_provisioning_step SET status = ?, attempts = attempts + 1,
                    error = ?, finished_at = ?
                WHERE provisioning_id = ? AND step_code = ?
                """, status, error, ts(finishedAt), provisioningId, stepCode);
    }

    public void resetProvisioningStep(String provisioningId, String stepCode) {
        jdbc.update("""
                UPDATE tenant_provisioning_step SET status = 'PENDING', error = NULL, finished_at = NULL
                WHERE provisioning_id = ? AND step_code = ? AND status = 'FAILED'
                """, provisioningId, stepCode);
    }

    public List<StepRow> provisioningSteps(String provisioningId) {
        return jdbc.query("""
                SELECT * FROM tenant_provisioning_step WHERE provisioning_id = ? ORDER BY step_code
                """, (rs, i) -> new StepRow(rs.getString("step_code"), rs.getString("status"),
                rs.getInt("attempts"), rs.getString("error"), instant(rs, "started_at"),
                instant(rs, "finished_at")), provisioningId);
    }

    public Optional<IdemRecord> findIdempotency(String scope, String key) {
        return jdbc.query("""
                        SELECT request_hash, response_json FROM idempotency_record
                        WHERE scope = ? AND idempotency_key = ?
                        """, (rs, i) -> new IdemRecord(rs.getString("request_hash"),
                        rs.getString("response_json")), scope, key).stream().findFirst();
    }

    public void insertIdempotency(String scope, String key, String hash, String responseJson,
                                  Instant now) {
        try {
            jdbc.update("""
                    INSERT INTO idempotency_record (scope, idempotency_key, request_hash,
                        response_json, created_at)
                    VALUES (?, ?, ?, ?, ?)
                    """, scope, key, hash, responseJson, Timestamp.from(now));
        } catch (DuplicateKeyException ignored) {
            // 并发同键：先写入者生效
        }
    }

    public boolean acquireLock(String tenantId, String operation, String owner, Instant now,
                               Instant expiresAt) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tenant_operation_lock WHERE tenant_id = ?", Integer.class, tenantId);
        if (existing != null && existing > 0) {
            Timestamp expires = jdbc.queryForObject("""
                    SELECT expires_at FROM tenant_operation_lock WHERE tenant_id = ?
                    """, Timestamp.class, tenantId);
            if (expires != null && expires.toInstant().isAfter(now)) {
                return false;
            }
            jdbc.update("""
                    UPDATE tenant_operation_lock SET operation = ?, locked_at = ?, expires_at = ?, owner = ?
                    WHERE tenant_id = ?
                    """, operation, Timestamp.from(now), Timestamp.from(expiresAt), owner, tenantId);
            return true;
        }
        jdbc.update("""
                INSERT INTO tenant_operation_lock (tenant_id, operation, locked_at, expires_at, owner)
                VALUES (?, ?, ?, ?, ?)
                """, tenantId, operation, Timestamp.from(now), Timestamp.from(expiresAt), owner);
        return true;
    }

    public void releaseLock(String tenantId) {
        jdbc.update("DELETE FROM tenant_operation_lock WHERE tenant_id = ?", tenantId);
    }

    public List<SuiteRow> listSuites(String industryCode, String status, String keyword) {
        StringBuilder sql = new StringBuilder("SELECT * FROM suite_package WHERE 1 = 1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (industryCode != null && !industryCode.isBlank()) {
            sql.append(" AND industry_code = ?");
            args.add(industryCode);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (suite_code LIKE ? OR suite_name LIKE ?)");
            args.add("%" + keyword + "%");
            args.add("%" + keyword + "%");
        }
        sql.append(" ORDER BY suite_code");
        return jdbc.query(sql.toString(), (rs, i) -> mapSuite(rs), args.toArray());
    }

    public Optional<SuiteRow> findSuite(String suiteCode) {
        return jdbc.query("SELECT * FROM suite_package WHERE suite_code = ?",
                (rs, i) -> mapSuite(rs), suiteCode).stream().findFirst();
    }

    public Optional<SuiteVersionRow> findSuiteVersion(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT * FROM suite_package_version WHERE suite_code = ? AND version = ?
                        """, (rs, i) -> mapSuiteVersion(rs), suiteCode, version).stream().findFirst();
    }

    public List<SuiteUnitRow> suiteUnits(String suiteCode, String version) {
        return jdbc.query("""
                SELECT * FROM suite_unit WHERE suite_code = ? AND version = ? ORDER BY sort_order
                """, (rs, i) -> new SuiteUnitRow(rs.getString("unit_code"), rs.getString("app_ids"),
                rs.getBoolean("required"), rs.getBoolean("default_enabled"),
                rs.getString("config_json")), suiteCode, version);
    }

    public List<SuiteFlagRow> suiteFlags(String suiteCode, String version) {
        return jdbc.query("""
                SELECT * FROM suite_feature_flag WHERE suite_code = ? AND version = ?
                """, (rs, i) -> new SuiteFlagRow(rs.getString("flag_key"),
                rs.getString("default_value"), rs.getString("value_type"),
                rs.getString("unit_code")), suiteCode, version);
    }

    public void insertInstall(String installId, String tenantId, String suiteCode, String version,
                              String status, String mode, String currentStep, String idempotencyKey,
                              String requestHash, String optionsJson, String createdBy, Instant now) {
        jdbc.update("""
                INSERT INTO tenant_suite_install (install_id, tenant_id, suite_code, suite_version,
                    status, mode, sample_data, idempotency_key, request_hash, options_json,
                    current_step, revision, started_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?, FALSE, ?, ?, ?, ?, 1, ?, ?)
                """, installId, tenantId, suiteCode, version, status, mode, idempotencyKey,
                requestHash, optionsJson, currentStep, Timestamp.from(now), createdBy);
    }

    public Optional<InstallRow> findInstall(String installId) {
        return jdbc.query("SELECT * FROM tenant_suite_install WHERE install_id = ?",
                (rs, i) -> mapInstall(rs), installId).stream().findFirst();
    }

    public Optional<InstallRow> findInstallByKey(String tenantId, String idempotencyKey) {
        return jdbc.query("""
                        SELECT * FROM tenant_suite_install
                        WHERE tenant_id = ? AND idempotency_key = ?
                        ORDER BY started_at DESC
                        """, (rs, i) -> mapInstall(rs), tenantId, idempotencyKey)
                .stream().findFirst();
    }

    public List<InstallRow> listInstalls(String tenantId) {
        return jdbc.query("""
                SELECT * FROM tenant_suite_install WHERE tenant_id = ? ORDER BY started_at DESC
                """, (rs, i) -> mapInstall(rs), tenantId);
    }

    public Optional<InstallRow> findActiveInstall(String tenantId, String suiteCode) {
        return jdbc.query("""
                        SELECT * FROM tenant_suite_install
                        WHERE tenant_id = ? AND suite_code = ? AND status IN ('INSTALLED','UPGRADING')
                        ORDER BY started_at DESC
                        """, (rs, i) -> mapInstall(rs), tenantId, suiteCode).stream().findFirst();
    }

    public void updateInstall(String installId, String status, String currentStep, String lastError,
                              String suiteVersion, Instant finishedAt) {
        jdbc.update("""
                UPDATE tenant_suite_install SET status = ?, current_step = ?, last_error = ?,
                    suite_version = COALESCE(?, suite_version), finished_at = ?, revision = revision + 1
                WHERE install_id = ?
                """, status, currentStep, lastError, suiteVersion, ts(finishedAt), installId);
    }

    public void insertInstallStep(String installId, String stepCode, Instant now) {
        jdbc.update("""
                INSERT INTO tenant_suite_install_step (install_id, step_code, status, attempts, started_at)
                VALUES (?, ?, 'PENDING', 0, ?)
                """, installId, stepCode, Timestamp.from(now));
    }

    public void updateInstallStep(String installId, String stepCode, String status, String payloadJson,
                                  String error, Instant finishedAt) {
        jdbc.update("""
                UPDATE tenant_suite_install_step SET status = ?, attempts = attempts + 1,
                    payload_json = ?, error = ?, finished_at = ?
                WHERE install_id = ? AND step_code = ?
                """, status, payloadJson, error, ts(finishedAt), installId, stepCode);
    }

    public List<StepRow> installSteps(String installId) {
        return jdbc.query("""
                SELECT * FROM tenant_suite_install_step WHERE install_id = ? ORDER BY step_code
                """, (rs, i) -> new StepRow(rs.getString("step_code"), rs.getString("status"),
                rs.getInt("attempts"), rs.getString("error"), instant(rs, "started_at"),
                instant(rs, "finished_at")), installId);
    }

    public void upsertUnitSubscription(String tenantId, String unitCode, String source,
                                       String suiteCode, String appIds, String suiteVersion,
                                       String status, Instant now) {
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_unit_subscription
                WHERE tenant_id = ? AND unit_code = ? AND source = ? AND suite_code = ?
                """, Integer.class, tenantId, unitCode, source, suiteCode);
        if (existing != null && existing > 0) {
            jdbc.update("""
                    UPDATE tenant_unit_subscription SET app_ids = ?, suite_version = ?, status = ?,
                        effective_at = ?, expire_at = NULL
                    WHERE tenant_id = ? AND unit_code = ? AND source = ? AND suite_code = ?
                    """, appIds, suiteVersion, status, Timestamp.from(now), tenantId, unitCode,
                    source, suiteCode);
            return;
        }
        jdbc.update("""
                INSERT INTO tenant_unit_subscription (tenant_id, unit_code, source, suite_code,
                    app_ids, suite_version, status, effective_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, tenantId, unitCode, source, suiteCode, appIds, suiteVersion, status,
                Timestamp.from(now));
    }

    public List<UnitSubscriptionRow> subscribedUnits(String tenantId) {
        return jdbc.query("""
                SELECT * FROM tenant_unit_subscription WHERE tenant_id = ? AND status = 'SUBSCRIBED'
                ORDER BY unit_code
                """, (rs, i) -> new UnitSubscriptionRow(rs.getString("unit_code"),
                rs.getString("source"), rs.getString("suite_code"), rs.getString("app_ids"),
                rs.getString("status")), tenantId);
    }

    public void disableSuiteUnits(String tenantId, String suiteCode, Instant now) {
        jdbc.update("""
                UPDATE tenant_unit_subscription SET status = 'DISABLED', expire_at = ?
                WHERE tenant_id = ? AND suite_code = ? AND status = 'SUBSCRIBED'
                """, Timestamp.from(now), tenantId, suiteCode);
    }

    public void deleteEntitlements(String tenantId) {
        jdbc.update("DELETE FROM tenant_entitlement WHERE tenant_id = ?", tenantId);
    }

    public void insertEntitlement(String tenantId, String key, String valueJson, String valueType,
                                  String source, int version, Instant now) {
        jdbc.update("""
                INSERT INTO tenant_entitlement (tenant_id, entitlement_key, value_json, value_type,
                    source, effective_at, expire_at, version, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?)
                """, tenantId, key, valueJson, valueType, source, Timestamp.from(now), version,
                Timestamp.from(now));
    }

    public List<String> reconcileTenantIds() {
        return jdbc.queryForList("""
                SELECT tenant_id FROM tenant
                WHERE status IN ('ACTIVE','PROVISIONING','SUSPENDED') AND subscription_id IS NOT NULL
                ORDER BY tenant_id
                """, String.class);
    }

    public List<EntitlementRow> entitlements(String tenantId) {        return jdbc.query("""
                SELECT * FROM tenant_entitlement WHERE tenant_id = ? ORDER BY entitlement_key
                """, (rs, i) -> new EntitlementRow(rs.getString("entitlement_key"),
                rs.getString("value_json"), rs.getString("value_type"),
                rs.getString("source")), tenantId);
    }

    public void upsertFeatureFlag(String tenantId, String flagKey, boolean enabled, String source,
                                  String updatedBy, Instant now) {
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_feature_flag WHERE tenant_id = ? AND flag_key = ?
                """, Integer.class, tenantId, flagKey);
        if (existing != null && existing > 0) {
            jdbc.update("""
                    UPDATE tenant_feature_flag SET enabled = ?, source = ?, updated_by = ?, updated_at = ?
                    WHERE tenant_id = ? AND flag_key = ?
                    """, enabled, source, updatedBy, Timestamp.from(now), tenantId, flagKey);
            return;
        }
        jdbc.update("""
                INSERT INTO tenant_feature_flag (tenant_id, flag_key, enabled, source, updated_by, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, tenantId, flagKey, enabled, source, updatedBy, Timestamp.from(now));
    }

    public List<FeatureFlagRow> featureFlags(String tenantId) {
        return jdbc.query("""
                SELECT * FROM tenant_feature_flag WHERE tenant_id = ?
                """, (rs, i) -> new FeatureFlagRow(rs.getString("flag_key"),
                rs.getBoolean("enabled"), rs.getString("source")), tenantId);
    }

    private static TenantRow mapTenant(ResultSet rs) throws SQLException {
        return new TenantRow(rs.getString("tenant_id"), rs.getString("tenant_code"),
                rs.getString("tenant_name"), rs.getInt("isolation_level"),
                rs.getString("plan_code"), rs.getString("status"), rs.getInt("seat_quota"),
                rs.getString("industry_code"), rs.getString("subscription_id"),
                rs.getInt("entitlement_version"), instant(rs, "trial_expire_at"),
                instant(rs, "service_expire_at"));
    }

    private static ProvisioningRow mapProvisioning(ResultSet rs) throws SQLException {
        return new ProvisioningRow(rs.getString("provisioning_id"), rs.getString("tenant_id"),
                rs.getString("status"), rs.getString("current_step"), rs.getString("last_error"),
                instant(rs, "started_at"), instant(rs, "finished_at"),
                rs.getString("request_json"));
    }

    private static SuiteRow mapSuite(ResultSet rs) throws SQLException {
        return new SuiteRow(rs.getString("suite_code"), rs.getString("suite_name"),
                rs.getString("industry_code"), rs.getString("status"),
                rs.getString("latest_version"), rs.getString("description"),
                rs.getString("vendor"));
    }

    private static SuiteVersionRow mapSuiteVersion(ResultSet rs) throws SQLException {
        return new SuiteVersionRow(rs.getString("suite_code"), rs.getString("version"),
                rs.getString("manifest_json"), rs.getString("checksum"), rs.getString("status"),
                instant(rs, "published_at"));
    }

    private static InstallRow mapInstall(ResultSet rs) throws SQLException {
        return new InstallRow(rs.getString("install_id"), rs.getString("tenant_id"),
                rs.getString("suite_code"), rs.getString("suite_version"), rs.getString("status"),
                rs.getString("mode"), rs.getString("current_step"), rs.getString("last_error"),
                instant(rs, "started_at"), instant(rs, "finished_at"),
                rs.getString("idempotency_key"));
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
