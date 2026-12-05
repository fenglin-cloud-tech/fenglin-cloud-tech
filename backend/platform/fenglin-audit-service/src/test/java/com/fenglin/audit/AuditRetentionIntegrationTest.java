package com.fenglin.audit;

import com.fenglin.audit.service.AuditArchiveService;
import com.fenglin.audit.service.AuditPartitionMaintainer;
import com.fenglin.audit.service.AuditRetentionPolicyService;
import com.fenglin.audit.service.AuditRetirementService;
import com.fenglin.audit.service.AuditService;
import com.fenglin.audit.storage.AuditArchiveStorage;
import com.fenglin.audit.storage.LocalAuditArchiveStorage;
import com.fenglin.audit.web.dto.ArchiveView;
import com.fenglin.audit.web.dto.ChainVerifyResult;
import com.fenglin.audit.web.dto.RecordAuditRequest;
import com.fenglin.audit.web.dto.RestoreDrillResult;
import com.fenglin.audit.web.dto.RetentionPolicyRequest;
import com.fenglin.audit.web.dto.RetentionPolicyView;
import com.fenglin.audit.web.dto.RetirementView;
import com.fenglin.common.core.BizException;
import com.fenglin.common.tenant.TenantContext;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.common.test.EmbeddedPostgresSupport;
import org.flywaydb.core.Flyway;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 2.4 审计保留/归档真实环境验证：内嵌 PostgreSQL + 本地对象存储。
 * 覆盖 归档 → DETACH → PURGE → 在线查询/链校验返回归档元数据 → legal hold 阻断 →
 * 存储失败不 DETACH → 7 天窗口恢复 → 恢复演练。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "fenglin.audit.partition-maintenance-enabled=true",
                "fenglin.audit.retention.enabled=false",
                "fenglin.db.ddl.self-check-enabled=false"
        })
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuditRetentionIntegrationTest {

    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String JDBC_URL;
    private static final Path ARCHIVE_DIR;

    static {
        EmbeddedPostgresSupport postgres = EmbeddedPostgresSupport.start();
        JDBC_URL = postgres.jdbcUrl();
        Flyway.configure()
                .dataSource(postgres.dataSource())
                .schemas("fenglin_hub")
                .defaultSchema("fenglin_hub")
                .locations("classpath:db/migration")
                .load()
                .migrate();
        try {
            ARCHIVE_DIR = Files.createTempDirectory("fenglin-audit-archive-test");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> JDBC_URL + (JDBC_URL.contains("?") ? "&" : "?") + "currentSchema=fenglin_hub");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE fl_app");
        registry.add("fenglin.db.ddl.url", () -> JDBC_URL);
        registry.add("fenglin.db.ddl.username", () -> "postgres");
        registry.add("fenglin.db.ddl.password", () -> "test");
        registry.add("fenglin.db.ddl.role", () -> "fl_ddl_owner");
        registry.add("fenglin.audit.retention.archive-dir", () -> ARCHIVE_DIR.toString());
    }

    @TestConfiguration
    static class StorageConfig {
        @Bean
        @Primary
        AuditArchiveStorage testArchiveStorage() {
            return new ToggleStorage();
        }
    }

    @Autowired
    private AuditService auditService;
    @Autowired
    private AuditPartitionMaintainer maintainer;
    @Autowired
    private AuditRetirementService retirementService;
    @Autowired
    private AuditArchiveService archiveService;
    @Autowired
    private AuditRetentionPolicyService policyService;
    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private ObjectMapper objectMapper;

    @LocalServerPort
    private int port;

    @Test
    @Order(1)
    void retentionLifecycleArchivesDetachesPurgesAndRestores() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        YearMonth archivedMonth = now.minusMonths(30);
        YearMonth holdMonth = now.minusMonths(20);
        YearMonth retryMonth = now.minusMonths(19);

        // 1) 归档 → DETACH
        prepareMonth(archivedMonth, 1001L, 2);
        prepareMonth(archivedMonth, 1002L, 2);
        assertThat(policyService.effectiveOnlineMonths("STANDARD")).isEqualTo(12);

        retirementService.runOnce(Instant.now());

        RetirementView archived = retirement(archivedMonth);
        assertThat(archived.status()).isEqualTo("RETIRED");
        assertThat(archived.archiveCount()).isEqualTo(2);
        assertThat(partitionExists(archivedMonth)).isFalse();
        assertThat(retiredTableExists(archivedMonth)).isTrue();
        assertThat(archiveFiles(archivedMonth, 1001L)).isTrue();

        List<ArchiveView> archives = archiveService.list(archivedMonth.format(SUFFIX), null, null);
        assertThat(archives).hasSize(2);
        assertThat(archives).allSatisfy(view -> {
            assertThat(view.wormMode()).isEqualTo(AuditArchiveStorage.FILESYSTEM_DEV);
            assertThat(view.archiveSha256()).hasSize(64);
            assertThat(view.firstChainHash()).isNotNull();
            assertThat(view.lastChainHash()).isNotNull();
        });

        // 2) 在线链校验：已退役月份必须返回 ARCHIVED 与归档链头，不能 PASS
        Instant from = archivedMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = archivedMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        ChainVerifyResult tenantVerify = auditService.verifyChain(1001L, from, to);
        assertThat(tenantVerify.status()).isEqualTo(ChainVerifyResult.ARCHIVED);
        assertThat(tenantVerify.valid()).isFalse();
        assertThat(tenantVerify.archivedMonths()).hasSize(1);
        assertThat(tenantVerify.archivedMonths().get(0).firstChainHash()).isNotNull();
        assertThat(tenantVerify.archivedMonths().get(0).archiveUri())
                .as("租户侧不得看到存储 URI").isNull();
        ChainVerifyResult platformVerify = auditService.verifyChain(-1L, from, to, true);
        assertThat(platformVerify.archivedMonths().get(0).archiveUri()).isNotNull();

        // 3) 在线查询返回 archived_months，且租户看不到 URI
        JsonNode listBody = get("/api/hub/v1/admin/audits?from=" + from + "&to=" + to,
                Map.of("X-Tenant-Id", "1001", "X-Permissions", "hub:audit:read")).body().get("data");
        assertThat(listBody.get("archived_months")).hasSize(1);
        assertThat(listBody.get("archived_months").get(0).get("archive_uri")).isNull();
        assertThat(listBody.get("archived_months").get(0).get("first_chain_hash").asText()).isNotBlank();

        // 4) legal hold 阻断整月退役
        prepareMonth(holdMonth, 1001L, 2);
        long holdId = createHold(holdMonth);
        retirementService.runOnce(Instant.now());
        RetirementView blocked = retirement(holdMonth);
        assertThat(blocked.status()).isEqualTo("BLOCKED");
        assertThat(blocked.blockReason()).contains("legal hold");
        assertThat(partitionExists(holdMonth)).isTrue();

        releaseHold(holdId);
        retirementService.runOnce(Instant.now());
        assertThat(retirement(holdMonth).status()).isEqualTo("RETIRED");

        // 5) 对象存储失败时保持在线，不 DETACH；恢复后重试成功
        prepareMonth(retryMonth, 1001L, 2);
        ToggleStorage.fail = true;
        retirementService.runOnce(Instant.now());
        RetirementView failed = retirement(retryMonth);
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(failed.lastError()).contains("模拟对象存储失败");
        assertThat(partitionExists(retryMonth)).isTrue();
        assertThat(retiredTableExists(retryMonth)).isFalse();

        ToggleStorage.fail = false;
        retirementService.runOnce(Instant.now());
        assertThat(retirement(retryMonth).status()).isEqualTo("RETIRED");

        // 6) 7 天后悔窗口内恢复：DETACH 的分区 ATTACH 回父表
        RetirementView restored = retirementService.restore(holdMonth.format(SUFFIX), 2001L);
        assertThat(restored.status()).isEqualTo("RESTORED");
        assertThat(partitionExists(holdMonth)).isTrue();
        retirementService.runOnce(Instant.now());
        assertThat(retirement(holdMonth).status()).as("RESTORED 不再自动退役").isEqualTo("RESTORED");

        // 7) 后悔窗口到期后 PURGE：同事务删链 + DROP 退役分区
        expireRegretWindow(archivedMonth);
        retirementService.runOnce(Instant.now());
        assertThat(retirement(archivedMonth).status()).isEqualTo("PURGED");
        assertThat(retiredTableExists(archivedMonth)).isFalse();
        assertThat(chainRows(archivedMonth)).isZero();
        assertThat(archiveService.list(archivedMonth.format(SUFFIX), null, null))
                .allSatisfy(view -> assertThat(view.status()).isEqualTo("PURGED"));
        assertThat(auditService.verifyChain(1001L, from, to).status())
                .as("PURGED 后仍需返回 ARCHIVED 而不是 PASS")
                .isEqualTo(ChainVerifyResult.ARCHIVED);

        // 8) 恢复演练：从归档对象复算校验和/链连续性
        ArchiveView purgeArchive = archiveService.list(archivedMonth.format(SUFFIX), 1001L, "PURGED").get(0);
        RestoreDrillResult drill = archiveService.restoreDrill(purgeArchive.id(), 2001L);
        assertThat(drill.checksumVerified()).isTrue();
        assertThat(drill.chainVerified()).isTrue();
        assertThat(drill.logChainMatched()).isTrue();
        assertThat(drill.logCount()).isEqualTo(2);
        assertThat(drill.chainCount()).isEqualTo(2);
        assertThat(drill.restoredAt()).isNotNull();
        assertThat(archiveService.list(archivedMonth.format(SUFFIX), 1001L, "PURGED").get(0).restoredAt())
                .isNotNull();
    }

    @Test
    @Order(2)
    void tenantPolicyCanOnlyExtendOnlineMonths() {
        RetentionPolicyView extended = policyService.upsert(new RetentionPolicyRequest(
                "TENANT", 1001L, "STANDARD", 24, 5, true, "监管要求延长"), 2001L);
        assertThat(extended.scope()).isEqualTo("TENANT");
        assertThat(extended.tenantId()).isEqualTo(1001L);
        assertThat(extended.onlineMonths()).isEqualTo(24);
        assertThat(policyService.effectiveOnlineMonths("STANDARD")).isEqualTo(24);

        assertThatThrownBy(() -> policyService.upsert(new RetentionPolicyRequest(
                "TENANT", 1001L, "STANDARD", 6, 5, true, "试图缩短"), 2001L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("只能延长");
    }

    private void prepareMonth(YearMonth month, long tenantId, int rows) {
        maintainer.ensureMonth(month);
        TenantContext.Snapshot previous = TenantContext.get();
        try {
            TenantContext.set(tenantId, null, "SYSTEM", null, false);
            for (int i = 0; i < rows; i++) {
                Instant occurredAt = month.atDay(3 + i).atStartOfDay(ZoneOffset.UTC).toInstant();
                auditService.record(new RecordAuditRequest(null, "IAM_USER_CREATED", "iam", "CREATE", "LOW",
                        2001L, "系统管理员", "USER", "u-" + tenantId + "-" + i, null, null, "ADMIN", null,
                        "SUCCESS", null, occurredAt), false);
            }
        } finally {
            TenantContext.restore(previous);
        }
    }

    private RetirementView retirement(YearMonth month) {
        return retirementService.list(null).stream()
                .filter(row -> row.partitionKey().equals(month.format(SUFFIX)))
                .findFirst()
                .orElseThrow();
    }

    private long createHold(YearMonth month) throws Exception {
        try (Connection connection = ownerConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO fenglin_hub.hub_audit_legal_hold
                         (id, tenant_id, case_no, reason, from_month, to_month, status, set_by)
                     VALUES (90001, -1, 'CASE-2.4', '监管取证', ?, ?, 'ACTIVE', 2001)
                     """)) {
            statement.setString(1, month.format(SUFFIX));
            statement.setString(2, month.format(SUFFIX));
            statement.executeUpdate();
        }
        return 90001L;
    }

    private void releaseHold(long id) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE fenglin_hub.hub_audit_legal_hold
                       SET status = 'RELEASED', released_at = now(), released_by = 2001,
                           release_reason = '取证结束'
                     WHERE id = %d
                    """.formatted(id));
        }
    }

    private void expireRegretWindow(YearMonth month) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE fenglin_hub.hub_audit_partition_retirement
                       SET retire_after = now() - interval '1 hour',
                           purge_after = now() - interval '1 hour'
                     WHERE partition_key = '%s'
                    """.formatted(month.format(SUFFIX)));
        }
    }

    private boolean partitionExists(YearMonth month) throws Exception {
        return queryBoolean("SELECT to_regclass('fenglin_hub.hub_audit_log_"
                + month.format(SUFFIX) + "') IS NOT NULL");
    }

    private boolean retiredTableExists(YearMonth month) throws Exception {
        return queryBoolean("SELECT to_regclass('fenglin_hub.hub_audit_log_"
                + month.format(SUFFIX) + "_retired') IS NOT NULL");
    }

    private long chainRows(YearMonth month) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT count(*) FROM fenglin_hub.hub_audit_chain"
                     + " WHERE partition_key = '" + month.format(SUFFIX) + "'")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private boolean archiveFiles(YearMonth month, long tenantId) {
        Path base = ARCHIVE_DIR.resolve("audit").resolve(String.valueOf(tenantId))
                .resolve(month.format(SUFFIX));
        return Files.isRegularFile(base.resolve("logs.csv.gz"))
                && Files.isRegularFile(base.resolve("chain.jsonl.gz"))
                && Files.isRegularFile(base.resolve("manifest.json"));
    }

    private boolean queryBoolean(String sql) throws Exception {
        try (Connection connection = ownerConnection(); Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getBoolean(1);
        }
    }

    private HttpResult get(String path, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        headers.forEach(httpHeaders::set);
        ResponseEntity<String> response = restTemplate.exchange("http://localhost:" + port + path,
                HttpMethod.GET, new HttpEntity<>(null, httpHeaders), String.class);
        try {
            return new HttpResult(response.getStatusCode().value(), objectMapper.readTree(response.getBody()));
        } catch (Exception ex) {
            throw new IllegalStateException("响应不是合法 JSON: " + response.getBody(), ex);
        }
    }

    private Connection ownerConnection() throws Exception {
        return DriverManager.getConnection(JDBC_URL, "postgres", "");
    }

    private record HttpResult(int status, JsonNode body) {
    }

    /**
     * 可切换失败的对象存储包装：仅用于验证“归档失败绝不 DETACH”。
     */
    static class ToggleStorage implements AuditArchiveStorage {

        static volatile boolean fail;

        private final AuditArchiveStorage delegate = new LocalAuditArchiveStorage(ARCHIVE_DIR);

        @Override
        public String wormMode() {
            return delegate.wormMode();
        }

        @Override
        public StoredObject put(String objectKey, byte[] content, Instant retainUntil) {
            if (fail) {
                throw new IllegalStateException("模拟对象存储失败");
            }
            return delegate.put(objectKey, content, retainUntil);
        }

        @Override
        public byte[] get(String objectKey) {
            return delegate.get(objectKey);
        }

        @Override
        public String objectKey(String uri) {
            return delegate.objectKey(uri);
        }
    }
}
