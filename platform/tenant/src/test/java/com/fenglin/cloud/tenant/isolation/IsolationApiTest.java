package com.fenglin.cloud.tenant.isolation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * L1/L2 隔离 API 全链路（H2 多 schema）：
 * 隔离档案 → 申请升级 → 预检/备份/克隆/追平/校验 → 切流 → 72h 回滚 → 备份恢复。
 *
 * <p>真实 PostgreSQL 的事务级 {@code SET LOCAL search_path}、逻辑复制槽与
 * pg_dump/PITR 需 Testcontainers；本环境无 Docker，相关边界在 rls 模块测试与
 * 交付报告中说明。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:isolation_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC",
        "fl.tenancy.isolation.migration-mode=SYNC",
        "fl.tenancy.isolation.observe-sweep-ms=3600000"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Import(IsolationApiTest.ClockConfig.class)
class IsolationApiTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_iso";
    private static final MutableClock CLOCK = new MutableClock(
            Instant.parse("2026-12-20T08:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private com.fenglin.cloud.rls.TenantDataSourceRegistry l2Registry;

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        Clock isolationTestClock() {
            return CLOCK;
        }

        /** L2 独立实例用独立 H2 库模拟；生产由 L2DataSourceRegistry 解析 KMS 引用。 */
        @Bean(destroyMethod = "close")
        @Primary
        com.fenglin.cloud.rls.TenantDataSourceRegistry testL2Registry() {
            com.zaxxer.hikari.HikariDataSource dataSource =
                    new com.zaxxer.hikari.HikariDataSource();
            dataSource.setJdbcUrl("jdbc:h2:mem:isolation_l2;MODE=PostgreSQL;"
                    + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
            dataSource.setMaximumPoolSize(5);
            dataSource.setPoolName("test-l2");
            return new com.fenglin.cloud.rls.TenantDataSourceRegistry() {
                @Override
                public javax.sql.DataSource resolve(com.fenglin.cloud.rls.TenantRoute route) {
                    return dataSource;
                }

                public void close() {
                    dataSource.close();
                }
            };
        }
    }

    @BeforeEach
    void setUp() {
        CLOCK.set(Instant.parse("2026-12-20T08:00:00Z"));
        jdbc.update("DELETE FROM tenant_isolation_migration_step");
        jdbc.update("DELETE FROM tenant_isolation_migration");
        jdbc.update("DELETE FROM tenant_backup");
        jdbc.update("DELETE FROM tenant_db_route");
        jdbc.update("DELETE FROM tenant");
        jdbc.update("DROP SCHEMA IF EXISTS t_iso CASCADE");
        jdbc.update("""
                INSERT INTO tenant (tenant_id, tenant_code, tenant_name, isolation_level, plan_code,
                    status, seat_quota, created_at, updated_at, entitlement_version, industry_code)
                VALUES (?, 'iso', '隔离测试公司', 0, 'PRO', 'ACTIVE', 100, CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, 0, 'GENERAL')
                """, TENANT);
        jdbc.update("""
                INSERT INTO tenant_db_route (route_id, tenant_id, level, cluster_code,
                    database_name, schema_name, shard_key, dsn_secret_ref, max_pool_size, status,
                    decision_reason, data_region, version, updated_at)
                VALUES ('rte_l0_tnt_iso', ?, 0, 'pg-cluster-a', 'fl_tenant', NULL, 0, '', 8,
                    'ACTIVE', '测试初始 L0 路由', 'cn-east-1', 1, CURRENT_TIMESTAMP)
                """, TENANT);
        jdbc.update("DROP TABLE IF EXISTS public.iso_doc");
        try (var connection = l2Registry.resolve(new com.fenglin.cloud.rls.TenantRoute(
                "stub", TENANT, 2, "dedicated-east", "fl_tenant_iso", null, 0,
                "secret://fl/l2/dedicated-east", 20, "ACTIVE", 1)).getConnection();
             var statement = connection.createStatement()) {
            assertThat(connection.getMetaData().getURL()).contains("isolation_l2");
            statement.execute("DROP TABLE IF EXISTS public.iso_doc");
        } catch (Exception ex) {
            throw new IllegalStateException("初始化 L2 测试库失败", ex);
        }
        jdbc.update("""
                CREATE TABLE public.iso_doc (
                    id VARCHAR(32) PRIMARY KEY,
                    tenant_id VARCHAR(32) NOT NULL,
                    title VARCHAR(100),
                    amount DECIMAL(12,2),
                    updated_at TIMESTAMP
                )
                """);
        jdbc.update("""
                INSERT INTO public.iso_doc VALUES
                    ('d1', ?, '差旅报销', 100.00, CURRENT_TIMESTAMP),
                    ('d2', ?, '采购申请', 200.00, CURRENT_TIMESTAMP)
                """, TENANT, TENANT);
        jdbc.update("""
                INSERT INTO public.iso_doc VALUES
                    ('o1', 'tnt_other', '其他租户数据', 999.00, CURRENT_TIMESTAMP)
                """);
    }

    @Test
    @Order(1)
    void upgradeCutoverAndRollbackWithin72Hours() throws Exception {
        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L0"))
                .andExpect(jsonPath("$.data.dbRouteId").value("rte_l0_tnt_iso"))
                .andExpect(jsonPath("$.data.backup.policy").value("SHARED_LOGICAL"));

        MvcResult accepted = mockMvc.perform(admin(put(
                        "/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "iso-change-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetLevel":"L1","reason":"金融客户要求逻辑隔离",
                                 "targetRegion":"cn-east-1","approverIds":["u_arch"]}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andReturn();
        String migrationId = MAPPER.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("migrationId").asText();

        MvcResult detail = mockMvc.perform(admin(get(
                        "/api/admin/isolation/migrations/" + migrationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andExpect(jsonPath("$.data.verification.passed").value(true))
                .andExpect(jsonPath("$.data.confirmToken").isNotEmpty())
                .andReturn();
        String confirmToken = MAPPER.readTree(detail.getResponse().getContentAsString())
                .path("data").path("confirmToken").asText();

        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/cutover"))
                        .header("Idempotency-Key", "iso-cutover-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmToken\":\"" + confirmToken + "\",\"dryRun\":false}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("OBSERVING"))
                .andExpect(jsonPath("$.data.cutoverDeadline").isNotEmpty());

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L1"))
                .andExpect(jsonPath("$.data.schemaName").value("t_iso"));

        mockMvc.perform(get("/api/internal/tenant/route").header("X-FL-Tenant", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L1"))
                .andExpect(jsonPath("$.data.schemaName").value("t_iso"))
                .andExpect(jsonPath("$.data.version").value(2));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM t_iso.iso_doc WHERE tenant_id = ?",
                Integer.class, TENANT)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM t_iso.iso_doc WHERE tenant_id = 'tnt_other'",
                Integer.class)).isZero();

        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/rollback"))
                        .header("Idempotency-Key", "iso-rollback-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"业务验证不通过\",\"restoreFrom\":\"SOURCE_LIVE\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("ROLLED_BACK"));

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L0"))
                .andExpect(jsonPath("$.data.schemaName").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @Order(2)
    void rollbackAfterObservationWindowIsRejected() throws Exception {
        String migrationId = migrateToL1();
        CLOCK.advance(Duration.ofHours(73));

        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/rollback"))
                        .header("Idempotency-Key", "iso-rollback-late")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"超期回滚\",\"restoreFrom\":\"SOURCE_LIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL170106"));

        mockMvc.perform(admin(get("/api/admin/isolation/migrations/" + migrationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));
    }

    @Test
    @Order(3)
    void backupVerifiesAndRestoreCanActivateNewSchema() throws Exception {
        migrateToL1();

        MvcResult backup = mockMvc.perform(admin(post(
                        "/api/admin/tenants/" + TENANT + "/backups"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"kind\":\"MANUAL\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("VERIFIED"))
                .andExpect(jsonPath("$.data.rowCount").value(2))
                .andReturn();
        String backupId = MAPPER.readTree(backup.getResponse().getContentAsString())
                .path("data").path("backupId").asText();

        MvcResult restore = mockMvc.perform(admin(post(
                        "/api/admin/isolation/backups/" + backupId + "/restore"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activate\":true,\"reason\":\"演练恢复\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.passed").value(true))
                .andReturn();
        String restoredSchema = MAPPER.readTree(restore.getResponse().getContentAsString())
                .path("data").path("targetSchema").asText();
        assertThat(restoredSchema).startsWith("rs_iso_");

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L1"))
                .andExpect(jsonPath("$.data.schemaName").value(restoredSchema));
    }

    @Test
    @Order(4)
    void l2DedicatedInstanceUpgradeAndRollback() throws Exception {
        MvcResult accepted = mockMvc.perform(admin(put(
                        "/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "iso-l2-change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetLevel\":\"L2\",\"reason\":\"金融客户要求独立实例\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.targetLevel").value("L2"))
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andReturn();
        String migrationId = MAPPER.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("migrationId").asText();
        MvcResult detail = mockMvc.perform(admin(get(
                        "/api/admin/isolation/migrations/" + migrationId)))
                .andExpect(status().isOk()).andReturn();
        String token = MAPPER.readTree(detail.getResponse().getContentAsString())
                .path("data").path("confirmToken").asText();

        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/cutover"))
                        .header("Idempotency-Key", "iso-l2-cutover")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmToken\":\"" + token + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("OBSERVING"));

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L2"))
                .andExpect(jsonPath("$.data.dedicatedInstance").value("dbi_l2s_east"))
                .andExpect(jsonPath("$.data.schemaName").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.backup.policy").value("PHYSICAL_PITR"));

        try (var connection = l2Registry.resolve(new com.fenglin.cloud.rls.TenantRoute(
                "stub", TENANT, 2, "dedicated-east", "fl_tenant_iso", null, 0,
                "secret://fl/l2/dedicated-east", 20, "ACTIVE", 1)).getConnection();
             var statement = connection.createStatement();
             var rs = statement.executeQuery(
                     "SELECT COUNT(*) FROM public.iso_doc WHERE tenant_id = '" + TENANT + "'")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(2);
        }

        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/rollback"))
                        .header("Idempotency-Key", "iso-l2-rollback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"L2 演练回滚\",\"restoreFrom\":\"SOURCE_LIVE\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("ROLLED_BACK"));

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT + "/isolation")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("L0"));
    }

    @Test
    @Order(5)
    void idempotencyAndRouteNotFound() throws Exception {
        String body = """
                {"targetLevel":"L1","reason":"幂等测试"}
                """;
        MvcResult first = mockMvc.perform(admin(put(
                        "/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "same-key-001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted()).andReturn();
        String firstId = MAPPER.readTree(first.getResponse().getContentAsString())
                .path("data").path("migrationId").asText();
        MvcResult second = mockMvc.perform(admin(put(
                        "/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "same-key-001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted()).andReturn();
        assertThat(MAPPER.readTree(second.getResponse().getContentAsString())
                .path("data").path("migrationId").asText()).isEqualTo(firstId);

        mockMvc.perform(admin(put("/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "same-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetLevel\":\"L2\",\"reason\":\"不同请求\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL170109"));

        mockMvc.perform(get("/api/internal/tenant/route")
                        .header("X-FL-Tenant", "tnt_unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL170104"));

        mockMvc.perform(admin(get("/api/admin/isolation/routes"))
                        .param("level", "L0").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.total").value(1))
                .andExpect(jsonPath("$.data.items[0].tenantId").value(TENANT));
    }

    private String migrateToL1() throws Exception {
        MvcResult accepted = mockMvc.perform(admin(put(
                        "/api/admin/tenants/" + TENANT + "/isolation"))
                        .header("Idempotency-Key", "migrate-" + System.nanoTime())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetLevel\":\"L1\",\"reason\":\"迁移测试\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andReturn();
        String migrationId = MAPPER.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("migrationId").asText();
        MvcResult detail = mockMvc.perform(admin(get(
                        "/api/admin/isolation/migrations/" + migrationId)))
                .andExpect(status().isOk()).andReturn();
        String token = MAPPER.readTree(detail.getResponse().getContentAsString())
                .path("data").path("confirmToken").asText();
        mockMvc.perform(admin(post("/api/admin/isolation/migrations/" + migrationId + "/cutover"))
                        .header("Idempotency-Key", "cutover-" + migrationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmToken\":\"" + token + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("OBSERVING"));
        return migrationId;
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }

    static final class MutableClock extends Clock {

        private volatile Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            this.instant = this.instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
