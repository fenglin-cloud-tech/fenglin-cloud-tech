package com.fenglin.cloud.tenant.suite;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 召回/弃用阻断安装与升级（AC-01-08）：投影状态优先于旧目录，已装租户不受影响。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:suite_recall;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SuiteRecallBlockTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_recall";
    private static String installId;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedRecalledProjection() {
        jdbc.update("""
                MERGE INTO tenant (tenant_id, tenant_code, tenant_name, isolation_level,
                    plan_code, status, seat_quota, created_at)
                KEY (tenant_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, TENANT, "recall", "召回验证租户", 2, "ENTERPRISE", "ACTIVE", 50,
                Timestamp.from(Instant.now()));
        jdbc.update("""
                MERGE INTO suite_catalog_projection (suite_code, version, manifest_json,
                    config_schema_json, checksum, signature_key_id, status, replacement, synced_at)
                KEY (suite_code, version) VALUES (?, ?, '{}', NULL, ?, NULL, 'REVOKED', ?, ?)
                """, "test-suite", "1.1.0", "b".repeat(64), "1.0.0", Timestamp.from(Instant.now()));
    }

    @Test
    @Order(1)
    void recalledVersionCannotBeInstalled() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT + "/suite-installations"))
                        .header("Idempotency-Key", "recall-install-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suiteCode\":\"test-suite\",\"version\":\"1.1.0\","
                                + "\"mode\":\"PRODUCTION\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110201"));
    }

    @Test
    @Order(2)
    void upgradeToRecalledVersionIsBlocked() throws Exception {
        MvcResult installed = mockMvc.perform(
                        admin(post("/api/admin/tenants/" + TENANT + "/suite-installations"))
                                .header("Idempotency-Key", "recall-install-0002")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"suiteCode\":\"test-suite\",\"version\":\"1.0.0\","
                                        + "\"mode\":\"PRODUCTION\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("INSTALLED"))
                .andReturn();
        installId = data(installed).path("installId").asText();

        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations/" + installId + "/upgrade"))
                        .header("Idempotency-Key", "recall-upgrade-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":\"1.1.0\",\"billingMode\":\"SUBSCRIPTION\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110203"));

        // 已装 1.0.0 不受影响（召回只阻断新增，不自动卸载）
        assertThat(jdbc.queryForObject("""
                SELECT suite_version FROM tenant_suite_install
                 WHERE tenant_id = ? AND status = 'INSTALLED'
                """, String.class, TENANT)).isEqualTo("1.0.0");
    }

    private JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_platform")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN")
                .header("X-FL-Tenant", TENANT);
    }
}
