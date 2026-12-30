package com.fenglin.cloud.tenant.suite;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 租户开通实例与步骤。
 */
@Repository
public class TenantProvisioningRepository {

    public static final String PROVISIONING = "PROVISIONING";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";

    /**
     * P6 统一开通 Saga 步骤（顺序即执行顺序）：
     * 创建租户 → 计费订阅 → 权益快照 → 套件安装 → 管理员账号 → 激活。
     */
    public static final List<String> STEPS = List.of(
            "TENANT_RECORD", "BILLING_SUBSCRIBE", "ENTITLEMENT_SNAPSHOT", "SUITE_INSTALL",
            "ADMIN_ACCOUNT", "ACTIVATE");

    private final JdbcTemplate jdbc;

    public TenantProvisioningRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String COLUMNS = """
            provisioning_id, tenant_id, tenant_code, status, current_step, idempotency_key,
            request_hash, request_json, suite_codes, revision, last_error, started_at, finished_at,
            created_by
            """;

    /**
     * 开通记录，作为租户平台域内部传递的数据载体。
     */
    public record ProvisioningRow(String provisioningId, String tenantId, String tenantCode,
                                  String status, String currentStep, String idempotencyKey,
                                  String requestHash, String requestJson, String suiteCodes,
                                  int revision, String lastError, Instant startedAt,
                                  Instant finishedAt, String createdBy) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record StepRow(String provisioningId, String stepCode, String status, int attempts,
                          String payloadJson, String error, Instant startedAt,
                          Instant finishedAt) {
    }

    public ProvisioningRow insert(String tenantId, String tenantCode, String idempotencyKey,
                                  String requestHash, String requestJson, String suiteCodes,
                                  String actor) {
        Instant now = Instant.now();
        ProvisioningRow row = new ProvisioningRow("prv_" + SuiteInstallRepository.token(),
                tenantId, tenantCode, PROVISIONING, "TENANT_RECORD", idempotencyKey, requestHash,
                requestJson, suiteCodes, 0, null, now, null, actor);
        jdbc.update("""
                        INSERT INTO tenant_provisioning (provisioning_id, tenant_id, tenant_code,
                            status, current_step, idempotency_key, request_hash, request_json,
                            suite_codes, revision, started_at, created_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.provisioningId(), tenantId, tenantCode, row.status(), row.currentStep(),
                idempotencyKey, requestHash, requestJson, suiteCodes, 0, Timestamp.from(now),
                actor);
        for (String step : STEPS) {
            jdbc.update("""
                            INSERT INTO tenant_provisioning_step
                                (provisioning_id, step_code, status, attempts)
                            VALUES (?, ?, 'PENDING', 0)
                            """, row.provisioningId(), step);
        }
        return row;
    }

    /**
     * 查询相关数据，入参依次为开通。
     *
     * @param provisioningId 开通
     *
     * @return 相关数据
     */
    public Optional<ProvisioningRow> find(String provisioningId) {
        return jdbc.query("SELECT " + COLUMNS
                        + " FROM tenant_provisioning WHERE provisioning_id = ?",
                mapper(), provisioningId).stream().findFirst();
    }

    /**
     * 查询幂等，入参依次为租户标识、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     *
     * @return 幂等
     */
    public Optional<ProvisioningRow> findByIdempotency(String tenantId, String key) {
        return jdbc.query("SELECT " + COLUMNS + """
                         FROM tenant_provisioning
                        WHERE tenant_id = ? AND idempotency_key = ?
                        """, mapper(), tenantId, key).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Optional<ProvisioningRow> findLatest(String tenantId) {
        return jdbc.query("SELECT " + COLUMNS + """
                         FROM tenant_provisioning WHERE tenant_id = ?
                        ORDER BY started_at DESC
                        """, mapper(), tenantId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为开通。
     *
     * @param provisioningId 开通
     *
     * @return 相关数据
     */
    public List<StepRow> steps(String provisioningId) {
        return jdbc.query("""
                        SELECT provisioning_id, step_code, status, attempts, payload_json, error,
                               started_at, finished_at
                          FROM tenant_provisioning_step WHERE provisioning_id = ?
                        ORDER BY CASE step_code WHEN 'TENANT_RECORD' THEN 1
                            WHEN 'BILLING_SUBSCRIBE' THEN 2
                            WHEN 'ENTITLEMENT_SNAPSHOT' THEN 3
                            WHEN 'SUITE_INSTALL' THEN 4
                            WHEN 'ADMIN_ACCOUNT' THEN 5
                            WHEN 'ACTIVATE' THEN 6 ELSE 9 END
                        """,
                (rs, i) -> new StepRow(rs.getString("provisioning_id"),
                        rs.getString("step_code"), rs.getString("status"),
                        rs.getInt("attempts"), rs.getString("payload_json"),
                        rs.getString("error"), instant(rs, "started_at"),
                        instant(rs, "finished_at")), provisioningId);
    }

    /**
     * 处理相关数据，入参依次为开通、编码。
     *
     * @param provisioningId 开通
     *
     * @param stepCode 编码
     *
     * @return 相关数据
     */
    public boolean claimStep(String provisioningId, String stepCode) {
        return jdbc.update("""
                        UPDATE tenant_provisioning_step
                           SET status = 'RUNNING', attempts = attempts + 1, started_at = ?, error = NULL
                         WHERE provisioning_id = ? AND step_code = ?
                           AND status IN ('PENDING', 'FAILED')
                        """,
                Timestamp.from(Instant.now()), provisioningId, stepCode) > 0;
    }

    public void finishStep(String provisioningId, String stepCode, String status,
                           String payloadJson, String error) {
        jdbc.update("""
                        UPDATE tenant_provisioning_step
                           SET status = ?, payload_json = ?, error = ?, finished_at = ?
                         WHERE provisioning_id = ? AND step_code = ?
                        """,
                status, SuiteInstallRepository.truncate(payloadJson, 4000),
                SuiteInstallRepository.truncate(error, 1000), Timestamp.from(Instant.now()),
                provisioningId, stepCode);
    }

    /**
     * 处理相关数据，入参依次为开通。
     *
     * @param provisioningId 开通
     */
    public void resetFailedSteps(String provisioningId) {
        jdbc.update("""
                        UPDATE tenant_provisioning_step SET status = 'PENDING', error = NULL
                         WHERE provisioning_id = ? AND status IN ('FAILED', 'RUNNING')
                        """, provisioningId);
    }

    public void update(String provisioningId, String status, String currentStep, String lastError,
                       Instant finishedAt) {
        jdbc.update("""
                        UPDATE tenant_provisioning
                           SET status = ?, current_step = ?, last_error = ?, finished_at = ?,
                               revision = revision + 1
                         WHERE provisioning_id = ?
                        """,
                status, currentStep, SuiteInstallRepository.truncate(lastError, 1000),
                finishedAt == null ? null : Timestamp.from(finishedAt), provisioningId);
    }

    private RowMapper<ProvisioningRow> mapper() {
        return (rs, i) -> new ProvisioningRow(rs.getString("provisioning_id"),
                rs.getString("tenant_id"), rs.getString("tenant_code"), rs.getString("status"),
                rs.getString("current_step"), rs.getString("idempotency_key"),
                rs.getString("request_hash"), rs.getString("request_json"),
                rs.getString("suite_codes"), rs.getInt("revision"), rs.getString("last_error"),
                instant(rs, "started_at"), instant(rs, "finished_at"),
                rs.getString("created_by"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
