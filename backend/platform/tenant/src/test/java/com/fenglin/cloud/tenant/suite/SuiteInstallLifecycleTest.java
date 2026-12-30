package com.fenglin.cloud.tenant.suite;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 套件引擎主流程：目录 → 安装幂等 → 权益/开关 → 升级 → 卸载 → 审计。
 * 使用测试内容包（含 1.0.0/1.1.0 两个版本），安装模式为 SYNC 以便确定性断言。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:suite_engine;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SuiteInstallLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static String installId;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void catalogListDetailAndMatrix() throws Exception {
        mockMvc.perform(admin(get("/api/admin/suites")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].suiteCode").value("test-suite"))
                .andExpect(jsonPath("$.data.items[0].latestVersion").value("1.1.0"))
                .andExpect(jsonPath("$.data.items[0].unitCount").value(3))
                .andExpect(jsonPath("$.data.items[0].requiredCount").value(2));

        mockMvc.perform(admin(get("/api/admin/suites/test-suite")
                        .param("version", "1.0.0")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.version").value("1.0.0"))
                .andExpect(jsonPath("$.data.units.length()").value(3))
                .andExpect(jsonPath("$.data.menus.length()").value(3))
                .andExpect(jsonPath("$.data.roles[?(@.roleCode == 'TEST_AR_CLERK')]")
                        .exists())
                .andExpect(jsonPath("$.data.masterData.length()").value(4));

        mockMvc.perform(admin(get("/api/admin/suites/unit-matrix")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.suites[0].suiteCode").value("test-suite"))
                .andExpect(jsonPath("$.data.units.length()").value(3));
    }

    @Test
    @Order(2)
    void installIsIdempotentAndRejectsNewKeyWhenInstalled() throws Exception {
        String body = installBody("1.0.0", false);
        MvcResult first = mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .header("Idempotency-Key", "install-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("INSTALLED"))
                .andExpect(jsonPath("$.data.suiteVersion").value("1.0.0"))
                .andReturn();
        installId = data(first).path("installId").asText();
        assertThat(installId).startsWith("ins_");

        mockMvc.perform(admin(get("/api/admin/tenants/" + TENANT
                        + "/suite-installations/" + installId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result.units").value(
                        org.hamcrest.Matchers.contains("P0-1", "P1-3")))
                .andExpect(jsonPath("$.data.result.appIds").value(
                        org.hamcrest.Matchers.contains("fl-exp", "fl-fin-ar")))
                .andExpect(jsonPath("$.data.result.roles").value(
                        org.hamcrest.Matchers.hasItem("TEST_AR_CLERK")))
                .andExpect(jsonPath("$.data.result.masterDataRows").value(4))
                .andExpect(jsonPath("$.data.steps[?(@.stepCode == 'ACTIVATE')].status").value(
                        org.hamcrest.Matchers.contains("DONE")));

        // 相同幂等键 + 相同请求：返回同一 installId，不新建实例
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .header("Idempotency-Key", "install-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.installId").value(installId));
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_install WHERE tenant_id = ?
                """, Integer.class, TENANT);
        assertThat(count).isEqualTo(1);

        // 相同幂等键 + 不同请求：FL110206
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .header("Idempotency-Key", "install-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(installBody("1.0.0", true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110206"));

        // 新幂等键但套件已安装：FL110203
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .header("Idempotency-Key", "install-key-0002")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL110203"));

        // 缺少幂等键：400 FL110101
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL110101"));
    }

    @Test
    @Order(3)
    void entitlementSnapshotAndManualFeatureFlag() throws Exception {
        mockMvc.perform(asTenant(get("/api/tenants/current/entitlements"), "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units").value(
                        org.hamcrest.Matchers.contains("P0-1", "P1-3")))
                .andExpect(jsonPath("$.data.features['unit.P0-1.enabled']").value(true))
                .andExpect(jsonPath("$.data.features['unit.P1-5.enabled']").doesNotExist())
                .andExpect(jsonPath("$.data.routes['/api/fin']").exists());

        mockMvc.perform(admin(put("/api/admin/tenants/" + TENANT
                        + "/feature-flags/unit.P0-1.enabled"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"reason\":\"灰度关闭\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(asTenant(get("/api/tenants/current/entitlements"), "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.features['unit.P0-1.enabled']").value(false));
    }

    @Test
    @Order(4)
    void upgradeSwitchesUnitsAndKeepsManualFlag() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations/" + installId + "/upgrade"))
                        .header("Idempotency-Key", "upgrade-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":\"1.1.0\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("INSTALLED"))
                .andExpect(jsonPath("$.data.suiteVersion").value("1.1.0"))
                .andExpect(jsonPath("$.data.result.units").value(
                        org.hamcrest.Matchers.contains("P0-1", "P1-4")));

        mockMvc.perform(asTenant(get("/api/tenants/current/entitlements"), "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units").value(
                        org.hamcrest.Matchers.contains("P0-1", "P1-4")))
                .andExpect(jsonPath("$.data.features['test.expense.autoAudit']").value(true))
                .andExpect(jsonPath("$.data.features['unit.P0-1.enabled']").value(false));

        String p13 = jdbc.queryForObject("""
                SELECT status FROM tenant_unit_subscription
                 WHERE tenant_id = ? AND unit_code = 'P1-3' AND source = 'SUITE'
                """, String.class, TENANT);
        assertThat(p13).isEqualTo("DISABLED");
    }

    @Test
    @Order(5)
    void uninstallRevokesUnitsAndWritesAudit() throws Exception {
        mockMvc.perform(admin(delete("/api/admin/tenants/" + TENANT
                        + "/suite-installations/" + installId))
                        .header("Idempotency-Key", "uninstall-key-0001"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("UNINSTALLED"));

        mockMvc.perform(asTenant(get("/api/tenants/current/entitlements"), "workbench:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.units.length()").value(0));

        Integer audits = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event
                 WHERE topic = 'fl.audit.event' AND payload LIKE '%SUITE_UNINSTALL%'
                """, Integer.class);
        assertThat(audits).isGreaterThanOrEqualTo(1);
        Integer installAudits = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event
                 WHERE topic = 'fl.audit.event' AND payload LIKE '%SUITE_INSTALL%'
                """, Integer.class);
        assertThat(installAudits).isGreaterThanOrEqualTo(1);
    }

    @Test
    @Order(6)
    void sampleDataIsMaterializedWhenConfirmed() throws Exception {
        mockMvc.perform(admin(post("/api/admin/tenants/" + TENANT
                        + "/suite-installations"))
                        .header("Idempotency-Key", "install-key-0100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(installBody("1.0.0", true)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("INSTALLED"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.result.sampleDocuments").value(1));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_bootstrap
                 WHERE tenant_id = ? AND bootstrap_type = 'SAMPLE_DOCUMENT' AND sample_flag = TRUE
                """, Integer.class, TENANT)).isEqualTo(1);
    }

    private String installBody(String version, boolean sample) {
        return """
                {"suiteCode":"test-suite","version":"%s","mode":"PRODUCTION",
                 "sampleData":%s,"confirmSampleData":%s}
                """.formatted(version, sample, sample);
    }

    private JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private static org.springframework.test.web.servlet.request
            .MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_admin")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN");
    }

    private static org.springframework.test.web.servlet.request
            .MockHttpServletRequestBuilder asTenant(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder,
            String permission) {
        return builder.header("X-FL-User", "u_demo")
                .header("X-FL-User-Name", "演示用户")
                .header("X-FL-Tenant", TENANT)
                .header("X-FL-Roles", "EMPLOYEE")
                .header("X-FL-Perms", permission);
    }
}
