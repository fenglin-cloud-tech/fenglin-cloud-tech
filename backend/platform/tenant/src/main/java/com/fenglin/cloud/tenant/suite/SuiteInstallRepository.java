package com.fenglin.cloud.tenant.suite;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 套件安装实例、步骤、单元订阅与预置内容落地记录的读写。
 * 所有租户级查询显式带 tenant_id，与 RLS 形成双保险。
 */
@Repository
public class SuiteInstallRepository {

    public static final String INSTALLING = "INSTALLING";
    public static final String INSTALLED = "INSTALLED";
    public static final String FAILED = "FAILED";
    public static final String UPGRADING = "UPGRADING";
    public static final String UNINSTALLING = "UNINSTALLING";
    public static final String UNINSTALLED = "UNINSTALLED";

    public static final String STEP_PENDING = "PENDING";
    public static final String STEP_RUNNING = "RUNNING";
    public static final String STEP_DONE = "DONE";
    public static final String STEP_FAILED = "FAILED";
    public static final String STEP_SKIPPED = "SKIPPED";

    private final JdbcTemplate jdbc;

    public SuiteInstallRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 安装实例

    private static final String INSTALL_COLUMNS = """
            install_id, tenant_id, suite_code, suite_version, status, operation, mode, sample_data,
            idempotency_key, request_hash, options_json, current_step, revision, last_error,
            provisioning_id, started_at, finished_at, created_by, created_at, updated_at
            """;

    /**
     * 安装记录，作为租户平台域内部传递的数据载体。
     */
    public record InstallRow(String installId, String tenantId, String suiteCode,
                             String suiteVersion, String status, String operation, String mode,
                             boolean sampleData,
                             String idempotencyKey, String requestHash, String optionsJson,
                             String currentStep, int revision, String lastError,
                             String provisioningId, Instant startedAt, Instant finishedAt,
                             String createdBy, Instant createdAt, Instant updatedAt) {
    }

    public InstallRow insertInstall(String tenantId, String suiteCode, String suiteVersion,
                                    String mode, boolean sampleData, String idempotencyKey,
                                    String requestHash, String optionsJson, String provisioningId,
                                    String createdBy) {
        Instant now = Instant.now();
        InstallRow row = new InstallRow("ins_" + token(), tenantId, suiteCode, suiteVersion,
                INSTALLING, "INSTALL", mode, sampleData, idempotencyKey, requestHash, optionsJson,
                "VALIDATE", 0, null, provisioningId, now, null, createdBy, now, now);
        jdbc.update("""
                        INSERT INTO tenant_suite_install (install_id, tenant_id, suite_code,
                            suite_version, status, operation, mode, sample_data, idempotency_key,
                            request_hash, options_json, current_step, revision, provisioning_id,
                            started_at, created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.installId(), row.tenantId(), row.suiteCode(), row.suiteVersion(),
                row.status(), row.operation(), row.mode(), row.sampleData(),
                row.idempotencyKey(), row.requestHash(), row.optionsJson(), row.currentStep(),
                row.revision(), row.provisioningId(), Timestamp.from(now), row.createdBy(),
                Timestamp.from(now), Timestamp.from(now));
        return row;
    }

    /**
     * 查询安装，入参依次为安装。
     *
     * @param installId 安装
     *
     * @return 安装
     */
    public Optional<InstallRow> findInstall(String installId) {
        return jdbc.query("SELECT " + INSTALL_COLUMNS
                        + " FROM tenant_suite_install WHERE install_id = ?",
                installMapper(), installId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public List<InstallRow> findInstalls(String tenantId, String suiteCode) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + INSTALL_COLUMNS
                + " FROM tenant_suite_install WHERE tenant_id = ?");
        params.add(tenantId);
        if (suiteCode != null && !suiteCode.isBlank()) {
            sql.append(" AND suite_code = ?");
            params.add(suiteCode);
        }
        sql.append(" ORDER BY started_at DESC");
        return jdbc.query(sql.toString(), installMapper(), params.toArray());
    }

    public Optional<InstallRow> findByIdempotency(String tenantId, String suiteCode,
                                                  String suiteVersion, String idempotencyKey) {
        return jdbc.query("SELECT " + INSTALL_COLUMNS + """
                         FROM tenant_suite_install
                        WHERE tenant_id = ? AND suite_code = ? AND suite_version = ?
                          AND idempotency_key = ?
                        """,
                installMapper(), tenantId, suiteCode, suiteVersion, idempotencyKey)
                .stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public Optional<InstallRow> findActive(String tenantId, String suiteCode) {
        return jdbc.query("SELECT " + INSTALL_COLUMNS + """
                         FROM tenant_suite_install
                        WHERE tenant_id = ? AND suite_code = ?
                          AND status IN ('INSTALLING', 'UPGRADING', 'UNINSTALLING')
                        ORDER BY started_at DESC
                        """,
                installMapper(), tenantId, suiteCode).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public Optional<InstallRow> findInstalled(String tenantId, String suiteCode) {
        return jdbc.query("SELECT " + INSTALL_COLUMNS + """
                         FROM tenant_suite_install
                        WHERE tenant_id = ? AND suite_code = ? AND status = 'INSTALLED'
                        ORDER BY started_at DESC
                        """,
                installMapper(), tenantId, suiteCode).stream().findFirst();
    }

    public void updateInstall(String installId, String status, String currentStep,
                              String lastError, Instant finishedAt, int revision) {
        jdbc.update("""
                        UPDATE tenant_suite_install
                           SET status = ?, current_step = ?, last_error = ?, finished_at = ?,
                               revision = revision + 1, updated_at = ?
                         WHERE install_id = ?
                        """,
                status, currentStep, truncate(lastError, 1000),
                finishedAt == null ? null : Timestamp.from(finishedAt),
                Timestamp.from(Instant.now()), installId);
    }

    /**
     * 更新安装，入参依次为安装、套件。
     *
     * @param installId 安装
     *
     * @param suiteVersion 套件
     */
    public void updateInstallVersion(String installId, String suiteVersion) {
        jdbc.update("""
                        UPDATE tenant_suite_install SET suite_version = ?, revision = revision + 1,
                               updated_at = ? WHERE install_id = ?
                        """,
                suiteVersion, Timestamp.from(Instant.now()), installId);
    }

    /**
     * 更新相关数据，入参依次为安装、operation 入参、JSON。
     *
     * @param installId 安装
     *
     * @param operation operation 入参
     *
     * @param optionsJson JSON
     */
    public void updateOperation(String installId, String operation, String optionsJson) {
        jdbc.update("""
                        UPDATE tenant_suite_install SET operation = ?, options_json = ?,
                               revision = revision + 1, updated_at = ?
                         WHERE install_id = ?
                        """,
                operation, optionsJson, Timestamp.from(Instant.now()), installId);
    }

    // ---------------------------------------------------------------- 步骤

    private static final String STEP_COLUMNS = """
            install_id, step_code, status, attempts, payload_json, error, started_at, finished_at
            """;

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record StepRow(String installId, String stepCode, String status, int attempts,
                          String payloadJson, String error, Instant startedAt,
                          Instant finishedAt) {
    }

    /**
     * 写入相关数据，入参依次为安装、stepCodes 入参。
     *
     * @param installId 安装
     *
     * @param stepCodes stepCodes 入参
     */
    public void insertSteps(String installId, List<String> stepCodes) {
        for (String stepCode : stepCodes) {
            Integer exists = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM tenant_suite_install_step
                             WHERE install_id = ? AND step_code = ?
                            """, Integer.class, installId, stepCode);
            if (exists != null && exists > 0) {
                // 安装/升级/卸载共用同一实例时，重跑步骤只重置状态，不重复插入主键。
                jdbc.update("""
                                UPDATE tenant_suite_install_step
                                   SET status = 'PENDING', attempts = 0, payload_json = NULL,
                                       error = NULL, started_at = NULL, finished_at = NULL
                                 WHERE install_id = ? AND step_code = ?
                                """, installId, stepCode);
                continue;
            }
            jdbc.update("""
                            INSERT INTO tenant_suite_install_step
                                (install_id, step_code, status, attempts)
                            VALUES (?, ?, 'PENDING', 0)
                            """, installId, stepCode);
        }
    }

    /**
     * 查询相关数据，入参依次为安装。
     *
     * @param installId 安装
     *
     * @return 相关数据
     */
    public List<StepRow> findSteps(String installId) {
        return jdbc.query("SELECT " + STEP_COLUMNS + """
                         FROM tenant_suite_install_step
                        WHERE install_id = ?
                        ORDER BY CASE step_code
                            WHEN 'VALIDATE' THEN 1 WHEN 'CREATE_INSTALL' THEN 2
                            WHEN 'RESOLVE_EXTENSIONS' THEN 3 WHEN 'MATERIALIZE_APPS' THEN 4
                            WHEN 'APPLY_ROLES' THEN 5 WHEN 'APPLY_ENTITLEMENTS' THEN 6
                            WHEN 'PROVISION_EXTENSION_SCHEMA' THEN 7 WHEN 'BIND_CONNECTORS' THEN 8
                            WHEN 'BOOTSTRAP_MASTER_DATA' THEN 9 WHEN 'BOOTSTRAP_KPI' THEN 10
                            WHEN 'SAMPLE_DOCS' THEN 11 WHEN 'APPLY_DATA_SCOPE' THEN 12
                            WHEN 'PUBLISH_EVENT' THEN 13 WHEN 'ACTIVATE' THEN 14
                            WHEN 'SNAPSHOT_CONFIG' THEN 15 WHEN 'APPLY_UNIT_ADD' THEN 16
                            WHEN 'APPLY_UNIT_DEPRECATE' THEN 17 WHEN 'APPLY_CONFIG' THEN 18
                            WHEN 'APPLY_KPI' THEN 19 WHEN 'DISABLE_APPS' THEN 20
                            WHEN 'REVOKE_ENTITLEMENTS' THEN 21 WHEN 'DISABLE_ROLES' THEN 22
                            WHEN 'MARK_DISABLED' THEN 23 WHEN 'FINALIZE' THEN 24
                            ELSE 99 END
                        """,
                stepMapper(), installId);
    }

    /** 抢占步骤：只有 PENDING/FAILED 能被置为 RUNNING，返回 false 表示已被其它线程执行。 */
    public boolean claimStep(String installId, String stepCode) {
        return jdbc.update("""
                        UPDATE tenant_suite_install_step
                           SET status = 'RUNNING', attempts = attempts + 1, started_at = ?, error = NULL
                         WHERE install_id = ? AND step_code = ? AND status IN ('PENDING', 'FAILED')
                        """,
                Timestamp.from(Instant.now()), installId, stepCode) > 0;
    }

    public void finishStep(String installId, String stepCode, String status,
                           String payloadJson, String error) {
        jdbc.update("""
                        UPDATE tenant_suite_install_step
                           SET status = ?, payload_json = ?, error = ?, finished_at = ?
                         WHERE install_id = ? AND step_code = ?
                        """,
                status, truncate(payloadJson, 4000), truncate(error, 1000),
                Timestamp.from(Instant.now()), installId, stepCode);
    }

    /**
     * 处理相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void resetStepsAfterFailure(String installId) {
        jdbc.update("""
                        UPDATE tenant_suite_install_step SET status = 'PENDING', error = NULL
                         WHERE install_id = ? AND status IN ('FAILED', 'RUNNING')
                        """, installId);
    }

    /**
     * 处理相关数据，入参依次为安装。
     *
     * @param installId 安装
     */
    public void resetAllSteps(String installId) {
        jdbc.update("""
                        UPDATE tenant_suite_install_step
                           SET status = 'PENDING', payload_json = NULL, error = NULL,
                               started_at = NULL, finished_at = NULL
                         WHERE install_id = ?
                        """, installId);
    }

    // ---------------------------------------------------------------- 单元订阅

    public void subscribeUnit(String tenantId, String unitCode, String suiteCode,
                              String suiteVersion, List<String> appIds, String installId,
                              String updatedBy) {
        String apps = SuiteJson.canonical(appIds);
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                        UPDATE tenant_unit_subscription
                           SET app_ids = ?, suite_version = ?, status = 'SUBSCRIBED',
                               install_id = ?, effective_at = ?, expire_at = NULL, updated_by = ?
                         WHERE tenant_id = ? AND unit_code = ? AND source = 'SUITE'
                           AND suite_code = ?
                        """,
                apps, suiteVersion, installId, now, updatedBy, tenantId, unitCode, suiteCode);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO tenant_unit_subscription (tenant_id, unit_code, source,
                                suite_code, app_ids, suite_version, status, install_id,
                                effective_at, updated_by)
                            VALUES (?, ?, 'SUITE', ?, ?, ?, 'SUBSCRIBED', ?, ?, ?)
                            """,
                    tenantId, unitCode, suiteCode, apps, suiteVersion, installId, now,
                    updatedBy);
        }
    }

    /**
     * 停用相关数据，入参依次为租户标识、编码、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param unitCode 编码
     *
     * @param suiteCode 套件编码
     */
    public void disableUnit(String tenantId, String unitCode, String suiteCode) {
        jdbc.update("""
                        UPDATE tenant_unit_subscription SET status = 'DISABLED', effective_at = ?
                         WHERE tenant_id = ? AND unit_code = ? AND suite_code = ?
                           AND source = 'SUITE'
                        """,
                Timestamp.from(Instant.now()), tenantId, unitCode, suiteCode);
    }

    /**
     * 停用套件，入参依次为租户标识、套件编码、updatedBy 入参。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @param updatedBy updatedBy 入参
     *
     * @return 套件
     */
    public int disableSuiteUnits(String tenantId, String suiteCode, String updatedBy) {        return jdbc.update("""
                        UPDATE tenant_unit_subscription
                           SET status = 'DISABLED', effective_at = ?, updated_by = ?
                         WHERE tenant_id = ? AND suite_code = ? AND source = 'SUITE'
                           AND status = 'SUBSCRIBED'
                        """,
                Timestamp.from(Instant.now()), updatedBy, tenantId, suiteCode);
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<String> activeUnitCodes(String tenantId) {
        return jdbc.query("""
                        SELECT DISTINCT unit_code FROM tenant_unit_subscription
                         WHERE tenant_id = ? AND status = 'SUBSCRIBED'
                         ORDER BY unit_code
                        """,
                (rs, i) -> rs.getString("unit_code"), tenantId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、套件编码。
     *
     * @param tenantId 租户标识
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public List<String> activeUnitCodes(String tenantId, String suiteCode) {
        return jdbc.query("""
                        SELECT DISTINCT unit_code FROM tenant_unit_subscription
                         WHERE tenant_id = ? AND suite_code = ? AND status = 'SUBSCRIBED'
                         ORDER BY unit_code
                        """,
                (rs, i) -> rs.getString("unit_code"), tenantId, suiteCode);
    }

    // ---------------------------------------------------------------- 预置内容落地

    public void applyBootstrap(String tenantId, String bootstrapType, String dataSet,
                               String naturalKey, String ownerDomain, String suiteCode,
                               String suiteVersion, String installId, String payloadJson,
                               boolean sample) {
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                        UPDATE tenant_suite_bootstrap
                           SET owner_domain = ?, suite_code = ?, suite_version = ?, install_id = ?,
                               payload_json = ?, sample_flag = ?, updated_at = ?
                         WHERE tenant_id = ? AND bootstrap_type = ? AND data_set = ?
                           AND natural_key = ?
                        """,
                ownerDomain, suiteCode, suiteVersion, installId, payloadJson, sample, now,
                tenantId, bootstrapType, dataSet, naturalKey);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO tenant_suite_bootstrap (tenant_id, bootstrap_type,
                                data_set, natural_key, owner_domain, suite_code, suite_version,
                                install_id, payload_json, sample_flag, applied_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    tenantId, bootstrapType, dataSet, naturalKey, ownerDomain, suiteCode,
                    suiteVersion, installId, payloadJson, sample, now, now);
        }
    }

    /**
     * 统计相关数据，入参依次为租户标识、安装、bootstrapType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param installId 安装
     *
     * @param bootstrapType bootstrapType 入参
     *
     * @return 相关数据
     */
    public int countBootstrap(String tenantId, String installId, String bootstrapType) {
        Integer count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM tenant_suite_bootstrap
                         WHERE tenant_id = ? AND install_id = ? AND bootstrap_type = ?
                        """, Integer.class, tenantId, installId, bootstrapType);
        return count == null ? 0 : count;
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、bootstrapType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param bootstrapType bootstrapType 入参
     *
     * @return 相关数据
     */
    public List<Map<String, Object>> listBootstrap(String tenantId, String bootstrapType) {
        List<Map<String, Object>> result = new ArrayList<>();
        jdbc.query("""
                        SELECT data_set, natural_key, owner_domain, suite_code, suite_version,
                               payload_json, sample_flag
                          FROM tenant_suite_bootstrap
                         WHERE tenant_id = ? AND bootstrap_type = ?
                         ORDER BY data_set, natural_key
                        """,
                rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("dataSet", rs.getString("data_set"));
                    row.put("naturalKey", rs.getString("natural_key"));
                    row.put("ownerDomain", rs.getString("owner_domain"));
                    row.put("suiteCode", rs.getString("suite_code"));
                    row.put("suiteVersion", rs.getString("suite_version"));
                    row.put("payload", readMap(rs.getString("payload_json")));
                    row.put("sample", rs.getBoolean("sample_flag"));
                    result.add(row);
                }, tenantId, bootstrapType);
        return result;
    }

    // ---------------------------------------------------------------- 工具

    static Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return SuiteJson.MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (JsonProcessingException ex) {
            // 摘要字段仅用于展示，解析失败降级为空视图，不影响主流程
            return Map.of();
        }
    }

    static String token() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    }

    static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 3) + "...";
    }

    private RowMapper<InstallRow> installMapper() {
        return (rs, i) -> new InstallRow(rs.getString("install_id"), rs.getString("tenant_id"),
                rs.getString("suite_code"), rs.getString("suite_version"), rs.getString("status"),
                rs.getString("operation"), rs.getString("mode"), rs.getBoolean("sample_data"),
                rs.getString("idempotency_key"), rs.getString("request_hash"),
                rs.getString("options_json"), rs.getString("current_step"),
                rs.getInt("revision"), rs.getString("last_error"),
                rs.getString("provisioning_id"), instant(rs, "started_at"),
                instant(rs, "finished_at"), rs.getString("created_by"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private RowMapper<StepRow> stepMapper() {
        return (rs, i) -> new StepRow(rs.getString("install_id"), rs.getString("step_code"),
                rs.getString("status"), rs.getInt("attempts"), rs.getString("payload_json"),
                rs.getString("error"), instant(rs, "started_at"), instant(rs, "finished_at"));
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
